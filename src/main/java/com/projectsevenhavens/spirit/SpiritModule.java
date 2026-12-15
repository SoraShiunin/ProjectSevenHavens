package com.projectsevenhavens.spirit;


import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.CollisionInitializer;

import com.projectsevenhavens.spirit.ability.dark.DarkBlast;
import com.projectsevenhavens.spirit.ability.dark.Intoxicate;
import com.projectsevenhavens.spirit.ability.dark.Shackle;
import com.projectsevenhavens.spirit.ability.dark.Strike;
import com.projectsevenhavens.spirit.ability.light.LightBlast;
import com.projectsevenhavens.spirit.ability.light.LightShot;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.ability.spirit.Possess;
import com.projectsevenhavens.spirit.ability.spirit.Swap;
import com.projectsevenhavens.spirit.config.Config;
import com.projectsevenhavens.spirit.listeners.Abilities;
import com.projectsevenhavens.spirit.listeners.Passives;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.listeners.TetherHealthListener;
import com.projectsevenhavens.spirit.listeners.SpiritBendingListener;
import com.projectsevenhavens.spirit.utilities.SpiritPlaceholder;
import com.projectsevenhavens.spirit.utilities.versionadapter.ParticleAdapter;
import com.projectsevenhavens.spirit.utilities.versionadapter.ParticleAdapterFactory;

public final class SpiritModule {
    public static JavaPlugin plugin;

    private static com.projectsevenhavens.configuration.Config settings;
    private static ParticleAdapter particleAdapter;
    private static Runnable unregisterPlaceholder;
    private static com.projectsevenhavens.spirit.utilities.SpiritSizeLeases sizes;

    private SpiritModule() {}

    public static void initialize(JavaPlugin owner) {
        plugin = owner;
        settings = new com.projectsevenhavens.configuration.Config(com.projectsevenhavens.configuration.ConfigManager.defaultConfig, "Spirits");
        particleAdapter = new ParticleAdapterFactory().getAdapter();
        reloadConfig();
    }

    public static void reloadConfig() {
        LightShot.clearFlashes();
        if (sizes != null) sizes.closeAll();
        com.projectsevenhavens.spirit.ability.primal.PrimalLink2.closeAll();
        com.projectsevenhavens.spirit.utilities.WishShield.clear();
        com.projectsevenhavens.spirit.utilities.SpiritSummons.closeAll();
        com.projectsevenhavens.spirit.listeners.SpiritReactions.clear();
        TetherAbility.cleanupAll();
        com.projectsevenhavens.spirit.ability.spirit.combo.Skyrocket.clearDebris();
        settings.reload();
        new Config();
    }

    public static FileConfiguration getConfig() {
        return settings.get();
    }

    public static void saveConfig() {
        settings.save();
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
        manager.registerEvents(new com.projectsevenhavens.spirit.ability.light.LightBarrier.DamageListener(), plugin);
        manager.registerEvents(new com.projectsevenhavens.spirit.listeners.PredatorFeedingListener(), plugin);
        manager.registerEvents(new com.projectsevenhavens.spirit.listeners.OvertakeListener(), plugin);
        manager.registerEvents(new Shackle.RestraintListener(), plugin);
        manager.registerEvents(new Shelter.DamageWatch(), plugin);
        manager.registerEvents(new TetherHealthListener(), plugin);
        manager.registerEvents(new com.projectsevenhavens.spirit.ability.primal.PrimalLink2.Controls(), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, com.projectsevenhavens.spirit.ability.primal.PrimalLink2::cleanOffers, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, com.projectsevenhavens.spirit.ability.primal.PrimalLink::pulse, 5L, 5L);
        manager.registerEvents(new com.projectsevenhavens.spirit.utilities.SpiritSummons(), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, com.projectsevenhavens.spirit.utilities.SpiritSummons::tick, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, com.projectsevenhavens.spirit.utilities.WishShield::tick, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, LightShot::tickFlashes, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections::pulse, 1L, 1L);
        if (sizes == null) sizes = new com.projectsevenhavens.spirit.utilities.SpiritSizeLeases(plugin);
        // Reload unregisters all listeners and cancels all repeating tasks. Keep any outstanding restores.
        manager.registerEvents(sizes, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, sizes::retry, 4L, 4L);
        manager.registerEvents(new com.projectsevenhavens.spirit.ability.spirit.SelfScale.Controls(), plugin);
        manager.registerEvents(new com.projectsevenhavens.spirit.ability.light.LightForm.Controls(), plugin);
        manager.registerEvents(new com.projectsevenhavens.spirit.ability.spirit.Scale.Controls(), plugin);
        manager.registerEvents(new Abilities(), plugin);
        manager.registerEvents(new com.projectsevenhavens.spirit.listeners.SpiritReactions(), plugin);
        manager.registerEvents(new Passives(), plugin);
        manager.registerEvents(new SpiritBendingListener(), plugin);
    }

    public static void registerPlaceholder() {
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            var expansion = new SpiritPlaceholder();
            if (expansion.register()) unregisterPlaceholder = expansion::unregister;
        }
    }

    public static com.projectsevenhavens.spirit.utilities.SpiritSizeLeases getSizeLeases() { return sizes; }

    public static void shutdown() {
        LightShot.clearFlashes();
        if (sizes != null) {
            sizes.closeAll();
            sizes = null;
        }
        com.projectsevenhavens.spirit.ability.primal.PrimalLink2.closeAll();
        com.projectsevenhavens.spirit.utilities.WishShield.clear();
        com.projectsevenhavens.spirit.utilities.SpiritSummons.closeAll();
        com.projectsevenhavens.spirit.listeners.SpiritReactions.clear();
        TetherAbility.cleanupAll();
        com.projectsevenhavens.spirit.ability.spirit.combo.Skyrocket.clearDebris();
        if (unregisterPlaceholder != null) {
            unregisterPlaceholder.run();
            unregisterPlaceholder = null;
        }
    }

    public static ParticleAdapter getParticleAdapter() {
        return particleAdapter;
    }
}
