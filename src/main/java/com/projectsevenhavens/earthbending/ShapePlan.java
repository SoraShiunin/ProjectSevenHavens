package com.projectsevenhavens.earthbending;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.interaction.PermanentTerrain.Cell;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;

/** A move conserves the exact BlockData of each connected source, including overlapping columns. */
final class ShapePlan {
    private static final List<BlockFace> FACES = List.of(BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST,
            BlockFace.WEST, BlockFace.UP, BlockFace.DOWN);

    private ShapePlan() {}

    record Target(Block block, BlockFace face) {}

    /** Use the actual entry face even for shallow gazes. Only an ice selection can see through water. */
    static Target aimed(CoreAbility cast, double range, boolean selecting) {
        var eye = GeneralMethods.getBendingEye(cast.getPlayer());
        if (!BlockSource.loaded(eye)) return null;
        var direction = eye.getDirection();
        var world = eye.getWorld();
        double reach = 0;
        Location previous = eye;
        while (reach < range) {
            double next = Math.min(range, reach + .25);
            Location step = eye.clone().add(direction.clone().multiply(next));
            if (!BlockSource.loaded(step) || !world.isChunkLoaded(step.getBlockX() >> 4, previous.getBlockZ() >> 4)
                    || !world.isChunkLoaded(previous.getBlockX() >> 4, step.getBlockZ() >> 4)) break;
            reach = next;
            previous = step;
        }
        if (reach <= 0) return null;
        var hit = world.rayTraceBlocks(eye, direction, reach, FluidCollisionMode.ALWAYS, false);
        if (hit == null || hit.getHitBlock() == null) return null;
        if (selecting && cast instanceof IceAbility && hit.getHitBlock().getType() == Material.WATER) {
            hit = world.rayTraceBlocks(eye, direction, reach, FluidCollisionMode.NEVER, false);
            if (hit == null || hit.getHitBlock() == null) return null;
        }
        double length = hit.getHitPosition().distance(eye.toVector());
        Block prior = null;
        for (double t = 0; t < length; t += .2) {
            var point = eye.clone().add(direction.clone().multiply(t));
            if (!BlockSource.loaded(point)) return null;
            var cell = point.getBlock();
            if (cell.equals(prior)) continue;
            if (cell.getType() == Material.LAVA || !CastChecks.permitted(cast, point)) return null;
            prior = cell;
        }
        return new Target(hit.getHitBlock(), hit.getHitBlockFace());
    }

    static boolean material(CoreAbility cast, Material type) {
        if (type.isAir() || type == Material.LAVA || type == Material.WATER || type.name().endsWith("CAULDRON")) return false;
        var profile = cast.getBendingPlayer();
        if (cast instanceof IceAbility)
            return profile.canIcebend() && (ElementalAbility.isIce(type) || ElementalAbility.isSnow(type));
        if (ElementalAbility.isMetal(type)) return profile.canMetalbend();
        if (ElementalAbility.isSand(type)) return profile.canSandbend();
        return ElementalAbility.isEarth(type) || ElementalAbility.isMud(type);
    }

    static boolean selectable(CoreAbility cast, Block block, double range) {
        if (!TempBlock.loaded(block) || !within(cast, block, range + 1)) return false;
        var expected = block.getBlockData();
        return material(cast, expected.getMaterial()) && !(expected instanceof Waterlogged wet && wet.isWaterlogged())
                && PermanentTerrain.available(cast, block) && expected.equals(block.getBlockData());
    }

    static boolean within(CoreAbility cast, Block block, double distance) {
        Location eye = cast.getPlayer().getEyeLocation();
        return eye.getWorld() == block.getWorld()
                && eye.distanceSquared(block.getLocation().add(.5, .5, .5)) <= distance * distance;
    }

