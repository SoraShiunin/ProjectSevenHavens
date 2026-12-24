package com.projectsevenhavens.firebending.lightning;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.LightningAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;

/** Shared, bounded physical routes. The caller controls lifetime, presentation and per-target hit limits. */
final class Conduction {
    private Conduction() {}
    private static final List<BlockFace> FACES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH,
            BlockFace.WEST, BlockFace.UP, BlockFace.DOWN);
    interface Receiver { boolean receive(Location sample); }
    private static final Map<Player, Receiver> CATCHERS = new HashMap<>();

    static void listen(Player player, Receiver receiver) { CATCHERS.put(player, receiver); }
    static void forget(Player player, Receiver receiver) { CATCHERS.remove(player, receiver); }

    static boolean redirect(LightningAbility cast, Location point) {
        return redirect(cast, point, player -> true);
    }

    static boolean redirect(CoreAbility cast, Location point, Predicate<? super Player> eligible) {
        if (CATCHERS.isEmpty() || CATCHERS.size() == 1 && CATCHERS.containsKey(cast.getPlayer())) return false;
        return point.getWorld().getNearbyEntities(point, 2.5, 2.5, 2.5, e ->
                        e instanceof Player p && p != cast.getPlayer() && p.isSneaking() && CATCHERS.containsKey(p)).stream()
                .map(Player.class::cast).sorted(Comparator.comparingDouble(p -> p.getEyeLocation().distanceSquared(point)))
                .anyMatch(p -> {
                    var receiver = CATCHERS.get(p);
                    return receiver != null && !cast.isRemoved() && eligible.test(p) && !cast.isRemoved() && receiver.receive(point);
                });
    }

    static boolean rod(Block block) {
        return Reaction.ELECTRICITY_CONDUCTS_METAL.enabled() && block.getType() == Material.LIGHTNING_ROD;
    }

    static boolean copper(Block block) {
        return Reaction.ELECTRICITY_CONDUCTS_METAL.enabled() && block.getType().name().contains("COPPER");
    }

    static boolean wet(Block block, boolean ice) {
        return Reaction.ELECTRICITY_CONDUCTS_WATER.enabled() && (ElementalAbility.isWater(block)
                || ice && ElementalAbility.isIce(block));
    }

    static Location center(Block block) { return block.getLocation().add(.5,.5,.5); }

    record Edge(Block from, Block to) {
        Location start() { return center(from); }
        Location end() { return center(to); }
    }

    /** Only contiguous six-face neighbors can carry current. A diagonal, air gap or protected cell stops it. */
    static List<Edge> connected(LightningAbility owner, Block root, boolean ice, double radius, int max) {
        return connected(owner, root, block -> wet(block, ice), radius, max);
    }

    static List<Edge> connected(LightningAbility owner, Block root, Predicate<Block> conducts, double radius, int max) {
        return connected(owner, root, conducts, radius, max, max);
    }

    /** Follow the actual route around corners. A two-cell depth never lights a six-cell detour. */
    static List<Edge> connected(LightningAbility owner, Block root, Predicate<Block> conducts, double radius, int max, int depth) {
        if (depth <= 0 || !conducts.test(root) || !owner.allowed(center(root)) || !Double.isFinite(radius) || radius < 1 || max <= 0) return List.of();
        double squared = Math.pow(Math.min(radius, 16), 2);
        int limit = Math.min(max, 128);
        List<Edge> result = new ArrayList<>();
        var visited = new HashSet<Block>();
        var pending = new ArrayDeque<Block>();
        pending.add(root);
        visited.add(root);
        int remaining = 1;
        while (depth > 0 && !pending.isEmpty() && result.size() < limit && !owner.isRemoved()) {
            Block cell = pending.removeFirst();
            for (BlockFace face : FACES) {
                if (result.size() >= limit) break;
                Block next = cell.getRelative(face);
                Location at = center(next);
                if (!visited.add(next) || !BlockSource.loaded(at) || next.getLocation().distanceSquared(root.getLocation()) > squared
                        || !conducts.test(next) || !owner.allowed(at) || AirShield.blocksAttack(owner, center(cell), at)) continue;
                result.add(new Edge(cell, next));
                pending.addLast(next);
            }
            if (--remaining == 0) {
                remaining = pending.size();
                depth--;
            }
        }
        return result;
    }

    static boolean grounded(Block block) {
        for (int i = 1; i <= 64 && block.getY() - i >= block.getWorld().getMinHeight(); i++) {
            Block below = block.getRelative(0, -i, 0);
            if (!rod(below)) return GeneralMethods.isSolid(below);
        }
        return true;
    }

    static void power(LightningAbility owner, Block block, boolean chain, Map<Block, Long> rods) {
        for (int n = 0; n < (chain ? 64 : 1); n++) {
            if (owner.isRemoved() || block.getY() - n < block.getWorld().getMinHeight()) return;
            Block next = block.getRelative(0,-n,0);
            Location at = center(next);
            if (!owner.allowed(at) || !rod(next)) return;
            if (!rods.containsKey(next) && LightningRodPulses.acquire(owner, next)) {
                if (owner.isRemoved()) { LightningRodPulses.release(owner, next); return; }
                rods.put(next, CoreAbility.getCurrentTick() + 8);
                next.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, at, 6, .125,.125,.125,.05);
            }
        }
    }

    static void retire(LightningAbility owner, Map<Block, Long> rods, boolean all) {
        for (Map.Entry<Block, Long> entry : List.copyOf(rods.entrySet())) {
            if (all || entry.getValue() <= CoreAbility.getCurrentTick() || !owner.allowed(center(entry.getKey()))) {
                rods.remove(entry.getKey());
                LightningRodPulses.release(owner, entry.getKey());
            }
        }
    }

    static Block next(LightningAbility owner, Block start, Set<Block> visited, boolean arcCopper, boolean ice, double range) {
        if (!Reaction.ELECTRICITY_CONDUCTS_METAL.enabled() || !Double.isFinite(range)) return null;
        double radius = Math.clamp(range, 0, 16);
        int extent = (int) Math.ceil(radius);
        List<Block> candidates = new ArrayList<>();
        for (int x = -extent; x <= extent; x++) for (int z = -extent; z <= extent; z++) {
            if (!start.getWorld().isChunkLoaded((start.getX() + x) >> 4, (start.getZ() + z) >> 4)) continue;
            for (int y = -extent; y <= extent; y++) {
                if (x*x + y*y + z*z > radius * radius || start.getY() + y < start.getWorld().getMinHeight()
                        || start.getY() + y >= start.getWorld().getMaxHeight()) continue;
                Block next = start.getRelative(x,y,z);
                if (visited.contains(next)) continue;
                Material type = next.getType();
                if (type == Material.LIGHTNING_ROD || arcCopper && type.name().contains("COPPER")) candidates.add(next);
            }
        }
        candidates.sort(Comparator.comparingInt((Block target) -> target.getType() == Material.LIGHTNING_ROD ? 0 : 1)
                .thenComparingDouble(target -> start.getLocation().distanceSquared(target.getLocation())));
        int checked = 0;
        for (Block candidate : candidates) {
            if (owner.isRemoved() || ++checked > 96) break;
            if (!owner.allowed(center(candidate))) continue;
            Location from = start.getLocation().add(.5,.65,.5);
            Location to = candidate.getLocation().add(.5,.8,.5);
            Vector delta = to.toVector().subtract(from.toVector());
            int steps = (int) Math.ceil(delta.length() / .2);
            boolean clear = true;
            for (int n = 1; n < steps; n++) {
                Location at = from.clone().add(delta.clone().multiply(n / (double) steps));
                if (!owner.allowed(at)) { clear = false; break; }
                Block block = at.getBlock();
                if (!block.equals(start) && !block.equals(candidate) && !(ElementalAbility.isIce(block) ? ice && wet(block, true)
                        : block.isPassable() || block.isLiquid())) { clear = false; break; }
            }
            if (clear && !AirShield.blocksAttack(owner, from, to)) return candidate;
        }
        return null;
    }
}
