package com.projectsevenhavens.earthbending;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;

/** Route accepted terrain activity to the viewer's existing Tremorsense instance. */
public final class TremorEvents implements Listener {
	enum Kind { BREAK, PLACE, MOVE, FALL }

	private final Map<UUID, Long> falls = new HashMap<>();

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
		long now = CoreAbility.getCurrentTick();
		if (actor.getFallDistance() >= 5 && now - falls.getOrDefault(id, now - 20) >= 20) {
			BendingPlayer profile = BendingPlayer.getBendingPlayer(actor);
			if (profile != null && !profile.hasElement(Element.AIR)) {
				if (falls.size() >= 1024) falls.values().removeIf(tick -> now - tick > 40);
				if (falls.size() >= 1024 && !falls.containsKey(id)) return;
				falls.put(id, now);
				emit(actor, to.clone().subtract(0, 1, 0), Kind.FALL);
			}
		}
		if ((from.getBlockX() != to.getBlockX() || from.getBlockY() != to.getBlockY()
				|| from.getBlockZ() != to.getBlockZ()) && ThreadLocalRandom.current().nextDouble() < .05) {
			emit(actor, to.clone().subtract(0, 1, 0), Kind.MOVE);
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void quit(PlayerQuitEvent event) {
		falls.remove(event.getPlayer().getUniqueId());
	}
}
