package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
                        long[] bits = new long[4];
                        var effectGate435 = BloodGate.TeamLinks_load_effect1.observe(line.length() != 73);
                        if (effectGate435.probe == 2) effectGate435 = effectGate435.observe(BloodRules.linked_pair(line.chars().toArray(), bits));
                        if (effectGate435.accept())
                            throw new IOException("Invalid team link");
                        UUID first = new UUID(bits[0], bits[1]);
                        UUID second = new UUID(bits[2], bits[3]);
                        if (loaded.containsKey(first) || loaded.containsKey(second))
                            throw new IOException("Conflicting team link");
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
        boolean saved = second.equals(partner(first)), same = first.equals(second);
        return BloodRules.joint_link(false, false, same, saved && same && a.isOp() && b.isOp(), saved, false);
    }

    public static boolean solo(Player player) {
        var policy = BloodGate.TeamLinks_solo;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player != null;
                case 2 -> player.isOp();
                case 3 -> player.getUniqueId().equals(partner(player.getUniqueId()));
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Called after both players consent. Neither existing link may be displaced. */
    public static boolean pair(Player a, Player b) {
        if (a == null || b == null) return false;
        return connect(a.getUniqueId(), b.getUniqueId(), false, false);
    }

    public static boolean enableSolo(Player player) {
        if (player == null) return false;
        UUID id = player.getUniqueId();
        return connect(id, id, true, player.isOp());
    }

    private static boolean connect(UUID first, UUID second, boolean solo, boolean operator) {
        boolean free = file != null && !partners.containsKey(first) && !partners.containsKey(second);
        if (!BloodRules.joint_link(true, solo, first.equals(second), operator, false, free)) return false;
        return add(first, second);
    }

    private static boolean add(UUID first, UUID second) {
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
        long[] bits = new long[next.size() * 4];
        int cursor = 0;
        for (var entry : next.entrySet()) {
            bits[cursor++] = entry.getKey().getMostSignificantBits();
            bits[cursor++] = entry.getKey().getLeastSignificantBits();
            bits[cursor++] = entry.getValue().getMostSignificantBits();
            bits[cursor++] = entry.getValue().getLeastSignificantBits();
        }
        int end = bits.length == 0 ? 0 : BloodRules.linked_rows(bits);
        for (int i = 0; i < end; i += 4) {
            data.append(new UUID(bits[i], bits[i + 1])).append('\t')
                    .append(new UUID(bits[i + 2], bits[i + 3])).append('\n');
        }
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
