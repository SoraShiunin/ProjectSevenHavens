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
        private boolean sentWet;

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
        var policy = BloodGate.LightManager_visible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player != null;
                case 2 -> player.isOnline();
                case 3 -> player.getWorld() == at.getWorld();
                case 4 -> player.getLocation().distanceSquared(at) <= range * range;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void addLight(Location location, int brightness, long expiry, Collection<? extends Player> observers) {
        if (!Bukkit.isPrimaryThread()) {
            Location copy = location.clone();
            Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, () -> addLight(copy, brightness, expiry, observers));
            return;
        }
        if (!loaded(location)) return;
        var block = location.getBlock();
        int requested = BloodRules.motion_light_request(brightness, block.getLightLevel(),
                block.isEmpty(), block.getType() == Material.WATER);
        if (requested == 0) return;
        Location cell = block.getLocation();
        long now = System.currentTimeMillis();
        double range = Bukkit.getViewDistance() * 16.0;
        Map<UUID, Light> viewers = cells.get(cell);
        for (Player viewer : observers) {
            if (!visible(viewer, cell, range)) continue;
            UUID id = viewer.getUniqueId();
            Light light = viewers == null ? null : viewers.get(id);
            long until = BloodRules.motion_light_add(now, expiry, requested, viewer.isDead(),
                    light == null ? 0 : light.brightness, light == null ? 0 : light.until);
            if (until < 0) continue;
            if (viewers == null) viewers = cells.computeIfAbsent(cell, key -> new HashMap<>());
            if (light == null) light = viewers.computeIfAbsent(id, key -> new Light());
            light.brightness = requested;
            light.until = until;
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
            var decision1119 = BloodGate.LightManager_tick_decision1.observe(water);
            if (decision1119.probe == 2) decision1119 = decision1119.observe(block.isEmpty());
            boolean open = decision1119.accept();
            BlockState[] snapshots = null;
            var viewers = entry.getValue().entrySet().iterator();
            while (viewers.hasNext()) {
                var view = viewers.next();
                Player player = Bukkit.getPlayer(view.getKey());
                boolean sameWorld = player != null && player.getWorld() == at.getWorld();
                Light light = view.getValue();
                // Equal brightness only suppresses a packet if the waterlogged bit is also unchanged.
                // A negative previous level still records a live override for the restore path.
                int previous = light.sentWet == water ? light.sent : -light.sent;
                int action = BloodRules.motion_light_tick(now, light.until, light.brightness, previous,
                        sameWorld, open, sameWorld && open && visible(player, at, range), updates != null);
                if (action < 0) continue;
                int level = action & 15;
                if (action != 0) {
                    if ((action & 16) != 0) {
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
                    light.sentWet = water;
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
                var gate2339 = BloodGate.LightManager_restart_gate1.observe(light.sent != 0);
                if (gate2339.probe == 2) gate2339 = gate2339.observe(viewer != null);
                if (gate2339.probe == 3) gate2339 = gate2339.observe(viewer.getWorld() == at.getWorld());
                if (gate2339.accept()) {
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
            this.brightness = brightness; // Clamped on the server thread in addLight.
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
