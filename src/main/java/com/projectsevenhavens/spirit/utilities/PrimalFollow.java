package com.projectsevenhavens.spirit.utilities;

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
        if (mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE
                || Manager.getManager(FlightHandler.class).getInstance(player) != null
                || player.getPersistentDataContainer().has(RETURN) || pending(player)
                || player.isFlying() && !player.getAllowFlight()) return null;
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
        return player.getGameMode() == GameMode.SPECTATOR && player.getSpectatorTarget() == null;
    }

    private static PrimalFollow read(Player player) {
        String value = player.getPersistentDataContainer().get(RETURN, PersistentDataType.STRING);
        if (value == null) return null;
        String[] parts = value.split(",", -1);
        if (parts.length != 4 || !(parts[0].equals("SURVIVAL") || parts[0].equals("ADVENTURE"))
                || !(parts[1].equals("true") || parts[1].equals("false"))
                || !(parts[2].equals("true") || parts[2].equals("false"))) return null;
        float speed = Float.parseFloat(parts[3]);
        boolean allow = Boolean.parseBoolean(parts[1]), flying = Boolean.parseBoolean(parts[2]);
        if (!Float.isFinite(speed) || Math.abs(speed) > 1 || flying && !allow) return null;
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
        if (current != null && current != player) return;
        if (original == null && !data.has(RETURN)) {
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
            if ((spectator || !first) && player.getGameMode() == saved.mode) {
                player.setAllowFlight(saved.allowFlight);
                player.setFlying(saved.flying);
                player.setFlySpeed(saved.flySpeed);
                if (player.getAllowFlight() != saved.allowFlight || player.isFlying() != saved.flying) return;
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
            if (!player.isOnline() || Bukkit.getPlayer(player.getUniqueId()) != player) {
                PENDING.remove(player.getUniqueId(), player);
                continue;
            }
            restore(player, null);
            // Movement remains locked during retries. Do not leave an unrestricted spectator on disable.
            if (stopping && pending(player) && player.getGameMode() == GameMode.SPECTATOR)
                player.kickPlayer("PrimalLink could not restore your game mode. Reconnect for recovery.");
        }
    }
}
