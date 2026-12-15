package com.projectsevenhavens.configuration;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import com.projectsevenhavens.ProjectSevenHavens;

final class BundledDefaults {
    private static final String RESOURCE = "config-defaults.yml";

    private BundledDefaults() {}

    static YamlConfiguration load(String resource) {
        String key = resource.endsWith(".yml") ? resource.substring(0, resource.length() - 4) : resource;
        return copy(loadBundle(RESOURCE).getConfigurationSection(key), key);
    }

    private static YamlConfiguration copy(ConfigurationSection source, String key) {
        if (source == null) throw new IllegalStateException("Missing defaults group " + key);
        var result = new YamlConfiguration();
        for (String path : source.getKeys(true)) {
            if (source.isConfigurationSection(path)) continue;
            result.set(path, source.get(path));
            result.setComments(path, source.getComments(path));
            result.setInlineComments(path, source.getInlineComments(path));
        }
        return result;
    }

    static YamlConfiguration loadBundle(String resource) {
        var stream = ProjectSevenHavens.plugin.getResource(resource);
        if (stream == null) throw new IllegalStateException("Missing " + resource);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        } catch (IOException | InvalidConfigurationException ex) {
            throw new IllegalStateException("Could not read " + resource, ex);
        }
    }
}
