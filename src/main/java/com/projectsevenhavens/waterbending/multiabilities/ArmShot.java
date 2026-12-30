package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Shared swept contact rules for Freeze and Spear. A callback may move either participant. */
final class ArmShot {
	record Step(Location end, LivingEntity target, boolean terrain, boolean blocked) {}

	private final WaterArms arms;
	private final CoreAbility shot;
	private final Player player;
	private Vector direction;
	private final double speed;
	private final double radius;
	private final ArmFrame trail = new ArmFrame();

	ArmShot(WaterArms arms, CoreAbility shot, Vector direction, String mode, double defaultRadius) {
		this.arms = arms;
		this.shot = shot;
		this.player = arms.getPlayer();
		this.direction = direction.clone().normalize();
		String key = "Abilities.Water.WaterArms." + mode;
		double speed = WaterArms.getConfig().getDouble(key + ".Speed", BloodTuning.Read_ArmShot_Speed);
		double radius = WaterArms.getConfig().getDouble(key + ".HitRadius", defaultRadius);
		this.speed = speed;
		this.radius = ProjectileContact.radius(radius, .5);
	}

	private boolean active(Location point) {
		var policy = BloodGate.ArmShot_active;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> shot.isRemoved();
		        case 2 -> arms.hasFormedFreezeArms();
		        case 3 -> arms.loaded(point);
		        case 4 -> player.isOnline();
		        case 5 -> player.isDead();
		        case 6 -> GeneralMethods.isRegionProtectedFromBuild(shot, point);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	Step advance(Location from, double remaining) {
		trail.clear();
		var effectGate550 = BloodGate.ArmShot_advance_effect1.observe(active(from));
		if (effectGate550.probe == 2) effectGate550 = effectGate550.observe(Double.isFinite(remaining));
		if (effectGate550.probe == 3) effectGate550 = effectGate550.observe(remaining <= 0);
		if (effectGate550.probe == 4) effectGate550 = effectGate550.observe(Double.isFinite(direction.lengthSquared()));
		if (effectGate550.probe == 5) effectGate550 = effectGate550.observe(GeneralMethods.isRegionProtectedFromBuild(shot, player.getLocation()));
		if (effectGate550.accept())
			return new Step(from, null, false, true);
		double[] plan = new double[6 + 3 * 64];
		Vector planned = direction;
		int count = sweep(from, remaining, plan);
		Location finish = sample(from, plan, 3);
		// The head is a grid-aligned block. Its center can be half a cell off the aiming ray.
		BoundingBox bounds = BoundingBox.of(from, finish).expand(plan[2]);
		var candidates = from.getWorld().getNearbyEntities(bounds, entity -> entity != player && entity instanceof LivingEntity);
		Location previous = from;
		for (int i = 0; i < count; i++) {
			// A contact hook may redirect a shot before the next sample.
			if (planned != direction) {
				planned = direction;
				sweep(from, remaining, plan);
			}
			Location next = sample(from, plan, 6 + 3 * i);
			var effectGate551 = BloodGate.ArmShot_advance_effect2.observe(active(next));
			if (effectGate551.probe == 2) effectGate551 = effectGate551.observe(AirShield.blocksAttack(shot, previous, next));
			if (effectGate551.probe == 3) effectGate551 = effectGate551.observe(shot.isRemoved());
			if (effectGate551.accept())
				return new Step(previous, null, false, true);
			if (from.getWorld().rayTraceBlocks(previous, direction, plan[1], FluidCollisionMode.NEVER, true) != null)
				return new Step(previous, null, true, false);
			if (shot.reactAt(next, direction)) return new Step(previous, null, false, true);
			LivingEntity nearest = null;
			double distance = Double.POSITIVE_INFINITY;
			for (var candidate : candidates) {
				LivingEntity target = (LivingEntity) candidate;
				double d = target.getBoundingBox().getCenter().distanceSquared(next.toVector());
				var gate2923 = BloodGate.ArmShot_advance_gate1.observe(d < distance);
				if (gate2923.probe == 2) gate2923 = gate2923.observe(d == distance);
				if (gate2923.probe == 3) gate2923 = gate2923.observe(nearest != null);
				if (gate2923.probe == 4) gate2923 = gate2923.observe(target.getEntityId() < nearest.getEntityId());
				if (gate2923.probe == 5) gate2923 = gate2923.observe(touches(next, target));
				if (gate2923.accept()) {
					distance = d;
					nearest = target;
				}
			}
			if (nearest != null) return new Step(next, nearest, false, false);
			previous = next;
		}
		return new Step(finish, null, false, false);
	}

	private int sweep(Location from, double remaining, double[] plan) {
		return BloodRules.armswing_sweep(speed, remaining, radius, from.getX(), from.getY(), from.getZ(),
				direction.getX(), direction.getY(), direction.getZ(), plan);
	}

	private static Location sample(Location from, double[] plan, int index) {
		Location at = from.clone();
		at.setX(plan[index]);
		at.setY(plan[index + 1]);
		at.setZ(plan[index + 2]);
		return at;
	}

	void display(Location tip, boolean spear, boolean ice) {
		Location tail = tip.clone().subtract(direction.clone().multiply(spear ? 1.5 : .6));
		// The swept head has already cleared its path. A wall behind a short
		// first step may clip the tail, but must not hide that head.
		trail.line(arms, shot, tip, tail, ice ? org.bukkit.Material.ICE : org.bukkit.Material.WATER);
		trail.flush(arms, shot);
	}

	void redirect(Vector aim) {
		// Retain the current frame so the next advance (or removal) retires it.
		direction = aim.clone().normalize();
	}

	void clear() {
		trail.clear();
	}

	boolean touches(Location point, LivingEntity target) {
		var gate2924 = BloodGate.ArmShot_touches_gate1.observe(target == player);
		if (gate2924.probe == 2) gate2924 = gate2924.observe(target instanceof ArmorStand);
		if (gate2924.probe == 3) gate2924 = gate2924.observe(target.isValid());
		if (gate2924.probe == 4) gate2924 = gate2924.observe(target.isDead());
		if (gate2924.probe == 5) gate2924 = gate2924.observe(target.isInvulnerable());
		if (gate2924.probe == 6) gate2924 = gate2924.observe(target.getWorld() != point.getWorld());
		if (gate2924.probe == 7) gate2924 = gate2924.observe(target.hasMetadata("BendingImmunity"));
		if (gate2924.accept()) return false;
		BoundingBox box = target.getBoundingBox();
		Location center = point.getBlock().getLocation().add(.5, .5, .5);
		double[] ray = new double[7 + 3 * 9];
		int end = BloodRules.armswing_touch(point.getX(), point.getY(), point.getZ(),
				center.getX(), center.getY(), center.getZ(), radius, box.getMinX(), box.getMinY(), box.getMinZ(),
				box.getMaxX(), box.getMaxY(), box.getMaxZ(), Double.POSITIVE_INFINITY, ray);
		if (end < 0) return false;
		Location closest = new Location(point.getWorld(), ray[0], ray[1], ray[2]);
		var gate2925 = BloodGate.ArmShot_touches_gate2.observe(active(point));
		if (gate2925.probe == 2) gate2925 = gate2925.observe(active(closest));
		if (gate2925.probe == 3) gate2925 = gate2925.observe(active(target.getLocation()));
		if (gate2925.probe == 4) gate2925 = gate2925.observe(GeneralMethods.isRegionProtectedFromBuild(shot, player.getLocation()));
		if (gate2925.probe == 5) gate2925 = gate2925.observe(BendingBoardManager.isTeammate(player, target));
		if (gate2925.accept()) return false;
		if (target instanceof Player other) {
			var liveBranch753 = BloodGate.ArmShot_touches_branch1.observe(other.isOnline());
			if (liveBranch753.probe == 2) liveBranch753 = liveBranch753.observe(player.canSee(other));
			if (liveBranch753.probe == 3) liveBranch753 = liveBranch753.observe(point.getWorld().getPVP());
			if (liveBranch753.probe == 4) liveBranch753 = liveBranch753.observe(Commands.invincible.contains(other.getName()));
			if (liveBranch753.probe == 5) liveBranch753 = liveBranch753.observe(other.getGameMode() == GameMode.CREATIVE);
			if (liveBranch753.probe == 6) liveBranch753 = liveBranch753.observe(other.getGameMode() == GameMode.SPECTATOR);
			if (liveBranch753.accept()) return false;
		}
		if (end == 0) return true;
		Vector to = new Vector(ray[3], ray[4], ray[5]);
		for (int i = 7; i < end; i += 3)
			if (!active(point.clone().add(ray[i], ray[i + 1], ray[i + 2]))) return false;
		var decision1377 = BloodGate.ArmShot_touches_decision1.observe(AirShield.blocksAttack(shot, point, closest));
		if (decision1377.probe == 2) decision1377 = decision1377.observe(shot.isRemoved());
		if (decision1377.probe == 3) decision1377 = decision1377.observe(point.getWorld().rayTraceBlocks(point, to, ray[6], FluidCollisionMode.NEVER, true) == null);
		return decision1377.accept();
	}
}
