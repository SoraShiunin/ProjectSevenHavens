package com.projectsevenhavens;

import java.util.HashSet;
import java.util.logging.Logger;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.dark.Shadow;

import com.djrapitops.plan.extension.ExtensionService;
import com.projectsevenhavens.hooks.PlanExtension;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.CollisionInitializer;
import com.projectsevenhavens.ability.util.CollisionManager;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.airbending.util.AirbendingManager;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.chiblocking.util.ChiblockingManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.util.EarthbendingManager;
import com.projectsevenhavens.firebending.util.FirebendingManager;
import com.projectsevenhavens.hooks.PlaceholderAPIHook;
import com.projectsevenhavens.hooks.WorldGuardFlag;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.storage.DBConnection;
import com.projectsevenhavens.util.RevertChecker;
import com.projectsevenhavens.util.StatisticsManager;
import com.projectsevenhavens.waterbending.util.WaterbendingManager;

public class ProjectSevenHavens extends JavaPlugin {

	public static ProjectSevenHavens plugin;
	public static Logger log;
	public static CollisionManager collisionManager;
	public static CollisionInitializer collisionInitializer;
	public static long time_step = 1;
	BukkitTask revertChecker;
	private static PlaceholderAPIHook papiHook;
	private boolean initialized;

	@Override
	public void onEnable() {
		plugin = this;
		ProjectSevenHavens.log = this.getLogger();


		if (!ConfigManager.preflight()) {
			getServer().getPluginManager().disablePlugin(this);
			return;
		}
		try {
			new ConfigManager();
			com.projectsevenhavens.avatar.EnergyLocks.open(this);
		} catch (IllegalStateException failure) {
			log.log(java.util.logging.Level.SEVERE, "Unable to initialize the configuration", failure);
			getServer().getPluginManager().disablePlugin(this);
			return;
		}
		initialized = true;
		com.projectsevenhavens.team.TeamLinks.load();
        SpiritModule.initialize(this);
		new Commands(this);
		new MultiAbilityManager();
		new ComboManager();
		new RegionProtection();
		collisionManager = new CollisionManager();
		collisionInitializer = new CollisionInitializer(collisionManager);
		CoreAbility.registerAbilities();
		SpiritModule.configureCollisionGroups();
        collisionInitializer.initializeDefaultCollisions();
        Shadow.registerCollisions();
		collisionManager.startCollisionDetection();

		Preset.loadExternalPresets();

		DBConnection.init();
		if (!DBConnection.isOpen()) {
			return;
		}

		OfflineBendingPlayer.resumeLoads();
		Manager.startup();
		com.projectsevenhavens.util.TempBlock.recoverLoadedChunks();
		BendingBoardManager.setup();
		BendingPlayer.DISABLED_WORLDS = new HashSet<>(ConfigManager.ownerSettings().getStringList("Properties.DisabledWorlds"));

		this.getServer().getPluginManager().registerEvents(new com.projectsevenhavens.util.TempEquipmentListener(), this);
		BendingListener.register(this);
		com.projectsevenhavens.wilds.WildsControls.register(this);
		this.getServer().getPluginManager().registerEvents(new com.projectsevenhavens.chiblocking.RopeArrow.Hits(), this);
		this.getServer().getPluginManager().registerEvents(new com.projectsevenhavens.earthbending.TremorEvents(), this);
		com.projectsevenhavens.command.ElementMenu.start(this);
        SpiritModule.registerListeners();
		com.projectsevenhavens.earthbending.metal.Extraction.initializeRecovery();
		scheduleManagers();
		for (final Player player : Bukkit.getOnlinePlayers()) {
			BendingListener.getJumpStatistics().put(player, player.getStatistic(Statistic.JUMP));

			com.projectsevenhavens.util.TempArmor.recover(player);
			OfflineBendingPlayer.loadAsync(player.getUniqueId(), true);
			if (isStatisticsEnabled()) Manager.getManager(StatisticsManager.class).load(player.getUniqueId());
		}



		if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
			papiHook = new PlaceholderAPIHook(this);
			papiHook.register();
            SpiritModule.registerPlaceholder();
		}

		if (Bukkit.getPluginManager().isPluginEnabled("Plan")) {
			new PlanExtension();
		}
	}

	void scheduleManagers() {
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new BendingManager(), 0, 1);
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new AirbendingManager(this), 0, 1);
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new WaterbendingManager(this), 0, 1);
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new EarthbendingManager(this), 0, 1);
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new FirebendingManager(this), 0, 1);
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new ChiblockingManager(this), 0, 1);
		this.getServer().getScheduler().runTaskTimer(this, new BendingManager.TempElementsRunnable(), 20, 20);
		this.revertChecker = this.getServer().getScheduler().runTaskTimer(this, new RevertChecker(this), 0, 200);
		RegionProtection.startCleanCacheTask(ConfigManager.getConfig().getDouble("Properties.RegionProtection.CacheBlockTime", 5000));
	}

	@Override
	public void onDisable() {
		if (!initialized) return;
		initialized = false;
		com.projectsevenhavens.command.ElementMenu.stop();
        BendingBoardManager.shutdown();
		com.projectsevenhavens.ability.util.Stamina.shutdown();
		if (this.revertChecker != null) this.revertChecker.cancel();
		GeneralMethods.stopBending();
		com.projectsevenhavens.team.TeamLinks.shutdown();
		com.projectsevenhavens.avatar.EnergyLocks.close();
		com.projectsevenhavens.util.LightManager.get().restart();
        com.projectsevenhavens.waterbending.util.WaterSourceVolume.clearRecovered();
		OfflineBendingPlayer.prepareForShutdown();
		Manager.shutdown();
		DBConnection.close();

		SpiritModule.shutdown();
        if (papiHook != null) {
            papiHook.unregister();
            papiHook = null;
        }
	}

	@Override
	public void onLoad() {
		if (Bukkit.getPluginManager().getPlugin("WorldGuard") != null) {
			WorldGuardFlag.registerBendingWorldGuardFlag();
		}
	}

	public static CollisionManager getCollisionManager() {
		return collisionManager;
	}

	public static void setCollisionManager(final CollisionManager collisionManager) {
		ProjectSevenHavens.collisionManager = collisionManager;
	}

	public static CollisionInitializer getCollisionInitializer() {
		return collisionInitializer;
	}

	public static void setCollisionInitializer(final CollisionInitializer collisionInitializer) {
		ProjectSevenHavens.collisionInitializer = collisionInitializer;
	}

	public static boolean isStatisticsEnabled() {
		return ConfigManager.getConfig().getBoolean("Properties.Statistics");
	}

	public static boolean isDatabaseCooldownsEnabled() {
		return ConfigManager.getConfig().getBoolean("Properties.DatabaseCooldowns");
	}
}
