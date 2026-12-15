package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.Suffocate;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.chiblocking.combo.Immobilize;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.event.PlayerSwingEvent;
import com.projectsevenhavens.util.MovementHandler;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Shape checks after the ability's own PvP, team, immunity and region checks. */
public final class ChiContact {
	private ChiContact() {}

	// Each queued fallback belongs to one connection and one particular swing.
	private static final Map<Player, PlayerSwingEvent> AIMS = new IdentityHashMap<>();

	public static void discardAim(Player player) {
		AIMS.remove(player);
	}

	public static void clearAims() {
		AIMS.clear();
	}

	/** Preserve synchronous dispatch for standalone addon swings. */
	public static void punchAir(Player player, CoreAbility ability) {
		punchAir(player, ability, null, null);
	}

	public static void punchAir(Player player, CoreAbility ability, PlayerSwingEvent swing, PlayerInteractEvent origin) {
		if (!(ability instanceof QuickStrike || ability instanceof RapidPunch || ability instanceof SwiftKick || ability instanceof Backstab)
				|| ability instanceof SwiftKick && player.isOnGround() || CoreAbility.hasAbility(player, RapidPunch.class)) return;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null || profile.getPlayer() != player || !profile.canBend(ability)) return;
		double range = CoreAbility.getConfig().getDouble("Abilities.Chi." + ability.getName() + ".Range", ability instanceof Backstab ? 5 : 3);
		// SwiftKick and Backstab use literal contact reach.
		if (!(ability instanceof SwiftKick || ability instanceof Backstab)) range = AvatarState.referenceValue(profile, "Range", range);
		LivingEntity target = aimed(player, Math.clamp(range, 0, 8), victim -> victim.isValid() && !victim.isDead()
				&& (!(victim instanceof Player other) || player.canSee(other)));
		if (target == null) return;
		if (origin == null) {
			strike(player, ability, target);
			return;
		}
		// Native damage and interaction callbacks can arrive in either order. Capture the
		// original victim now, but let a real contact (including a veto) claim the tick first.
		if (swing == null || AIMS.putIfAbsent(player, swing) != null) return;
		var world = player.getWorld();
		int slot = profile.getCurrentSlot();
		Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, () -> {
			if (AIMS.get(player) != swing) return;
			try {
				// Air has no usable block and can start with useInteractedBlock == DENY.
				if (swing.isCancelled() || origin.useItemInHand() == Event.Result.DENY
						|| origin.getAction() == Action.LEFT_CLICK_BLOCK && origin.isCancelled()
						|| !player.isOnline() || player.isDead() || player.getWorld() != world || target.getWorld() != world
						|| BendingPlayer.getBendingPlayer(player) != profile || profile.getCurrentSlot() != slot
						|| profile.getBoundAbility() != ability || !profile.canCurrentlyBendWithWeapons()
						|| MovementHandler.blocksAttacks(player) || Suffocate.isBreathbent(player)
						|| BendingListener.spiritInputReserved(player, ability.getName())
						|| !target.isValid() || target.isDead() || !player.canSee(target)
						|| !profile.canBend(ability) || AIMS.get(player) != swing) return;
				strike(player, ability, target);
			} finally {
				AIMS.remove(player, swing);
			}
		});
	}

	private static void strike(Player player, CoreAbility ability, LivingEntity target) {
		if (ability instanceof Backstab) new Backstab(player, target, false);
		else if (ability instanceof QuickStrike) new QuickStrike(player, target);
		else if (ability instanceof SwiftKick) new SwiftKick(player, target);
		else new RapidPunch(player, target);
	}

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
		Location eye = GeneralMethods.getBendingEye(player);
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

	static boolean visible(Location eye, Vector point) {
		// A centre ray can graze a wall even when the strike's narrow path is obstructed.
		final Vector delta = point.clone().subtract(eye.toVector());
		final int steps = (int) Math.ceil(delta.length() / .2);
		if (steps > 1000) return false;
		final var world = eye.getWorld();
		for (int step = 1; step <= steps; step++) {
			Vector sample = eye.toVector().add(delta.clone().multiply(step / (double) steps));
			BoundingBox probe = BoundingBox.of(sample, .05, .05, .05);
			for (int x = (int) Math.floor(probe.getMinX()); x <= Math.floor(probe.getMaxX()); x++) {
				for (int z = (int) Math.floor(probe.getMinZ()); z <= Math.floor(probe.getMaxZ()); z++) {
					if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
					for (int y = (int) Math.floor(probe.getMinY()); y <= Math.floor(probe.getMaxY()); y++) {
						if (y < world.getMinHeight() || y >= world.getMaxHeight()) return false;
						var block = world.getBlockAt(x, y, z);
						if (!block.isPassable() && block.getBoundingBox().overlaps(probe)) return false;
					}
				}
			}
		}
		// Preserve the exact collision ray as well for thin shapes between samples.
		double distance = delta.length();
		return distance < 1E-7 || world.rayTraceBlocks(eye, delta.normalize(), distance, FluidCollisionMode.NEVER, true) == null;
	}

	private static final List<Class<? extends CoreAbility>> HELD = List.of(QuickStrike.class,
			RapidPunch.class, Paralyze.class, Immobilize.class, AcrobatStance.class, WarriorStance.class,
			Backstab.class, Jab.class, NinjaStance.class, FlyingKick.class, WeakeningJab.class);

	/** Normal bind edits are announced before the one-based slot map changes. */
	public static void bindingChanged(Player player, int slot, String replacement) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null || slot < 1 || slot > 9) return;
		bindingChanged(player, slot, profile.savedBinds().get(slot), replacement);
	}

	public static void bindingChanged(Player player, int slot, String old, String replacement) {
		if (old == null || old.equalsIgnoreCase(replacement)) return;
		if (slot == player.getInventory().getHeldItemSlot() + 1) {
			discardAim(player);
			if ("RopeArrow".equalsIgnoreCase(old)) RopeArrow.release(player);
		}
		for (var type : HELD) {
			for (CoreAbility active : List.copyOf(CoreAbility.getAbilities(player, type))) {
				if (old.equalsIgnoreCase(active.getName())) active.remove();
			}
		}
	}

	public static void leave(Player player) {
		discardAim(player);
		RopeArrow.release(player);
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
