package com.projectsevenhavens.util;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.UUID;

import org.bukkit.entity.Player;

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

	private StatisticsManager() {}

	@Override
	public void onActivate() {
		if (!ProjectSevenHavens.isStatisticsEnabled()) {
			ProjectSevenHavens.plugin.getServer().getScheduler().scheduleSyncRepeatingTask(ProjectSevenHavens.plugin, this, 20 * this.INTERVAL, 20 * this.INTERVAL);
		}
		this.setupStatistics();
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
		// Insert all abilities into psh_stat_keys for all statistics.
		for (final CoreAbility ability : CoreAbility.getAbilitiesByName()) {
			if (ability.isHarmlessAbility()) {
				continue;
			}
			for (final Statistic statistic : Statistic.values()) {
				final String statName = statistic.getStatisticName(ability);
				final ResultSet rs = DBConnection.sql.readQuery("SELECT * FROM psh_stat_keys WHERE statName = ?", statName);
				try {
					if (!rs.next()) {
						DBConnection.sql.modifyQuerySync("INSERT INTO psh_stat_keys (statName) VALUES (?)", statName);
					}
				} catch (final SQLException e) {
					e.printStackTrace();
				}
			}
		}
		// Populate Keys Map with all loaded statName(s) in psh_stat_keys.
		final ResultSet rs = DBConnection.sql.readQuery("SELECT * FROM psh_stat_keys");
		try {
			while (rs.next()) {
				this.KEYS_BY_NAME.put(rs.getString("statName"), rs.getInt("id"));
				this.KEYS_BY_ID.put(rs.getInt("id"), rs.getString("statName"));
			}
		} catch (final SQLException e) {
			e.printStackTrace();
		}
	}

	public void load(final UUID uuid) {
		this.STATISTICS.put(uuid, new HashMap<>());
		this.DELTA.put(uuid, new HashMap<>());
		try (ResultSet rs = DBConnection.sql.readQuery("SELECT * FROM psh_stats WHERE uuid = ?", uuid.toString())) {
			while (rs.next()) {
				this.STATISTICS.get(uuid).put(rs.getInt("statId"), rs.getLong("statValue"));
				this.DELTA.get(uuid).put(rs.getInt("statId"), 0L);
			}
		} catch (final SQLException e) {
			e.printStackTrace();
		}
	}

	public void save(final UUID uuid, final boolean async) {
		if (!this.DELTA.containsKey(uuid)) {
			return;
		}
		final Map<Integer, Long> stats = this.DELTA.get(uuid);
		for (final Entry<Integer, Long> entry : stats.entrySet()) {
			final int statId = entry.getKey();
			final long statValue = entry.getValue();
			try (ResultSet rs = DBConnection.sql.readQuery("SELECT * FROM psh_stats WHERE uuid = ? AND statId = ?", uuid.toString(), statId)) {
				if (!rs.next()) {
					if (async) {
						DBConnection.sql.modifyQueryAsync("INSERT INTO psh_stats (statId, uuid, statValue) VALUES (?, ?, ?)", statId, uuid.toString(), statValue);
					} else {
						DBConnection.sql.modifyQuerySync("INSERT INTO psh_stats (statId, uuid, statValue) VALUES (?, ?, ?)", statId, uuid.toString(), statValue);
					}
				} else {
					if (async) {
						DBConnection.sql.modifyQueryAsync("UPDATE psh_stats SET statValue = statValue + ? WHERE uuid = ? AND statId = ?;", statValue, uuid.toString(), statId);
					} else {
						DBConnection.sql.modifyQuerySync("UPDATE psh_stats SET statValue = statValue + ? WHERE uuid = ? AND statId = ?;", statValue, uuid.toString(), statId);
					}
				}
			} catch (final SQLException e) {
				e.printStackTrace();
			}
		}
	}

	public long getStatisticDelta(final UUID uuid, final int statId) {
		// If the player is offline, pull value from database.
		if (!this.DELTA.containsKey(uuid)) {
			return 0;
		} else if (!this.DELTA.get(uuid).containsKey(statId)) {
			return 0;
		}
		return this.DELTA.get(uuid).get(statId);
	}

	public long getStatisticCurrent(final UUID uuid, final int statId) {
		// If the player is offline, pull value from database.
		if (!this.STATISTICS.containsKey(uuid)) {
			try (ResultSet rs = DBConnection.sql.readQuery("SELECT statValue FROM psh_stats WHERE uuid = ? AND statId = ?;", uuid.toString(), statId)) {
				if (rs.next()) {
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
		if (!this.STATISTICS.containsKey(uuid) || !this.DELTA.containsKey(uuid)) {
			return;
		}
		this.STATISTICS.get(uuid).put(statId, this.getStatisticCurrent(uuid, statId) + statDelta);
		this.DELTA.get(uuid).put(statId, this.getStatisticDelta(uuid, statId) + statDelta);

	}

	public Map<Integer, Long> getStatisticsMap(final UUID uuid) {
		final Map<Integer, Long> map = new HashMap<>();
		// If the player is offline, create a new temporary Map from the database.
		if (!this.STATISTICS.containsKey(uuid)) {
			try (ResultSet rs = DBConnection.sql.readQuery("SELECT * FROM psh_stats WHERE uuid = ?", uuid.toString())) {
				while (rs.next()) {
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
		for (final UUID uuid : this.STORAGE) {
			// Confirm that the player is offline.
			final Player player = ProjectSevenHavens.plugin.getServer().getPlayer(uuid);
			if (player == null) {
				this.save(uuid, true);
			}
		}
		this.STORAGE.clear();
	}

	public Map<String, Integer> getKeysByName() {
		return this.KEYS_BY_NAME;
	}

	public Map<Integer, String> getKeysById() {
		return this.KEYS_BY_ID;
	}

}
