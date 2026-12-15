package com.projectsevenhavens.airbending;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataType;

import com.projectsevenhavens.Manager;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.util.FlightHandler;

/** Persistent return journal. Restore the exact anchor before giving up spectator movement. */
record ScoutReturn(GameMode mode, boolean allow, boolean flying, float speed,
                   UUID world, double x, double y, double z, float yaw, float pitch) {
    private static final NamespacedKey KEY = new NamespacedKey("projectsevenhavens", "scout_return");
    private static final Map<Player, GameMode> CHANGING = new IdentityHashMap<>();
    private static final Map<Player, Location> RETURNING = new IdentityHashMap<>();
    private static final Set<Player> PENDING = Collections.newSetFromMap(new IdentityHashMap<>());

    static ScoutReturn capture(Player player) {
        // Never preserve a temporary flight grant, another spectator lease, or somebody else's return.
        if (player.getGameMode() == GameMode.SPECTATOR || player.isFlying() && !player.getAllowFlight()
                || PrimalConnectionLease.occupied(player) || Manager.getManager(FlightHandler.class).getInstance(player) != null
                || player.getPersistentDataContainer().has(KEY) || pending(player)) return null;
        Location at = player.getLocation();
        return new ScoutReturn(player.getGameMode(), player.getAllowFlight(), player.isFlying(), player.getFlySpeed(),
                player.getWorld().getUID(), at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch());
    }

    private static ScoutReturn read(String value) {
        String[] parts = value.split(",", -1);
        if (parts.length != 10 || !parts[1].matches("true|false") || !parts[2].matches("true|false")) return null;
        var state = new ScoutReturn(GameMode.valueOf(parts[0]), Boolean.parseBoolean(parts[1]), Boolean.parseBoolean(parts[2]),
                Float.parseFloat(parts[3]), UUID.fromString(parts[4]), Double.parseDouble(parts[5]), Double.parseDouble(parts[6]),
                Double.parseDouble(parts[7]), Float.parseFloat(parts[8]), Float.parseFloat(parts[9]));
        if (state.mode == GameMode.SPECTATOR || state.flying && !state.allow || !(Math.abs(state.speed) <= 1)
                || !(Math.abs(state.x) <= 30000000 && Math.abs(state.z) <= 30000000) || !Double.isFinite(state.y)
                || !Float.isFinite(state.yaw) || !Float.isFinite(state.pitch)) return null;
        return state;
    }

    static boolean pending(Player player) { return PENDING.contains(player); }

    static boolean internal(PlayerGameModeChangeEvent event) {
        return CHANGING.get(event.getPlayer()) == event.getNewGameMode();
    }

    static boolean returning(PlayerTeleportEvent event) {
        Location target = RETURNING.get(event.getPlayer());
        return target != null && event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN && event.getTo() != null
                && target.getWorld() == event.getTo().getWorld() && target.distanceSquared(event.getTo()) <= 1e-6;
    }

    private static boolean changeMode(Player player, GameMode mode) {
        if (CHANGING.putIfAbsent(player, mode) != null) return false;
        try {
            player.setGameMode(mode);
            return player.getGameMode() == mode;
        } finally {
            CHANGING.remove(player);
        }
    }

    boolean enter(Player player) {
        String record = mode.name() + "," + allow + "," + flying + "," + speed + "," + world + ","
                + x + "," + y + "," + z + "," + yaw + "," + pitch;
        player.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, record);
        player.saveData();
        if (!changeMode(player, GameMode.SPECTATOR)) return false;
        player.setSpectatorTarget(null);
        return player.getGameMode() == GameMode.SPECTATOR && player.getSpectatorTarget() == null;
    }

    private boolean home(Player player) {
        var level = Bukkit.getWorld(world);
        if (level == null || y < level.getMinHeight() || y >= level.getMaxHeight()) return false;
        Location target = new Location(level, x, y, z, yaw, pitch);
        if (player.getGameMode() == GameMode.SPECTATOR && player.getSpectatorTarget() != null)
            player.setSpectatorTarget(null);
        RETURNING.put(player, target);
        try {
            if (!player.getLocation().equals(target) && !player.teleport(target.clone(), PlayerTeleportEvent.TeleportCause.PLUGIN))
                return false;
            if (player.getWorld() != level || player.getLocation().distanceSquared(target) > 1e-6) return false;
            player.setFallDistance(0);
            player.setVelocity(new org.bukkit.util.Vector());
            return true;
        } finally {
            RETURNING.remove(player);
        }
    }

    static void restore(Player player, ScoutReturn original) {
        if (CHANGING.containsKey(player) || RETURNING.containsKey(player)) return;
        var data = player.getPersistentDataContainer();
        if (original == null && !data.has(KEY)) {
            PENDING.remove(player);
            return;
        }
        Player current = Bukkit.getPlayer(player.getUniqueId());
        if (current != null && current != player) return;
        boolean first = PENDING.add(player);
        if (player.isDead() || !player.isOnline()) return;
        try {
            var saved = original != null ? original : read(data.getOrDefault(KEY, PersistentDataType.STRING, ""));
            if (saved == null) throw new IllegalArgumentException("Invalid return record");
            boolean spectator = player.getGameMode() == GameMode.SPECTATOR;
            if (spectator && (!saved.home(player) || !changeMode(player, saved.mode))) return;
            // Do not restore revoked flight or change a normal game mode from a stale login journal.
            if ((spectator || !first) && player.getGameMode() == saved.mode) {
                player.setAllowFlight(saved.allow);
                player.setFlying(saved.flying);
                player.setFlySpeed(saved.speed);
                if (player.getAllowFlight() != saved.allow || player.isFlying() != saved.flying
                        || player.getFlySpeed() != saved.speed) return;
            }
            data.remove(KEY);
            player.saveData();
            PENDING.remove(player);
        } catch (RuntimeException failure) {
            if (first) ProjectSevenHavens.log.warning("SpiritScout return interrupted. Checking recovery again.");
            if (player.getGameMode() != GameMode.SPECTATOR && original == null) PENDING.remove(player);
        }
    }

    static void retry(boolean stopping) {
        for (Player player : List.copyOf(PENDING)) {
            if (!player.isOnline() || Bukkit.getPlayer(player.getUniqueId()) != player) {
                PENDING.remove(player);
                continue;
            }
            restore(player, null);
            if (stopping && pending(player) && player.getGameMode() == GameMode.SPECTATOR)
                player.kickPlayer("SpiritScout could not restore your game mode. Reconnect for recovery.");
        }
    }
}
