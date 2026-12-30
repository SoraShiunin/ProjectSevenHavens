package com.projectsevenhavens.storage;

import java.sql.Connection;
import java.sql.SQLException;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.configuration.ConfigManager;

public class DBConnection {

	public static volatile Database sql;

	private static String host;
	private static int port;
	private static String db;
	private static String user;
	private static String pass;
	private static String properties;
	private static volatile boolean isOpen = false;
	private static volatile boolean bendingMirrorAvailable;

	public static void close() {
		isOpen = false;
		if (sql != null) sql.close();
	}

	public static void init() {
		isOpen = false;
		bendingMirrorAvailable = false;
		DBConnection.host = ConfigManager.getConfig().getString("Storage.MySQL.host");
		DBConnection.port = ConfigManager.getConfig().getInt("Storage.MySQL.port");
		DBConnection.pass = ConfigManager.getConfig().getString("Storage.MySQL.pass");
		DBConnection.db = ConfigManager.getConfig().getString("Storage.MySQL.db");
		DBConnection.user = ConfigManager.getConfig().getString("Storage.MySQL.user");
		DBConnection.properties = ConfigManager.getConfig().getString("Storage.MySQL.properties");

		sql = "mysql".equalsIgnoreCase(ConfigManager.getConfig().getString("Storage.engine"))
				? new MySQL(ProjectSevenHavens.log, host, port, user, pass, db, properties)
				: new SQLite(ProjectSevenHavens.log, "projectsevenhavens.db", ProjectSevenHavens.plugin.getDataFolder().getAbsolutePath());
		try {
			if (sql.open() == null) throw new SQLException("No open database connection");
			initializeSchema();
		} catch (SQLException | RuntimeException failure) {
			ProjectSevenHavens.log.log(java.util.logging.Level.SEVERE,
					"Unable to initialize the required Project Seven Havens database tables. Disabling plugin.", failure);
			close();
			GeneralMethods.stopPlugin();
			return;
		}

		// Old rows remain unknown until their player data is available on login.
		try {
			ensurePlayerColumn("bending_enabled", sql instanceof MySQL ? "BOOLEAN" : "INTEGER");
			bendingMirrorAvailable = true;
		} catch (SQLException failure) {
			// A display-only column must not stop servers with restricted ALTER permissions.
			ProjectSevenHavens.log.log(java.util.logging.Level.WARNING,
					"Offline bending status is unavailable. Player toggle preferences still use player data.", failure);
		}
		isOpen = true;
	}

