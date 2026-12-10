package com.projectsevenhavens.configuration;

import java.io.File;

import org.bukkit.configuration.ConfigurationSection;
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
		this.config = YamlConfiguration.loadConfiguration(this.file);
		this.reload();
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
		if (this.root != null) return;
		if (!this.file.getParentFile().exists()) {
			try {
				this.file.getParentFile().mkdir();
				this.plugin.getLogger().info("Generating new directory for " + this.file.getName() + "!");
				save();
			} catch (final Exception e) {
				this.plugin.getLogger().info("Failed to generate directory!");
				e.printStackTrace();
			}
		}

		if (!this.file.exists()) {
			try {
				this.file.createNewFile();
				this.plugin.getLogger().info("Generating new " + this.file.getName() + "!");
			} catch (final Exception e) {
				this.plugin.getLogger().info("Failed to generate " + this.file.getName() + "!");
				e.printStackTrace();
			}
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
		this.create();
		try {
			this.config.load(this.file);
		} catch (final Exception e) {
			e.printStackTrace();
		}
	}

	/**
	 * Saves the {@link FileConfiguration} object.
	 * {@code config.options().copyDefaults(true)} is called before saving the
	 * config.
	 */
	public void save() {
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
