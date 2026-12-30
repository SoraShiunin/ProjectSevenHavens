package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;

/** Route accepted terrain activity to the viewer's existing Tremorsense instance. */
public final class TremorEvents implements Listener {
	enum Kind { BREAK, PLACE, MOVE, FALL }

	private final Map<UUID, Long> falls = new HashMap<>();
	private final Map<UUID, UUID> descending = new HashMap<>();
	private boolean scheduled;

	private static void emit(Player actor, Location origin, Kind kind) {
		if (!EarthAim.loaded(origin) || actor.getWorld() != origin.getWorld()) return;
		for (Tremorsense sense : List.copyOf(CoreAbility.getAbilities(Tremorsense.class))) {
			sense.receive(actor, origin, kind);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void broken(BlockBreakEvent event) {
		emit(event.getPlayer(), event.getBlock().getLocation().add(.5, -1, .5), Kind.BREAK);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void placed(BlockPlaceEvent event) {
		if (event.canBuild()) emit(event.getPlayer(), event.getBlockPlaced().getLocation().add(.5, 0, .5), Kind.PLACE);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void moved(PlayerMoveEvent event) {
		Location from = event.getFrom(), to = event.getTo();
		var gate946 = BloodGate.TremorEvents_moved_gate1.observe(event instanceof PlayerTeleportEvent);
		if (gate946.probe == 2) gate946 = gate946.observe(to == null);
		if (gate946.probe == 3) gate946 = gate946.observe(from.getWorld() != to.getWorld());
		if (gate946.accept()) return;
		Player actor = event.getPlayer();
		UUID id = actor.getUniqueId();
		if (CoreAbility.getAbilities(Tremorsense.class).isEmpty()) return;
		var decision538 = BloodGate.TremorEvents_moved_decision1.observe(from.getBlockX() != to.getBlockX());
		if (decision538.probe == 2) decision538 = decision538.observe(from.getBlockZ() != to.getBlockZ());
		boolean crossed = decision538.accept();
		if (crossed) Tremorsense.interruptListen(actor);
		var decision539 = BloodGate.TremorEvents_moved_decision2.observe(interrupted(actor));
		if (decision539.probe == 2) decision539 = decision539.observe(EarthAim.loaded(to));
		if (decision539.probe == 3) decision539 = decision539.observe(to.getBlock().isLiquid());
		boolean blocked = decision539.accept();
		int events = BloodRules.sense_movement(crossed, !blocked && crossed && actor.isSprinting(),
				!blocked && actor.isOnGround(), blocked ? 0 : actor.getFallDistance(), from.getY(), to.getY(),
				!blocked && crossed ? from.distanceSquared(to) : 0, descending.size(), blocked);
		if (events < 0) {
			descending.remove(id);
			return;
		}
		if ((events & 1) != 0) {
			for (Tremorsense sense : CoreAbility.getAbilities(Tremorsense.class)) sense.footstep(actor, from, to);
			// Re-read live state after listeners, without dispatching the same step twice.
			events = BloodRules.ground_motion(crossed, false, actor.isOnGround(), actor.getFallDistance(),
					from.getY(), to.getY(), 0, descending.size());
		}
		if ((events & 6) == 0) return;
		BendingPlayer profile = (events & 2) != 0 ? BendingPlayer.getBendingPlayer(actor) : null;
		var decision540 = BloodGate.TremorEvents_moved_decision3.observe(profile != null);
		if (decision540.probe == 2) decision540 = decision540.observe(profile.hasElement(Element.AIR));
		boolean air = decision540.accept();
		boolean pending = descending.containsKey(id);
		double sample = (events & 4) != 0 && !pending && (profile == null || air)
				? ThreadLocalRandom.current().nextDouble() : 1;
		switch (BloodRules.sense_emit(events, profile != null, air, pending, sample)) {
			case 1 -> {
				descending.putIfAbsent(id, actor.getWorld().getUID());
				scheduleLandings();
			}
			case 2 -> emit(actor, actor.getLocation().subtract(0, .06, 0), Kind.MOVE);
		}
	}

	private static boolean interrupted(Player actor) {
		var decision541 = BloodGate.TremorEvents_interrupted_decision1.observe(actor.isValid());
		if (decision541.probe == 2) decision541 = decision541.observe(BloodRules.sense_body(false, true, true, actor.isDead(), false, actor.isInWater(), false, actor.isGliding(), actor.isFlying(), actor.isInsideVehicle(), actor.isRiptiding()));
		return decision541.accept();
	}

	private void scheduleLandings() {
		var gate947 = BloodGate.TremorEvents_scheduleLandings_gate1.observe(scheduled);
		if (gate947.probe == 2) gate947 = gate947.observe(descending.isEmpty());
		if (gate947.accept()) return;
		scheduled = true;
		Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, this::landings);
	}

	private void landings() {
		scheduled = false;
		long now = CoreAbility.getCurrentTick();
		for (UUID id : List.copyOf(descending.keySet())) {
			Player actor = Bukkit.getPlayer(id);
			var gate948 = BloodGate.TremorEvents_landings_gate1.observe(actor == null);
			if (gate948.probe == 2) gate948 = gate948.observe(interrupted(actor));
			if (gate948.probe == 3) gate948 = gate948.observe(actor.getWorld().getUID().equals(descending.get(id)));
			if (gate948.probe == 4) gate948 = gate948.observe(EarthAim.loaded(actor.getLocation()));
			if (gate948.probe == 5) gate948 = gate948.observe(actor.getLocation().getBlock().isLiquid());
			if (gate948.accept()) {
				descending.remove(id);
				continue;
			}
			boolean ground = actor.isOnGround();
			double distance = actor.getFallDistance();
			Long last = falls.get(id);
			int actions = BloodRules.finalseismic_landing(ground, distance, now, last != null, last == null ? 0 : last);
			for (; actions != 0; actions >>>= 4) {
				switch (actions & 15) {
					case 1 -> descending.remove(id);
					case 2 -> publishLanding(actor, id, now);
				}
			}
		}
		scheduleLandings();
	}

	private void publishLanding(Player actor, UUID id, long now) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(actor);
		if (profile == null) return;
		int action = BloodRules.sense_land(0, profile.hasElement(Element.AIR), falls.size(), falls.containsKey(id));
		if (action == 2) {
			Tremorsense.pruneHistory(falls, now, true);
			action = BloodRules.sense_land(1, false, falls.size(), falls.containsKey(id));
		}
		if (action != 1) return;
		falls.put(id, now);
		emit(actor, actor.getLocation().subtract(0, .06, 0), Kind.FALL);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void changedSlot(PlayerItemHeldEvent event) {
		if (event.getPreviousSlot() != event.getNewSlot()) Tremorsense.interruptListen(event.getPlayer());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void teleport(PlayerTeleportEvent event) {
		Tremorsense.interruptListen(event.getPlayer());
		descending.remove(event.getPlayer().getUniqueId());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void quit(PlayerQuitEvent event) {
		Tremorsense.interruptListen(event.getPlayer());
		descending.remove(event.getPlayer().getUniqueId());
		falls.remove(event.getPlayer().getUniqueId());
	}
}
