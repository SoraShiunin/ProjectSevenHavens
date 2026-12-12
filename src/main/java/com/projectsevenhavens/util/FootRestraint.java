package com.projectsevenhavens.util;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Owns horizontal and upward restraint while leaving gravity and looking available. */
public final class FootRestraint implements AutoCloseable {
	private static final Map<UUID, TargetState> TARGETS = new HashMap<>();
	private static int active;
	private final TargetState state;
	private final CoreAbility owner;
	private final Runnable cleanup;

	private FootRestraint(LivingEntity target, CoreAbility owner, Runnable cleanup) {
		state = TARGETS.computeIfAbsent(target.getUniqueId(), ignored -> new TargetState(target));
		state.owners.add(this);
		active++;
		this.owner = owner;
		this.cleanup = cleanup;
	}

	public static FootRestraint apply(LivingEntity target, Runnable cleanup) {
		return apply(target, null, cleanup);
	}

	/** Shipped casts check the current cell themselves. Keep their owner for attempted movement into a new cell. */
	public static FootRestraint apply(LivingEntity target, CoreAbility owner, Runnable cleanup) {
		if (!Bukkit.isPrimaryThread() || target == null || cleanup == null || !valid(target)
				|| owner != null && owner.isRemoved()) return null;
		TargetState previous = TARGETS.get(target.getUniqueId());
		if (previous != null && (previous.target != target || previous.world != target.getWorld())) {
			release(target.getUniqueId());
			previous = TARGETS.get(target.getUniqueId());
			if (!valid(target) || owner != null && owner.isRemoved()) return null;
		}
		if (active >= 1024 || previous != null && (previous.target != target || previous.world != target.getWorld()
				|| previous.owners.size() >= 16)) return null;
		FootRestraint hold = new FootRestraint(target, owner, cleanup);
		try {
			hold.limitVelocity();
			return hold;
		} catch (RuntimeException failure) {
			hold.close();
			throw failure;
		}
	}

	public boolean progress() {
		if (!state.owners.contains(this)) return false;
		if (state.world != state.target.getWorld() || !valid(state.target)) {
			release(state.target.getUniqueId());
			return false;
		}
		if (owner != null && owner.isRemoved()) {
			close();
			return false;
		}
		limitVelocity();
		return true;
	}

	private void limitVelocity() {
		Vector velocity = state.target.getVelocity();
		if (velocity.getX() != 0 || velocity.getZ() != 0 || velocity.getY() > 0) {
			state.target.setVelocity(new Vector(0, Math.min(0, velocity.getY()), 0));
		}
	}

	static boolean valid(LivingEntity target) {
		return target.isValid() && !target.isDead() && !target.isInsideVehicle() && !target.isInvulnerable()
				&& !target.hasMetadata("BendingImmunity") && !target.hasMetadata("BendingMovementImmunity")
				&& (!(target instanceof Player player) || player.isOnline() && player.getGameMode() != GameMode.CREATIVE
					&& player.getGameMode() != GameMode.SPECTATOR && !Commands.invincible.contains(player.getName()));
	}

	private boolean permitted(Player target, Location to) {
		if (owner == null) return true;
		Player source = owner.getPlayer();
		return !owner.isRemoved() && source != null && source.isOnline() && !source.isDead()
				&& source.getWorld() == state.world && (source == target || state.world.getPVP()
					&& source.canSee(target) && !BendingBoardManager.isTeammate(source, target))
				&& state.world.isChunkLoaded(to.getBlockX() >> 4, to.getBlockZ() >> 4)
				&& !RegionProtection.isRegionProtected(source, to, owner) && !owner.isRemoved();
	}

	public static Location constrain(Player player, Location from, Location to) {
		TargetState state = TARGETS.get(player.getUniqueId());
		if (state == null) return to;
		if (state.target != player || !valid(player) || state.world != player.getWorld() || from == null || to == null
				|| from.getWorld() != state.world || to.getWorld() != state.world) {
			release(player.getUniqueId());
			return to;
		}
		if (from.getBlockX() != to.getBlockX() || from.getBlockY() != to.getBlockY() || from.getBlockZ() != to.getBlockZ()) {
			for (FootRestraint hold : Set.copyOf(state.owners)) {
				if (state.owners.contains(hold) && !hold.permitted(player, to)) hold.close();
			}
			if (state.owners.isEmpty()) return to;
		}
		if (from.getX() == to.getX() && from.getZ() == to.getZ() && to.getY() <= from.getY()) return to;
		return new Location(from.getWorld(), from.getX(), Math.min(from.getY(), to.getY()), from.getZ(),
				to.getYaw(), to.getPitch());
	}

	public static void release(UUID id) {
		TargetState state = TARGETS.get(id);
		if (state != null) Set.copyOf(state.owners).forEach(FootRestraint::close);
	}

	public static void resetAll() {
		Set.copyOf(TARGETS.keySet()).forEach(FootRestraint::release);
	}

	@Override
	public void close() {
		if (!state.owners.remove(this)) return;
		active--;
		// Detach before cleanup. A cleanup callback may acquire another hold on the same mob.
		if (state.owners.isEmpty()) {
			TARGETS.remove(state.target.getUniqueId(), state);
			if (state.suspendedAwareness && state.target instanceof Mob mob && mob.isValid()) mob.setAware(true);
		}
		cleanup.run();
	}

	private static final class TargetState {
		private final LivingEntity target;
		private final World world;
		private final Set<FootRestraint> owners = new HashSet<>();
		private final boolean suspendedAwareness;

		private TargetState(LivingEntity target) {
			this.target = target;
			world = target.getWorld();
			suspendedAwareness = target instanceof Mob mob && mob.isAware();
			if (suspendedAwareness && target instanceof Mob mob) mob.setAware(false);
		}
	}
}
