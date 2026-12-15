package com.projectsevenhavens.storage;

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
                for (int i = 1; exists && i <= 9; i++) {
                    String move = savedAbilityName(row.getString("slot" + i));
                    if (move != null && !move.isBlank() && !"null".equalsIgnoreCase(move)) slots.put(i, move);
                }
            }
        }
        if (!exists) {
            if (name == null) throw new SQLException("No profile or player name for " + id);
            try (var create = db.prepareStatement("INSERT INTO psh_players (uuid, player, slot1, slot2, slot3, slot4, slot5, slot6, slot7, slot8, slot9) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                create.setString(1, id);
                create.setString(2, name);
                for (int i = 3; i <= 11; i++) create.setString(i, "null");
                create.executeUpdate();
            }
        } else if (name != null && !name.equals(previous)) {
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
            connection.setAutoCommit(false);
            try {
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
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            } finally {
                connection.setAutoCommit(true);
            }
            return null;
        });
        if (!async) db.flush();
    }
}
