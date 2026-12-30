package com.projectsevenhavens;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.projectsevenhavens.event.WorldTimeEvent;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.TempFallingBlock;
import org.apache.commons.lang3.tuple.Pair;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.object.HorizontalVelocityTracker;
import com.projectsevenhavens.util.RevertChecker;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempPotionEffect;

public class BendingManager implements Runnable {

	private static BendingManager instance;
	private static final WorldTimeEvent.Time[] PHASES = WorldTimeEvent.Time.values();
	@Deprecated(since = "1.13.0", forRemoval = true)
	public static HashMap<World, String> events = new HashMap<>(); // holds any current event.

	long time;
	long interval;
	private final HashMap<World, WorldTimeEvent.Time> times = new HashMap<>(); // true if day time
	private final TempBlock.TempBlockRevertTask tempBlockRevertTask = new TempBlock.TempBlockRevertTask();
	public BendingManager() {
		instance = this;
		this.time = System.currentTimeMillis();

		times.clear();

		handleDayNight();
	}

	public static BendingManager getInstance() {
		return instance;
	}

	public void handleCooldowns() {
		for (Map.Entry<UUID, BendingPlayer> entry : BendingPlayer.getPlayers().entrySet()) {
			BendingPlayer bPlayer = entry.getValue();

			bPlayer.removeOldCooldowns();
		}
	}

	public void handleDayNight() {
		for (final World world : Bukkit.getServer().getWorlds()) {
			WorldTimeEvent.Time from = this.times.get(world);
			long time = world.getTime();
			World.Environment environment = world.getEnvironment();
			int transition = BloodRules.input_world_phase(time, environment == World.Environment.NETHER || environment == World.Environment.THE_END,
					from == null ? -1 : from.ordinal());
			// Disabled worlds retain their last observed phase. No event or player checks on stable ticks.
			var liveBranch101 = BloodGate.BendingManager_handleDayNight_branch1.observe(transition == 0);
			if (liveBranch101.probe == 2) liveBranch101 = liveBranch101.observe(ConfigManager.ownerSettings().getStringList("Properties.DisabledWorlds").contains(world.getName()));
			if (liveBranch101.accept()) {
				continue;
			}
			from = PHASES[transition & 3];
			WorldTimeEvent.Time to = PHASES[(transition >> 2) & 3];

			if (from != to) {
				WorldTimeEvent event = new WorldTimeEvent(world, from, to);
				Bukkit.getPluginManager().callEvent(event);

				this.times.put(world, to);

				for (final Player player : world.getPlayers()) {
					final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
					if (bPlayer == null) continue;

					var gate36 = BloodGate.BendingManager_handleDayNight_gate1.observe(bPlayer.hasElement(Element.WATER));
					if (gate36.probe == 2) gate36 = gate36.observe(player.hasPermission("bending.message.daymessage"));
					if (gate36.probe == 3) gate36 = gate36.observe((transition & 16) != 0);
					if (gate36.accept()) {
						player.sendMessage(Element.WATER.getColor() + getMoonsetMessage());
					} else {
						var liveBranch102 = BloodGate.BendingManager_handleDayNight_branch2.observe(bPlayer.hasElement(Element.WATER));
						if (liveBranch102.probe == 2) liveBranch102 = liveBranch102.observe(player.hasPermission("bending.message.nightmessage"));
						if (liveBranch102.probe == 3) liveBranch102 = liveBranch102.observe((transition & 32) != 0);
						if (liveBranch102.accept()) {
						player.sendMessage(Element.WATER.getColor() + getMoonriseMessage());
					}
					}

					var gate37 = BloodGate.BendingManager_handleDayNight_gate2.observe(bPlayer.hasElement(Element.FIRE));
					if (gate37.probe == 2) gate37 = gate37.observe(player.hasPermission("bending.message.nightmessage"));
					if (gate37.probe == 3) gate37 = gate37.observe((transition & 64) != 0);
					if (gate37.accept()) {
						player.sendMessage(Element.FIRE.getColor() + getSunsetMessage());
					} else {
						var liveBranch103 = BloodGate.BendingManager_handleDayNight_branch3.observe(bPlayer.hasElement(Element.FIRE));
						if (liveBranch103.probe == 2) liveBranch103 = liveBranch103.observe(player.hasPermission("bending.message.daymessage"));
						if (liveBranch103.probe == 3) liveBranch103 = liveBranch103.observe((transition & 128) != 0);
						if (liveBranch103.accept()) {
						player.sendMessage(Element.FIRE.getColor() + getSunriseMessage());
					}
					}
				}
			}
		}
	}

