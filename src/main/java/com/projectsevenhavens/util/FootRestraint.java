package com.projectsevenhavens.util;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Owns horizontal and upward restraint while leaving gravity and looking available. */
public final class FootRestraint implements AutoCloseable {
	private static final Map<UUID, TargetState> TARGETS = new HashMap<>();
	private final TargetState state;
	private final Runnable cleanup;

	private FootRestraint(LivingEntity target, Runnable cleanup) {
		state = TARGETS.computeIfAbsent(target.getUniqueId(), ignored -> new TargetState(target));
		state.owners.add(this);
		this.cleanup = cleanup;
		progress();
	}

	public static FootRestraint apply(LivingEntity target, Runnable cleanup) {
		if (!valid(target)) return null;
		return new FootRestraint(target, cleanup);
	}

	public boolean progress() {
		if (!state.owners.contains(this)) return false;
		if (!valid(state.target)) {
			close();
			return false;
		}
		Vector velocity = state.target.getVelocity();
		if (velocity.getX() != 0 || velocity.getZ() != 0 || velocity.getY() > 0) {
			state.target.setVelocity(new Vector(0, Math.min(0, velocity.getY()), 0));
		}
		return true;
	}

	private static boolean valid(LivingEntity target) {
		return target.isValid() && !target.isDead() && !target.isInsideVehicle()
				&& (!(target instanceof Player player) || player.isOnline());
	}

	public static Location constrain(Player player, Location from, Location to) {
		if (!TARGETS.containsKey(player.getUniqueId()) || from.getWorld() != to.getWorld()) return to;
		if (from.getX() == to.getX() && from.getZ() == to.getZ() && to.getY() <= from.getY()) return to;
		return new Location(from.getWorld(), from.getX(), Math.min(from.getY(), to.getY()), from.getZ(),
				to.getYaw(), to.getPitch());
	}

	public static void release(UUID id) {
		TargetState state = TARGETS.get(id);
		if (state != null) Set.copyOf(state.owners).forEach(FootRestraint::close);
	}

	@Override
	public void close() {
		if (!state.owners.remove(this)) return;
		cleanup.run();
		if (state.owners.isEmpty()) {
			TARGETS.remove(state.target.getUniqueId(), state);
			if (state.suspendedAwareness && state.target instanceof Mob mob && mob.isValid()) mob.setAware(true);
		}
	}

	private static final class TargetState {
		private final LivingEntity target;
		private final Set<FootRestraint> owners = new HashSet<>();
		private final boolean suspendedAwareness;

		private TargetState(LivingEntity target) {
			this.target = target;
			suspendedAwareness = target instanceof Mob mob && mob.isAware();
			if (suspendedAwareness && target instanceof Mob mob) mob.setAware(false);
		}
	}
}
