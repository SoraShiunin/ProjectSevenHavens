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
    private static final int WRITES_PER_TICK = 256;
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
        boolean matches(Information current) {
            return current == info && current.getTime() == time;
        }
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
        return TempBlock.loaded(block) && (occupied.isEmpty() || !occupied.contains(Chunk.at(block.getLocation())));
    }

    public static void revertAirBlocks() {
        if (airRevertQueue.isEmpty() || !ConfigManager.ownerSettings().getBoolean("Properties.Earth.RevertEarthbending")) return;
        // A player can enter either chunk after the periodic scan and before its queued write.
        Set<Chunk> occupied = occupiedChunks();
        int budget = WRITES_PER_TICK;
        for (int id : airRevertQueue.keySet()) {
            if (budget-- == 0) break;
            airRevertQueue.remove(id);
            Pending pending = air.remove(id);
            Information current = EarthAbility.getTempAirLocations().get(id);
            if (current != null && pending != null && pending.matches(current)
                    && available(current.getState().getBlock(), occupied)) EarthAbility.revertAirBlock(id);
        }
    }

    public static void revertEarthBlocks() {
        if (earthRevertQueue.isEmpty() || !ConfigManager.ownerSettings().getBoolean("Properties.Earth.RevertEarthbending")) return;
        Set<Chunk> occupied = occupiedChunks();
        int budget = WRITES_PER_TICK;
        for (Block block : earthRevertQueue.keySet()) {
            if (budget-- == 0) break;
            earthRevertQueue.remove(block);
            Pending pending = earth.remove(block);
            Information current = EarthAbility.getMovedEarth().get(block);
            if (current != null && pending != null && pending.matches(current)
                    && available(block, occupied) && available(current.getState().getBlock(), occupied)) EarthAbility.revertBlock(block);
        }
    }

    @Override
    public void run() {
        var config = ConfigManager.ownerSettings();
        if (!plugin.isEnabled() || !config.getBoolean("Properties.Earth.RevertEarthbending")) return;
        long delay = Math.max(0, config.getLong("Properties.Earth.RevertCheckTime"));
        Set<Chunk> occupied = occupiedChunks();
        EarthAbility.getMovedEarth().forEach((block, info) -> {
            if (!EarthAbility.readyToRestore(info, delay) || !available(block, occupied)) return;
            Block original = info.getState().getBlock();
            if (!available(original, occupied)) return;
            earth.put(block, new Pending(info, info.getTime()));
            earthRevertQueue.put(block, block);
        });
        EarthAbility.getTempAirLocations().forEach((id, info) -> {
            Block block = info.getState().getBlock();
            if (!EarthAbility.readyToRestore(info, delay) || !available(block, occupied)) return;
            air.put(id, new Pending(info, info.getTime()));
            airRevertQueue.put(id, id);
        });
    }
}
