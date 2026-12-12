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

    private static boolean loaded(Block block) {
        return block != null && block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
    }

    public static void revertAirBlocks() {
        for (int id : airRevertQueue.keySet()) {
            airRevertQueue.remove(id);
            Pending pending = air.remove(id);
            Information current = EarthAbility.getTempAirLocations().get(id);
            if (current != null && (pending == null || pending.matches(current))
                    && loaded(current.getState().getBlock())) EarthAbility.revertAirBlock(id);
        }
    }

    public static void revertEarthBlocks() {
        for (Block block : earthRevertQueue.keySet()) {
            earthRevertQueue.remove(block);
            Pending pending = earth.remove(block);
            Information current = EarthAbility.getMovedEarth().get(block);
            if (current != null && (pending == null || pending.matches(current))
                    && loaded(block) && loaded(current.getState().getBlock())) EarthAbility.revertBlock(block);
        }
    }

    @Override
    public void run() {
        var config = ConfigManager.defaultConfig.get();
        if (!plugin.isEnabled() || !config.getBoolean("Properties.Earth.RevertEarthbending")) return;
        long cutoff = System.currentTimeMillis() - Math.max(0, config.getLong("Properties.Earth.RevertCheckTime"));
        Set<Chunk> occupied = new HashSet<>();
        if (config.getBoolean("Properties.Earth.SafeRevert")) {
            for (Player player : plugin.getServer().getOnlinePlayers()) occupied.add(Chunk.at(player.getLocation()));
        }
        EarthAbility.getMovedEarth().forEach((block, info) -> {
            if (info.getTime() >= cutoff || !loaded(block) || occupied.contains(Chunk.at(block.getLocation()))) return;
            Block original = info.getState().getBlock();
            if (!loaded(original) || occupied.contains(Chunk.at(original.getLocation()))) return;
            earth.put(block, new Pending(info, info.getTime()));
            earthRevertQueue.put(block, block);
        });
        EarthAbility.getTempAirLocations().forEach((id, info) -> {
            Block block = info.getState().getBlock();
            if (info.getTime() >= cutoff || !loaded(block) || occupied.contains(Chunk.at(block.getLocation()))) return;
            air.put(id, new Pending(info, info.getTime()));
            airRevertQueue.put(id, id);
        });
    }
}