	@Override
	public void run() {
		this.interval = System.currentTimeMillis() - this.time;
		this.time = System.currentTimeMillis();
		ProjectSevenHavens.time_step = this.interval;

		for (long tasks = BloodRules.clock_open(); tasks != 0; tasks >>>= 4) {
			switch ((int) (tasks & 15)) {
				case BloodRules.CLOCK_OP_DEBRIS -> com.projectsevenhavens.interaction.ExplosionDebris.tick();
				case BloodRules.CLOCK_OP_ACTIONS -> {
					try {
						CoreAbility.progressAll();
						com.projectsevenhavens.wilds.WildsControls.tick();
					} finally {
						BendingListener.clearTurns();
					}
				}
				case BloodRules.CLOCK_OP_STAMINA -> Stamina.tick();
				case BloodRules.CLOCK_OP_LANDINGS -> com.projectsevenhavens.airbending.AirStep.landings();
				case BloodRules.CLOCK_OP_DETONATIONS -> com.projectsevenhavens.firebending.FireBlastCharged.cleanupExplosions();
				case BloodRules.CLOCK_OP_LIGHT -> com.projectsevenhavens.util.LightManager.get().tick();
				default -> throw new IllegalStateException("Invalid Blood frame operation");
			}
		}
		for (long tasks = BloodRules.intent_tick(CoreAbility.getCurrentTick()); tasks != 0; tasks >>>= 4) {
			switch ((int) (tasks & 15)) {
				case 1 -> BendingBoardManager.refreshStatus();
				case 2 -> TempPotionEffect.progressAll();
				case 3 -> this.handleDayNight();
				case 4 -> RevertChecker.revertAirBlocks();
				case 5 -> HorizontalVelocityTracker.updateAll();
				case 6 -> this.handleCooldowns();
				case 7 -> TempArmor.cleanup();
				case 8 -> TempFallingBlock.manage();
				case 9 -> tempBlockRevertTask.run();
			}
		}
	}

	public static String getSunriseMessage() {
		return ChatUtil.color(ConfigManager.languageConfig.get().getString("Extras.Fire.DayMessage"));
	}

	public static String getSunsetMessage() {
		return ChatUtil.color(ConfigManager.languageConfig.get().getString("Extras.Fire.NightMessage"));
	}

	public static String getMoonriseMessage() {
		return ChatUtil.color(ConfigManager.languageConfig.get().getString("Extras.Water.NightMessage"));
	}

	public static String getMoonsetMessage() {
		return ChatUtil.color(ConfigManager.languageConfig.get().getString("Extras.Water.DayMessage"));
	}

	/**
	 * A runnable that manages temp elements for players.
	 * It runs for online players and only polls the next element that is due to expire.
	 * This runnable runs every 20 ticks (1 second).
	 */
	public static class TempElementsRunnable implements Runnable {
		@Override
		public void run() {
			for (Player owner : Bukkit.getOnlinePlayers()) {
				com.projectsevenhavens.earthbending.metal.MetalClips.returnPendingIron(owner);
				com.projectsevenhavens.spirit.listeners.SpiritBendingListener.refresh(owner);
			}
			while (!BendingPlayer.TEMP_ELEMENTS.isEmpty()) {
				Pair<Player, Long> pair = BendingPlayer.TEMP_ELEMENTS.peek();
				if (!BloodRules.intent_temp_expiry(System.currentTimeMillis(), pair.getRight())) break;
				BendingPlayer.TEMP_ELEMENTS.poll();
				BendingPlayer current = BendingPlayer.getBendingPlayer(pair.getLeft());
				var effectGate3 = BloodGate.BendingManager_run_effect1.observe(current != null);
				if (effectGate3.probe == 2) effectGate3 = effectGate3.observe(current.getPlayer() == pair.getLeft());
				if (effectGate3.accept()) current.recalculateTempElements(false);
			}
		}
	}

}
