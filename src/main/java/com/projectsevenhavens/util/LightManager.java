package com.projectsevenhavens.util;

import com.projectsevenhavens.ProjectSevenHavens;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Viewer-only light overrides. All world reads and packet sends belong to the server tick. */
public class LightManager {
    private static final LightManager INSTANCE = new LightManager();
    private final Map<Location, Map<UUID, Light>> cells = new HashMap<>();
    private final BlockData[][] levels = new BlockData[2][16];

    private static final class Light {
        private int brightness;
        private long until;
        private int sent;

        int level(long now) {
            if (now < until) return brightness;
            return (int) Math.max(0L, brightness - 1L - (now - until) / 50L);
        }
    }

    // Keep a batch strictly within one viewer, one section and one call to tick/restart.
    // Spigot packs all positions in a section into a single client update. These are
    // snapshots for the wire only. Never call BlockState.update() on a light override.
    private record Section(Player viewer, int x, int y, int z) {}

    private static final class Updates {
        private final Map<Section, List<BlockState>> groups = new HashMap<>();

        void add(Player viewer, Location at, BlockState state) {
            var section = new Section(viewer, at.getBlockX() >> 4, at.getBlockY() >> 4, at.getBlockZ() >> 4);
            groups.computeIfAbsent(section, ignored -> new ArrayList<>()).add(state);
        }

        void flush() {
            groups.forEach((section, states) -> {
                if (states.size() == 1) {
                    BlockState state = states.getFirst();
                    section.viewer.sendBlockChange(state.getLocation(), state.getBlockData());
                } else section.viewer.sendBlockChanges(states);
            });
        }
    }

    private LightManager() {
        for (int level = 1; level <= 15; level++) {
            BlockData data = Material.LIGHT.createBlockData();
            ((Levelled) data).setLevel(level);
            levels[0][level] = data;
            BlockData wet = data.clone();
            ((Waterlogged) wet).setWaterlogged(true);
            levels[1][level] = wet;
        }
    }

    public static LightManager get() {
        return INSTANCE;
    }

    public static LightBuilder createLight(Location location) {
        return new LightBuilder(location);
    }

    private static boolean loaded(Location location) {
        return location != null && location.isWorldLoaded()
                && location.getBlockY() >= location.getWorld().getMinHeight()
                && location.getBlockY() < location.getWorld().getMaxHeight()
                && location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }

    private static boolean visible(Player player, Location at, double range) {
        return player != null && player.isOnline() && player.getWorld() == at.getWorld()
                && player.getLocation().distanceSquared(at) <= range * range;
    }

    private void addLight(Location location, int brightness, long expiry, Collection<? extends Player> observers) {
        if (!Bukkit.isPrimaryThread()) {
            Location copy = location.clone();
            Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, () -> addLight(copy, brightness, expiry, observers));
            return;
        }
        if (!loaded(location)) return;
        var block = location.getBlock();
        if (block.getLightLevel() >= brightness || (!block.isEmpty() && block.getType() != Material.WATER)) return;
        Location cell = block.getLocation();
        long now = System.currentTimeMillis();
        long until = now + Math.min(Math.max(0L, expiry), Long.MAX_VALUE - now);
        double range = Bukkit.getViewDistance() * 16.0;
        Map<UUID, Light> viewers = null;
        for (Player viewer : observers) {
            if (!visible(viewer, cell, range) || viewer.isDead()) continue;
            if (viewers == null) viewers = cells.computeIfAbsent(cell, key -> new HashMap<>());
            Light light = viewers.computeIfAbsent(viewer.getUniqueId(), id -> new Light());
            if (light.level(now) <= brightness || until >= light.until) {
                light.brightness = brightness;
                light.until = until;
            }
        }
    }

    public void tick() {
        if (cells.isEmpty()) return;
        long now = System.currentTimeMillis();
        double range = Bukkit.getViewDistance() * 16.0;
        Updates updates = cells.size() > 1 ? new Updates() : null;
        var entries = cells.entrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            Location at = entry.getKey();
            if (!loaded(at)) {
                entries.remove();
                continue;
            }
            var block = at.getBlock();
            boolean water = block.getType() == Material.WATER;
            boolean open = water || block.isEmpty();
            BlockState[] snapshots = null;
            var viewers = entry.getValue().entrySet().iterator();
            while (viewers.hasNext()) {
                var view = viewers.next();
                Player player = Bukkit.getPlayer(view.getKey());
                if (player == null || player.getWorld() != at.getWorld()) {
                    viewers.remove();
                    continue;
                }
                Light light = view.getValue();
                int level = open && visible(player, at, range) ? light.level(now) : 0;
                if (level != light.sent) {
                    if (updates == null || !open) {
                        player.sendBlockChange(at, level == 0 ? block.getBlockData() : levels[water ? 1 : 0][level]);
                    } else {
                        if (snapshots == null) snapshots = new BlockState[16];
                        if (snapshots[level] == null) {
                            BlockState state = block.getState();
                            if (level > 0) state.setBlockData(levels[water ? 1 : 0][level]);
                            snapshots[level] = state;
                        }
                        updates.add(player, at, snapshots[level]);
                    }
                    light.sent = level;
                }
                if (level == 0) viewers.remove();
            }
            if (entry.getValue().isEmpty()) entries.remove();
        }
        if (updates != null) updates.flush();
    }

    /** Restore even partially faded overrides before reload or disable. */
    public void restart() {
        Updates updates = new Updates();
        cells.forEach((at, viewers) -> {
            if (!loaded(at)) return;
            var block = at.getBlock();
            var state = cells.size() > 1 && (block.isEmpty() || block.getType() == Material.WATER) ? block.getState() : null;
            viewers.forEach((id, light) -> {
                Player viewer = Bukkit.getPlayer(id);
                if (light.sent != 0 && viewer != null && viewer.getWorld() == at.getWorld()) {
                    if (state == null) viewer.sendBlockChange(at, block.getBlockData());
                    else updates.add(viewer, at, state);
                }
            });
        });
        updates.flush();
        cells.clear();
    }

    public static class LightBuilder {
        private final Location location;
        private int brightness = 15; // default brightness
        private long timeUntilFade = 50; // default expiry time in ms
        private Collection<? extends Player> observers = Bukkit.getOnlinePlayers(); // default to all players

        public LightBuilder(Location location) {
            this.location = location;
        }

        /**
         * Sets the brightness value, 1-15, for this light.
         *
         * @param brightness the new brightness value, a value 1-15.
         * @return the current instance of the LightBuilder
         */
        public LightBuilder brightness(int brightness) {
            this.brightness = Math.max(1, Math.min(15, brightness));
            return this;
        }

        /**
         * Sets the expiry time in ms for this light, defaults to 50ms.
         *
         * @param expiry the new expiry time in milliseconds
         * @return the current instance of the LightBuilder
         */
        public LightBuilder timeUntilFadeout(long expiry) {
            this.timeUntilFade = expiry;
            return this;
        }

        /**
         * Sets the collection of observers for this light, defaults to everybody.
         *
         * @param observers the collection of observers to set
         * @return the current instance of the LightBuilder
         */
        public LightBuilder observers(Collection<? extends Player> observers) {
            this.observers = observers;
            return this;
        }

        /**
         * Emits this light at the specified location with the given brightness, expiry time, and observers.
         */
        public void emit() {
            LightManager.get().addLight(location, brightness, timeUntilFade, observers);
        }
    }
}
