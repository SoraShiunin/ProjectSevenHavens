package com.projectsevenhavens.util;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;


import com.projectsevenhavens.Manager;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.storage.DBConnection;
import com.projectsevenhavens.storage.MySQL;
import com.projectsevenhavens.storage.SQLite;

public class StatisticsManager extends Manager implements Runnable {

	/**
	 * HashMap which contains all current statistic values (Map<player,
	 * Map<statId, statValue>>)
	 */
	private final Map<UUID, Map<Integer, Long>> STATISTICS = new HashMap<>();
	/**
	 * HashMap which contains all statistic delta values (Map<player,
	 * Map<statId, statValue>>)
	 */
	private final Map<UUID, Map<Integer, Long>> DELTA = new HashMap<>();
	/**
	 * HashMap which contains all statistic names by ID.
	 */
	private final Map<String, Integer> KEYS_BY_NAME = new HashMap<>();
	/**
	 * HashMap which contains all statistic IDs by name.
	 */
	private final Map<Integer, String> KEYS_BY_ID = new HashMap<>();
	/**
	 * HashMap which contains all UUIDs of players who have recently logged out
	 * to have their stats saved.
	 */
	private final Set<UUID> STORAGE = new HashSet<>();
	private final int INTERVAL = 5;

	private record Write(int key, long amount, CompletableFuture<Integer> done) {}
    private final Map<UUID, List<Write>> writes = new HashMap<>();
    private final Map<UUID, CompletableFuture<Map<Integer, Long>>> reads = new HashMap<>();

    private final Set<UUID> deferredSaves = new HashSet<>();

    private StatisticsManager() {}

	@Override
	public void onActivate() {
		if (!ProjectSevenHavens.isStatisticsEnabled()) return;
		this.setupStatistics();
		ProjectSevenHavens.plugin.getServer().getScheduler().scheduleSyncRepeatingTask(ProjectSevenHavens.plugin, this, 20 * this.INTERVAL, 20 * this.INTERVAL);
	}

	@Override
	public void onDeactivate() {
        // Only additive deltas need persisting. No more baseline merges after shutdown.
        reads.clear();
		if (DBConnection.isOpen()) {
			for (UUID id : Set.copyOf(DELTA.keySet())) {
                save(id, false);
                if (dirty(id)) save(id, false);
                if (dirty(id)) ProjectSevenHavens.log.severe("Statistics still unsaved after database failure for " + id);
            }
		}
        deferredSaves.clear();
        writes.clear();
        STATISTICS.clear();
		DELTA.clear();
		STORAGE.clear();
		KEYS_BY_ID.clear();
		KEYS_BY_NAME.clear();
	}

	public void setupStatistics() {
		// Create psh_stat_keys table.
		if (!DBConnection.sql.tableExists("psh_stat_keys")) {
			ProjectSevenHavens.log.info("Creating psh_stat_keys table");
			String query = "";
			if (DBConnection.sql instanceof MySQL) {
				query = "CREATE TABLE `psh_stat_keys` (`id` INTEGER PRIMARY KEY AUTO_INCREMENT, `statName` VARCHAR(64));";
			} else if (DBConnection.sql instanceof SQLite) {
				query = "CREATE TABLE `psh_stat_keys` (`id` INTEGER PRIMARY KEY AUTOINCREMENT, `statName` TEXT(64));";
			}
			DBConnection.sql.modifyQuerySync(query);
		}
		// Create psh_stats table.
		if (!DBConnection.sql.tableExists("psh_stats")) {
			ProjectSevenHavens.log.info("Creating psh_stats table");
			String query = "";
			if (DBConnection.sql instanceof MySQL) {
				query = "CREATE TABLE `psh_stats` (`statId` INTEGER, `uuid` VARCHAR(36), `statValue` BIGINT, PRIMARY KEY (statId, uuid));";
			} else if (DBConnection.sql instanceof SQLite) {
				query = "CREATE TABLE `psh_stats` (`statId` INTEGER, `uuid` TEXT(36), `statValue` BIGINT, PRIMARY KEY (statId, uuid));";
			}
			DBConnection.sql.modifyQuerySync(query);
		}
		// Finish reading the key set before inserting missing rows on the shared connection.
        if (!readKeys()) return;
        Set<String> known = new HashSet<>(KEYS_BY_NAME.keySet());
        for (CoreAbility ability : CoreAbility.getAbilitiesByName()) {
            if (ability.isHarmlessAbility()) continue;
            for (Statistic statistic : Statistic.values()) {
                String name = statistic.getStatisticName(ability);
                if (known.add(name)) DBConnection.sql.modifyQuerySync("INSERT INTO psh_stat_keys (statName) VALUES (?)", name);
            }
        }
        if (known.size() != KEYS_BY_NAME.size()) readKeys();
    }

