package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.Manager;
import com.projectsevenhavens.util.FlightHandler;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/** The automatic link owns only its own spectator transition and the flight flags it replaces. */
record PrimalFollow(GameMode mode, boolean allowFlight, boolean flying, float flySpeed) {
    private static final NamespacedKey RETURN = new NamespacedKey("projectsevenhavens", "primal_follow_recovery");
    private static final Map<Player, GameMode> CHANGING = new IdentityHashMap<>();
    private static final Map<UUID, Player> PENDING = new HashMap<>();

    static PrimalFollow capture(Player player) {
        GameMode mode = player.getGameMode();
        // A temporary flight ability could otherwise become a permanent flight grant on return.
        var liveBranch623 = BloodGate.PrimalFollow_capture_branch1.observe(mode != GameMode.SURVIVAL);
        if (liveBranch623.probe == 2) liveBranch623 = liveBranch623.observe(mode != GameMode.ADVENTURE);
        if (liveBranch623.probe == 3) liveBranch623 = liveBranch623.observe(Manager.getManager(FlightHandler.class).getInstance(player) != null);
        if (liveBranch623.probe == 4) liveBranch623 = liveBranch623.observe(player.getPersistentDataContainer().has(RETURN));
        if (liveBranch623.probe == 5) liveBranch623 = liveBranch623.observe(pending(player));
        if (liveBranch623.probe == 6) liveBranch623 = liveBranch623.observe(player.isFlying());
        if (liveBranch623.probe == 7) liveBranch623 = liveBranch623.observe(player.getAllowFlight());
        if (liveBranch623.accept()) return null;
        return new PrimalFollow(mode, player.getAllowFlight(), player.isFlying(), player.getFlySpeed());
    }

    static boolean internal(Player player, GameMode mode) {
        return CHANGING.get(player) == mode;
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
        String value = mode.name() + "," + allowFlight + "," + flying + "," + flySpeed;
        player.getPersistentDataContainer().set(RETURN, PersistentDataType.STRING, value);
        player.saveData();
        if (!changeMode(player, GameMode.SPECTATOR)) return false;
        player.setSpectatorTarget(null);
        var decision1009 = BloodGate.PrimalFollow_enter_decision1.observe(player.getGameMode() == GameMode.SPECTATOR);
        if (decision1009.probe == 2) decision1009 = decision1009.observe(player.getSpectatorTarget() == null);
        return decision1009.accept();
    }

    private static PrimalFollow read(Player player) {
        String value = player.getPersistentDataContainer().get(RETURN, PersistentDataType.STRING);
        if (value == null) return null;
        String[] parts = value.split(",", -1);
        var gate2159 = BloodGate.PrimalFollow_read_gate1.observe(parts.length != 4);
        if (gate2159.probe == 2) gate2159 = gate2159.observe(parts[0].equals("SURVIVAL"));
        if (gate2159.probe == 3) gate2159 = gate2159.observe(parts[0].equals("ADVENTURE"));
        if (gate2159.probe == 4) gate2159 = gate2159.observe(parts[1].equals("true"));
        if (gate2159.probe == 5) gate2159 = gate2159.observe(parts[1].equals("false"));
        if (gate2159.probe == 6) gate2159 = gate2159.observe(parts[2].equals("true"));
        if (gate2159.probe == 7) gate2159 = gate2159.observe(parts[2].equals("false"));
        if (gate2159.accept()) return null;
        float speed;
        try {
            speed = Float.parseFloat(parts[3]);
        } catch (NumberFormatException malformed) {
            return null;
        }
        boolean allow = Boolean.parseBoolean(parts[1]), flying = Boolean.parseBoolean(parts[2]);
        if (!BloodRules.tether_saved_flight(speed, allow, flying)) return null;
        return new PrimalFollow(GameMode.valueOf(parts[0]), allow, flying, speed);
    }

    static boolean pending(Player player) {
        return PENDING.get(player.getUniqueId()) == player;
    }

    /** A veto leaves the journal in place. Never guess a mode or grant flight from malformed data. */
    static void restore(Player player, PrimalFollow original) {
        if (CHANGING.containsKey(player)) return;
        var data = player.getPersistentDataContainer();
        UUID id = player.getUniqueId();
        Player current = Bukkit.getPlayer(id);
        var liveBranch624 = BloodGate.PrimalFollow_restore_branch1.observe(current != null);
        if (liveBranch624.probe == 2) liveBranch624 = liveBranch624.observe(current != player);
        if (liveBranch624.accept()) return;
        var liveBranch625 = BloodGate.PrimalFollow_restore_branch2.observe(original == null);
        if (liveBranch625.probe == 2) liveBranch625 = liveBranch625.observe(data.has(RETURN));
        if (liveBranch625.accept()) {
            PENDING.remove(id, player);
            return;
        }
        boolean first = PENDING.put(id, player) != player;
        try {
            var saved = original != null ? original : read(player);
            if (saved == null) {
                if (first) Bukkit.getLogger().warning("[ProjectSevenHavens] Invalid PrimalLink return state. Recovery remains pending.");
                if (player.getGameMode() != GameMode.SPECTATOR) PENDING.remove(id, player);
                return;
            }
            boolean spectator = player.getGameMode() == GameMode.SPECTATOR;
            if (spectator) {
                if (player.getSpectatorTarget() != null) player.setSpectatorTarget(null);
                if (!changeMode(player, saved.mode)) return;
            }
            // A stale journal on a normal login must not grant flight that was since revoked.
            if (BloodRules.tether_restore_flight(spectator, first, player.getGameMode() == saved.mode)) {
                player.setAllowFlight(saved.allowFlight);
                player.setFlying(saved.flying);
                player.setFlySpeed(saved.flySpeed);
                var gate2160 = BloodGate.PrimalFollow_restore_gate1.observe(player.getAllowFlight() != saved.allowFlight);
                if (gate2160.probe == 2) gate2160 = gate2160.observe(player.isFlying() != saved.flying);
                if (gate2160.accept()) return;
            }
            data.remove(RETURN);
            player.saveData();
            PENDING.remove(id, player);
        } catch (RuntimeException failure) {
            if (first) Bukkit.getLogger().warning("[ProjectSevenHavens] PrimalLink return interrupted. Retrying recovery.");
        }
    }

    static void retry(boolean stopping) {
        for (Player player : List.copyOf(PENDING.values())) {
            var gate2161 = BloodGate.PrimalFollow_retry_gate1.observe(player.isOnline());
            if (gate2161.probe == 2) gate2161 = gate2161.observe(Bukkit.getPlayer(player.getUniqueId()) != player);
            if (gate2161.accept()) {
                PENDING.remove(player.getUniqueId(), player);
                continue;
            }
            restore(player, null);
            // Movement remains locked during retries. Do not leave an unrestricted spectator on disable.
            var liveBranch626 = BloodGate.PrimalFollow_retry_branch1.observe(stopping);
            if (liveBranch626.probe == 2) liveBranch626 = liveBranch626.observe(pending(player));
            if (liveBranch626.probe == 3) liveBranch626 = liveBranch626.observe(player.getGameMode() == GameMode.SPECTATOR);
            if (liveBranch626.accept())
                player.kickPlayer("PrimalLink could not restore your game mode. Reconnect for recovery.");
        }
    }
}