    static List<Cell> select(CoreAbility cast, Target target, int mode, boolean raise, double range) {
        var origin = target.block();
        var look = GeneralMethods.getBendingEye(cast.getPlayer()).getDirection();
        boolean alongX = Math.abs(look.getX()) > Math.abs(look.getZ());
        int fx = alongX ? (look.getX() < 0 ? -1 : 1) : 0;
        int fz = alongX ? 0 : (look.getZ() < 0 ? -1 : 1);
        int sign = raise ? 1 : -1;
        Map<Block, Block> candidates = new LinkedHashMap<>();
        for (int side = -1; side <= 1; side++) for (int row = 0; row < 3; row++) {
            if (mode == 0 && (side != 0 || row != 0) || mode == 3 && side != 0) continue;
            int vertical = target.face() == BlockFace.UP ? -row : target.face() == BlockFace.DOWN ? row : row - 1;
            int forward = mode == 2 ? row - 1 : mode == 4 ? row : 0;
            Block cell = origin.getRelative(fx * forward - fz * side,
                    mode == 1 || mode == 3 || mode == 5 ? vertical : 0, fz * forward + fx * side);
            if (!TempBlock.loaded(cell) || !material(cast, cell.getType()) || !within(cast, cell, range + 4)) continue;
            Block destination = mode == 5 ? cell.getRelative(sign * fx, 0, sign * fz)
                    : cell.getRelative(0, sign * (mode == 4 ? row + 1 : 1), 0);
            candidates.put(cell, destination);
        }

        // Determine connectivity before access checks so protection never silently clips a connected shape.
        var connected = new LinkedHashMap<Block, Block>();
        var queue = new ArrayDeque<Block>();
        queue.add(origin);
        while (!queue.isEmpty()) {
            var block = queue.removeFirst();
            var destination = candidates.remove(block);
            if (destination == null) continue;
            connected.put(block, destination);
            for (var face : FACES) queue.addLast(block.getRelative(face));
        }
        return plan(connected);
    }

    static List<Cell> plan(Map<Block, Block> moves) {
        if (moves.isEmpty() || moves.size() > 9) return List.of();
        var cells = new LinkedHashSet<>(moves.keySet());
        var destinations = new LinkedHashMap<Block, BlockData>();
        for (var move : moves.entrySet()) {
            var from = move.getKey();
            var to = move.getValue();
            if (!TempBlock.loaded(from) || !TempBlock.loaded(to) || from.getWorld() != to.getWorld()
                    || from.equals(to) || from.getType().isAir()
                    || destinations.put(to, from.getBlockData()) != null || !sweep(from, to, cells)) return List.of();
        }

        var plan = new ArrayList<Cell>(cells.size());
        for (Block block : cells) {
            if (!TempBlock.loaded(block)) return List.of();
            boolean source = moves.containsKey(block);
            var before = block.getBlockData();
            if (!source && !before.getMaterial().isAir()) return List.of();
            var after = destinations.get(block);
            if (after == null) after = source ? Material.AIR.createBlockData() : before;
            plan.add(new Cell(block, before, after));
        }
        return List.copyOf(plan);
    }

    // Between successive integer crossings the unit cube overlaps a constant set of cells.
    // Sampling each such interval also captures very short diagonal corner contacts.
    private static boolean sweep(Block from, Block to, LinkedHashSet<Block> cells) {
        int dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
        var crossings = new TreeSet<Double>();
        for (int steps : new int[]{Math.abs(dx), Math.abs(dy), Math.abs(dz)}) {
            if (steps > 20) return false;
            for (int i = 1; i <= steps; i++) crossings.add(i / (double) steps);
        }
        double start = 0;
        for (double end : crossings) {
            double t = (start + end) / 2;
            for (int x = (int) Math.floor(dx * t); x <= Math.ceil(dx * t); x++)
                for (int y = (int) Math.floor(dy * t); y <= Math.ceil(dy * t); y++)
                    for (int z = (int) Math.floor(dz * t); z <= Math.ceil(dz * t); z++) {
                        cells.add(from.getRelative(x, y, z));
                        if (cells.size() > PermanentTerrain.MAX_CELLS) return false;
                    }
            start = end;
        }
        return cells.contains(to);
    }
}
