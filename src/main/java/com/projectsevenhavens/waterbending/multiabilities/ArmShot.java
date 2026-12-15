package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.waterbending.WaterPace;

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
		double speed = WaterArms.getConfig().getDouble(key + ".Speed", 2);
		double radius = WaterArms.getConfig().getDouble(key + ".HitRadius", defaultRadius);
		this.speed = Double.isFinite(speed) ? Math.clamp(speed, .1, 16) : 2;
		this.radius = ProjectileContact.radius(radius, .5);
	}

	private boolean active(Location point) {
		return !shot.isRemoved() && arms.hasFormedFreezeArms() && arms.loaded(point) && player.isOnline()
				&& !player.isDead() && !GeneralMethods.isRegionProtectedFromBuild(shot, point);
	}

	Step advance(Location from, double remaining) {
		trail.clear();
		if (!active(from) || !Double.isFinite(remaining) || remaining <= 0
				|| !Double.isFinite(direction.lengthSquared()) || GeneralMethods.isRegionProtectedFromBuild(shot, player.getLocation()))
			return new Step(from, null, false, true);
		double step = Math.min(remaining, WaterPace.ATTACK.scale(speed));
		Location finish = from.clone().add(direction.clone().multiply(step));
		// The head is a grid-aligned block. Its center can be half a cell off the aiming ray.
		BoundingBox bounds = BoundingBox.of(from, finish).expand(.5 + radius);
		var candidates = from.getWorld().getNearbyEntities(bounds, entity -> entity != player && entity instanceof LivingEntity);
		Location previous = from;
		int count = (int) Math.ceil(step / .2);
		for (int i = 1; i <= count; i++) {
			Location next = from.clone().add(direction.clone().multiply(i * step / count));
			if (!active(next) || AirShield.blocksAttack(shot, previous, next) || shot.isRemoved())
				return new Step(previous, null, false, true);
			if (from.getWorld().rayTraceBlocks(previous, direction, step / count, FluidCollisionMode.NEVER, true) != null)
				return new Step(previous, null, true, false);
			if (shot.reactAt(next, direction)) return new Step(previous, null, false, true);
			LivingEntity nearest = null;
			double distance = Double.POSITIVE_INFINITY;
			for (var candidate : candidates) {
				LivingEntity target = (LivingEntity) candidate;
				double d = target.getBoundingBox().getCenter().distanceSquared(next.toVector());
				if ((d < distance || d == distance && nearest != null && target.getEntityId() < nearest.getEntityId())
						&& touches(next, target)) {
					distance = d;
					nearest = target;
				}
			}
			if (nearest != null) return new Step(next, nearest, false, false);
			previous = next;
		}
		return new Step(finish, null, false, false);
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
		if (target == player || target instanceof ArmorStand || !target.isValid() || target.isDead() || target.isInvulnerable()
				|| target.getWorld() != point.getWorld() || target.hasMetadata("BendingImmunity")) return false;
		BoundingBox box = target.getBoundingBox();
		Location center = point.getBlock().getLocation().add(.5, .5, .5);
		if (!ProjectileContact.touches(center, center, radius, box)) return false;
		Location closest = new Location(point.getWorld(), Math.clamp(point.getX(), box.getMinX(), box.getMaxX()),
				Math.clamp(point.getY(), box.getMinY(), box.getMaxY()), Math.clamp(point.getZ(), box.getMinZ(), box.getMaxZ()));
		double distance = point.distance(closest);
		if (!active(point) || !active(closest) || !active(target.getLocation())
				|| GeneralMethods.isRegionProtectedFromBuild(shot, player.getLocation())
				|| BendingBoardManager.isTeammate(player, target)) return false;
		if (target instanceof Player other && (!other.isOnline() || !player.canSee(other) || !point.getWorld().getPVP()
				|| Commands.invincible.contains(other.getName()) || other.getGameMode() == GameMode.CREATIVE
				|| other.getGameMode() == GameMode.SPECTATOR)) return false;
		if (distance < .00001) return true;
		Vector to = closest.toVector().subtract(point.toVector()).normalize();
		for (double d = .2; d < distance; d += .2) if (!active(point.clone().add(to.clone().multiply(d)))) return false;
		return !AirShield.blocksAttack(shot, point, closest) && !shot.isRemoved()
				&& point.getWorld().rayTraceBlocks(point, to, distance, FluidCollisionMode.NEVER, true) == null;
	}
}
