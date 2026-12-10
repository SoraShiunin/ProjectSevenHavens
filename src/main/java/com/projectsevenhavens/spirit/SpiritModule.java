package com.projectsevenhavens.spirit;

import java.io.File;
import java.io.IOException;

import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.CollisionInitializer;

import com.projectsevenhavens.spirit.ability.dark.DarkBlast;
import com.projectsevenhavens.spirit.ability.dark.Intoxicate;
import com.projectsevenhavens.spirit.ability.dark.Shackle;
import com.projectsevenhavens.spirit.ability.dark.Strike;
import com.projectsevenhavens.spirit.ability.light.LightBlast;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.ability.spirit.Possess;
import com.projectsevenhavens.spirit.ability.spirit.Swap;
import com.projectsevenhavens.spirit.config.Config;
import com.projectsevenhavens.spirit.listeners.Abilities;
import com.projectsevenhavens.spirit.listeners.Passives;
import com.projectsevenhavens.spirit.listeners.PKEvents;
import com.projectsevenhavens.spirit.utilities.SpiritPlaceholder;
import com.projectsevenhavens.spirit.utilities.versionadapter.ParticleAdapter;
import com.projectsevenhavens.spirit.utilities.versionadapter.ParticleAdapterFactory;

public final class SpiritModule {
    public static JavaPlugin plugin;

    private static File configFile;
    private static FileConfiguration config;
    private static ParticleAdapter particleAdapter;
    private static Runnable unregisterPlaceholder;

    private SpiritModule() {}

    public static void initialize(JavaPlugin owner) {
        plugin = owner;
        configFile = new File(owner.getDataFolder(), "spirits.yml");
        particleAdapter = new ParticleAdapterFactory().getAdapter();
        reloadConfig();
    }

    public static void reloadConfig() {
        File legacy = new File(plugin.getDataFolder().getParentFile(), "Spirits/config.yml");
        File input = configFile.isFile() ? configFile : legacy;
        var loaded = new YamlConfiguration();
        if (input.isFile()) {
            try {
                loaded.load(input);
            } catch (IOException | InvalidConfigurationException ex) {
                plugin.getLogger().warning("Could not read " + input + ": " + ex.getMessage());
                if (config != null) return;
                config = loaded;
                new Config(false);
                return;
            }
        }
        config = loaded;
        new Config();
    }

    public static FileConfiguration getConfig() {
        return config;
    }

    public static void saveConfig() {
        try {
            config.save(configFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save " + configFile + ": " + ex.getMessage());
        }
    }

    public static JavaPlugin getInstance() {
        return plugin;
    }

    public static void configureCollisionGroups() {
        CollisionInitializer groups = ProjectSevenHavens.getCollisionInitializer();
        groups.addSmallAbility(CoreAbility.getAbility(DarkBlast.class));
        groups.addSmallAbility(CoreAbility.getAbility(Possess.class));
        groups.addSmallAbility(CoreAbility.getAbility(Intoxicate.class));
        groups.addSmallAbility(CoreAbility.getAbility(Shackle.class));
        groups.addSmallAbility(CoreAbility.getAbility(Swap.class));
        groups.addSmallAbility(CoreAbility.getAbility(Strike.class));
        groups.addSmallAbility(CoreAbility.getAbility(LightBlast.class));
        groups.addLargeAbility(CoreAbility.getAbility(Shelter.class));
    }

    public static void registerListeners() {
        var manager = plugin.getServer().getPluginManager();
        manager.registerEvents(new Abilities(), plugin);
        manager.registerEvents(new Passives(), plugin);
        manager.registerEvents(new PKEvents(), plugin);
    }

    public static void registerPlaceholder() {
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            var expansion = new SpiritPlaceholder();
            if (expansion.register()) unregisterPlaceholder = expansion::unregister;
        }
    }

    public static void shutdown() {
        if (unregisterPlaceholder != null) {
            unregisterPlaceholder.run();
            unregisterPlaceholder = null;
        }
    }

    public static ParticleAdapter getParticleAdapter() {
        return particleAdapter;
    }
}
