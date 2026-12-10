package com.projectsevenhavens;

import java.util.HashMap;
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
import com.projectsevenhavens.util.Metrics;
import com.projectsevenhavens.util.RevertChecker;
import com.projectsevenhavens.util.StatisticsManager;
import com.projectsevenhavens.util.Updater;
import com.projectsevenhavens.waterbending.util.WaterbendingManager;

public class ProjectSevenHavens extends JavaPlugin {

	public static ProjectSevenHavens plugin;
	public static Logger log;
	public static CollisionManager collisionManager;
	public static CollisionInitializer collisionInitializer;
	public static long time_step = 1;
	public Updater updater;
	BukkitTask revertChecker;
	private static PlaceholderAPIHook papiHook;

	@Override
	public void onEnable() {
		plugin = this;
		ProjectSevenHavens.log = this.getLogger();


		new ConfigManager();
        SpiritModule.initialize(this);
		this.updater = new Updater(this, "https://projectkorra.com/forum/resources/projectkorra-core.1/", false);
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

		Manager.startup();
		BendingBoardManager.setup();
		BendingPlayer.DISABLED_WORLDS = new HashSet<>(ConfigManager.ownerSettings().getStringList("Properties.DisabledWorlds"));

		this.getServer().getPluginManager().registerEvents(new PKListener(), this);
        SpiritModule.registerListeners();
		com.projectsevenhavens.earthbending.metal.Extraction.initializeRecovery();
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new BendingManager(), 0, 1);
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new AirbendingManager(this), 0, 1);
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new WaterbendingManager(this), 0, 1);
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new EarthbendingManager(this), 0, 1);
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new FirebendingManager(this), 0, 1);
		this.getServer().getScheduler().scheduleSyncRepeatingTask(this, new ChiblockingManager(this), 0, 1);
		this.getServer().getScheduler().runTaskTimerAsynchronously(this, new BendingManager.TempElementsRunnable(), 20, 20);
		this.revertChecker = this.getServer().getScheduler().runTaskTimerAsynchronously(this, new RevertChecker(this), 0, 200);

		for (final Player player : Bukkit.getOnlinePlayers()) {
			PKListener.getJumpStatistics().put(player, player.getStatistic(Statistic.JUMP));

			OfflineBendingPlayer.loadAsync(player.getUniqueId(), true);
			Manager.getManager(StatisticsManager.class).load(player.getUniqueId());
		}

		final Metrics metrics = new Metrics(this, 909);
		metrics.addCustomChart(new Metrics.AdvancedPie("Elements", () -> {

			final HashMap<String, Integer> valueMap = new HashMap<>();
			for (final Element element : Element.getMainElements()) {
				int counter = 0;
				for (final Player player : Bukkit.getOnlinePlayers()) {
					final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
					if (bPlayer != null && bPlayer.hasElement(element)) {
						counter++;
					}
				}
				valueMap.put(element.getName(), counter);
			}

			return valueMap;
		}));

		final double cacheTime = ConfigManager.getConfig().getDouble("Properties.RegionProtection.CacheBlockTime");

		RegionProtection.startCleanCacheTask(cacheTime);

		if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
			papiHook = new PlaceholderAPIHook(this);
			papiHook.register();
            SpiritModule.registerPlaceholder();
		}

		if (Bukkit.getPluginManager().isPluginEnabled("Plan")) {
			new PlanExtension();
		}
	}

	@Override
	public void onDisable() {
        BendingBoardManager.shutdown();
		com.projectsevenhavens.ability.util.Stamina.shutdown();
		if (this.revertChecker != null) this.revertChecker.cancel();
		GeneralMethods.stopBending();
        com.projectsevenhavens.waterbending.util.WaterSourceVolume.clearRecovered();
		for (final Player player : this.getServer().getOnlinePlayers()) {
			if (isStatisticsEnabled()) {
				Manager.getManager(StatisticsManager.class).save(player.getUniqueId(), false);
			}
			final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
			if (bPlayer != null && isDatabaseCooldownsEnabled()) {
				bPlayer.saveCooldowns(false);
			}
		}
		Manager.shutdown();
		if (DBConnection.isOpen()) {
			DBConnection.sql.close();
		}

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
