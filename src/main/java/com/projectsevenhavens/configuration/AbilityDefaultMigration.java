package com.projectsevenhavens.configuration;

import com.projectsevenhavens.util.BloodRules;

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
		int sources = BloodRules.settings_default_sources(previousVersion);
		boolean migrate = sources != 0;
		YamlConfiguration historical = migrate ? load(historicalResource) : null;
		List<YamlConfiguration> defaults = new ArrayList<>();
		for (String resource : resources) defaults.add(load(resource));

		for (YamlConfiguration incoming : defaults) {
			List<String> paths = incoming.getKeys(true).stream().filter(path -> !incoming.isConfigurationSection(path)).toList();
			if (historical != null) {
				int[] matches = new int[paths.size()];
				for (int i = 0; i < paths.size(); i++) {
					String path = paths.get(i);
					if (!config.contains(path, true)) continue;
					boolean documented = historical.contains(path, true);
					Object previous = documented ? historical.get(path)
							: config.getDefaults() == null ? null : config.getDefaults().get(path);
					if (previous != null && sameValue(previous, config.get(path))) matches[i] = documented ? 1 : 2;
				}
				int count = BloodRules.settings_defaults(sources, matches);
				for (int i = 0; i < count; i++) {
					String path = paths.get(matches[i]);
					config.set(path, incoming.get(path));
				}
			}
			for (String path : paths) config.addDefault(path, incoming.get(path));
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
