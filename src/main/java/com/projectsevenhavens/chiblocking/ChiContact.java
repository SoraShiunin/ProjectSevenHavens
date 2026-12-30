package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
		double[] options = new double[2];
		int style = BloodRules.finaltraumas_style(ability instanceof QuickStrike, ability instanceof RapidPunch,
				ability instanceof SwiftKick, ability instanceof Backstab, ability instanceof SwiftKick && player.isOnGround(), options);
		var gate448 = BloodGate.ChiContact_punchAir_gate1.observe(style == 0);
		if (gate448.probe == 2) gate448 = gate448.observe(CoreAbility.hasAbility(player, RapidPunch.class));
		if (gate448.accept()) return;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		var gate449 = BloodGate.ChiContact_punchAir_gate2.observe(profile == null);
		if (gate449.probe == 2) gate449 = gate449.observe(profile.getPlayer() != player);
		if (gate449.probe == 3) gate449 = gate449.observe(profile.canBend(ability));
		if (gate449.accept()) return;
		double range = CoreAbility.getConfig().getDouble("Abilities.Chi." + ability.getName() + ".Range", options[0]);
		// SwiftKick and Backstab use literal contact reach.
		if (options[1] != 0) range = AvatarState.referenceValue(profile, "Range", range);
		LivingEntity target = aimed(player, BloodRules.ninja_reach(range), victim -> victim.isValid() && !victim.isDead()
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
				long pending = BloodRules.stance_pending();
				while (pending != 0) {
					boolean eligible = switch ((int) (pending & 15)) {
						case BloodRules.STANCE_OP_SWING -> !swing.isCancelled() && origin.useItemInHand() != Event.Result.DENY;
						case BloodRules.STANCE_OP_ORIGIN -> origin.getAction() != Action.LEFT_CLICK_BLOCK || !origin.isCancelled();
						case BloodRules.STANCE_OP_SESSION -> player.isOnline() && !player.isDead() && player.getWorld() == world && target.getWorld() == world;
						case BloodRules.STANCE_OP_PROFILE -> BendingPlayer.getBendingPlayer(player) == profile;
						case BloodRules.STANCE_OP_SLOT -> profile.getCurrentSlot() == slot && profile.getBoundAbility() == ability;
						case BloodRules.STANCE_OP_WEAPONS -> profile.canCurrentlyBendWithWeapons();
						case BloodRules.STANCE_OP_MOTION -> !MovementHandler.blocksAttacks(player) && !Suffocate.isBreathbent(player);
						case BloodRules.STANCE_OP_SPIRIT -> !BendingListener.spiritInputReserved(player, ability.getName());
						case BloodRules.STANCE_OP_VICTIM -> target.isValid() && !target.isDead() && player.canSee(target);
						case BloodRules.STANCE_OP_ABILITY -> profile.canBend(ability);
						case BloodRules.STANCE_OP_PENDING -> AIMS.get(player) == swing;
						default -> false;
					};
					if (!eligible) return;
					pending >>>= 4;
				}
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
		var decision310 = BloodGate.ChiContact_reachable_decision1.observe(target instanceof LivingEntity);
		if (decision310.probe == 2) decision310 = decision310.observe(BloodRules.finaltraumas_search(range, false) < 0);
		if (decision310.probe == 3) decision310 = decision310.observe(player.isOnline());
		if (decision310.probe == 4) decision310 = decision310.observe(player.isDead());
		if (decision310.probe == 5) decision310 = decision310.observe(target.isDead());
		if (decision310.probe == 6) decision310 = decision310.observe(target.isValid());
		if (decision310.probe == 7) decision310 = decision310.observe(player.getWorld() != target.getWorld());
		if (decision310.accept()) return false;
		Location eye = player.getEyeLocation();
		var box = target.getBoundingBox();
		double[] nearest = new double[3];
		int contact = BloodRules.stance_reachable(eye.getX(), eye.getY(), eye.getZ(),
				box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ(), range, followUp, nearest);
		return contact != 0 && visible(eye, contact == 2 ? box.getCenter() : new Vector(nearest[0], nearest[1], nearest[2]));
	}

	public static LivingEntity aimed(Player player, double range, Predicate<LivingEntity> eligible) {
		var gate450 = BloodGate.ChiContact_aimed_gate1.observe(player == null);
		if (gate450.probe == 2) gate450 = gate450.observe(player.isOnline());
		if (gate450.probe == 3) gate450 = gate450.observe(player.isDead());
		if (gate450.accept()) return null;
		double best = BloodRules.finaltraumas_search(range, true);
		if (best < 0) return null;
		Location eye = GeneralMethods.getBendingEye(player);
		Vector aim = eye.getDirection();
		LivingEntity selected = null;
		for (Entity entity : eye.getWorld().getNearbyEntities(eye, range, range, range)) {
			if (!(entity instanceof LivingEntity victim) || entity == player) continue;
			var box = entity.getBoundingBox();
			Vector center = box.getCenter();
			double distance = BloodRules.finaltraumas_aim(center.getX(), center.getY(), center.getZ(),
					eye.getX(), eye.getY(), eye.getZ(),
					aim.getX(), aim.getY(), aim.getZ(), range, box.getWidthX(), best);
			var gate451 = BloodGate.ChiContact_aimed_gate2.observe(distance < 0);
			if (gate451.probe == 2) gate451 = gate451.observe(visible(eye, box.getCenter()));
			if (gate451.probe == 3) gate451 = gate451.observe(eligible.test(victim));
			if (gate451.accept()) continue;
			selected = victim;
			best = distance;
		}
		return selected;
	}

	static boolean visible(Location eye, Vector point) {
		// A centre ray can graze a wall even when the strike's narrow path is obstructed.
		// Size the synchronous buffer for the supplied distance, capped at 1000 probes.
		int capacity = Math.clamp((int) Math.ceil(point.distance(eye.toVector()) / .2), BloodTuning.Rule_ChiContact_Bounds_Samples_Min, BloodTuning.Rule_ChiContact_Bounds_Samples_Max);
		double[] path = new double[4 + 9 * capacity];
		int steps = BloodRules.finaltraumas_path(eye.getX(), eye.getY(), eye.getZ(),
				point.getX(), point.getY(), point.getZ(), path);
		if (steps < 0) return false;
		var world = eye.getWorld();
		for (int i = 4; i < 4 + steps * 9; i += 9) {
			BoundingBox probe = BoundingBox.of(new Vector(path[i], path[i+1], path[i+2]), .05, .05, .05);
			for (int x = (int) path[i+3]; x <= path[i+6]; x++) {
				for (int z = (int) path[i+5]; z <= path[i+8]; z++) {
					if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
					for (int y = (int) path[i+4]; y <= path[i+7]; y++) {
						var gate452 = BloodGate.ChiContact_visible_gate1.observe(y < world.getMinHeight());
						if (gate452.probe == 2) gate452 = gate452.observe(y >= world.getMaxHeight());
						if (gate452.accept()) return false;
						var block = world.getBlockAt(x, y, z);
						var gate453 = BloodGate.ChiContact_visible_gate2.observe(block.isPassable());
						if (gate453.probe == 2) gate453 = gate453.observe(block.getBoundingBox().overlaps(probe));
						if (gate453.accept()) return false;
					}
				}
			}
		}
		var decision311 = BloodGate.ChiContact_visible_decision1.observe(path[0] < 0);
		if (decision311.probe == 2) decision311 = decision311.observe(world.rayTraceBlocks(eye, new Vector(path[1], path[2], path[3]), path[0], FluidCollisionMode.NEVER, true) == null);
		return decision311.accept();
	}

	private static final List<Class<? extends CoreAbility>> HELD = List.of(QuickStrike.class,
			RapidPunch.class, Paralyze.class, Immobilize.class, AcrobatStance.class, WarriorStance.class,
			Backstab.class, Jab.class, NinjaStance.class, FlyingKick.class, WeakeningJab.class);

	/** Normal bind edits are announced before the one-based slot map changes. */
	public static void bindingChanged(Player player, int slot, String replacement) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		var gate454 = BloodGate.ChiContact_bindingChanged_gate1.observe(profile == null);
		if (gate454.probe == 2) gate454 = gate454.observe(slot < 1);
		if (gate454.probe == 3) gate454 = gate454.observe(slot > 9);
		if (gate454.accept()) return;
		bindingChanged(player, slot, profile.savedBinds().get(slot), replacement);
	}

	public static void bindingChanged(Player player, int slot, String old, String replacement) {
		boolean changed = old != null && !old.equalsIgnoreCase(replacement);
		int action = BloodRules.stance_binding(changed, changed && slot == player.getInventory().getHeldItemSlot() + 1,
				"RopeArrow".equalsIgnoreCase(old));
		if (action == 0) return;
		if (action >= 2) discardAim(player);
		if (action == 3) RopeArrow.release(player);
		for (var type : HELD) {
			for (CoreAbility active : List.copyOf(CoreAbility.getAbilities(player, type))) {
				if (old.equalsIgnoreCase(active.getName())) active.remove();
			}
		}
	}

	public static void leave(Player player) {
		for (long plan = BloodRules.jabcast_leave(); plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.JABCAST_OP_PENDING -> discardAim(player);
				case BloodRules.JABCAST_OP_ROPE -> RopeArrow.release(player);
				case BloodRules.JABCAST_OP_HELD -> {
					for (var type : HELD) {
						for (CoreAbility active : List.copyOf(CoreAbility.getAbilities(player, type))) active.remove();
					}
				}
				case BloodRules.JABCAST_OP_JUMP -> {
					HighJump jump = CoreAbility.getAbility(player, HighJump.class);
					if (jump != null) jump.remove();
				}
				case BloodRules.JABCAST_OP_WALL -> {
					var run = CoreAbility.getAbility(player, com.projectsevenhavens.ability.passive.WallRun.class);
					if (run != null) run.remove();
				}
				case BloodRules.JABCAST_OP_PASSIVE -> ChiPassive.clear(player);
				default -> { return; }
			}
		}
	}
}