	private static void initializeSchema() throws SQLException {
		if (sql instanceof MySQL) {
			if (!sql.tableExists("psh_players")) {
				ProjectSevenHavens.log.info("Creating psh_players table");
				final String query = "CREATE TABLE `psh_players` (" + "`uuid` varchar(36) NOT NULL," + "`player` varchar(16) NOT NULL," + "`element` varchar(255)," + "`subelement` varchar(255)," + "`permaremoved` varchar(5)," + "`bending_enabled` BOOLEAN," + "`slot1` varchar(255)," + "`slot2` varchar(255)," + "`slot3` varchar(255)," + "`slot4` varchar(255)," + "`slot5` varchar(255)," + "`slot6` varchar(255)," + "`slot7` varchar(255)," + "`slot8` varchar(255)," + "`slot9` varchar(255)," + " PRIMARY KEY (uuid));";
				createTable(query);
			} else {
				ensurePlayerColumn("subelement", "varchar(255)");
			}
			if (!sql.tableExists("psh_presets")) {
				ProjectSevenHavens.log.info("Creating psh_presets table");
				final String query = "CREATE TABLE `psh_presets` (" + "`uuid` varchar(36) NOT NULL," + "`name` varchar(255) NOT NULL," + "`slot1` varchar(255)," + "`slot2` varchar(255)," + "`slot3` varchar(255)," + "`slot4` varchar(255)," + "`slot5` varchar(255)," + "`slot6` varchar(255)," + "`slot7` varchar(255)," + "`slot8` varchar(255)," + "`slot9` varchar(255)," + " PRIMARY KEY (uuid, name));";
				createTable(query);
			}
			if (!sql.tableExists("psh_cooldowns")) {
				ProjectSevenHavens.log.info("Creating psh_cooldowns table");
				final String query = "CREATE TABLE `psh_cooldowns` (uuid VARCHAR(36) NOT NULL, cooldown VARCHAR(255) NOT NULL, value BIGINT, PRIMARY KEY (uuid, cooldown));";
				createTable(query);
			}
			if (!sql.tableExists("psh_board")) {
				ProjectSevenHavens.log.info("Creating psh_board table");
				final String query = "CREATE TABLE `psh_board` (uuid VARCHAR(36) NOT NULL, enabled BOOLEAN NOT NULL, PRIMARY KEY (uuid));";
				createTable(query);
			}
			//Table for temp elements
			if (!sql.tableExists("psh_temp_elements")) {
				ProjectSevenHavens.log.info("Creating psh_temp_elements table");
				final String query = "CREATE TABLE `psh_temp_elements` (uuid VARCHAR(36) NOT NULL, element VARCHAR(255) NOT NULL, expiry BIGINT);";
				createTable(query);
			}
		} else {
			if (!sql.tableExists("psh_players")) {
				ProjectSevenHavens.log.info("Creating psh_players table.");
				final String query = "CREATE TABLE `psh_players` (" + "`uuid` TEXT(36) PRIMARY KEY," + "`player` TEXT(16)," + "`element` TEXT(255)," + "`subelement` TEXT(255)," + "`permaremoved` TEXT(5)," + "`bending_enabled` INTEGER," + "`slot1` TEXT(255)," + "`slot2` TEXT(255)," + "`slot3` TEXT(255)," + "`slot4` TEXT(255)," + "`slot5` TEXT(255)," + "`slot6` TEXT(255)," + "`slot7` TEXT(255)," + "`slot8` TEXT(255)," + "`slot9` TEXT(255));";
				createTable(query);
			} else {
				ensurePlayerColumn("subelement", "TEXT(255)");
			}
			if (!sql.tableExists("psh_presets")) {
				ProjectSevenHavens.log.info("Creating psh_presets table");
				final String query = "CREATE TABLE `psh_presets` (" + "`uuid` TEXT(36)," + "`name` TEXT(255)," + "`slot1` TEXT(255)," + "`slot2` TEXT(255)," + "`slot3` TEXT(255)," + "`slot4` TEXT(255)," + "`slot5` TEXT(255)," + "`slot6` TEXT(255)," + "`slot7` TEXT(255)," + "`slot8` TEXT(255)," + "`slot9` TEXT(255)," + "PRIMARY KEY (uuid, name));";
				createTable(query);
			}
			if (!sql.tableExists("psh_cooldowns")) {
				ProjectSevenHavens.log.info("Creating psh_cooldowns table");
				final String query = "CREATE TABLE `psh_cooldowns` (uuid TEXT(36) NOT NULL, cooldown TEXT(255) NOT NULL, value BIGINT, PRIMARY KEY (uuid, cooldown));";
				createTable(query);
			}
			if (!sql.tableExists("psh_board")) {
				ProjectSevenHavens.log.info("Creating psh_board table");
				final String query = "CREATE TABLE `psh_board` (uuid TEXT(36) NOT NULL, enabled INTEGER NOT NULL, PRIMARY KEY (uuid));";
				createTable(query);
			}
			//Table for temp elements
			if (!sql.tableExists("psh_temp_elements")) {
				ProjectSevenHavens.log.info("Creating psh_temp_elements table");
				final String query = "CREATE TABLE `psh_temp_elements` (uuid TEXT(36) NOT NULL, element TEXT(255) NOT NULL, expiry BIGINT);";
				createTable(query);
			}
		}

		// Check the required columns without reading any player rows. The display mirror is optional.
		String slots = "slot1, slot2, slot3, slot4, slot5, slot6, slot7, slot8, slot9";
		verifyTable("psh_players", "uuid, player, element, subelement, permaremoved, " + slots);
		verifyTable("psh_presets", "uuid, name, " + slots);
		verifyTable("psh_cooldowns", "uuid, cooldown, value");
		verifyTable("psh_board", "uuid, enabled");
		verifyTable("psh_temp_elements", "uuid, element, expiry");
	}

	private static void createTable(String query) throws SQLException {
		try (var statement = sql.getConnection().createStatement()) {
			statement.executeUpdate(query);
		}
	}

	private static void verifyTable(String table, String columns) throws SQLException {
		try (var statement = sql.getConnection().createStatement();
				var result = statement.executeQuery("SELECT " + columns + " FROM " + table + " WHERE 1 = 0")) {
			// A successful projection validates both the schema and SELECT access.
		} catch (SQLException failure) {
			throw new SQLException("Cannot read required table " + table, failure);
		}
	}

	public static boolean hasBendingMirror() {
		return bendingMirrorAvailable;
	}

	private static void ensurePlayerColumn(String name, String type) throws SQLException {
		Connection connection = sql.getConnection();
		if (Database.columnExists(connection, "psh_players", name)) return;
		try (var statement = connection.createStatement()) {
			statement.executeUpdate("ALTER TABLE psh_players ADD " + name + " " + type);
		} catch (SQLException failure) {
			// Another instance may have finished the same migration.
			if (!Database.columnExists(connection, "psh_players", name)) throw failure;
		}
	}

	public static boolean isOpen() {
		return isOpen;
	}
}
