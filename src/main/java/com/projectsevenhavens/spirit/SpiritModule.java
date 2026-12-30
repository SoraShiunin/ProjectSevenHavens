package com.projectsevenhavens.spirit;

import com.projectsevenhavens.util.BloodRules;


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

    private enum Cleanup { FLASHES, SIZES, LINKS, SHIELDS, SUMMONS, REACTIONS, TETHERS, DEBRIS, SETTINGS, DEFAULTS, PLACEHOLDER }

    private static void cleanup(boolean shutdown) {
        int[] actions = new int[10];
        int count = BloodRules.affinity_cleanup(shutdown, actions);
        Cleanup[] steps = Cleanup.values();
        for (int i = 0; i < count; i++) {
            switch (steps[actions[i]]) {
                case FLASHES -> LightShot.clearFlashes();
                case SIZES -> {
                    if (sizes != null) {
                        sizes.closeAll();
                        if (shutdown) sizes = null;
                    }
                }
                case LINKS -> com.projectsevenhavens.spirit.ability.primal.PrimalLink2.closeAll();
                case SHIELDS -> com.projectsevenhavens.spirit.utilities.WishShield.clear();
                case SUMMONS -> com.projectsevenhavens.spirit.utilities.SpiritSummons.closeAll();
                case REACTIONS -> com.projectsevenhavens.spirit.listeners.SpiritReactions.clear();
                case TETHERS -> TetherAbility.cleanupAll();
                case DEBRIS -> com.projectsevenhavens.spirit.ability.spirit.combo.Skyrocket.clearDebris();
                case SETTINGS -> settings.reload();
                case DEFAULTS -> new Config();
                case PLACEHOLDER -> {
                    if (unregisterPlaceholder != null) {
                        unregisterPlaceholder.run();
                        unregisterPlaceholder = null;
                    }
                }
            }
        }
    }

    public static void reloadConfig() {
        cleanup(false);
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
        var types = java.util.List.<Class<? extends CoreAbility>>of(DarkBlast.class, Possess.class,
                Intoxicate.class, Shackle.class, Swap.class, Strike.class, LightBlast.class, Shelter.class);
        int[] classes = new int[types.size()];
        int count = BloodRules.affinity_collisions(classes);
        for (int i = 0; i < count; i++) {
            CoreAbility ability = CoreAbility.getAbility(types.get(i));
            switch (classes[i]) {
                case 1 -> groups.addSmallAbility(ability);
                case 2 -> groups.addLargeAbility(ability);
            }
        }
    }

    public static void registerListeners() {
        var manager = plugin.getServer().getPluginManager();
        int[] period = new int[7];
        BloodRules.affinity_periods(period);
        manager.registerEvents(new com.projectsevenhavens.spirit.ability.light.LightBarrier.DamageListener(), plugin);
        manager.registerEvents(new com.projectsevenhavens.spirit.listeners.PredatorFeedingListener(), plugin);
        manager.registerEvents(new com.projectsevenhavens.spirit.listeners.OvertakeListener(), plugin);
        manager.registerEvents(new Shackle.RestraintListener(), plugin);
        manager.registerEvents(new Shelter.DamageWatch(), plugin);
        manager.registerEvents(new TetherHealthListener(), plugin);
        manager.registerEvents(new com.projectsevenhavens.spirit.ability.primal.PrimalLink2.Controls(), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, com.projectsevenhavens.spirit.ability.primal.PrimalLink2::cleanOffers, period[0], period[0]);
        Bukkit.getScheduler().runTaskTimer(plugin, com.projectsevenhavens.spirit.ability.primal.PrimalLink::pulse, period[1], period[1]);
        manager.registerEvents(new com.projectsevenhavens.spirit.utilities.SpiritSummons(), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, com.projectsevenhavens.spirit.utilities.SpiritSummons::tick, period[2], period[2]);
        Bukkit.getScheduler().runTaskTimer(plugin, com.projectsevenhavens.spirit.utilities.WishShield::tick, period[3], period[3]);
        Bukkit.getScheduler().runTaskTimer(plugin, LightShot::tickFlashes, period[4], period[4]);
        Bukkit.getScheduler().runTaskTimer(plugin, com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections::pulse, period[5], period[5]);
        if (sizes == null) sizes = new com.projectsevenhavens.spirit.utilities.SpiritSizeLeases(plugin);
        // Reload unregisters all listeners and cancels all repeating tasks. Keep any outstanding restores.
        manager.registerEvents(sizes, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, sizes::retry, period[6], period[6]);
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
        cleanup(true);
    }

    public static ParticleAdapter getParticleAdapter() {
        return particleAdapter;
    }
}
