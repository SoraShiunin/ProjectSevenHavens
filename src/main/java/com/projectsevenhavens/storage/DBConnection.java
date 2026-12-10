package com.projectsevenhavens.storage;

import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.configuration.ConfigManager;

public class DBConnection {

	public static Database sql;

	private static String host;
	private static int port;
	private static String db;
	private static String user;
	private static String pass;
	private static String properties;
	private static boolean isOpen = false;

	public static void init() {
		DBConnection.host = ConfigManager.getConfig().getString("Storage.MySQL.host");
		DBConnection.port = ConfigManager.getConfig().getInt("Storage.MySQL.port");
		DBConnection.pass = ConfigManager.getConfig().getString("Storage.MySQL.pass");
		DBConnection.db = ConfigManager.getConfig().getString("Storage.MySQL.db");
		DBConnection.user = ConfigManager.getConfig().getString("Storage.MySQL.user");
		DBConnection.properties = ConfigManager.getConfig().getString("Storage.MySQL.properties");

		if (ProjectSevenHavens.plugin.getConfig().getString("Storage.engine").equalsIgnoreCase("mysql")) {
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
				final String query = "CREATE TABLE `psh_players` (" + "`uuid` varchar(36) NOT NULL," + "`player` varchar(16) NOT NULL," + "`element` varchar(255)," + "`subelement` varchar(255)," + "`permaremoved` varchar(5)," + "`slot1` varchar(255)," + "`slot2` varchar(255)," + "`slot3` varchar(255)," + "`slot4` varchar(255)," + "`slot5` varchar(255)," + "`slot6` varchar(255)," + "`slot7` varchar(255)," + "`slot8` varchar(255)," + "`slot9` varchar(255)," + " PRIMARY KEY (uuid));";
				sql.modifyQuerySync(query);
			} else {
				try {
					final DatabaseMetaData md = sql.connection.getMetaData();
					if (!md.getColumns(null, null, "psh_players", "subelement").next()) {
						ProjectSevenHavens.log.info("Updating Database with subelements...");
						sql.getConnection().setAutoCommit(false);
						sql.modifyQuerySync("ALTER TABLE `psh_players` ADD subelement varchar(255);");
						sql.getConnection().commit();
						sql.modifyQuerySync("UPDATE psh_players SET subelement = '-';");
						sql.getConnection().setAutoCommit(true);
						ProjectSevenHavens.log.info("Database Updated.");
					}
				} catch (final SQLException e) {
					e.printStackTrace();
				}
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
				final String query = "CREATE TABLE `psh_players` (" + "`uuid` TEXT(36) PRIMARY KEY," + "`player` TEXT(16)," + "`element` TEXT(255)," + "`subelement` TEXT(255)," + "`permaremoved` TEXT(5)," + "`slot1` TEXT(255)," + "`slot2` TEXT(255)," + "`slot3` TEXT(255)," + "`slot4` TEXT(255)," + "`slot5` TEXT(255)," + "`slot6` TEXT(255)," + "`slot7` TEXT(255)," + "`slot8` TEXT(255)," + "`slot9` TEXT(255));";
				sql.modifyQuerySync(query);
			} else {
				try {
					final DatabaseMetaData md = sql.connection.getMetaData();
					if (!md.getColumns(null, null, "psh_players", "subelement").next()) {
						ProjectSevenHavens.log.info("Updating Database with subelements...");
						sql.getConnection().setAutoCommit(false);
						sql.modifyQuerySync("ALTER TABLE `psh_players` ADD subelement TEXT(255);");
						sql.getConnection().commit();
						sql.modifyQuerySync("UPDATE psh_players SET subelement = '-';");
						sql.getConnection().setAutoCommit(true);
						ProjectSevenHavens.log.info("Database Updated.");
					}

				} catch (final SQLException e) {
					e.printStackTrace();
				}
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
	}


	public static boolean isOpen() {
		return isOpen;
	}
}
