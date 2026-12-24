package com.projectsevenhavens.earthbending;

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
		if (event instanceof PlayerTeleportEvent || to == null || from.getWorld() != to.getWorld()) return;
		Player actor = event.getPlayer();
		UUID id = actor.getUniqueId();
		if (CoreAbility.getAbilities(Tremorsense.class).isEmpty()) return;
		boolean crossed = from.getBlockX() != to.getBlockX() || from.getBlockZ() != to.getBlockZ();
		if (crossed) Tremorsense.interruptListen(actor);
		if (interrupted(actor) || !EarthAim.loaded(to) || to.getBlock().isLiquid()) {
			descending.remove(id);
			return;
		}
		// Listening counts real horizontal floor crossings, independent of decorative sampling.
		if (crossed && actor.isSprinting() && actor.isOnGround() && actor.getFallDistance() == 0
				&& Math.abs(from.getY() - to.getY()) < .01 && from.distanceSquared(to) <= 1) {
			for (Tremorsense sense : CoreAbility.getAbilities(Tremorsense.class)) sense.footstep(actor, from, to);
		}
		// Move events can precede the server's ground flag and the fall-distance reset.
		if (actor.getFallDistance() >= 5 && descending.size() < 1024 && to.getY() <= from.getY()) {
			BendingPlayer profile = BendingPlayer.getBendingPlayer(actor);
			if (profile != null && !profile.hasElement(Element.AIR)) {
				descending.putIfAbsent(id, actor.getWorld().getUID());
				scheduleLandings();
			}
		}
		if (crossed && !descending.containsKey(id) && actor.isOnGround() && Math.abs(from.getY() - to.getY()) < .01
				&& ThreadLocalRandom.current().nextDouble() < .05) {
			emit(actor, actor.getLocation().subtract(0, .06, 0), Kind.MOVE);
		}
	}

	private static boolean interrupted(Player actor) {
		return !actor.isValid() || actor.isDead() || actor.isFlying() || actor.isGliding()
				|| actor.isInWater() || actor.isInsideVehicle() || actor.isRiptiding();
	}

	private void scheduleLandings() {
		if (scheduled || descending.isEmpty()) return;
		scheduled = true;
		Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, this::landings);
	}

	private void landings() {
		scheduled = false;
		long now = CoreAbility.getCurrentTick();
		for (UUID id : List.copyOf(descending.keySet())) {
			Player actor = Bukkit.getPlayer(id);
			if (actor == null || interrupted(actor) || !actor.getWorld().getUID().equals(descending.get(id))
					|| !EarthAim.loaded(actor.getLocation()) || actor.getLocation().getBlock().isLiquid()) {
				descending.remove(id);
				continue;
			}
			if (!actor.isOnGround()) {
				if (actor.getFallDistance() < 5) descending.remove(id);
				continue;
			}
			descending.remove(id);
			BendingPlayer profile = BendingPlayer.getBendingPlayer(actor);
			if (profile == null || profile.hasElement(Element.AIR) || now - falls.getOrDefault(id, now - 20) < 20) continue;
			if (falls.size() >= 1024) falls.values().removeIf(tick -> now - tick > 40);
			if (falls.size() >= 1024 && !falls.containsKey(id)) continue;
			falls.put(id, now);
			emit(actor, actor.getLocation().subtract(0, .06, 0), Kind.FALL);
		}
		scheduleLandings();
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
