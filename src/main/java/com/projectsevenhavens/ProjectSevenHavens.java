package com.projectsevenhavens;

import com.projectsevenhavens.util.BloodTuning;
import com.projectsevenhavens.util.BloodRules;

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

	public ProjectSevenHavens() {
		// Spigot can construct dependent plugins before calling any onLoad hook.
		com.projectsevenhavens.util.BloodGeometry.armStartup(this);
	}

	@Override
	public void onEnable() {
		plugin = this;
		ProjectSevenHavens.log = this.getLogger();

		try {
			if (!com.projectsevenhavens.util.BloodGeometry.install(this)) {
				getServer().getPluginManager().disablePlugin(this);
				return;
			}
			new ConfigManager();
			com.projectsevenhavens.avatar.EnergyLocks.open(this);
			initialized = true;
			enableHavens();
		} catch (RuntimeException | LinkageError failure) {
			log.log(java.util.logging.Level.SEVERE, "Unable to initialize ProjectSevenHavens", failure);
			getServer().getPluginManager().disablePlugin(this);
		}
	}

	private void enableHavens() {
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
		var scheduler = getServer().getScheduler();
		int[] tasks = new int[24];
		int size = BloodRules.foundation_services(tasks);
		if (size < 0) throw new IllegalStateException("Missing manager schedule");
		for (int i = 0; i < size; i += 3) {
			int code = tasks[i], delay = tasks[i + 1], period = tasks[i + 2];
			Runnable routine = switch (code) {
				case BloodRules.FOUNDATION_OP_FRAME -> new BendingManager();
				case BloodRules.FOUNDATION_OP_AIR -> new AirbendingManager(this);
				case BloodRules.FOUNDATION_OP_WATER -> new WaterbendingManager(this);
				case BloodRules.FOUNDATION_OP_EARTH -> new EarthbendingManager(this);
				case BloodRules.FOUNDATION_OP_FIRE -> new FirebendingManager(this);
				case BloodRules.FOUNDATION_OP_CHI -> new ChiblockingManager(this);
				case BloodRules.FOUNDATION_OP_EXPIRY -> new BendingManager.TempElementsRunnable();
				case BloodRules.FOUNDATION_OP_REVERT -> new RevertChecker(this);
				default -> throw new IllegalStateException("Unknown manager");
			};
			if (code == BloodRules.FOUNDATION_OP_REVERT) this.revertChecker = scheduler.runTaskTimer(this, routine, delay, period);
			else if (code == BloodRules.FOUNDATION_OP_EXPIRY) scheduler.runTaskTimer(this, routine, delay, period);
			else scheduler.scheduleSyncRepeatingTask(this, routine, delay, period);
		}
		RegionProtection.startCleanCacheTask(ConfigManager.getConfig().getDouble("Properties.RegionProtection.CacheBlockTime", BloodTuning.Read_Properties_RegionProtection_CacheBlockTime));
	}

	@Override
	public void onDisable() {
		com.projectsevenhavens.util.BloodGeometry.shutdown(this, this::shutdownHavens);
	}

	private void shutdownHavens() {
		if (!initialized) return;
		initialized = false;
        // A failed native request must never skip independent database,
        // UI or world cleanup. Do not retry the failed call or replay a cast.
        cleanup("element menu", com.projectsevenhavens.command.ElementMenu::stop);
        cleanup("scoreboard", BendingBoardManager::shutdown);
        cleanup("stamina", com.projectsevenhavens.ability.util.Stamina::shutdown);
        if (this.revertChecker != null) cleanup("terrain task", this.revertChecker::cancel);
        cleanup("active abilities", GeneralMethods::stopBending);
        cleanup("team links", com.projectsevenhavens.team.TeamLinks::shutdown);
        cleanup("energy locks", com.projectsevenhavens.avatar.EnergyLocks::close);
        cleanup("lighting", () -> com.projectsevenhavens.util.LightManager.get().restart());
        cleanup("water sources", com.projectsevenhavens.waterbending.util.WaterSourceVolume::clearRecovered);
        cleanup("profiles", OfflineBendingPlayer::prepareForShutdown);
        cleanup("managers", Manager::shutdown);
        cleanup("database", DBConnection::close);
        cleanup("spirits", SpiritModule::shutdown);
        if (papiHook != null) {
            cleanup("placeholders", () -> papiHook.unregister());
            papiHook = null;
        }
    }

    static void cleanup(String phase, Runnable step) {
        try {
            step.run();
        } catch (RuntimeException | LinkageError failure) {
            log.log(java.util.logging.Level.SEVERE, "Unable to clean up " + phase, failure);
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
