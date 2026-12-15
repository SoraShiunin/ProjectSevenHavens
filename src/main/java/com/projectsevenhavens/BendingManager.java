package com.projectsevenhavens;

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
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.object.HorizontalVelocityTracker;
import com.projectsevenhavens.util.RevertChecker;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempPotionEffect;

public class BendingManager implements Runnable {

	private static BendingManager instance;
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

			WorldTimeEvent.Time to = ElementalAbility.isDay(world) ? WorldTimeEvent.Time.DAY :
					(ElementalAbility.isNight(world) ? WorldTimeEvent.Time.NIGHT :
							(ElementalAbility.isDusk(world) ? WorldTimeEvent.Time.DUSK : WorldTimeEvent.Time.DAWN));

			// Only a transition can publish an event. Keep disabled worlds at their last observed phase.
			if (from == to || ConfigManager.ownerSettings().getStringList("Properties.DisabledWorlds").contains(world.getName())) {
				continue;
			}
			if (from == null) { //If the time is null, the server/plugin probably just started, so set the previous time to the previous one
				int ord = to.ordinal() - 1;
				if (ord < 0) ord = WorldTimeEvent.Time.values().length - 1;
				from = WorldTimeEvent.Time.values()[ord];
			}

			if (from != to) {
				WorldTimeEvent event = new WorldTimeEvent(world, from, to);
				Bukkit.getPluginManager().callEvent(event);

				this.times.put(world, to);

				for (final Player player : world.getPlayers()) {
					final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
					if (bPlayer == null) continue;

					if (bPlayer.hasElement(Element.WATER) && player.hasPermission("bending.message.daymessage") && to != WorldTimeEvent.Time.NIGHT && from == WorldTimeEvent.Time.NIGHT) {
						player.sendMessage(Element.WATER.getColor() + getMoonsetMessage());
					} else if (bPlayer.hasElement(Element.WATER) && player.hasPermission("bending.message.nightmessage") && to == WorldTimeEvent.Time.NIGHT) {
						player.sendMessage(Element.WATER.getColor() + getMoonriseMessage());
					}

					if (bPlayer.hasElement(Element.FIRE) && player.hasPermission("bending.message.nightmessage") && to != WorldTimeEvent.Time.DAY && from == WorldTimeEvent.Time.DAY) {
						player.sendMessage(Element.FIRE.getColor() + getSunsetMessage());
					} else if (bPlayer.hasElement(Element.FIRE) && player.hasPermission("bending.message.daymessage") && to == WorldTimeEvent.Time.DAY) {
						player.sendMessage(Element.FIRE.getColor() + getSunriseMessage());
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

		com.projectsevenhavens.interaction.ExplosionDebris.tick();
		try {
			CoreAbility.progressAll();
			com.projectsevenhavens.wilds.WildsControls.tick();
		} finally {
			BendingListener.clearTurns();
		}
		Stamina.tick();
		com.projectsevenhavens.airbending.AirStep.landings();
		com.projectsevenhavens.firebending.FireBlastCharged.cleanupExplosions();
		com.projectsevenhavens.util.LightManager.get().tick();
		if (CoreAbility.getCurrentTick() % 10 == 0) {
			BendingBoardManager.refreshStatus();
		}
		TempPotionEffect.progressAll();
		this.handleDayNight();
		RevertChecker.revertAirBlocks();
		HorizontalVelocityTracker.updateAll();
		this.handleCooldowns();
		TempArmor.cleanup();

		TempFallingBlock.manage();

		tempBlockRevertTask.run();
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
			//Manage Temp elements
			while (!BendingPlayer.TEMP_ELEMENTS.isEmpty()) { //We use a while loop so if multiple expire in the same tick, all are done together
				Pair<Player, Long> pair = BendingPlayer.TEMP_ELEMENTS.peek();

				if (System.currentTimeMillis() > pair.getRight()) { //Check if the top temp element has expired
					BendingPlayer.TEMP_ELEMENTS.poll(); //And if it has, remove from the queue, and recalculate temp elements for that player
					BendingPlayer current = BendingPlayer.getBendingPlayer(pair.getLeft());
					if (current != null && current.getPlayer() == pair.getLeft()) current.recalculateTempElements(false);
				} else {
					break; //Break the loop if the top element hasn't expired, as all elements below it won't have either
				}
			}
		}
	}

}
