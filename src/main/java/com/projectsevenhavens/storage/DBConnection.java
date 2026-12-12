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

		if ("mysql".equalsIgnoreCase(ConfigManager.getConfig().getString("Storage.engine"))) {
			sql = new MySQL(ProjectSevenHavens.log, host, port, user, pass, db, properties);
			if (((MySQL) sql).open() == null) {
				ProjectSevenHavens.log.severe("Disabling due to database error");
				GeneralMethods.stopPlugin();
				return;
			}
			isOpen = true;
			ProjectSevenHavens.log.info("Database connection established.");

			if (!sql.tableExists("psh_players")) {
				ProjectSevenHavens.log.info("Creating psh_players table");
				final String query = "CREATE TABLE `psh_players` (" + "`uuid` varchar(36) NOT NULL," + "`player` varchar(16) NOT NULL," + "`element` varchar(255)," + "`subelement` varchar(255)," + "`permaremoved` varchar(5)," + "`bending_enabled` BOOLEAN," + "`slot1` varchar(255)," + "`slot2` varchar(255)," + "`slot3` varchar(255)," + "`slot4` varchar(255)," + "`slot5` varchar(255)," + "`slot6` varchar(255)," + "`slot7` varchar(255)," + "`slot8` varchar(255)," + "`slot9` varchar(255)," + " PRIMARY KEY (uuid));";
				sql.modifyQuerySync(query);
			} else if (!ensureSubelements(true)) {
				return;
			}
			if (!sql.tableExists("psh_presets")) {
				ProjectSevenHavens.log.info("Creating psh_presets table");
				final String query = "CREATE TABLE `psh_presets` (" + "`uuid` varchar(36) NOT NULL," + "`name` varchar(255) NOT NULL," + "`slot1` varchar(255)," + "`slot2` varchar(255)," + "`slot3` varchar(255)," + "`slot4` varchar(255)," + "`slot5` varchar(255)," + "`slot6` varchar(255)," + "`slot7` varchar(255)," + "`slot8` varchar(255)," + "`slot9` varchar(255)," + " PRIMARY KEY (uuid, name));";
				sql.modifyQuerySync(query);
			}
			if (!sql.tableExists("psh_cooldowns")) {
				ProjectSevenHavens.log.info("Creating psh_cooldowns table");
				final String query = "CREATE TABLE `psh_cooldowns` (uuid VARCHAR(36) NOT NULL, cooldown VARCHAR(255) NOT NULL, value BIGINT, PRIMARY KEY (uuid, cooldown));";
				sql.modifyQuerySync(query);
			}
			if (!sql.tableExists("psh_board")) {
				ProjectSevenHavens.log.info("Creating psh_board table");
				final String query = "CREATE TABLE `psh_board` (uuid VARCHAR(36) NOT NULL, enabled BOOLEAN NOT NULL, PRIMARY KEY (uuid));";
				sql.modifyQuerySync(query);
			}
			//Table for temp elements
			if (!sql.tableExists("psh_temp_elements")) {
				ProjectSevenHavens.log.info("Creating psh_temp_elements table");
				final String query = "CREATE TABLE `psh_temp_elements` (uuid VARCHAR(36) NOT NULL, element VARCHAR(255) NOT NULL, expiry BIGINT);";
				sql.modifyQuerySync(query);
			}
		} else {
			sql = new SQLite(ProjectSevenHavens.log, "projectsevenhavens.db", ProjectSevenHavens.plugin.getDataFolder().getAbsolutePath());
			if (((SQLite) sql).open() == null) {
				ProjectSevenHavens.log.severe("Disabling due to database error");
				GeneralMethods.stopPlugin();
				return;
			}
			isOpen = true;

			if (!sql.tableExists("psh_players")) {
				ProjectSevenHavens.log.info("Creating psh_players table.");
				final String query = "CREATE TABLE `psh_players` (" + "`uuid` TEXT(36) PRIMARY KEY," + "`player` TEXT(16)," + "`element` TEXT(255)," + "`subelement` TEXT(255)," + "`permaremoved` TEXT(5)," + "`bending_enabled` INTEGER," + "`slot1` TEXT(255)," + "`slot2` TEXT(255)," + "`slot3` TEXT(255)," + "`slot4` TEXT(255)," + "`slot5` TEXT(255)," + "`slot6` TEXT(255)," + "`slot7` TEXT(255)," + "`slot8` TEXT(255)," + "`slot9` TEXT(255));";
				sql.modifyQuerySync(query);
			} else if (!ensureSubelements(false)) {
				return;
			}
			if (!sql.tableExists("psh_presets")) {
				ProjectSevenHavens.log.info("Creating psh_presets table");
				final String query = "CREATE TABLE `psh_presets` (" + "`uuid` TEXT(36)," + "`name` TEXT(255)," + "`slot1` TEXT(255)," + "`slot2` TEXT(255)," + "`slot3` TEXT(255)," + "`slot4` TEXT(255)," + "`slot5` TEXT(255)," + "`slot6` TEXT(255)," + "`slot7` TEXT(255)," + "`slot8` TEXT(255)," + "`slot9` TEXT(255)," + "PRIMARY KEY (uuid, name));";
				sql.modifyQuerySync(query);
			}
			if (!sql.tableExists("psh_cooldowns")) {
				ProjectSevenHavens.log.info("Creating psh_cooldowns table");
				final String query = "CREATE TABLE `psh_cooldowns` (uuid TEXT(36) NOT NULL, cooldown TEXT(255) NOT NULL, value BIGINT, PRIMARY KEY (uuid, cooldown));";
				sql.modifyQuerySync(query);
			}
			if (!sql.tableExists("psh_board")) {
				ProjectSevenHavens.log.info("Creating psh_board table");
				final String query = "CREATE TABLE `psh_board` (uuid TEXT(36) NOT NULL, enabled INTEGER NOT NULL, PRIMARY KEY (uuid));";
				sql.modifyQuerySync(query);
			}
			//Table for temp elements
			if (!sql.tableExists("psh_temp_elements")) {
				ProjectSevenHavens.log.info("Creating psh_temp_elements table");
				final String query = "CREATE TABLE `psh_temp_elements` (uuid TEXT(36) NOT NULL, element TEXT(255) NOT NULL, expiry BIGINT);";
				sql.modifyQuerySync(query);
			}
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

	/** SQL NULL already means an empty grant list. Never rewrite existing profiles during migration. */
	private static boolean ensureSubelements(boolean mysql) {
		try {
			ensurePlayerColumn("subelement", mysql ? "varchar(255)" : "TEXT(255)");
			return true;
		} catch (SQLException failure) {
			isOpen = false;
			ProjectSevenHavens.log.log(java.util.logging.Level.SEVERE, "Unable to initialize player subelements", failure);
			GeneralMethods.stopPlugin();
			return false;
		}
	}

	public static boolean isOpen() {
		return isOpen;
	}
}
