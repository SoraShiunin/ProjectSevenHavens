package com.projectsevenhavens.configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;


final class AbilityDefaultMigration {
	private static final String VERSION_KEY = "ConfigVersion.AbilityDefaults";
	private static final int VERSION = 2;

	private AbilityDefaultMigration() {}

	static void apply(FileConfiguration config, List<String> resources, String historicalResource) {
		int previousVersion = config.getInt(VERSION_KEY, 0);
		boolean migrate = previousVersion < VERSION;
		YamlConfiguration historical = migrate ? load(historicalResource) : null;
		List<YamlConfiguration> defaults = new ArrayList<>();
		for (String resource : resources) defaults.add(load(resource));

		for (YamlConfiguration incoming : defaults) {
			for (String path : incoming.getKeys(true)) {
				if (incoming.isConfigurationSection(path)) continue;
				Object value = incoming.get(path);
				if (historical != null && config.contains(path, true)) {
					Object previous = historical.contains(path, true) ? historical.get(path)
							: previousVersion < 1 && config.getDefaults() != null ? config.getDefaults().get(path) : null;
					if (previous != null && sameValue(previous, config.get(path))) config.set(path, value);
				}
				config.addDefault(path, value);
			}
		}
		if (migrate) config.set(VERSION_KEY, VERSION);
	}

	private static boolean sameValue(Object historical, Object current) {
		if (historical instanceof Number old && current instanceof Number actual) {
			return Double.compare(old.doubleValue(), actual.doubleValue()) == 0;
		}
		if (historical instanceof List<?> old && current instanceof List<?> actual) {
			if (old.size() != actual.size()) return false;
			for (int index = 0; index < old.size(); index++) {
				if (!sameValue(old.get(index), actual.get(index))) return false;
			}
			return true;
		}
		return Objects.equals(historical, current);
	}

	private static YamlConfiguration load(String resource) {
		return BundledDefaults.load(resource);
	}
}
