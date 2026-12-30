package com.projectsevenhavens.configuration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import com.projectsevenhavens.ProjectSevenHavens;

/**
 * A config utility class for ProjectSevenHavens. To get the config itself use
 * {@link #get()}.
 */
public class Config {

	private final ProjectSevenHavens plugin;

	private final File file;
	private final FileConfiguration config;
	private final Config root;
	private final String section;
	private boolean loaded;

	/**
	 * Creates a new {@link Config} with the file being the configuration file.
	 *
	 * @param file The file to create/load
	 */
	public Config(final File file) {
		this.root = null;
		this.section = null;
		this.plugin = ProjectSevenHavens.plugin;
		this.file = new File(this.plugin.getDataFolder() + File.separator + file);
		this.config = new YamlConfiguration();
		this.reload();
	}

	// Bukkit's loadConfiguration(File) logs parse errors and returns a configuration
	// that can be empty. Never allow that fallback to replace an owner's file.
	static void read(File file, FileConfiguration target) throws IOException, InvalidConfigurationException {
		target.loadFromString(Files.readString(file.toPath()));
		if ("config.yml".equals(file.getName())) {
			// Earlier defaults spelled the passive Hydrosink. Normalize before defaults
			// are copied on startup, and on reload when an older file is supplied.
			String legacy = "Abilities.Water.Passive.Hydrosink";
			String current = "Abilities.Water.Passive.HydroSink";
			ConfigurationSection old = target.getConfigurationSection(legacy);
			if (old != null && old.contains("Enabled", true) && old.get("Enabled") instanceof Boolean enabled
					&& (!target.contains(current, true) || target.isConfigurationSection(current))
					&& !target.contains(current + ".Enabled", true)) {
				target.set(current + ".Enabled", enabled);
				old.set("Enabled", null);
				if (old.getKeys(false).isEmpty()) target.set(legacy, null);
			}
			for (String key : java.util.List.of("Stamina", "AvatarState", "Spirits")) {
				if (target.contains(key, true) && !target.isConfigurationSection(key)) {
					throw new InvalidConfigurationException("Expected a mapping for " + key);
				}
			}
		}
	}

	/** A file-shaped view backed by a top-level section of the main config. */
	public Config(final Config root, final String section) {
		this.root = java.util.Objects.requireNonNull(root);
		this.section = java.util.Objects.requireNonNull(section);
		this.plugin = root.plugin;
		this.file = root.file;
		this.config = new YamlConfiguration();
		this.reload();
	}

	private static void copySection(ConfigurationSection from, ConfigurationSection to) {
		for (String key : from.getKeys(false)) {
			ConfigurationSection child = from.getConfigurationSection(key);
			if (child != null) copySection(child, to.createSection(key));
			else to.set(key, from.get(key));
			to.setComments(key, from.getComments(key));
			to.setInlineComments(key, from.getInlineComments(key));
		}
	}

	/**
	 * Creates a file for the {@link FileConfiguration} object. If there are
	 * missing folders, this method will try to create them before create a file
	 * for the config.
	 */
	public void create() {
		if (this.root != null || this.file.exists()) return;
		try {
			Files.createDirectories(this.file.getParentFile().toPath());
			if (this.file.createNewFile()) {
				this.plugin.getLogger().info("Generating new " + this.file.getName() + "!");
			}
		} catch (IOException e) {
			throw new IllegalStateException("Cannot create " + this.file.getName());
		}
	}

	/**
	 * Gets the {@link FileConfiguration} object from the {@link Config}.
	 *
	 * @return the file configuration object
	 */
	public FileConfiguration get() {
		return this.config;
	}

	/**
	 * Reloads the {@link FileConfiguration} object. If the config object does
	 * not exist it will run {@link #create()} first before loading the config.
	 */
	public void reload() {
		if (this.root != null) {
			for (String key : this.config.getValues(false).keySet()) this.config.set(key, null);
			ConfigurationSection saved = this.root.get().getConfigurationSection(this.section);
			if (saved != null) copySection(saved, this.config);
			return;
		}
		this.loaded = false;
		this.create();
		try {
			read(this.file, this.config);
			this.loaded = true;
		} catch (IOException | InvalidConfigurationException | RuntimeException e) {
			// Parser exception text can include private configuration values.
			throw new IllegalStateException("Cannot load " + this.file.getName() + " (" + e.getClass().getSimpleName() + ")");
		}
	}

	/**
	 * Saves the {@link FileConfiguration} object.
	 * {@code config.options().copyDefaults(true)} is called before saving the
	 * config.
	 */
	public void save() {
		Config source = this;
		while (source.root != null) source = source.root;
		if (!source.loaded) {
			throw new IllegalStateException("Refusing to overwrite unreadable " + this.file.getName());
		}
		if (this.root != null) {
			this.config.options().copyDefaults(true);
			ConfigurationSection target = this.root.get().createSection(this.section);
			copySection(this.config, target);
			this.root.save();
			return;
		}
		try {
			this.config.options().copyDefaults(true);
			this.config.save(this.file);
		} catch (final Exception e) {
			e.printStackTrace();
		}
	}
}