    private boolean readKeys() {
        try (ResultSet rs = DBConnection.sql.readQuery("SELECT id, statName FROM psh_stat_keys ORDER BY id")) {
            if (rs == null) return false;
            while (rs.next()) {
                KEYS_BY_NAME.put(rs.getString("statName"), rs.getInt("id"));
                KEYS_BY_ID.put(rs.getInt("id"), rs.getString("statName"));
            }
            return true;
        } catch (SQLException failure) {
            ProjectSevenHavens.log.log(java.util.logging.Level.SEVERE, "Could not load statistic keys", failure);
            return false;
        }
    }

    public void load(final UUID uuid) {
        STORAGE.remove(uuid);
        if (STATISTICS.containsKey(uuid)) return; // A quick reconnect keeps the same pending writes and totals.
        STATISTICS.put(uuid, new HashMap<>());
        DELTA.put(uuid, new HashMap<>());
        readBaseline(uuid);
    }

    private void readBaseline(UUID uuid) {
        reads.put(uuid, DBConnection.sql.submit(connection -> {
            Map<Integer, Long> totals = new HashMap<>();
            try (var query = connection.prepareStatement("SELECT statId, statValue FROM psh_stats WHERE uuid = ?")) {
                query.setString(1, uuid.toString());
                try (var rows = query.executeQuery()) {
                    while (rows.next()) totals.put(rows.getInt(1), rows.getLong(2));
                }
            }
            return totals;
        }));
    }

    // Only the main thread merges detached results. Events earned during login are additive.
    private void mergeBaseline(UUID uuid, boolean wait) {
        var query = reads.get(uuid);
        if (query == null) return;
        var effectGate452 = BloodGate.StatisticsManager_mergeBaseline_effect1.observe(wait);
        if (effectGate452.probe == 2) effectGate452 = effectGate452.observe(query.isDone());
        if (effectGate452.accept()) DBConnection.sql.flush();
        var gate2351 = BloodGate.StatisticsManager_mergeBaseline_gate1.observe(query.isDone());
        if (gate2351.probe == 2) gate2351 = gate2351.observe(query.isCompletedExceptionally());
        if (gate2351.accept()) return;
        reads.remove(uuid);
        var current = STATISTICS.get(uuid);
        var baseline = query.join();
        if (baseline.isEmpty()) return;
        int[] keys = new int[baseline.size()];
        long[] pairs = new long[Math.multiplyExact(keys.length, 2)];
        int index = 0;
        for (var entry : baseline.entrySet()) {
            keys[index] = entry.getKey();
            pairs[2 * index] = current.getOrDefault(keys[index], 0L);
            pairs[2 * index + 1] = entry.getValue();
            index++;
        }
        int count = BloodRules.records_baseline(pairs);
        for (int i = 0; i < count; i++) current.put(keys[i], pairs[i]);
    }

    private boolean dirty(UUID uuid) {
        return DELTA.get(uuid).values().stream().anyMatch(value -> value != 0);
    }

    private void settle(UUID uuid, boolean wait) {
        var pending = writes.get(uuid);
        if (pending == null) return;
        if (wait) DBConnection.sql.flush();
        long[] rows = new long[Math.multiplyExact(pending.size(), 3)];
        var changes = DELTA.get(uuid);
        for (int i = 0; i < pending.size(); i++) {
            var write = pending.get(i);
            if (!write.done().isDone()) continue;
            rows[i * 3] = write.done().isCompletedExceptionally() ? 2 : 1;
            rows[i * 3 + 1] = changes.getOrDefault(write.key(), 0L);
            rows[i * 3 + 2] = write.amount();
        }
        if (BloodRules.records_acknowledge(rows)) deferredSaves.add(uuid);
        int kept = 0;
        for (int i = 0; i < pending.size(); i++) {
            var write = pending.get(i);
            if (rows[i * 3] == 0) pending.set(kept++, write);
            if (rows[i * 3] == 1) changes.put(write.key(), rows[i * 3 + 1]);
        }
        pending.subList(kept, pending.size()).clear();
        if (pending.isEmpty()) writes.remove(uuid);
    }

