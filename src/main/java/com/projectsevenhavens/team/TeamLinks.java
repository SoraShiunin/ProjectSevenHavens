package com.projectsevenhavens.team;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.entity.Player;

import com.projectsevenhavens.ProjectSevenHavens;

/** Persistent Team Combo Mode membership. All operations run on the server thread. */
public final class TeamLinks {
    private static final String HEADER = "# ProjectSevenHavens team links v1";
    private static Map<UUID, UUID> partners = Map.of();
    private static Path file;

    private TeamLinks() {}

    public static void load() {
        shutdown();
        Path path = ProjectSevenHavens.plugin.getDataFolder().toPath().resolve("team-links.tsv");
        var loaded = new HashMap<UUID, UUID>();
        try {
            if (!Files.notExists(path)) {
                try (var reader = Files.newBufferedReader(path)) {
                    if (!HEADER.equals(reader.readLine())) throw new IOException("Unexpected team link format");
                    for (String line; (line = reader.readLine()) != null;) {
                        String[] pair = line.split("\\t", -1);
                        if (pair.length != 2) throw new IOException("Incomplete team link");
                        UUID first = UUID.fromString(pair[0]);
                        UUID second = UUID.fromString(pair[1]);
                        if (!first.toString().equalsIgnoreCase(pair[0]) || !second.toString().equalsIgnoreCase(pair[1])
                                || loaded.containsKey(first) || loaded.containsKey(second))
                            throw new IOException("Invalid or conflicting team link");
                        loaded.put(first, second);
                        loaded.put(second, first);
                    }
                }
            }
        } catch (IOException | IllegalArgumentException error) {
            // Never replace an unreadable file with an empty or partially loaded set.
            ProjectSevenHavens.log.severe("Cannot load team-links.tsv. Check its format and file access. Team Combo Mode is unavailable.");
            return;
        }
        partners = loaded;
        file = path;
    }

    public static void shutdown() {
        partners = Map.of();
        file = null;
    }

    /** Returns the saved partner, the same UUID for solo, or null. Use solo or linked to authorize play. */
    public static UUID partner(UUID id) {
        return id == null ? null : partners.get(id);
    }

    public static boolean linked(Player a, Player b) {
        if (a == null || b == null) return false;
        UUID first = a.getUniqueId(), second = b.getUniqueId();
        return second.equals(partner(first)) && (!first.equals(second) || a.isOp() && b.isOp());
    }

    public static boolean solo(Player player) {
        return player != null && player.isOp() && player.getUniqueId().equals(partner(player.getUniqueId()));
    }

    /** Called after both players consent. Neither existing link may be displaced. */
    public static boolean pair(Player a, Player b) {
        return a != null && b != null && !a.getUniqueId().equals(b.getUniqueId())
                && add(a.getUniqueId(), b.getUniqueId());
    }

    public static boolean enableSolo(Player player) {
        return player != null && player.isOp() && add(player.getUniqueId(), player.getUniqueId());
    }

    private static boolean add(UUID first, UUID second) {
        if (file == null || partners.containsKey(first) || partners.containsKey(second)) return false;
        var next = new HashMap<>(partners);
        next.put(first, second);
        next.put(second, first);
        return save(next);
    }

    public static boolean leave(Player player) {
        if (player == null) return false;
        UUID id = player.getUniqueId();
        UUID other = partner(id);
        if (other == null) return false;
        var next = new HashMap<>(partners);
        next.remove(id);
        next.remove(other);
        return save(next);
    }

    /** Persist one row per link before exposing either side of the change to casts. */
    private static boolean save(Map<UUID, UUID> next) {
        var data = new StringBuilder(HEADER).append('\n');
        next.forEach((first, second) -> {
            if (first.compareTo(second) <= 0) data.append(first).append('\t').append(second).append('\n');
        });
        Path temp = null;
        try {
            temp = Files.createTempFile(file.getParent(), "team-links-", ".tmp");
            Files.writeString(temp, data, StandardOpenOption.WRITE, StandardOpenOption.SYNC);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException error) {
            ProjectSevenHavens.log.severe("Cannot save team-links.tsv. Team links are unchanged. Check disk space and write access.");
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException cleanup) {
                    ProjectSevenHavens.log.warning("Could not remove a temporary team link file.");
                }
            }
            return false;
        }
        partners = next;
        return true;
    }
}
