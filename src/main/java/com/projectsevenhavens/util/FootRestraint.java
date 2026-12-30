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
		var gate2334 = BloodGate.FootRestraint_apply_gate1.observe(Bukkit.isPrimaryThread());
		if (gate2334.probe == 2) gate2334 = gate2334.observe(target == null);
		if (gate2334.probe == 3) gate2334 = gate2334.observe(cleanup == null);
		if (gate2334.probe == 4) gate2334 = gate2334.observe(valid(target));
		if (gate2334.probe == 5) gate2334 = gate2334.observe(owner != null);
		if (gate2334.probe == 6) gate2334 = gate2334.observe(owner.isRemoved());
		if (gate2334.accept()) return null;
		for (boolean retried = false; ; retried = true) {
			TargetState previous = TARGETS.get(target.getUniqueId());
			int action = BloodRules.motion_acquire(active, previous == null ? 0 : previous.owners.size(),
					previous == null || previous.target == target,
					previous == null || previous.world == target.getWorld(), retried);
			if (action == 0) return null;
			if (action == 1) break;
			// A release callback can acquire a different lease. Re-read all ownership facts.
			release(target.getUniqueId());
			var gate2335 = BloodGate.FootRestraint_apply_gate2.observe(valid(target));
			if (gate2335.probe == 2) gate2335 = gate2335.observe(owner != null);
			if (gate2335.probe == 3) gate2335 = gate2335.observe(owner.isRemoved());
			if (gate2335.accept()) return null;
		}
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
		int action = targetAction(state.target, state.world == state.target.getWorld(), owner);
		if (action == 0) {
			release(state.target.getUniqueId());
			return false;
		}
		if (action == 2) {
			close();
			return false;
		}
		limitVelocity();
		return true;
	}

	private void limitVelocity() {
		Vector velocity = state.target.getVelocity();
		double[] constrained = state.motion;
		if (BloodRules.terrain_hold_motion(0, 0, 0, velocity.getX(), velocity.getY(), velocity.getZ(), true, constrained)) {
			state.target.setVelocity(new Vector(constrained[0], constrained[1], constrained[2]));
		}
	}

	static boolean valid(LivingEntity target) {
		return targetAction(target, true, null) == 1;
	}

	private static int targetAction(LivingEntity target, boolean sameWorld, CoreAbility owner) {
		var gate2336 = BloodGate.FootRestraint_targetAction_gate1.observe(sameWorld);
		if (gate2336.probe == 2) gate2336 = gate2336.observe(target.isValid());
		if (gate2336.accept()) return 0;
		Player player = target instanceof Player p ? p : null;
		GameMode mode = player == null ? null : player.getGameMode();
		return BloodRules.motion_target(target.isDead(), target.isInsideVehicle(), target.isInvulnerable(),
				target.hasMetadata("BendingImmunity"), target.hasMetadata("BendingMovementImmunity"),
				player != null, player != null && player.isOnline(), mode == GameMode.CREATIVE,
				mode == GameMode.SPECTATOR, player != null && Commands.invincible.contains(player.getName()),
				owner != null && owner.isRemoved());
	}

	/** EarthGrab checks teams before visibility. Foot holds bypass PVP only on self. */
	static boolean ownerAllowed(CoreAbility owner, Player source, LivingEntity target, World world, boolean grab) {
		var gate2337 = BloodGate.FootRestraint_ownerAllowed_gate1.observe(owner.isRemoved());
		if (gate2337.probe == 2) gate2337 = gate2337.observe(source == null);
		if (gate2337.probe == 3) gate2337 = gate2337.observe(source.isOnline());
		if (gate2337.probe == 4) gate2337 = gate2337.observe(source.isDead());
		if (gate2337.probe == 5) gate2337 = gate2337.observe(source.getWorld() != world);
		if (gate2337.accept()) return false;
		boolean self = source == target, player = target instanceof Player;
		var decision1114 = BloodGate.FootRestraint_ownerAllowed_decision1.observe(grab);
		if (decision1114.probe == 2) decision1114 = decision1114.observe(BendingBoardManager.isTeammate(source, target));
		boolean teammate = decision1114.accept();
		var decision1115 = BloodGate.FootRestraint_ownerAllowed_decision2.observe(player);
		if (decision1115.probe == 2) decision1115 = decision1115.observe(grab);
		if (decision1115.probe == 3) decision1115 = decision1115.observe(self);
		if (decision1115.probe == 4) decision1115 = decision1115.observe(teammate);
		if (decision1115.probe == 5) decision1115 = decision1115.observe(world.getPVP());
		boolean pvp = decision1115.accept();
		var decision1116 = BloodGate.FootRestraint_ownerAllowed_decision3.observe(pvp);
		if (decision1116.probe == 2) decision1116 = decision1116.observe(source.canSee((Player) target));
		boolean visible = decision1116.accept();
		var effectGate446 = BloodGate.FootRestraint_ownerAllowed_effect1.observe(grab);
		if (effectGate446.probe == 2) effectGate446 = effectGate446.observe(visible);
		if (effectGate446.accept()) teammate = BendingBoardManager.isTeammate(source, target);
		return BloodRules.motion_owner(grab, self, player, teammate, pvp, visible);
	}

	private boolean permitted(Player target, Location to) {
		if (owner == null) return true;
		Player source = owner.getPlayer();
		var decision1117 = BloodGate.FootRestraint_permitted_decision1.observe(ownerAllowed(owner, source, target, state.world, false));
		if (decision1117.probe == 2) decision1117 = decision1117.observe(state.world.isChunkLoaded(to.getBlockX() >> 4, to.getBlockZ() >> 4));
		if (decision1117.probe == 3) decision1117 = decision1117.observe(RegionProtection.isRegionProtected(source, to, owner));
		if (decision1117.probe == 4) decision1117 = decision1117.observe(owner.isRemoved());
		return decision1117.accept();
	}

	public static Location constrain(Player player, Location from, Location to) {
		TargetState state = TARGETS.get(player.getUniqueId());
		if (state == null) return to;
		var gate2338 = BloodGate.FootRestraint_constrain_gate1.observe(state.target != player);
		if (gate2338.probe == 2) gate2338 = gate2338.observe(valid(player));
		if (gate2338.probe == 3) gate2338 = gate2338.observe(state.world != player.getWorld());
		if (gate2338.probe == 4) gate2338 = gate2338.observe(from == null);
		if (gate2338.probe == 5) gate2338 = gate2338.observe(to == null);
		if (gate2338.probe == 6) gate2338 = gate2338.observe(from.getWorld() != state.world);
		if (gate2338.probe == 7) gate2338 = gate2338.observe(to.getWorld() != state.world);
		if (gate2338.accept()) {
			release(player.getUniqueId());
			return to;
		}
		double[] constrained = state.motion;
		int action = BloodRules.vest_walk(from.getBlockX(), to.getBlockX(), from.getBlockY(),
				to.getBlockY(), from.getBlockZ(), to.getBlockZ(), from.getX(), from.getY(), from.getZ(),
				to.getX(), to.getY(), to.getZ(), constrained);
		if (action == 2) {
			for (FootRestraint hold : Set.copyOf(state.owners)) {
				var effectGate447 = BloodGate.FootRestraint_constrain_effect1.observe(state.owners.contains(hold));
				if (effectGate447.probe == 2) effectGate447 = effectGate447.observe(hold.permitted(player, to));
				if (effectGate447.accept()) hold.close();
			}
			var decision1118 = BloodGate.FootRestraint_constrain_decision1.observe(state.owners.isEmpty());
			if (decision1118.probe == 2) decision1118 = decision1118.observe(BloodRules.terrain_hold_motion(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), false, constrained));
			if (decision1118.accept()) return to;
		} else if (action == 0) return to;
		return new Location(from.getWorld(), constrained[0], constrained[1], constrained[2], to.getYaw(), to.getPitch());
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
		int handoff = BloodRules.vest_detach(!state.owners.isEmpty(), state.suspendedAwareness, false);
		if ((handoff & 1) != 0) {
			TARGETS.remove(state.target.getUniqueId(), state);
			if ((handoff & 2) != 0 && state.target instanceof Mob mob && mob.isValid()) mob.setAware(true);
		}
		cleanup.run();
	}

	private static final class TargetState {
		private final LivingEntity target;
		private final World world;
		private final double[] motion = new double[3];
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
