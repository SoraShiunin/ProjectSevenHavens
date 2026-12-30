package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashMap;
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

    // Load only on first use, after the native rules are available.
    static final class Circuit {
        static final double catchRadius, targetRadius, fieldReach, anchorSquared, sightThreshold, sparkReach, boltClearance, minWaterStep;
        static final int pulseTicks, linkDelay, linkDepth, bodyDelay, bodyDepth, selfGuards, enemyGuards;
        static {
            double[] ranges = new double[8];
            int[] schedule = new int[7];
            if (!BloodRules.finalthunderhead_circuit(ranges, schedule)) throw new IllegalStateException("Lightning circuit bounds");
            catchRadius = ranges[0];
            targetRadius = ranges[1];
            fieldReach = ranges[2];
            anchorSquared = ranges[3];
            sightThreshold = ranges[4];
            sparkReach = ranges[5];
            boltClearance = ranges[6];
            minWaterStep = ranges[7];
            pulseTicks = schedule[0];
            linkDelay = schedule[1];
            linkDepth = schedule[2];
            bodyDelay = schedule[3];
            bodyDepth = schedule[4];
            selfGuards = schedule[5];
            enemyGuards = schedule[6];
        }
    }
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
        var gate1464 = BloodGate.Conduction_redirect_gate1.observe(CATCHERS.isEmpty());
        if (gate1464.probe == 2) gate1464 = gate1464.observe(CATCHERS.size() == 1);
        if (gate1464.probe == 3) gate1464 = gate1464.observe(CATCHERS.containsKey(cast.getPlayer()));
        if (gate1464.accept()) return false;
        List<Player> players = point.getWorld().getNearbyEntities(point, Circuit.catchRadius, Circuit.catchRadius, Circuit.catchRadius, e ->
                        e instanceof Player p && p != cast.getPlayer() && p.isSneaking() && CATCHERS.containsKey(p)).stream()
                .map(Player.class::cast).toList();
        if (players.isEmpty()) return false;
        int[] order = new int[players.size()];
        double[] keys = new double[players.size() * 2];
        for (int i = 0; i < players.size(); i++)
            keys[2 * i + 1] = players.get(i).getEyeLocation().distanceSquared(point);
        int count = BloodRules.storm_order(keys, order);
        for (int i = 0; i < count; i++) {
            Player p = players.get(order[i]);
            var receiver = CATCHERS.get(p);
            var gate1465 = BloodGate.Conduction_redirect_gate2.observe(receiver != null);
            if (gate1465.probe == 2) gate1465 = gate1465.observe(cast.isRemoved());
            if (gate1465.probe == 3) gate1465 = gate1465.observe(eligible.test(p));
            if (gate1465.probe == 4) gate1465 = gate1465.observe(cast.isRemoved());
            if (gate1465.probe == 5) gate1465 = gate1465.observe(receiver.receive(point));
            if (gate1465.accept()) return true;
        }
        return false;
    }

    static boolean rod(Block block) {
        var policy = BloodGate.Conduction_rod;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Reaction.ELECTRICITY_CONDUCTS_METAL.enabled();
                case 2 -> block.getType() == Material.LIGHTNING_ROD;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static boolean copper(Block block) {
        var policy = BloodGate.Conduction_copper;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Reaction.ELECTRICITY_CONDUCTS_METAL.enabled();
                case 2 -> block.getType().name().contains("COPPER");
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static boolean wet(Block block, boolean ice) {
        var policy = BloodGate.Conduction_wet;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Reaction.ELECTRICITY_CONDUCTS_WATER.enabled();
                case 2 -> ElementalAbility.isWater(block);
                case 3 -> ice;
                case 4 -> ElementalAbility.isIce(block);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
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
        var gate1466 = BloodGate.Conduction_connected_gate1.observe(depth <= 0);
        if (gate1466.probe == 2) gate1466 = gate1466.observe(conducts.test(root));
        if (gate1466.probe == 3) gate1466 = gate1466.observe(owner.allowed(center(root)));
        if (gate1466.probe == 4) gate1466 = gate1466.observe(Double.isFinite(radius));
        if (gate1466.probe == 5) gate1466 = gate1466.observe(radius < Circuit.minWaterStep);
        if (gate1466.probe == 6) gate1466 = gate1466.observe(max <= 0);
        if (gate1466.accept()) return List.of();
        List<Edge> result = new ArrayList<>();
        List<Block> front = List.of(root);
        int[] seen = new int[1198]; // 33 cubed, packed in groups of 30
        int[] xyz = new int[128 * 3], masks = new int[128];
        for (int layer = 0; !front.isEmpty(); layer++) {
            for (int i = 0; i < front.size(); i++) {
                Block cell = front.get(i);
                xyz[i * 3] = cell.getX() - root.getX();
                xyz[i * 3 + 1] = cell.getY() - root.getY();
                xyz[i * 3 + 2] = cell.getZ() - root.getZ();
            }
            int limit = BloodRules.charge_frontier(radius, max, depth, layer, result.size(), front.size(), xyz, seen, masks);
            if (limit <= 0) break;
            List<Block> pending = new ArrayList<>();
            for (int i = 0; i < front.size(); i++) {
                var gate1467 = BloodGate.Conduction_connected_gate2.observe(result.size() >= limit);
                if (gate1467.probe == 2) gate1467 = gate1467.observe(owner.isRemoved());
                if (gate1467.accept()) return result;
                Block cell = front.get(i);
                for (int side = 0; side < FACES.size() && result.size() < limit; side++) {
                    if ((masks[i] & (1 << side)) == 0) continue;
                    Block next = cell.getRelative(FACES.get(side));
                    Location at = center(next);
                    var gate1468 = BloodGate.Conduction_connected_gate3.observe(BlockSource.loaded(at));
                    if (gate1468.probe == 2) gate1468 = gate1468.observe(conducts.test(next));
                    if (gate1468.probe == 3) gate1468 = gate1468.observe(owner.allowed(at));
                    if (gate1468.probe == 4) gate1468 = gate1468.observe(AirShield.blocksAttack(owner, center(cell), at));
                    if (gate1468.accept()) continue;
                    result.add(new Edge(cell, next));
                    pending.add(next);
                }
            }
            front = pending;
        }
        return result;
    }

    static boolean grounded(Block block) {
        int limit = BloodRules.charge_column(block.getY(), block.getWorld().getMinHeight(), true, true);
        for (int i = 1; i <= limit; i++) {
            Block below = block.getRelative(0, -i, 0);
            if (!rod(below)) return GeneralMethods.isSolid(below);
        }
        return true;
    }

    static void power(LightningAbility owner, Block block, boolean chain, Map<Block, Long> rods) {
        if (owner.isRemoved()) return;
        int limit = BloodRules.charge_column(block.getY(), block.getWorld().getMinHeight(), chain, false);
        for (int n = 0; n < limit; n++) {
            var gate1469 = BloodGate.Conduction_power_gate1.observe(n > 0);
            if (gate1469.probe == 2) gate1469 = gate1469.observe(owner.isRemoved());
            if (gate1469.accept()) return;
            Block next = block.getRelative(0,-n,0);
            Location at = center(next);
            var gate1470 = BloodGate.Conduction_power_gate2.observe(owner.allowed(at));
            if (gate1470.probe == 2) gate1470 = gate1470.observe(rod(next));
            if (gate1470.accept()) return;
            var gate1471 = BloodGate.Conduction_power_gate3.observe(rods.containsKey(next));
            if (gate1471.probe == 2) gate1471 = gate1471.observe(LightningRodPulses.acquire(owner, next));
            if (gate1471.accept()) {
                if (owner.isRemoved()) { LightningRodPulses.release(owner, next); return; }
                rods.put(next, CoreAbility.getCurrentTick() + Circuit.pulseTicks);
                next.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, at, 6, .125,.125,.125,.05);
            }
        }
    }

    static void retire(LightningAbility owner, Map<Block, Long> rods, boolean all) {
        if (rods.isEmpty()) return;
        var entries = List.copyOf(rods.entrySet());
        long[] expiry = all ? null : new long[entries.size()];
        if (!all) {
            for (int i = 0; i < entries.size(); i++) expiry[i] = entries.get(i).getValue();
            BloodRules.finalthunderhead_expire(CoreAbility.getCurrentTick(), expiry);
        }
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            var gate1472 = BloodGate.Conduction_retire_gate1.observe(all);
            if (gate1472.probe == 2) gate1472 = gate1472.observe(expiry[i] != 0);
            if (gate1472.probe == 3) gate1472 = gate1472.observe(owner.allowed(center(entry.getKey())));
            if (gate1472.accept()) {
                rods.remove(entry.getKey());
                LightningRodPulses.release(owner, entry.getKey());
            }
        }
    }

    static Block next(LightningAbility owner, Block start, Set<Block> visited, boolean arcCopper, boolean ice, double range) {
        var gate1473 = BloodGate.Conduction_next_gate1.observe(Reaction.ELECTRICITY_CONDUCTS_METAL.enabled());
        if (gate1473.probe == 2) gate1473 = gate1473.observe(Double.isFinite(range));
        if (gate1473.accept()) return null;
        int[] heights = new int[33 * 33];
        int extent = BloodRules.volt_conductor_columns(range, heights);
        if (extent < 0) throw new IllegalStateException("Lightning conduction bounds");
        List<Block> candidates = new ArrayList<>();
        for (int x = -extent; x <= extent; x++) for (int z = -extent; z <= extent; z++) {
            if (!start.getWorld().isChunkLoaded((start.getX() + x) >> 4, (start.getZ() + z) >> 4)) continue;
            int height = heights[(x + extent) * (2 * extent + 1) + z + extent];
            for (int y = -height; y <= height; y++) {
                if (start.getY() + y < start.getWorld().getMinHeight()
                        || start.getY() + y >= start.getWorld().getMaxHeight()) continue;
                Block next = start.getRelative(x,y,z);
                if (visited.contains(next)) continue;
                Material type = next.getType();
                var effectGate250 = BloodGate.Conduction_next_effect1.observe(type == Material.LIGHTNING_ROD);
                if (effectGate250.probe == 2) effectGate250 = effectGate250.observe(arcCopper);
                if (effectGate250.probe == 3) effectGate250 = effectGate250.observe(type.name().contains("COPPER"));
                if (effectGate250.accept()) candidates.add(next);
            }
        }
        if (candidates.isEmpty()) return null;
        double[] keys = new double[candidates.size() * 2];
        for (int i = 0; i < candidates.size(); i++) {
            Block target = candidates.get(i);
            keys[i * 2] = target.getType() == Material.LIGHTNING_ROD ? 0 : 1;
            keys[i * 2 + 1] = start.getLocation().distanceSquared(target.getLocation());
        }
        int[] order = new int[96];
        int count = BloodRules.storm_order(keys, order);
        double[] samples = new double[3 * 83], ends = new double[6];
        for (int i = 0; i < count && !owner.isRemoved(); i++) {
            Block candidate = candidates.get(order[i]);
            if (!owner.allowed(center(candidate))) continue;
            Location from = start.getLocation(), to = candidate.getLocation();
            int steps = BloodRules.finalthunderhead_path(from.getX(), from.getY(), from.getZ(),
                    to.getX(), to.getY(), to.getZ(), ends, samples);
            if (steps < 0) throw new IllegalStateException("Lightning conductor span");
            from.setX(ends[0]);
            from.setY(ends[1]);
            from.setZ(ends[2]);
            to.setX(ends[3]);
            to.setY(ends[4]);
            to.setZ(ends[5]);
            boolean clear = true;
            for (int n = 1; n < steps; n++) {
                Location at = from.clone().add(samples[3 * n], samples[3 * n + 1], samples[3 * n + 2]);
                if (!owner.allowed(at)) { clear = false; break; }
                Block block = at.getBlock();
                var liveBranch468 = BloodGate.Conduction_next_branch1.observe(block.equals(start));
                if (liveBranch468.probe == 2) liveBranch468 = liveBranch468.observe(block.equals(candidate));
                if (liveBranch468.probe == 3) liveBranch468 = liveBranch468.observe(ElementalAbility.isIce(block) ? ice && wet(block, true)
                        : block.isPassable() || block.isLiquid());
                if (liveBranch468.accept()) { clear = false; break; }
            }
            var gate1474 = BloodGate.Conduction_next_gate2.observe(clear);
            if (gate1474.probe == 2) gate1474 = gate1474.observe(AirShield.blocksAttack(owner, from, to));
            if (gate1474.accept()) return candidate;
        }
        return null;
    }
}
