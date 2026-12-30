package com.projectsevenhavens.util;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.configuration.ConfigManager;

/** Inspect loaded terrain on the main thread. A replacement must earn its own revert time. */
public class RevertChecker implements Runnable {
    private final ProjectSevenHavens plugin;
    public static Map<Block, Block> earthRevertQueue = new ConcurrentHashMap<>();
    static Map<Integer, Integer> airRevertQueue = new ConcurrentHashMap<>();
    private static final Map<Block, Pending> earth = new HashMap<>();
    private static final Map<Integer, Pending> air = new HashMap<>();
    private record Chunk(UUID world, int x, int z) {
        static Chunk at(Location loc) {
            return new Chunk(loc.getWorld().getUID(), loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
        }
    }

    private record Pending(Information info, long time) {
        boolean ready(Information current, Block moved, Set<Chunk> occupied) {
            boolean same = current != null && current == info;
            int plan = BloodRules.recover_shift(same, time, same ? current.getTime() : 0L, moved != null);
            return endpoints(plan, current, moved, null, occupied);
        }
    }

    private static boolean endpoints(int plan, Information info, Block moved, Block source, Set<Chunk> occupied) {
        if (plan == 0) return false;
        for (; plan != 0; plan >>>= 4) {
            Block endpoint = switch (plan & 15) {
                case BloodRules.RECOVER_OP_MOVED -> moved;
                case BloodRules.RECOVER_OP_ORIGIN -> source == null ? info.getState().getBlock() : source;
                default -> throw new IllegalStateException("Unknown recovery endpoint");
            };
            if (!available(endpoint, occupied)) return false;
        }
        return true;
    }

    public RevertChecker(final ProjectSevenHavens bending) {
        this.plugin = bending;
    }

    public static void clear() {
        earthRevertQueue.clear();
        earth.clear();
        airRevertQueue.clear();
        air.clear();
    }

    private static Set<Chunk> occupiedChunks() {
        if (!ConfigManager.ownerSettings().getBoolean("Properties.Earth.SafeRevert")) return Set.of();
        Set<Chunk> occupied = new HashSet<>();
        for (Player player : org.bukkit.Bukkit.getOnlinePlayers()) occupied.add(Chunk.at(player.getLocation()));
        return occupied;
    }

    private static boolean available(Block block, Set<Chunk> occupied) {
        var policy = BloodGate.RevertChecker_available;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> TempBlock.loaded(block);
                case 2 -> occupied.isEmpty();
                case 3 -> occupied.contains(Chunk.at(block.getLocation()));
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static void revertAirBlocks() {
        if (airRevertQueue.isEmpty()) return;
        int budget = BloodRules.recover_budget(BloodRules.RECOVER_OP_EARTH, airRevertQueue.size(),
                ConfigManager.ownerSettings().getBoolean("Properties.Earth.RevertEarthbending"), 0, 0);
        if (budget == 0) return;
        // A player can enter either chunk after the periodic scan and before its queued write.
        Set<Chunk> occupied = occupiedChunks();
        for (int id : airRevertQueue.keySet()) {
            if (budget-- == 0) break;
            airRevertQueue.remove(id);
            Pending pending = air.remove(id);
            Information current = EarthAbility.getTempAirLocations().get(id);
            var liveBranch668 = BloodGate.RevertChecker_revertAirBlocks_branch1.observe(pending != null);
            if (liveBranch668.probe == 2) liveBranch668 = liveBranch668.observe(pending.ready(current, null, occupied));
            if (liveBranch668.accept()) EarthAbility.revertAirBlock(id);
        }
    }

    public static void revertEarthBlocks() {
        if (earthRevertQueue.isEmpty()) return;
        int budget = BloodRules.recover_budget(BloodRules.RECOVER_OP_EARTH, earthRevertQueue.size(),
                ConfigManager.ownerSettings().getBoolean("Properties.Earth.RevertEarthbending"), 0, 0);
        if (budget == 0) return;
        Set<Chunk> occupied = occupiedChunks();
        for (Block block : earthRevertQueue.keySet()) {
            if (budget-- == 0) break;
            earthRevertQueue.remove(block);
            Pending pending = earth.remove(block);
            Information current = EarthAbility.getMovedEarth().get(block);
            var effectGate450 = BloodGate.RevertChecker_revertEarthBlocks_effect1.observe(pending != null);
            if (effectGate450.probe == 2) effectGate450 = effectGate450.observe(pending.ready(current, block, occupied));
            if (effectGate450.accept()) EarthAbility.revertBlock(block);
        }
    }

    @Override
    public void run() {
        var config = ConfigManager.ownerSettings();
        if (!plugin.isEnabled()) return;
        boolean enabled = config.getBoolean("Properties.Earth.RevertEarthbending");
        int[] paths = new int[2];
        long delay = BloodRules.bedrock_scan(enabled, enabled ? config.getLong("Properties.Earth.RevertCheckTime") : 0L, paths);
        if (delay < 0) return;
        Set<Chunk> occupied = occupiedChunks();
        EarthAbility.getMovedEarth().forEach((block, info) -> {
            var gate2347 = BloodGate.RevertChecker_run_gate1.observe(EarthAbility.readyToRestore(info, delay));
            if (gate2347.probe == 2) gate2347 = gate2347.observe(endpoints(paths[0], info, block, null, occupied));
            if (gate2347.accept()) return;
            earth.put(block, new Pending(info, info.getTime()));
            earthRevertQueue.put(block, block);
        });
        EarthAbility.getTempAirLocations().forEach((id, info) -> {
            Block block = info.getState().getBlock();
            var gate2348 = BloodGate.RevertChecker_run_gate2.observe(EarthAbility.readyToRestore(info, delay));
            if (gate2348.probe == 2) gate2348 = gate2348.observe(endpoints(paths[1], info, null, block, occupied));
            if (gate2348.accept()) return;
            air.put(id, new Pending(info, info.getTime()));
            airRevertQueue.put(id, id);
        });
    }
}