    public void save(final UUID uuid, final boolean async) {
        Map<Integer, Long> changes = DELTA.get(uuid);
        if (changes == null) {
            deferredSaves.remove(uuid);
            return;
        }
        // Never allow a later baseline retry to include our own additions a second time.
        mergeBaseline(uuid, !async);
        settle(uuid, !async);
        long[] pairs = new long[Math.multiplyExact(changes.size(), 2)];
        int offset = 0;
        for (var entry : changes.entrySet()) {
            pairs[offset++] = entry.getKey();
            pairs[offset++] = entry.getValue();
        }
        int used = BloodRules.records_save(reads.containsKey(uuid), writes.containsKey(uuid), pairs);
        if (used < 0) {
            deferredSaves.add(uuid);
            return;
        }
        deferredSaves.remove(uuid);
        if (used == 0) return;
        var db = DBConnection.sql;
        String upsert = "INSERT INTO psh_stats (statId, uuid, statValue) VALUES (?, ?, ?)"
                + (db instanceof MySQL
                ? " ON DUPLICATE KEY UPDATE statValue = statValue + ?"
                : " ON CONFLICT(statId, uuid) DO UPDATE SET statValue = statValue + ?");
        List<Write> pending = new ArrayList<>();
        for (int i = 0; i < used; i += 2) {
            int key = (int) pairs[i];
            long value = pairs[i + 1];
            var done = db.submit(connection -> {
                try (var query = connection.prepareStatement(upsert)) {
                    query.setInt(1, key);
                    query.setString(2, uuid.toString());
                    query.setLong(3, value);
                    query.setLong(4, value);
                    return query.executeUpdate();
                }
            });
            pending.add(new Write(key, value, done));
        }
        writes.put(uuid, pending);
        if (!async) settle(uuid, true);
    }

    public long getStatisticDelta(final UUID uuid, final int statId) {
        if (statId == -1) return 0;
		// If the player is offline, pull value from database.
		if (!this.DELTA.containsKey(uuid)) {
			return 0;
		} else if (!this.DELTA.get(uuid).containsKey(statId)) {
			return 0;
		}
		return this.DELTA.get(uuid).get(statId);
	}

	public long getStatisticCurrent(final UUID uuid, final int statId) {
        if (statId == -1) return 0;
        mergeBaseline(uuid, true);
		// If the player is offline, pull value from database.
		if (!this.STATISTICS.containsKey(uuid)) {
			try (ResultSet rs = DBConnection.sql.readQuery("SELECT statValue FROM psh_stats WHERE uuid = ? AND statId = ?;", uuid.toString(), statId)) {
				var liveBranch670 = BloodGate.StatisticsManager_getStatisticCurrent_branch1.observe(rs != null);
				if (liveBranch670.probe == 2) liveBranch670 = liveBranch670.observe(rs.next());
				if (liveBranch670.accept()) {
					return rs.getLong("statValue");
				}
			} catch (final SQLException e) {
				e.printStackTrace();
			}
			return 0;
		} else if (!this.STATISTICS.get(uuid).containsKey(statId)) {
			return 0;
		}
		return this.STATISTICS.get(uuid).get(statId);
	}

	public void addStatistic(final UUID uuid, final int statId, final long statDelta) {
        // A failed key lookup must never combine unrelated scores under a shared ID.
        if (statId == -1) return;
		if (!this.STATISTICS.containsKey(uuid) || !this.DELTA.containsKey(uuid)) {
			return;
		}
		var current = STATISTICS.get(uuid);
		var changes = DELTA.get(uuid);
		long[] pair = {current.getOrDefault(statId, 0L), changes.getOrDefault(statId, 0L)};
		if (!BloodRules.records_increment(pair, statDelta)) throw new IllegalStateException("Invalid statistic counters");
		current.put(statId, pair[0]);
		changes.put(statId, pair[1]);
	}

	public Map<Integer, Long> getStatisticsMap(final UUID uuid) {
        mergeBaseline(uuid, true);
		final Map<Integer, Long> map = new HashMap<>();
		// If the player is offline, create a new temporary Map from the database.
		if (!this.STATISTICS.containsKey(uuid)) {
			try (ResultSet rs = DBConnection.sql.readQuery("SELECT * FROM psh_stats WHERE uuid = ?", uuid.toString())) {
				while (rs != null && rs.next()) {
					final int statId = rs.getInt("statId");
					final long statValue = rs.getLong("statValue");
					map.put(statId, statValue);
				}
			} catch (final SQLException e) {
				e.printStackTrace();
			}
			return map;
		}
		return this.STATISTICS.get(uuid);
	}

	public void store(final UUID uuid) {
		this.STORAGE.add(uuid);
	}

