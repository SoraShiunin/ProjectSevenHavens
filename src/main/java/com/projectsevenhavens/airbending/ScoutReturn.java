package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        if (!BloodRules.gusts_capture(player.getGameMode() == GameMode.SPECTATOR, player.isFlying(),
                player.getAllowFlight(), PrimalConnectionLease.occupied(player),
                Manager.getManager(FlightHandler.class).getInstance(player) != null,
                player.getPersistentDataContainer().has(KEY), pending(player))) return null;
        Location at = player.getLocation();
        return new ScoutReturn(player.getGameMode(), player.getAllowFlight(), player.isFlying(), player.getFlySpeed(),
                player.getWorld().getUID(), at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch());
    }

    private static ScoutReturn read(String value) {
        String[] parts = value.split(",", -1);
        var gate276 = BloodGate.ScoutReturn_read_gate1.observe(parts.length != 10);
        if (gate276.probe == 2) gate276 = gate276.observe(parts[1].matches("true|false"));
        if (gate276.probe == 3) gate276 = gate276.observe(parts[2].matches("true|false"));
        if (gate276.accept()) return null;
        var state = new ScoutReturn(GameMode.valueOf(parts[0]), Boolean.parseBoolean(parts[1]), Boolean.parseBoolean(parts[2]),
                Float.parseFloat(parts[3]), UUID.fromString(parts[4]), Double.parseDouble(parts[5]), Double.parseDouble(parts[6]),
                Double.parseDouble(parts[7]), Float.parseFloat(parts[8]), Float.parseFloat(parts[9]));
        if (!BloodRules.wind_scout_return(state.mode == GameMode.SPECTATOR, state.flying, state.allow,
                state.speed, state.x, state.y, state.z, state.yaw, state.pitch)) return null;
        return state;
    }

    static boolean pending(Player player) { return PENDING.contains(player); }

    static boolean internal(PlayerGameModeChangeEvent event) {
        return CHANGING.get(event.getPlayer()) == event.getNewGameMode();
    }

    static boolean returning(PlayerTeleportEvent event) {
        Location target = RETURNING.get(event.getPlayer());
        var effectGate37 = BloodGate.ScoutReturn_returning_effect1.observe(target == null);
        if (effectGate37.probe == 2) effectGate37 = effectGate37.observe(event.getCause() != PlayerTeleportEvent.TeleportCause.PLUGIN);
        if (effectGate37.probe == 3) effectGate37 = effectGate37.observe(event.getTo() == null);
        if (effectGate37.accept())
            return false;
        boolean same = target.getWorld() == event.getTo().getWorld();
        return BloodRules.animal_home(same, same ? target.distanceSquared(event.getTo()) : 0, true);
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
        var decision173 = BloodGate.ScoutReturn_enter_decision1.observe(player.getGameMode() == GameMode.SPECTATOR);
        if (decision173.probe == 2) decision173 = decision173.observe(player.getSpectatorTarget() == null);
        return decision173.accept();
    }

    private boolean home(Player player) {
        var level = Bukkit.getWorld(world);
        var liveBranch56 = BloodGate.ScoutReturn_home_branch1.observe(level == null);
        if (liveBranch56.probe == 2) liveBranch56 = liveBranch56.observe(BloodRules.animal_home_height(y, level.getMinHeight(), level.getMaxHeight()));
        if (liveBranch56.accept()) return false;
        Location target = new Location(level, x, y, z, yaw, pitch);
        var effectGate38 = BloodGate.ScoutReturn_home_effect1.observe(player.getGameMode() == GameMode.SPECTATOR);
        if (effectGate38.probe == 2) effectGate38 = effectGate38.observe(player.getSpectatorTarget() != null);
        if (effectGate38.accept())
            player.setSpectatorTarget(null);
        RETURNING.put(player, target);
        try {
            var effectGate39 = BloodGate.ScoutReturn_home_effect2.observe(player.getLocation().equals(target));
            if (effectGate39.probe == 2) effectGate39 = effectGate39.observe(player.teleport(target.clone(), PlayerTeleportEvent.TeleportCause.PLUGIN));
            if (effectGate39.accept())
                return false;
            boolean same = player.getWorld() == level;
            if (!BloodRules.animal_home(same, same ? player.getLocation().distanceSquared(target) : 0, false)) return false;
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
        var liveBranch57 = BloodGate.ScoutReturn_restore_branch1.observe(original == null);
        if (liveBranch57.probe == 2) liveBranch57 = liveBranch57.observe(data.has(KEY));
        if (liveBranch57.accept()) {
            PENDING.remove(player);
            return;
        }
        Player current = Bukkit.getPlayer(player.getUniqueId());
        var liveBranch58 = BloodGate.ScoutReturn_restore_branch2.observe(current != null);
        if (liveBranch58.probe == 2) liveBranch58 = liveBranch58.observe(current != player);
        if (liveBranch58.accept()) return;
        boolean first = PENDING.add(player);
        var gate277 = BloodGate.ScoutReturn_restore_gate1.observe(player.isDead());
        if (gate277.probe == 2) gate277 = gate277.observe(player.isOnline());
        if (gate277.accept()) return;
        try {
            var saved = original != null ? original : read(data.getOrDefault(KEY, PersistentDataType.STRING, ""));
            if (saved == null) throw new IllegalArgumentException("Invalid return record");
            boolean spectator = player.getGameMode() == GameMode.SPECTATOR;
            int action = BloodRules.animal_restore(BloodRules.ANIMAL_OP_START, true, spectator, first,
                    !spectator && !first && player.getGameMode() == saved.mode);
            while (action != BloodRules.ANIMAL_OP_CLEAR) {
                boolean accepted;
                switch (action) {
                    case BloodRules.ANIMAL_OP_HOME -> accepted = saved.home(player);
                    case BloodRules.ANIMAL_OP_MODE -> accepted = changeMode(player, saved.mode);
                    case BloodRules.ANIMAL_OP_FLIGHT -> {
                        player.setAllowFlight(saved.allow);
                        player.setFlying(saved.flying);
                        player.setFlySpeed(saved.speed);
                        accepted = BloodRules.animal_flight(player.getAllowFlight(), player.isFlying(),
                                player.getFlySpeed(), saved.allow, saved.flying, saved.speed);
                    }
                    default -> { return; } // Leave the journal pending after a veto.
                }
                action = BloodRules.animal_restore(action, accepted, spectator, first,
                        accepted && action == BloodRules.ANIMAL_OP_MODE && player.getGameMode() == saved.mode);
            }
            data.remove(KEY);
            player.saveData();
            PENDING.remove(player);
        } catch (RuntimeException failure) {
            if (first) ProjectSevenHavens.log.warning("SpiritScout return interrupted. Checking recovery again.");
            var effectGate40 = BloodGate.ScoutReturn_restore_effect1.observe(player.getGameMode() != GameMode.SPECTATOR);
            if (effectGate40.probe == 2) effectGate40 = effectGate40.observe(original == null);
            if (effectGate40.accept()) PENDING.remove(player);
        }
    }

    static void retry(boolean stopping) {
        for (Player player : List.copyOf(PENDING)) {
            var gate278 = BloodGate.ScoutReturn_retry_gate1.observe(player.isOnline());
            if (gate278.probe == 2) gate278 = gate278.observe(Bukkit.getPlayer(player.getUniqueId()) != player);
            if (gate278.accept()) {
                PENDING.remove(player);
                continue;
            }
            restore(player, null);
            var decision174 = BloodGate.ScoutReturn_retry_decision1.observe(stopping);
            if (decision174.probe == 2) decision174 = decision174.observe(pending(player));
            boolean waiting = decision174.accept();
            if (BloodRules.animal_disconnect(stopping, waiting, waiting && player.getGameMode() == GameMode.SPECTATOR))
                player.kickPlayer("SpiritScout could not restore your game mode. Reconnect for recovery.");
        }
    }
}
