package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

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
        double[] points = new double[80 * 4];
        trace: while (reach < range) {
            int used = BloodRules.cliffs_trace(direction.getX(), direction.getY(), direction.getZ(), reach, range, true, points);
            for (int p = 0; p < used; p += 4) {
                Location step = eye.clone().add(points[p], points[p + 1], points[p + 2]);
                if (!BlockSource.loaded(step) || !world.isChunkLoaded(step.getBlockX() >> 4, previous.getBlockZ() >> 4)
                        || !world.isChunkLoaded(previous.getBlockX() >> 4, step.getBlockZ() >> 4)) break trace;
                reach = points[p + 3];
                previous = step;
            }
        }
        if (reach <= 0) return null;
        var hit = world.rayTraceBlocks(eye, direction, reach, FluidCollisionMode.ALWAYS, false);
        var gate888 = BloodGate.ShapePlan_aimed_gate1.observe(hit == null);
        if (gate888.probe == 2) gate888 = gate888.observe(hit.getHitBlock() == null);
        if (gate888.accept()) return null;
        var gate889 = BloodGate.ShapePlan_aimed_gate2.observe(selecting);
        if (gate889.probe == 2) gate889 = gate889.observe(cast instanceof IceAbility);
        if (gate889.probe == 3) gate889 = gate889.observe(hit.getHitBlock().getType() == Material.WATER);
        if (gate889.accept()) {
            hit = world.rayTraceBlocks(eye, direction, reach, FluidCollisionMode.NEVER, false);
            var gate890 = BloodGate.ShapePlan_aimed_gate3.observe(hit == null);
            if (gate890.probe == 2) gate890 = gate890.observe(hit.getHitBlock() == null);
            if (gate890.accept()) return null;
        }
        double length = hit.getHitPosition().distance(eye.toVector());
        Block prior = null;
        for (double t = 0; t < length;) {
            int used = BloodRules.cliffs_trace(direction.getX(), direction.getY(), direction.getZ(), t, length, false, points);
            for (int p = 0; p < used; p += 4) {
                t = points[p + 3];
                var point = eye.clone().add(points[p], points[p + 1], points[p + 2]);
                if (!BlockSource.loaded(point)) return null;
                var cell = point.getBlock();
                if (cell.equals(prior)) continue;
                var gate891 = BloodGate.ShapePlan_aimed_gate4.observe(cell.getType() == Material.LAVA);
                if (gate891.probe == 2) gate891 = gate891.observe(CastChecks.permitted(cast, point));
                if (gate891.accept()) return null;
                prior = cell;
            }
        }
        return new Target(hit.getHitBlock(), hit.getHitBlockFace());
    }

    static boolean material(CoreAbility cast, Material type) {
        var gate892 = BloodGate.ShapePlan_material_gate1.observe(type.isAir());
        if (gate892.probe == 2) gate892 = gate892.observe(type == Material.LAVA);
        if (gate892.probe == 3) gate892 = gate892.observe(type == Material.WATER);
        if (gate892.probe == 4) gate892 = gate892.observe(type.name().endsWith("CAULDRON"));
        if (gate892.accept()) return false;
        var profile = cast.getBendingPlayer();
        if (cast instanceof IceAbility)
            return profile.canIcebend() && (ElementalAbility.isIce(type) || ElementalAbility.isSnow(type));
        if (ElementalAbility.isMetal(type)) return profile.canMetalbend();
        if (ElementalAbility.isSand(type)) return profile.canSandbend();
        var decision520 = BloodGate.ShapePlan_material_decision1.observe(ElementalAbility.isEarth(type));
        if (decision520.probe == 2) decision520 = decision520.observe(ElementalAbility.isMud(type));
        return decision520.accept();
    }

    static boolean selectable(CoreAbility cast, Block block, double range) {
        var gate893 = BloodGate.ShapePlan_selectable_gate1.observe(TempBlock.loaded(block));
        if (gate893.probe == 2) gate893 = gate893.observe(within(cast, block, range, 1));
        if (gate893.accept()) return false;
        var expected = block.getBlockData();
        return material(cast, expected.getMaterial()) && !(expected instanceof Waterlogged wet && wet.isWaterlogged())
                && PermanentTerrain.available(cast, block) && expected.equals(block.getBlockData());
    }

    static boolean within(CoreAbility cast, Block block, double distance) {
        return within(cast, block, distance, 0);
    }

    private static boolean within(CoreAbility cast, Block block, double distance, int purpose) {
        Location eye = cast.getPlayer().getEyeLocation();
        var decision521 = BloodGate.ShapePlan_within_decision1.observe(eye.getWorld() == block.getWorld());
        if (decision521.probe == 2) decision521 = decision521.observe(BloodRules.finallandscape_reach(eye.getX(), eye.getY(), eye.getZ(), block.getX(), block.getY(), block.getZ(), distance, purpose));
        return decision521.accept();
    }

    static List<Cell> select(CoreAbility cast, Target target, int mode, boolean raise, double range) {
        var origin = target.block();
        var look = GeneralMethods.getBendingEye(cast.getPlayer()).getDirection();
        int face = target.face() == BlockFace.UP ? 1 : target.face() == BlockFace.DOWN ? -1 : 0;
        int[] cells = new int[9 * 6];
        int total = com.projectsevenhavens.util.BloodRules.stone_shape(mode, face, raise, look.getX(), look.getZ(), cells);
        Block[] sources = new Block[9], destinations = new Block[9];
        int valid = 0;
        for (int i = 0; i < total; i++) {
            int p = i * 6;
            Block cell = origin.getRelative(cells[p], cells[p + 1], cells[p + 2]);
            var gate894 = BloodGate.ShapePlan_select_gate1.observe(TempBlock.loaded(cell));
            if (gate894.probe == 2) gate894 = gate894.observe(material(cast, cell.getType()));
            if (gate894.probe == 3) gate894 = gate894.observe(within(cast, cell, range, 2));
            if (gate894.accept()) continue;
            sources[valid] = cell;
            destinations[valid] = cell.getRelative(cells[p + 3], cells[p + 4], cells[p + 5]);
            if (i != valid) System.arraycopy(cells, p, cells, valid * 6, 6);
            valid++;
        }

        // Connectivity precedes protection checks. Keep connected shapes atomic.
        var connected = new LinkedHashMap<Block, Block>();
        int[] order = new int[9];
        int count = com.projectsevenhavens.util.BloodRules.stone_connected(cells, valid, order);
        for (int i = 0; i < count; i++) connected.put(sources[order[i]], destinations[order[i]]);
        return plan(connected);
    }

    static List<Cell> plan(Map<Block, Block> moves) {
        var decision522 = BloodGate.ShapePlan_plan_decision1.observe(moves.isEmpty());
        if (decision522.probe == 2) decision522 = decision522.observe(BloodTuning.Quota_ShapePlan_moves.retain(moves.size()));
        if (decision522.accept()) return List.of();
        var cells = new LinkedHashSet<>(moves.keySet());
        var destinations = new LinkedHashMap<Block, BlockData>();
        for (var move : moves.entrySet()) {
            var from = move.getKey();
            var to = move.getValue();
            var gate895 = BloodGate.ShapePlan_plan_gate1.observe(TempBlock.loaded(from));
            if (gate895.probe == 2) gate895 = gate895.observe(TempBlock.loaded(to));
            if (gate895.probe == 3) gate895 = gate895.observe(from.getWorld() != to.getWorld());
            if (gate895.probe == 4) gate895 = gate895.observe(from.equals(to));
            if (gate895.probe == 5) gate895 = gate895.observe(from.getType().isAir());
            if (gate895.probe == 6) gate895 = gate895.observe(destinations.put(to, from.getBlockData()) != null);
            if (gate895.probe == 7) gate895 = gate895.observe(sweep(from, to, cells));
            if (gate895.accept()) return List.of();
        }

        int[] edits = new int[cells.size() * 3];
        BlockData[] originals = new BlockData[cells.size()];
        int index = 0;
        for (Block block : cells) {
            if (!TempBlock.loaded(block)) return List.of();
            boolean source = moves.containsKey(block);
            BlockData before = block.getBlockData();
            originals[index] = before;
            edits[index * 3] = source ? 1 : 0;
            edits[index * 3 + 1] = before.getMaterial().isAir() ? 1 : 0;
            edits[index * 3 + 2] = destinations.containsKey(block) ? 1 : 0;
            index++;
            // Stop accessing the world as soon as the sweep meets occupied terrain.
            var liveBranch373 = BloodGate.ShapePlan_plan_branch1.observe(source);
            if (liveBranch373.probe == 2) liveBranch373 = liveBranch373.observe(before.getMaterial().isAir());
            if (liveBranch373.accept()) break;
        }
        if (!BloodRules.shape_edits(edits)) return List.of();
        var plan = new ArrayList<Cell>(cells.size());
        index = 0;
        for (Block block : cells) {
            var before = originals[index];
            var after = switch (edits[index++ * 3]) {
                case 2 -> destinations.get(block);
                case 1 -> Material.AIR.createBlockData();
                default -> before;
            };
            plan.add(new Cell(block, before, after));
        }
        return List.copyOf(plan);
    }

    // Between successive integer crossings the unit cube overlaps a constant set of cells.
    // Sampling each such interval also captures very short diagonal corner contacts.
    private static boolean sweep(Block from, Block to, LinkedHashSet<Block> cells) {
        int dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
        // At most sixty crossings, eight offsets per interval.
        int[] offsets = new int[60 * 8 * 3];
        int used = com.projectsevenhavens.util.BloodRules.stone_sweep(dx, dy, dz, offsets);
        if (used < 0) return false;
        for (int i = 0; i < used; i += 3) {
            cells.add(from.getRelative(offsets[i], offsets[i + 1], offsets[i + 2]));
            if (cells.size() > PermanentTerrain.MAX_CELLS) return false;
        }
        return cells.contains(to);
    }
}