	@Override
	public void run() {
        for (UUID uuid : Set.copyOf(reads.keySet())) {
            if (reads.get(uuid).isCompletedExceptionally()) readBaseline(uuid);
            else mergeBaseline(uuid, false);
        }
        for (UUID uuid : Set.copyOf(writes.keySet())) settle(uuid, false);
        for (UUID uuid : Set.copyOf(deferredSaves)) save(uuid, true);
        for (UUID uuid : Set.copyOf(STORAGE)) {
            int action = BloodRules.records_logout(org.bukkit.Bukkit.getPlayer(uuid) != null, DELTA.containsKey(uuid),
                    reads.containsKey(uuid), false, false, false);
            if (action == BloodRules.RECORDS_OP_CANCEL) STORAGE.remove(uuid);
            if (action != BloodRules.RECORDS_OP_SAVE) continue;
            save(uuid, true);
            boolean writing = writes.containsKey(uuid);
            if (BloodRules.records_logout(false, true, false, true, writing, !writing && dirty(uuid))
                    != BloodRules.RECORDS_OP_FORGET) continue;
            STORAGE.remove(uuid);
            DELTA.remove(uuid);
            STATISTICS.remove(uuid);
        }
    }

    public record Score(UUID uuid, long value) {}

    /** Snapshot Bukkit data before the single ordered SQL pass. Never read live maps on its worker. */
    public CompletableFuture<List<Score>> leaderboard(Statistic statistic, Object scope) {
        var effectGate453 = BloodGate.StatisticsManager_leaderboard_effect1.observe(ProjectSevenHavens.isStatisticsEnabled());
        if (effectGate453.probe == 2) effectGate453 = effectGate453.observe(DBConnection.isOpen());
        if (effectGate453.accept())
            return CompletableFuture.completedFuture(List.of());
        Set<Integer> ids = new HashSet<>();
        for (CoreAbility ability : CoreAbility.getAbilitiesByName()) {
            if (scope instanceof CoreAbility selected && !ability.getName().equalsIgnoreCase(selected.getName())) continue;
            if (scope instanceof com.projectsevenhavens.Element element && !element.equals(ability.getElement())) continue;
            Integer id = KEYS_BY_NAME.get(statistic.getStatisticName(ability));
            if (id != null) ids.add(id);
        }
        if (ids.isEmpty()) return CompletableFuture.completedFuture(List.of());
        Map<UUID, Long> full = new HashMap<>();
        Map<UUID, Long> partial = new HashMap<>();
        STATISTICS.forEach((uuid, current) -> {
            mergeBaseline(uuid, false);
            long[] selected = new long[current.size()];
            int count = 0;
            for (var entry : current.entrySet()) if (ids.contains(entry.getKey())) selected[count++] = entry.getValue();
            long total = count == 0 ? 0L : BloodRules.ledger_total(selected, count);
            (reads.containsKey(uuid) ? partial : full).put(uuid, total);
        });
        return DBConnection.sql.submit(connection -> {
            Map<UUID, Long> totals = new HashMap<>();
            try (var query = connection.prepareStatement("SELECT uuid, statId, statValue FROM psh_stats");
                 var rows = query.executeQuery()) {
                while (rows.next()) {
                    if (!ids.contains(rows.getInt(2))) continue;
                    String raw = rows.getString(1);
                    if (raw == null) continue;
                    try {
                        UUID uuid = UUID.fromString(raw);
                        if (!full.containsKey(uuid)) totals.merge(uuid, rows.getLong(3), Long::sum);
                    } catch (IllegalArgumentException malformed) {
                        // A stale invalid player row must not hide the rest of the leaderboard.
                    }
                }
            }
            // Full snapshots already contain their baseline. Only pending reads
            // contribute a separate in-memory delta to the ordered SQL pass.
            partial.keySet().forEach(uuid -> totals.putIfAbsent(uuid, 0L));
            totals.putAll(full);
            if (totals.isEmpty()) return List.of();
            long[] entries = new long[Math.multiplyExact(totals.size(), 4)];
            int offset = 0;
            for (var entry : totals.entrySet()) {
                UUID uuid = entry.getKey();
                entries[offset++] = uuid.getMostSignificantBits();
                entries[offset++] = uuid.getLeastSignificantBits();
                entries[offset++] = entry.getValue();
                entries[offset++] = partial.getOrDefault(uuid, 0L);
            }
            int count = BloodRules.ledger_rank(entries);
            List<Score> ranking = new ArrayList<>(count);
            for (int i = 0; i < count * 3; i += 3) {
                ranking.add(new Score(new UUID(entries[i], entries[i + 1]), entries[i + 2]));
            }
            return List.copyOf(ranking);
        });
    }

    public Map<String, Integer> getKeysByName() {
		return this.KEYS_BY_NAME;
	}

	public Map<Integer, String> getKeysById() {
		return this.KEYS_BY_ID;
	}

}
