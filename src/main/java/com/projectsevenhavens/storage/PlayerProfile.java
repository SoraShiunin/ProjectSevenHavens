package com.projectsevenhavens.storage;

import com.projectsevenhavens.util.BloodRules;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The existing SQL format, detached from JDBC before any Bukkit state is touched. */
public record PlayerProfile(String elements, String subelements, boolean removed,
                            Map<Integer, String> slots, Map<String, Long> cooldowns,
                            Map<String, Long> temporary, Boolean bendingEnabled) {

    public PlayerProfile(String elements, String subelements, boolean removed,
                         Map<Integer, String> slots, Map<String, Long> cooldowns,
                         Map<String, Long> temporary) {
        this(elements, subelements, removed, slots, cooldowns, temporary, null);
    }

    /** Resolve retired names at the saved-slot boundary, without registering aliases or rewriting player data. */
    public static String savedAbilityName(String name) {
        return "LuminousCorruption".equalsIgnoreCase(name) ? "Lumen" : name;
    }

    /** Both profile and preset rows use the same nine-slot representation. */
    public static void readSlots(java.sql.ResultSet row, Map<Integer, String> slots) throws SQLException {
        String[] moves = new String[9];
        for (int i = 0; i < moves.length; i++) moves[i] = savedAbilityName(row.getString("slot" + (i + 1)));
        for (int slot : occupiedSlots(moves, false)) slots.put(slot, moves[slot - 1]);
    }

    /** Returns one-based occupied slots, or null for a disallowed external preset. */
    public static int[] occupiedSlots(String[] moves, boolean starter) {
        if (moves.length > 9 || moves.length == 0) return null;
        int[] facts = new int[moves.length * 2];
        for (int i = 0; i < moves.length; i++) {
            String move = moves[i];
            facts[i * 2] = move == null || move.isBlank() ? 1 : 0;
            facts[i * 2 + 1] = "null".equalsIgnoreCase(move) ? 1 : 0;
        }
        int count = com.projectsevenhavens.util.BloodRules.profile_slots(facts, starter);
        return count < 0 ? null : java.util.Arrays.copyOf(facts, count);
    }

    public static PlayerProfile read(Connection db, UUID uuid, String name, boolean includeCooldowns) throws SQLException {
        String id = uuid.toString();
        String previous;
        String elements;
        String subelements;
        boolean removed;
        Boolean bendingEnabled = null;
        Map<Integer, String> slots = new HashMap<>();
        boolean exists;
        try (var select = db.prepareStatement("SELECT * FROM psh_players WHERE uuid = ?")) {
            select.setString(1, id);
            try (var row = select.executeQuery()) {
                exists = row.next();
                previous = exists ? row.getString("player") : null;
                elements = exists ? row.getString("element") : null;
                subelements = exists ? row.getString("subelement") : null;
                removed = exists && Boolean.parseBoolean(row.getString("permaremoved"));
                if (exists && DBConnection.hasBendingMirror()) {
                    boolean enabled = row.getBoolean("bending_enabled");
                    if (!row.wasNull()) bendingEnabled = enabled;
                }
                if (exists) readSlots(row, slots);
            }
        }
        int action = BloodRules.records_profile(exists, name != null, java.util.Objects.equals(name, previous));
        if (action == BloodRules.RECORDS_OP_MISSING) throw new SQLException("No profile or player name for " + id);
        if (action == BloodRules.RECORDS_OP_CREATE) {
            try (var create = db.prepareStatement("INSERT INTO psh_players (uuid, player, slot1, slot2, slot3, slot4, slot5, slot6, slot7, slot8, slot9) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                create.setString(1, id);
                create.setString(2, name);
                for (int i = 3; i <= 11; i++) create.setString(i, "null");
                create.executeUpdate();
            }
        } else if (action == BloodRules.RECORDS_OP_RENAME) {
            try (var update = db.prepareStatement("UPDATE psh_players SET player = ? WHERE uuid = ?")) {
                update.setString(1, name);
                update.setString(2, id);
                update.executeUpdate();
            }
        }
        Map<String, Long> cooldowns = new HashMap<>();
        if (includeCooldowns) {
            try (var select = db.prepareStatement("SELECT cooldown, value FROM psh_cooldowns WHERE uuid = ?")) {
                select.setString(1, id);
                try (var rows = select.executeQuery()) {
                    while (rows.next()) cooldowns.put(rows.getString(1), rows.getLong(2));
                }
            }
        }
        Map<String, Long> temporary = new HashMap<>();
        try (var select = db.prepareStatement("SELECT element, expiry FROM psh_temp_elements WHERE uuid = ?")) {
            select.setString(1, id);
            try (var rows = select.executeQuery()) {
                while (rows.next()) temporary.put(rows.getString(1), rows.getLong(2));
            }
        }
        return new PlayerProfile(elements, subelements, removed, slots, cooldowns, temporary, bendingEnabled);
    }

    /** Replace a single player's timed rows as one transaction, including empty snapshots. */
    public static void saveTimes(Database db, UUID uuid, Map<String, Long> values, boolean cooldowns, boolean async) {
        String delete = cooldowns ? "DELETE FROM psh_cooldowns WHERE uuid = ?" : "DELETE FROM psh_temp_elements WHERE uuid = ?";
        String insert = cooldowns ? "INSERT INTO psh_cooldowns (uuid, cooldown, value) VALUES (?, ?, ?)"
                                  : "INSERT INTO psh_temp_elements (uuid, element, expiry) VALUES (?, ?, ?)";
        Map<String, Long> snapshot = Map.copyOf(values);
        db.submit(connection -> {
            boolean auto = connection.getAutoCommit();
            if (!auto) throw new SQLException("Cannot replace timed rows inside an unrelated transaction");
            boolean active = false;
            try {
                connection.setAutoCommit(false);
                active = true;
                try (var remove = connection.prepareStatement(delete)) {
                    remove.setString(1, uuid.toString());
                    remove.executeUpdate();
                }
                if (!snapshot.isEmpty()) {
                    try (var add = connection.prepareStatement(insert)) {
                        add.setString(1, uuid.toString());
                        for (var entry : snapshot.entrySet()) {
                            add.setString(2, entry.getKey());
                            add.setLong(3, entry.getValue());
                            add.addBatch();
                        }
                        add.executeBatch();
                    }
                }
                connection.commit();
                active = false;
                connection.setAutoCommit(true);
            } catch (SQLException | RuntimeException failure) {
                if (active) {
                    try {
                        // JDBC may commit pending work when auto-commit is enabled.
                        connection.rollback();
                        connection.setAutoCommit(true);
                    } catch (SQLException | RuntimeException cleanup) {
                        if (failure != cleanup) failure.addSuppressed(cleanup);
                        db.discardConnection(connection, failure);
                    }
                } else {
                    // A mode change failed before the transaction or after commit.
                    db.discardConnection(connection, failure);
                }
                throw failure;
            }
            return null;
        });
        if (!async) db.flush();
    }
}
