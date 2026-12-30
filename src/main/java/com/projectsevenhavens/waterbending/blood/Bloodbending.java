package com.projectsevenhavens.waterbending.blood;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Creature;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.BloodAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.object.HorizontalVelocityTracker;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempPotionEffect;

public class Bloodbending extends BloodAbility {

	private static final Map<Entity, Player> TARGETED_ENTITIES = new ConcurrentHashMap<Entity, Player>();
	private static final Set<EntityType> BLOODLESS_ENTITIES = bloodless();

	private boolean canOnlyBeUsedAtNight;
	@Attribute("CanBeUsedOnUndeadMobs")
	private boolean canBeUsedOnUndeadMobs;
	private boolean onlyUsableDuringMoon;
	@Attribute("CanBloodbendOtherBloodbenders")
	private boolean canBloodbendOtherBloodbenders;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long duration;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.KNOCKBACK) @DayNightFactor
	private double knockback;
	private Entity target;
	private Vector vector;
	private final Map<LivingEntity, BloodTargets.Pulse> incoming = new IdentityHashMap<>();
	private final java.util.Map<Entity, Vector> movement = new java.util.HashMap<>();
	private final Map<Creature, PriorTarget> suppressedTargets = new IdentityHashMap<>();
	private boolean closing;
	private final int startingSlot;
	private record HoldPlan(int binding, int slowTicks, int amplifier, int tracking, int effects) {}
	private HoldPlan holdPlan;
	private final org.bukkit.World castWorld;
	private static final Set<java.util.UUID> STARTING = new HashSet<>();
	private long lastPunch = Long.MIN_VALUE;
	private String actionBarMessage;

	private record PriorTarget(LivingEntity previous, boolean cleared) {}

	public Bloodbending(final Player player) {
		super(player);
		startingSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
		castWorld = player == null ? null : player.getWorld();
		if (bPlayer == null) return;

		final Bloodbending ability = getAbility(player, Bloodbending.class);
		if (ability != null) {
			ability.remove();
			return;
		}

		this.canOnlyBeUsedAtNight = getConfig().getBoolean("Abilities.Water.Bloodbending.CanOnlyBeUsedAtNight");
		this.canBeUsedOnUndeadMobs = getConfig().getBoolean("Abilities.Water.Bloodbending.CanBeUsedOnUndeadMobs");
		this.onlyUsableDuringMoon = getConfig().getBoolean("Abilities.Water.Bloodbending.CanOnlyBeUsedDuringFullMoon");
		this.canBloodbendOtherBloodbenders = getConfig().getBoolean("Abilities.Water.Bloodbending.CanBloodbendOtherBloodbenders");
		this.range = getConfig().getDouble("Abilities.Water.Bloodbending.Range");
		this.duration = getConfig().getInt("Abilities.Water.Bloodbending.Duration");
		this.cooldown = getConfig().getLong("Abilities.Water.Bloodbending.Cooldown");
		this.knockback = getConfig().getDouble("Abilities.Water.Bloodbending.Knockback");
		this.actionBarMessage = ChatUtil.color(ConfigManager.languageConfig.get().getString("Abilities.Water.Bloodbending.ActionBarMessage", "* Bloodbent *"));
		this.vector = new Vector(0, 0, 0);

		if (!permitted(true)) return;

		int[] setup = new int[4];
		int effects = BloodRules.veins_classic(startingSlot, setup);
		holdPlan = new HoldPlan(setup[0], setup[1], setup[2], setup[3], effects);

		this.recalculateAttributes(); //We call this so the range is updated based on the modifiers

		// No hold may escape a cancelled or reentrant start. Avatar capture begins on progress.
		if (!STARTING.add(player.getUniqueId())) return;
		try {
			start();
		} finally {
			STARTING.remove(player.getUniqueId());
		}
	}

	@Override
	public double applyModifiers(double value) {
		return canOnlyBeUsedAtNight ? value : super.applyModifiers(value);
	}

	@Override
	public long applyInverseModifiers(long value) {
		return canOnlyBeUsedAtNight ? value : super.applyInverseModifiers(value);
	}

	public static void launch(final Player player) {
		final Bloodbending bloodbending = getAbility(player, Bloodbending.class);
		if (bloodbending == null) return;
		int plan = BloodRules.finalhemostasis_punch(bloodbending.closing, bloodbending.lastPunch,
				bloodbending.closing ? 0 : getCurrentTick());
		if (plan == 0) return;
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.FINALHEMOSTASIS_OP_SNEAK -> { if (BloodGate.Bloodbending_sneakEdge.observe(player.isSneaking()).accept()) return; }
				case BloodRules.FINALHEMOSTASIS_OP_PERMISSION -> {
					if (!bloodbending.bPlayer.canBendIgnoreCooldowns(bloodbending)) return;
				}
				case BloodRules.FINALHEMOSTASIS_OP_RESERVE -> bloodbending.lastPunch = getCurrentTick();
				default -> throw new IllegalStateException("Unknown Bloodbending punch operation");
			}
		}
		// Prefer a new target even when the controlled group is between it and the caster.
		Entity aimed = bloodbending.aimed(false);
		int action = BloodRules.heal_punch(aimed != null, aimed != null && bloodbending.bPlayer.isAvatarState(),
				bloodbending.incoming.size(), bloodbending.incoming.containsKey(aimed));
		if (action == 0) return;
		if (action > 0) bloodbending.incoming.put((LivingEntity) aimed, new BloodTargets.Pulse(bloodbending));
		else {
			var liveBranch687 = BloodGate.Bloodbending_launch_branch1.observe(getConfig().getBoolean("Abilities.Water.Bloodbending.LaunchHeldTargets", BloodTuning.Read_Water_Bloodbending_LaunchHeldTargets));
			if (liveBranch687.probe == 2) liveBranch687 = liveBranch687.observe(bloodbending.aimed(true) != null);
			if (liveBranch687.accept()) bloodbending.launch();
		}
	}

	private Entity aimed(boolean held) {
		Location eye = GeneralMethods.getBendingEye(player);
		double[] ray = new double[4];
		if (!BloodRules.finalhemostasis_aim(range, isRemoved(), closing, player.getWorld() == castWorld, ray)) return null;
		var hit = castWorld.rayTraceEntities(eye, eye.getDirection(), ray[3], ray[0], entity ->
				(held ? TARGETED_ENTITIES.get(entity) == player : !TARGETED_ENTITIES.containsKey(entity))
						&& eligible(entity) && entity.getLocation().distanceSquared(player.getLocation()) <= ray[1]);
		if (hit == null) return null;
		double distance = hit.getHitPosition().distance(eye.toVector());
		var gate2686 = BloodGate.Bloodbending_aimed_gate1.observe(distance > ray[2]);
		if (gate2686.probe == 2) gate2686 = gate2686.observe(castWorld.rayTraceBlocks(eye, eye.getDirection(), distance, org.bukkit.FluidCollisionMode.NEVER, true) != null);
		if (gate2686.accept()) return null;
		return hit.getHitEntity();
	}

	public static void bindingChanged(Player player, int editedSlot) {
		Bloodbending held = getAbility(player, Bloodbending.class);
		var effectGate515 = BloodGate.Bloodbending_bindingChanged_effect1.observe(held != null);
		if (effectGate515.probe == 2) effectGate515 = effectGate515.observe(editedSlot == held.holdPlan.binding());
		if (effectGate515.accept()) held.remove();
	}

	private boolean permitted(boolean opening) {
		for (int order = BloodRules.heal_gates(opening, canOnlyBeUsedAtNight, onlyUsableDuringMoon);
				order != 0; order >>>= 4) {
			boolean pass = switch (order & 15) {
				case BloodRules.HEAL_OP_NIGHT -> isNight(player.getWorld()) || bPlayer.canBloodbendAtAnytime();
				case BloodRules.HEAL_OP_MOON -> isFullMoon(player.getWorld()) || bPlayer.canBloodbendAtAnytime();
				case BloodRules.HEAL_OP_OPEN -> bPlayer.canBend(this) || bPlayer.isAvatarState();
				case BloodRules.HEAL_OP_SUSTAIN -> bPlayer.canBendIgnoreBindsCooldowns(this);
				default -> false;
			};
			if (!pass) return false;
		}
		return true;
	}

	private boolean eligible(Entity entity) {
		var decision1288 = BloodGate.Bloodbending_eligible_decision1.observe(closing);
		if (decision1288.probe == 2) decision1288 = decision1288.observe(isRemoved());
		if (decision1288.probe == 3) decision1288 = decision1288.observe(player.getWorld() != castWorld);
		if (decision1288.probe == 4) decision1288 = decision1288.observe(BloodControl.held(entity));
		if (decision1288.probe == 5) decision1288 = decision1288.observe(entity instanceof LivingEntity);
		if (decision1288.probe == 6) decision1288 = decision1288.observe(entity == player);
		if (decision1288.probe == 7) decision1288 = decision1288.observe(entity instanceof ArmorStand);
		if (decision1288.probe == 8) decision1288 = decision1288.observe(entity.hasMetadata("BendingImmunity"));
		if (decision1288.probe == 9) decision1288 = decision1288.observe(BLOODLESS_ENTITIES.contains(entity.getType()));
		if (decision1288.probe == 10) decision1288 = decision1288.observe(entity.isDead());
		if (decision1288.probe == 11) decision1288 = decision1288.observe(entity.isValid());
		if (decision1288.probe == 12) decision1288 = decision1288.observe(entity.isInvulnerable());
		if (decision1288.probe == 13) decision1288 = decision1288.observe(BendingBoardManager.isTeammate(player, entity));
		if (decision1288.probe == 14) decision1288 = decision1288.observe(entity.getWorld() != player.getWorld());
		if (decision1288.probe == 15) decision1288 = decision1288.observe(RegionProtection.isRegionProtected(this, entity.getLocation()));
		if (decision1288.probe == 16) decision1288 = decision1288.observe(RegionProtection.isRegionProtected(this, entity.getBoundingBox().getCenter().toLocation(castWorld)));
		if (decision1288.probe == 17) decision1288 = decision1288.observe(canBeUsedOnUndeadMobs);
		if (decision1288.probe == 18) decision1288 = decision1288.observe(GeneralMethods.isUndead(entity));
		if (decision1288.accept()) return false;
		if (entity instanceof Player other) {
			BendingPlayer bp = BendingPlayer.getBendingPlayer(other);
			var gate2687 = BloodGate.Bloodbending_eligible_gate1.observe(other.isOnline());
			if (gate2687.probe == 2) gate2687 = gate2687.observe(player.getWorld().getPVP());
			if (gate2687.probe == 3) gate2687 = gate2687.observe(player.canSee(other));
			if (gate2687.accept()) return false;
			int checks = BloodRules.finalhemostasis_immunity(other.getGameMode() == org.bukkit.GameMode.CREATIVE,
					other.getGameMode() == org.bukkit.GameMode.SPECTATOR,
					com.projectsevenhavens.command.Commands.invincible.contains(other.getName()), bp != null);
			if (checks == 0) return false;
			for (; checks != 0; checks >>>= 4) {
				switch (checks & 15) {
					case BloodRules.PLASMA_OP_VULNERABLE -> { if (!bp.canBeBloodbent()) return false; }
					case BloodRules.PLASMA_OP_AVATAR -> { if (bp.isAvatarState()) return false; }
					case BloodRules.PLASMA_OP_BENDER -> {
						if (canBloodbendOtherBloodbenders) return true;
						if (bp.canBloodbend()) return false;
					}
					case BloodRules.PLASMA_OP_ANYTIME -> { if (bp.canBloodbendAtAnytime()) return false; }
					default -> throw new IllegalStateException("Unknown Bloodbending immunity check");
				}
			}
		}
		return true;
	}

	private void advancePulses() {
		for (LivingEntity entity : List.copyOf(incoming.keySet())) {
			var pulse = incoming.get(entity);
			var gate2688 = BloodGate.Bloodbending_advancePulses_gate1.observe(pulse == null);
			if (gate2688.probe == 2) gate2688 = gate2688.observe(closing);
			if (gate2688.probe == 3) gate2688 = gate2688.observe(isRemoved());
			if (gate2688.accept()) return;
			var decision1289 = BloodGate.Bloodbending_advancePulses_decision1.observe(eligible(entity));
			if (decision1289.probe == 2) decision1289 = decision1289.observe(TARGETED_ENTITIES.containsKey(entity));
			if (decision1289.probe == 3) decision1289 = decision1289.observe(pulse.advance(this, entity, range));
			boolean advanced = decision1289.accept();
			int action = BloodRules.plasma_capture(advanced, advanced && pulse.arrived(), false, 0);
			if (action < 0) incoming.remove(entity);
			else {
				var liveBranch688 = BloodGate.Bloodbending_advancePulses_branch1.observe(action == 1);
				if (liveBranch688.probe == 2) liveBranch688 = liveBranch688.observe(incoming.remove(entity, pulse));
				if (liveBranch688.accept()) addTarget(entity);
			}
		}
	}

	private void addTarget(Entity entity) {
		var decision1290 = BloodGate.Bloodbending_addTarget_decision1.observe(player.isSneaking());
		if (decision1290.probe == 2) decision1290 = decision1290.observe(bPlayer.canBendIgnoreCooldowns(this));
		if (decision1290.probe == 3) decision1290 = decision1290.observe(eligible(entity));
		if (decision1290.probe == 4) decision1290 = decision1290.observe(entity.getWorld() != castWorld);
		if (decision1290.probe == 5) decision1290 = decision1290.observe(player.getWorld() != castWorld);
		if (decision1290.probe == 6) decision1290 = decision1290.observe(BloodRules.seed_control_limit(player.getLocation().distanceSquared(entity.getLocation()), range, TARGETED_ENTITIES.containsKey(entity), TARGETED_ENTITIES.values().stream().filter(player::equals).count(), getConfig().getInt("Abilities.Water.Bloodbending.MaxTargets", BloodTuning.Read_Water_Bloodbending_MaxTargets), TARGETED_ENTITIES.size()));
		if (decision1290.accept()) return;
		claim(entity, false);
	}

	private boolean claim(Entity entity, boolean avatar) {
		int plan = BloodRules.veins_claim(avatar, avatar ? TARGETED_ENTITIES.size() : 0,
				!closing && !isRemoved());
		if (plan == 0) return false;
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.VEINS_OP_SPEND -> {
					var gate2689 = BloodGate.Bloodbending_claim_gate1.observe(com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "AddTarget"));
					if (gate2689.probe == 2) gate2689 = gate2689.observe(closing);
					if (gate2689.probe == 3) gate2689 = gate2689.observe(isRemoved());
					if (gate2689.accept()) return false;
				}
				case BloodRules.VEINS_OP_ACQUIRE -> {
					if (TARGETED_ENTITIES.putIfAbsent(entity, player) != null) return false;
				}
				case BloodRules.VEINS_OP_MOMENTUM -> HorizontalVelocityTracker.remove(entity);
				case BloodRules.VEINS_OP_MARK -> target = entity;
				case BloodRules.VEINS_OP_CONTACT -> DamageHandler.damageEntity(entity, 0, this);
				case BloodRules.VEINS_OP_INTERRUPT -> AirAbility.breakBreathbendingHold(entity);
				default -> throw new IllegalStateException("Unknown Bloodbending capture operation");
			}
		}
		return true;
	}

	private void launch() {
		final Location location = this.player.getLocation();
		for (final Entity entity : TARGETED_ENTITIES.keySet()) {
			var gate2690 = BloodGate.Bloodbending_launch_gate1.observe(TARGETED_ENTITIES.get(entity) != player);
			if (gate2690.probe == 2) gate2690 = gate2690.observe(eligible(entity));
			if (gate2690.accept()) continue;
			final Location target = entity.getLocation().clone();
			if (!location.getWorld().equals(target.getWorld())) continue;
			Location aim = GeneralMethods.getTargetedLocation(this.player, location.distance(target));
			double[] motion = {location.getX(), location.getY(), location.getZ()};
			if (!BloodRules.finalhemostasis_launch(aim.getX(), aim.getY(), aim.getZ(), knockback, motion)) continue;
			if (GeneralMethods.trySetVelocity(this, entity, new Vector(motion[0], motion[1], motion[2]),
					(affected, actual) -> affected == entity && TARGETED_ENTITIES.get(entity) == player
							&& eligible(entity) && permittedMotion(entity, actual))) {
				new HorizontalVelocityTracker(entity, this.player, holdPlan.tracking(), this);
			}
		}
		this.remove();
	}

	@Override
	public void progress() {
		final PotionEffect effect = new PotionEffect(PotionEffectType.SLOWNESS, holdPlan.slowTicks(), holdPlan.amplifier());

		var decision1291 = BloodGate.Bloodbending_progress_decision1.observe(player.isSneaking());
		if (decision1291.probe == 2) decision1291 = decision1291.observe(player.getWorld() == castWorld);
		boolean holding = decision1291.accept();
		int stage = BloodRules.heal_hold(holding, holding && getName().equalsIgnoreCase(bPlayer.getAbilities().get(holdPlan.binding())),
				getRunningTicks(), duration, canBeUsedOnUndeadMobs);
		if (stage < 0) { remove(); return; }
		if (stage == 1) {
			for (final Entity entity : TARGETED_ENTITIES.keySet()) {
				var gate2691 = BloodGate.Bloodbending_progress_gate1.observe(TARGETED_ENTITIES.get(entity) == player);
				if (gate2691.probe == 2) gate2691 = gate2691.observe(GeneralMethods.isUndead(entity));
				if (gate2691.accept()) {
					releaseTarget(entity);
				}
			}
		}

		if (!permitted(false)) { remove(); return; }

		int order = BloodRules.plasma_hold(false, true, bPlayer.isAvatarState());
		if (order == BloodRules.PLASMA_OP_ADVANCE) advancePulses();
		else if (order == BloodRules.PLASMA_OP_CLEAR) incoming.clear();
		var decision1292 = BloodGate.Bloodbending_progress_decision2.observe(closing);
		if (decision1292.probe == 2) decision1292 = decision1292.observe(isRemoved());
		boolean live = decision1292.accept();
		order = BloodRules.plasma_hold(true, live, live && bPlayer.isAvatarState());
		if (order == BloodRules.PLASMA_OP_WAVE) {
			final ArrayList<Entity> entities = new ArrayList<>();

			for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this, this.player.getLocation(), this.range)) {
				if (!eligible(entity)) continue;
				if (!TARGETED_ENTITIES.containsKey(entity)) {
					Location start = GeneralMethods.getBendingEye(player);
					Location end = BloodTargets.center((LivingEntity) entity);
					double[] delta = {end.getX(), end.getY(), end.getZ()};
					int action = BloodRules.finalhemostasis_wave(getRunningTicks(), range, start.getX(), start.getY(), start.getZ(), delta);
					if (action == 1) {
						Location tip = start.clone();
						tip.setX(delta[0]);
						tip.setY(delta[1]);
						tip.setZ(delta[2]);
						if (BloodTargets.clear(this, start, tip)) BloodTargets.pulse(tip);
						continue;
					}
					var decision1293 = BloodGate.Bloodbending_progress_decision3.observe(action == 0);
					if (decision1293.probe == 2) decision1293 = decision1293.observe(BloodTargets.clear(this, start, end));
					if (decision1293.probe == 3) decision1293 = decision1293.observe(claim(entity, true));
					if (decision1293.accept()) continue;
				}
				var gate2692 = BloodGate.Bloodbending_progress_gate2.observe(TARGETED_ENTITIES.get(entity) != player);
				if (gate2692.probe == 2) gate2692 = gate2692.observe(eligible(entity));
				if (gate2692.accept()) continue;
				if (!GeneralMethods.trySetVelocity(this, entity, new Vector(), (affected, actual) ->
						affected == entity && TARGETED_ENTITIES.get(entity) == player
								&& eligible(entity) && permittedMotion(entity, actual))) continue;
				entities.add(entity);
				maintainHold(entity, effect);
            }

			for (final Entity entity : TARGETED_ENTITIES.keySet()) {
				var gate2693 = BloodGate.Bloodbending_progress_gate3.observe(entities.contains(entity));
				if (gate2693.probe == 2) gate2693 = gate2693.observe(TARGETED_ENTITIES.get(entity) == this.player);
				if (gate2693.accept()) {
					releaseTarget(entity);
				}
			}
		} else if (order == BloodRules.PLASMA_OP_GUIDE) {
			var group = new ArrayList<Entity>();
            for (Entity entity : TARGETED_ENTITIES.keySet()) {
                if (TARGETED_ENTITIES.get(entity) != player) continue;
                boolean candidate = eligible(entity);
                if (!BloodRules.veins_guide(candidate, candidate
                        ? player.getLocation().distanceSquared(entity.getLocation()) : 0, range)) {
                    releaseTarget(entity);
                    continue;
                }
                group.add(entity);
            }
            if (group.isEmpty()) return;
            group.sort(java.util.Comparator.comparing(Entity::getUniqueId));
            double[] widths = group.stream().mapToDouble(Entity::getWidth).toArray();
            Vector aim = GeneralMethods.getBendingEye(player).getDirection();
            double[] offsets = new double[2 * group.size()], path = new double[90];
            int count = BloodRules.heal_formation(widths, aim.getX(), aim.getY(), aim.getZ(), range, offsets, path);
            if (count < 0) throw new IllegalStateException("Incomplete blood route");
            Location center = player.getEyeLocation();
            for (int index = 0; index < count; index++) {
                Location next = player.getEyeLocation().add(path[index*3], path[index*3+1], path[index*3+2]);
                var gate2694 = BloodGate.Bloodbending_progress_gate4.observe(next.getBlockY() < castWorld.getMinHeight());
                if (gate2694.probe == 2) gate2694 = gate2694.observe(next.getBlockY() >= castWorld.getMaxHeight());
                if (gate2694.probe == 3) gate2694 = gate2694.observe(!castWorld.isChunkLoaded(next.getBlockX() >> 4, next.getBlockZ() >> 4));
                if (gate2694.probe == 4) gate2694 = gate2694.observe(next.getBlock().isPassable());
                if (gate2694.probe == 5) gate2694 = gate2694.observe(RegionProtection.isRegionProtected(this, next));
                if (gate2694.accept()) break;
                center = next;
            }
            int destinations = BloodRules.veins_positions(center.getX(), center.getZ(), offsets);
            for (int i = 0; i < destinations; i++) {
                Entity entity = group.get(i);
                Location desired = center.clone();
                desired.setX(offsets[i*2]);
                desired.setZ(offsets[i*2+1]);
                var gate2695 = BloodGate.Bloodbending_progress_gate5.observe(com.projectsevenhavens.util.BlockSource.loaded(desired));
                if (gate2695.probe == 2) gate2695 = gate2695.observe(RegionProtection.isRegionProtected(this, desired));
                if (gate2695.accept()) {
                    releaseTarget(entity);
                    continue;
                }
                Vector delta = desired.toVector().subtract(entity.getLocation().toVector());
                vector = BloodFormation.steer(delta, entity.hasGravity());
                if (!GeneralMethods.trySetVelocity(this, entity, vector, (affected, actual) ->
                        affected == entity && !closing && TARGETED_ENTITIES.get(entity) == player
                                && eligible(entity) && permittedMotion(entity, actual))) {
                    releaseTarget(entity);
                    continue;
                }
                maintainHold(entity, effect);
            }
		}
	}

    private void maintainHold(Entity entity, PotionEffect effect) {
        for (int plan = holdPlan.effects(); plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.VEINS_OP_SNAPSHOT -> movement.put(entity, entity.getVelocity().clone());
                case BloodRules.VEINS_OP_SLOW -> new TempPotionEffect((LivingEntity) entity, effect);
                case BloodRules.VEINS_OP_FALL -> entity.setFallDistance(0);
                case BloodRules.VEINS_OP_SUPPRESS -> {
                    if (entity instanceof Creature creature) suppressCreatureTarget(creature);
                }
                case BloodRules.VEINS_OP_NOTIFY -> {
                    if (entity instanceof Player held) ChatUtil.sendActionBar(Element.BLOOD.getColor() + actionBarMessage, held);
                }
                case BloodRules.VEINS_OP_BREATH -> AirAbility.breakBreathbendingHold(entity);
                default -> throw new IllegalStateException("Unknown Bloodbending hold operation");
            }
        }
    }

    private boolean permittedMotion(Entity entity, Vector actual) {
        double[] points = new double[29 * 3];
        int samples = BloodRules.plasma_motion(actual.getX(), actual.getY(), actual.getZ(), points);
        if (samples < 0) return false;
        for (int step = 0; step <= samples; step++) {
            Location point = entity.getLocation().add(points[3*step], points[3*step + 1], points[3*step + 2]);
            var gate2696 = BloodGate.Bloodbending_permittedMotion_gate1.observe(point.getBlockY() < point.getWorld().getMinHeight());
            if (gate2696.probe == 2) gate2696 = gate2696.observe(point.getBlockY() >= point.getWorld().getMaxHeight());
            if (gate2696.probe == 3) gate2696 = gate2696.observe(!point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
            if (gate2696.probe == 4) gate2696 = gate2696.observe(RegionProtection.isRegionProtected(this, point));
            if (gate2696.accept()) return false;
        }
        return true;
    }

    @Override
    public boolean consumesSustainedStamina() { return BloodGate.Bloodbending_consumesSustainedStamina.observe(TARGETED_ENTITIES.containsValue(player)).accept();
    }

	private static void loadFromConfig(Set<EntityType> set) {
		for (String s : getConfig().getStringList("Abilities.Water.Bloodbending.Bloodless")) {
			try {
				EntityType type = EntityType.valueOf(s);
				if (type != null) {
					set.add(type);
				}
			} catch (Exception e) {
				e.printStackTrace();
			}
		}
	}
	
	private static Set<EntityType> bloodless() {
		Set<EntityType> set = new HashSet<>();
		loadFromConfig(set);
		return set;
	}
	
	public static void loadBloodlessFromConfig() {
		BLOODLESS_ENTITIES.clear();
		loadFromConfig(BLOODLESS_ENTITIES);
	}

	private void suppressCreatureTarget(final Creature creature) {
		var gate2697 = BloodGate.Bloodbending_suppressCreatureTarget_gate1.observe(closing);
		if (gate2697.probe == 2) gate2697 = gate2697.observe(TARGETED_ENTITIES.get(creature) != this.player);
		if (gate2697.accept()) return;
		final PriorTarget before = suppressedTargets.computeIfAbsent(creature,
				mob -> new PriorTarget(mob.getTarget(), false));
		if (creature.getTarget() == null) return;
		creature.setTarget(null);
		var gate2698 = BloodGate.Bloodbending_suppressCreatureTarget_gate2.observe(before.cleared());
		if (gate2698.probe == 2) gate2698 = gate2698.observe(suppressedTargets.get(creature) == before);
		if (gate2698.probe == 3) gate2698 = gate2698.observe(TARGETED_ENTITIES.get(creature) == this.player);
		if (gate2698.probe == 4) gate2698 = gate2698.observe(creature.getTarget() == null);
		if (gate2698.accept()) {
			suppressedTargets.put(creature, new PriorTarget(before.previous(), true));
		}
	}

	private void releaseTarget(final Entity entity) {
		var decision1294 = BloodGate.Bloodbending_releaseTarget_decision1.observe(TARGETED_ENTITIES.get(entity) == this.player);
		if (decision1294.probe == 2) decision1294 = decision1294.observe(TARGETED_ENTITIES.remove(entity, this.player));
		final boolean released = decision1294.accept();
		movement.remove(entity);
		if (!(entity instanceof Creature creature)) return;
		final PriorTarget saved = suppressedTargets.remove(creature);
		var gate2699 = BloodGate.Bloodbending_releaseTarget_gate1.observe(released);
		if (gate2699.probe == 2) gate2699 = gate2699.observe(saved == null);
		if (gate2699.probe == 3) gate2699 = gate2699.observe(saved.cleared());
		if (gate2699.probe == 4) gate2699 = gate2699.observe(creature.isValid());
		if (gate2699.probe == 5) gate2699 = gate2699.observe(creature.isDead());
		if (gate2699.probe == 6) gate2699 = gate2699.observe(creature.getTarget() != null);
		if (gate2699.probe == 7) gate2699 = gate2699.observe(TARGETED_ENTITIES.containsKey(creature));
		if (gate2699.accept()) return;
		final LivingEntity prior = saved.previous();
		var gate2700 = BloodGate.Bloodbending_releaseTarget_gate2.observe(prior == null);
		if (gate2700.probe == 2) gate2700 = gate2700.observe(prior.isValid());
		if (gate2700.probe == 3) gate2700 = gate2700.observe(prior.isDead());
		if (gate2700.probe == 4) gate2700 = gate2700.observe(prior.getWorld() != creature.getWorld());
		if (gate2700.accept()) return;
		try {
			creature.setTarget(prior);
		} catch (RuntimeException failure) {
			org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
					"Could not restore a released Bloodbending creature target", failure);
		}
	}

	@Override
	public void remove() {
		var gate2701 = BloodGate.Bloodbending_remove_gate1.observe(isRemoved());
		if (gate2701.probe == 2) gate2701 = gate2701.observe(closing);
		if (gate2701.accept()) return;
		closing = true;
		try {
			if (BloodRules.veins_close(false, false, isStarted(), target != null)) bPlayer.addCooldown(this);
		} finally {
			for (final Entity entity : TARGETED_ENTITIES.keySet()) {
				if (TARGETED_ENTITIES.get(entity) == this.player) releaseTarget(entity);
			}
			incoming.clear();
			suppressedTargets.clear();
			movement.clear();
			super.remove();
		}
	}

	public static boolean isBloodbent(final Entity entity) {
		var policy = BloodGate.Bloodbending_isBloodbent;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> entity != null;
		        case 2 -> TARGETED_ENTITIES.containsKey(entity);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static Location getBloodbendingLocation(final Entity entity) {
		Player owner = entity == null ? null : TARGETED_ENTITIES.get(entity);
		return owner == null ? null : owner.getLocation();
	}

	public static Vector getBloodbendingVector(final Entity entity) {
		if (!TARGETED_ENTITIES.containsKey(entity)) {
			return null;
		}

		final Bloodbending bb = getAbility(TARGETED_ENTITIES.get(entity), Bloodbending.class);
		return bb == null ? null : bb.movement.getOrDefault(entity, bb.vector);
	}

	public static BendingPlayer getBloodbender(final Entity entity) {
		if (!TARGETED_ENTITIES.containsKey(entity)) {
			return null;
		}

		final Bloodbending bb = getAbility(TARGETED_ENTITIES.get(entity), Bloodbending.class);
		return bb == null ? null : bb.getBendingPlayer();
	}
	
	public static Iterable<EntityType> getBloodlessEntities() {
		return BLOODLESS_ENTITIES;
	}

	@Override
	public String getName() {
		return "Bloodbending";
	}

	@Override
	public Location getLocation() {
		if (this.target != null) {
			return this.target.getLocation();
		}
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Bloodbending.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Bloodbending.isHarmlessAbility;
	}

	@Override
	public List<Location> getLocations() {
		// for collision purposes we only care about the player's location.
		final ArrayList<Location> locations = new ArrayList<>();
		if (this.player != null) {
			locations.add(this.player.getLocation());
		}
		return locations;
	}

	public boolean isCanOnlyBeUsedAtNight() {
		return this.canOnlyBeUsedAtNight;
	}

	public void setCanOnlyBeUsedAtNight(final boolean canOnlyBeUsedAtNight) {
		this.canOnlyBeUsedAtNight = canOnlyBeUsedAtNight;
	}

	public boolean isCanBeUsedOnUndeadMobs() {
		return this.canBeUsedOnUndeadMobs;
	}

	public void setCanBeUsedOnUndeadMobs(final boolean canBeUsedOnUndeadMobs) {
		this.canBeUsedOnUndeadMobs = canBeUsedOnUndeadMobs;
	}

	public boolean isOnlyUsableDuringMoon() {
		return this.onlyUsableDuringMoon;
	}

	public void setOnlyUsableDuringMoon(final boolean onlyUsableDuringMoon) {
		this.onlyUsableDuringMoon = onlyUsableDuringMoon;
	}

	public boolean isCanBloodbendOtherBloodbenders() {
		return this.canBloodbendOtherBloodbenders;
	}

	public void setCanBloodbendOtherBloodbenders(final boolean canBloodbendOtherBloodbenders) {
		this.canBloodbendOtherBloodbenders = canBloodbendOtherBloodbenders;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public long getDuration() {
		return this.duration;
	}

	public void setDuration(final long duration) {
		this.duration = duration;
	}

	public double getKnockback() {
		return this.knockback;
	}

	public void setKnockback(final double knockback) {
		this.knockback = knockback;
	}

	public Entity getTarget() {
		return this.target;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
