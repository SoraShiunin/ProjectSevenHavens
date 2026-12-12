package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.chiblocking.combo.Immobilize;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.function.Predicate;

/** Shape checks after the ability's own PvP, team, immunity and region checks. */
public final class ChiContact {
	private ChiContact() {}

	// A clicked entity need not be centered under the crosshair. Follow-up strikes
	// keep that target, but need an unobstructed line to its center.
	public static boolean reachable(Player player, Entity target, double range, boolean followUp) {
		if (!(target instanceof LivingEntity) || !Double.isFinite(range) || range < 0
				|| !player.isOnline() || player.isDead() || target.isDead() || !target.isValid()
				|| player.getWorld() != target.getWorld()) return false;
		Location eye = player.getEyeLocation();
		var box = target.getBoundingBox();
		Vector nearest = new Vector(Math.clamp(eye.getX(), box.getMinX(), box.getMaxX()),
				Math.clamp(eye.getY(), box.getMinY(), box.getMaxY()),
				Math.clamp(eye.getZ(), box.getMinZ(), box.getMaxZ()));
		return eye.toVector().distanceSquared(nearest) <= range * range
				&& visible(eye, followUp ? box.getCenter() : nearest);
	}

	public static LivingEntity aimed(Player player, double range, Predicate<LivingEntity> eligible) {
		if (player == null || !player.isOnline() || player.isDead() || !(range > 0) || !Double.isFinite(range)) return null;
		Location eye = player.getEyeLocation();
		Vector aim = eye.getDirection();
		double best = range * range;
		LivingEntity selected = null;
		for (Entity entity : eye.getWorld().getNearbyEntities(eye, range, range, range)) {
			if (!(entity instanceof LivingEntity victim) || entity == player) continue;
			var box = entity.getBoundingBox();
			Vector delta = box.getCenter().subtract(eye.toVector());
			double distance = delta.lengthSquared();
			if (distance > best) continue;
			double along = Math.clamp(delta.dot(aim), 0, range);
			double width = Math.max(.8, box.getWidthX() * .5);
			if (delta.distanceSquared(aim.clone().multiply(along)) > width * width
					|| !visible(eye, box.getCenter()) || !eligible.test(victim)) continue;
			selected = victim;
			best = distance;
		}
		return selected;
	}

	private static boolean visible(Location eye, Vector point) {
		Vector delta = point.clone().subtract(eye.toVector());
		double distance = delta.length();
		return distance < 1E-7 || eye.getWorld().rayTraceBlocks(eye, delta.normalize(), distance,
				FluidCollisionMode.NEVER, true) == null;
	}

	private static final List<Class<? extends CoreAbility>> HELD = List.of(QuickStrike.class,
			RapidPunch.class, Paralyze.class, Immobilize.class, AcrobatStance.class, WarriorStance.class);

	/** Normal bind edits are announced before the one-based slot map changes. */
	public static void bindingChanged(Player player, int slot, String replacement) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null || slot < 1 || slot > 9) return;
		bindingChanged(player, slot, profile.savedBinds().get(slot), replacement);
	}

	public static void bindingChanged(Player player, int slot, String old, String replacement) {
		if (old == null || old.equalsIgnoreCase(replacement)) return;
		for (var type : HELD) {
			for (CoreAbility active : List.copyOf(CoreAbility.getAbilities(player, type))) {
				if (old.equalsIgnoreCase(active.getName())) active.remove();
			}
		}
	}

	public static void leave(Player player) {
		for (var type : HELD) {
			for (CoreAbility active : List.copyOf(CoreAbility.getAbilities(player, type))) active.remove();
		}
		HighJump jump = CoreAbility.getAbility(player, HighJump.class);
		if (jump != null) jump.remove();
		var run = CoreAbility.getAbility(player, com.projectsevenhavens.ability.passive.WallRun.class);
		if (run != null) run.remove();
		ChiPassive.clear(player);
	}
}
