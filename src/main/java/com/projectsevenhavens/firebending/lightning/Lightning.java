package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreeperPowerEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.LightningAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.FootRestraint;

public class Lightning extends LightningAbility implements Conduction.Receiver {

	public enum State {
		START, STRIKE, MAINBOLT, CHAIN
	}

	private static final int POINT_GENERATION = BloodTuning.Constant_Lightning_POINT_GENERATION;

	@Attribute("Charged")
	private boolean charged;
	private boolean hitWater;
	private boolean hitIce;
	private boolean hitCopper;
	private boolean selfHitWater;
	private boolean selfHitClose;
	private boolean allowOnFireJet;
	private boolean transformMobs;
	private boolean chargeCreeper;
	private boolean chainLightningRods;
	@Attribute("ArcOnIce")
	private boolean arcOnIce;
	@Attribute("ArcOnCopper")
	private boolean arcOnCopper;
	private int waterArcs;
	@Attribute("MaxCopperArcs")
	private int maxCopperArcs;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.CHARGE_DURATION) @DayNightFactor(invert = true)
	private double chargeTime;
	@Attribute("SubArcChance")
	private double subArcChance;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute("MaxChainArcs")
	private double maxChainArcs;
	@Attribute("Chain" + Attribute.RANGE) @DayNightFactor
	private double chainRange;
	@Attribute("WaterArc" + Attribute.RANGE) @DayNightFactor
	private double waterArcRange;
	@Attribute("Conductivity" + Attribute.RANGE) @DayNightFactor
	private double conductivityRange;
	@Attribute("ChainArcChance")
	private double chainArcChance;
	@Attribute("StunChance")
	private double stunChance;
	@Attribute("Stun" + Attribute.DURATION)
	private double stunDuration;
	@Attribute("MaxArcAngle")
	private double maxArcAngle;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private State state;
	private Location origin;
    private Location visualOrigin;
	private Location destination;
	private ArrayList<Entity> affectedEntities;
	private ArrayList<Arc> arcs;
	private ArrayList<BukkitRunnable> tasks;
	private ArrayList<Location> locations;
	static final double ARC_RADIUS = BloodTuning.Constant_Lightning_ARC_RADIUS;
	private static final int MAX_ARCS = BloodTuning.Constant_Lightning_MAX_ARCS;
	private static final int MAX_SAMPLES = BloodTuning.Constant_Lightning_MAX_SAMPLES;
	private static final int VISUAL_FRAMES = BloodTuning.Constant_Lightning_VISUAL_FRAMES;
	private final ArrayList<Sample> samples = new ArrayList<>();
	private final Set<UUID> struck = new HashSet<>();
	private final Set<Block> visitedConductors = new HashSet<>();
	private final Set<Block> visitedWater = new HashSet<>();
	private final Map<Block, Long> rods = new HashMap<>();
	private final List<TimedHold> holds = new ArrayList<>();
	private final LightningVisual visual = new LightningVisual(this);
	private CloudStrike cloud;
	private boolean committed;
	private boolean recoveryStarted;
	private final World castWorld;
	private Arc mainArc;
	private SurfaceMark startMark, endMark;
	private int queuedArcs;
	private int bodyChains;

	private record Sample(Arc arc, Location at, long due) {}
	private record TimedHold(LivingEntity target, FootRestraint hold, long expires) {}

	/**
	 * One warned column. The team cast drives this bolt rather than registering a second
	 * hand cast. It owns damage, protection and cancellation, and has already paid for the hit.
	 */
	public static final class CloudStrike implements AutoCloseable {
		private final CoreAbility owner;
		private final Predicate<Location> permitted;
		private final Predicate<LivingEntity> enemy;
		private final Lightning bolt;
		private final int[] launch;
		private boolean closed;

		public CloudStrike(CoreAbility owner, Player caster, Predicate<Location> permitted, Predicate<LivingEntity> enemy) {
			this.owner = owner;
			this.permitted = permitted;
			this.enemy = enemy;
			bolt = new Lightning(caster, false);
			bolt.cloud = this;
			launch = launchPlan(BloodRules.THUNDERBOLTS_OP_CLOUD);
			bolt.damage = launch[3];
			bolt.selfHitClose = bolt.selfHitWater = false;
		}

		public void warn(Location at) {
			var gate1484 = BloodGate.Lightning_warn_gate1.observe(bolt.isRemoved());
			if (gate1484.probe == 2) gate1484 = gate1484.observe(bolt.player == null);
			if (gate1484.probe == 3) gate1484 = gate1484.observe(bolt.allowed(at));
			if (gate1484.accept()) return;
			bolt.visual.begin();
			try { bolt.visual.spark(at, getCurrentTick()); }
			finally { bolt.visual.end(); }
		}

		public void launch(Location at) {
			var gate1485 = BloodGate.Lightning_launch_gate1.observe(bolt.isRemoved());
			if (gate1485.probe == 2) gate1485 = gate1485.observe(bolt.player == null);
			if (gate1485.probe == 3) gate1485 = gate1485.observe(bolt.origin != null);
			if (gate1485.probe == 4) gate1485 = gate1485.observe(bolt.allowed(at));
			if (gate1485.accept()) return;
			bolt.state = State.STRIKE;
			bolt.origin = at.clone();
			bolt.destination = at.clone().subtract(0, launch[0], 0);
			playLightningbendingSound(at);
			// As for LightningSpan, never pre-seed random branches behind an untested roof.
			// Conduction and body chains are queued only after the front reaches them.
			bolt.queueArc(bolt.origin, bolt.destination, getCurrentTick() + launch[2], null, launch[1]);
		}

		/** A bolt can still be conducting or holding a target after the next aim window opens. */
		public boolean advance() {
			var gate1486 = BloodGate.Lightning_advance_gate1.observe(bolt.isRemoved());
			if (gate1486.probe == 2) gate1486 = gate1486.observe(bolt.origin == null);
			if (gate1486.accept()) return false;
			bolt.visual.begin();
			try {
				bolt.retireEffects();
				bolt.locations.clear();
				bolt.arcs.clear();
				bolt.progressBolt();
				return bolt.frameAction(true, true) == BloodRules.THUNDERBOLTS_OP_WAIT;
			} finally { bolt.visual.end(); }
		}

		@Override public void close() {
			if (closed) return;
			closed = true;
			bolt.releaseEffects();
		}
	}

	public static boolean catchAt(CoreAbility source, Location point, Predicate<? super Player> eligible) {
		return Conduction.redirect(source, point, eligible);
	}

	@Override public boolean isRemoved() {
		var policy = BloodGate.Lightning_isRemoved;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> super.isRemoved();
		        case 2 -> cloud != null;
		        case 3 -> cloud.closed;
		        case 4 -> cloud.owner.isRemoved();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public Lightning(final Player player) {
		this(player, true);
	}

	/** Spans and storm strikes supply their own origin and payment. */
	Lightning(final Player player, boolean chargeFromHand) {
		super(player);
		this.castWorld = player == null ? null : player.getWorld();

		if (bPlayer == null) return;
		var decision776 = BloodGate.Lightning_Lightning_decision1.observe(chargeFromHand);
		if (decision776.probe == 2) decision776 = decision776.observe(bPlayer.canBend(this));
		boolean eligible = decision776.accept();
		int admission = BloodRules.thunderbolts_start(chargeFromHand, eligible,
				eligible && chargeFromHand ? getAbilities(Lightning.class).size() : 0);
		if (admission == 0 || admission == BloodRules.THUNDERBOLTS_OP_REGISTER
				&& getAbilities(player, Lightning.class).stream().anyMatch(active -> active.state == State.START)) return;

		this.charged = false;
		this.hitWater = false;
		this.hitIce = false;
		this.hitCopper = false;
		this.state = State.START;
		this.affectedEntities = new ArrayList<>();
		this.arcs = new ArrayList<>();
		this.tasks = new ArrayList<>();
		this.locations = new ArrayList<>();

		this.selfHitWater = getConfig().getBoolean("Abilities.Fire.Lightning.SelfHitWater");
		this.selfHitClose = getConfig().getBoolean("Abilities.Fire.Lightning.SelfHitClose");
		this.arcOnIce = getConfig().getBoolean("Abilities.Fire.Lightning.ArcOnIce");
		this.arcOnCopper = getConfig().getBoolean("Abilities.Fire.Lightning.ArcOnCopper");
		this.range = getConfig().getDouble("Abilities.Fire.Lightning.Range");
		this.damage = getConfig().getDouble("Abilities.Fire.Lightning.Damage");
		this.maxArcAngle = getConfig().getDouble("Abilities.Fire.Lightning.MaxArcAngle");
		this.subArcChance = getConfig().getDouble("Abilities.Fire.Lightning.SubArcChance");
		this.chainRange = getConfig().getDouble("Abilities.Fire.Lightning.ChainArcRange");
		this.chainArcChance = getConfig().getDouble("Abilities.Fire.Lightning.ChainArcChance");
		this.waterArcRange = getConfig().getDouble("Abilities.Fire.Lightning.WaterArcRange");
		this.conductivityRange = getConfig().getDouble("Abilities.Fire.Lightning.ConductivityRange");
		this.stunChance = getConfig().getDouble("Abilities.Fire.Lightning.StunChance");
		this.stunDuration = getConfig().getDouble("Abilities.Fire.Lightning.StunDuration");
		this.maxChainArcs = getConfig().getInt("Abilities.Fire.Lightning.MaxChainArcs");
		this.waterArcs = getConfig().getInt("Abilities.Fire.Lightning.WaterArcs");
		this.maxCopperArcs = getConfig().getInt("Abilities.Fire.Lightning.MaxCopperArcs");
		this.chargeTime = getConfig().getLong("Abilities.Fire.Lightning.ChargeTime");
		this.cooldown = getConfig().getLong("Abilities.Fire.Lightning.Cooldown");
		this.allowOnFireJet = getConfig().getBoolean("Abilities.Fire.Lightning.AllowOnFireJet");
		this.transformMobs = getConfig().getBoolean("Abilities.Fire.Lightning.TransformMobs");
		this.chargeCreeper = getConfig().getBoolean("Abilities.Fire.Lightning.ChargeCreeper");
		this.chainLightningRods = getConfig().getBoolean("Abilities.Fire.Lightning.ChainLightningRods");
		if (admission == BloodRules.THUNDERBOLTS_OP_EXTERNAL) return;
		this.start(false);
		var effectGate252 = BloodGate.Lightning_Lightning_effect1.observe(isStarted());
		if (effectGate252.probe == 2) effectGate252 = effectGate252.observe(isRemoved());
		if (effectGate252.accept()) Conduction.listen(player, this);
	}

	/**
	 * Damages an entity, and may cause paralysis depending on the config.
	 *
	 * @param target the living entity that is being damaged
	 */
	public void electrocute(final LivingEntity target) {
		damageTarget(target, damage);
	}

	private CoreAbility source() { return cloud == null ? this : cloud.owner; }

	private boolean damageTarget(LivingEntity target, double amount) {
		var gate1487 = BloodGate.Lightning_damageTarget_gate1.observe(target.equals(player));
		if (gate1487.probe == 2) gate1487 = gate1487.observe(opponent(target));
		if (gate1487.probe == 3) gate1487 = gate1487.observe(AirShield.blocksAttack(source(), target.getLocation()));
		if (gate1487.accept()) return false;
		playLightningbendingSound(target.getLocation());
		playLightningbendingSound(player.getLocation());
		playLightningbendingHitSound(target.getLocation());
		playLightningbendingHitSound(player.getLocation());
		double before = target.getHealth() + target.getAbsorptionAmount();
		if (target.equals(player)) DamageHandler.damageSelf(this, amount, false);
		else DamageHandler.damageEntity(target, amount, source());
		boolean dead = target.isDead();
		int outcome = BloodRules.thunderbolts_aftermath(dead, before, dead ? 0 : target.getHealth(),
				dead ? 0 : target.getAbsorptionAmount());
		for (; outcome != 0; outcome >>>= 4) {
			switch (outcome & 15) {
				case BloodRules.THUNDERBOLTS_OP_SCOPE -> {
					var gate1488 = BloodGate.Lightning_damageTarget_gate2.observe(isRemoved());
					if (gate1488.probe == 2) gate1488 = gate1488.observe(target.getWorld() != castWorld);
					if (gate1488.probe == 3) gate1488 = gate1488.observe(allowed(target.getLocation()));
					if (gate1488.accept()) return false;
				}
				case BloodRules.THUNDERBOLTS_OP_SURVIVED -> {
					var gate1489 = BloodGate.Lightning_damageTarget_gate3.observe(target.isDead());
					if (gate1489.probe == 2) gate1489 = gate1489.observe(target.equals(player));
					if (gate1489.accept()) return true;
				}
				case BloodRules.THUNDERBOLTS_OP_ENEMY -> {
					if (!opponent(target)) return false;
				}
				case BloodRules.THUNDERBOLTS_OP_AVATAR -> {
					if (target instanceof Player victim) {
						BendingPlayer bending = BendingPlayer.getBendingPlayer(victim);
						var gate1490 = BloodGate.Lightning_damageTarget_gate4.observe(bending != null);
						if (gate1490.probe == 2) gate1490 = gate1490.observe(bending.isAvatarState());
						if (gate1490.accept()) return true;
					}
				}
				case BloodRules.THUNDERBOLTS_OP_STUN -> { return restrain(target); }
				default -> throw new IllegalStateException("Unknown lightning contact outcome");
			}
		}
		return false;
	}

	private boolean restrain(LivingEntity target) {
		long duration = (long) stunDuration;
		long ticks = duration <= 0 || target.hasMetadata("BendingImmunity") ? 0
				: BloodRules.storm_stun(duration, ThreadLocalRandom.current().nextDouble(), stunChance);
		if (ticks > 0) {
			FootRestraint hold = FootRestraint.apply(target, source(), () -> {});
			if (hold != null) {
				var effectGate253 = BloodGate.Lightning_restrain_effect1.observe(isRemoved());
				if (effectGate253.probe == 2) effectGate253 = effectGate253.observe(opponent(target));
				if (effectGate253.accept()) hold.close();
				else holds.add(new TimedHold(target, hold, getCurrentTick() + ticks));
			}
		}
		return true;
	}

	boolean opponent(LivingEntity target) {
		var liveBranch471 = BloodGate.Lightning_opponent_branch1.observe(target.hasMetadata("BendingImmunity"));
		if (liveBranch471.probe == 2) liveBranch471 = liveBranch471.observe(cloud == null ? !canAffectTarget(this, target)
				: target instanceof org.bukkit.entity.ArmorStand || !cloud.enemy.test(target));
		if (liveBranch471.accept()) return false;
		return !(target instanceof Player victim) || (victim.getGameMode() != org.bukkit.GameMode.CREATIVE
				&& victim.getGameMode() != org.bukkit.GameMode.SPECTATOR);
	}

	@Override public boolean allowed(Location at) {
		if (cloud != null) return !isRemoved() && at.getWorld() == castWorld && cloud.permitted.test(at);
		var world = at.getWorld();
		var decision777 = BloodGate.Lightning_allowed_decision1.observe(isRemoved());
		if (decision777.probe == 2) decision777 = decision777.observe(world != null);
		if (decision777.probe == 3) decision777 = decision777.observe(world == this.castWorld);
		if (decision777.probe == 4) decision777 = decision777.observe(world == player.getWorld());
		if (decision777.probe == 5) decision777 = decision777.observe(world.getWorldBorder().isInside(at));
		if (decision777.probe == 6) decision777 = decision777.observe(at.getY() >= world.getMinHeight());
		if (decision777.probe == 7) decision777 = decision777.observe(at.getY() < world.getMaxHeight());
		if (decision777.probe == 8) decision777 = decision777.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
		if (decision777.probe == 9) decision777 = decision777.observe(RegionProtection.isRegionProtected(this, at));
		return decision777.accept();
	}

	private boolean canTravel(Block block) {
		return isIce(block) ? Conduction.wet(block, arcOnIce) : block.isPassable() || block.isLiquid();
	}

	private boolean commit() {
		if (BloodRules.flash_charge(0, chargeTime, charged, 3, false, committed) == 2)
			committed = Stamina.spend(this, false);
		return committed;
	}

	@Override public boolean receive(Location at) {
		boolean eligible = canReleaseCharge();
		int checks = BloodRules.thunderbolts_charge(true, eligible, eligible && player.isSneaking());
		var gate1491 = BloodGate.Lightning_receive_gate1.observe(checks == 0);
		if (gate1491.probe == 2) gate1491 = gate1491.observe(allowed(at));
		if (gate1491.accept()) return false;
		final Location eye = GeneralMethods.getBendingEye(player);
		if (!acceptCharge(checks, at, eye)) return false;
		charged = true;
		Vector tangent = eye.getDirection();
		double[] point = new double[3];
		BloodRules.thunderbolts_spark(eye.getX(), eye.getY(), eye.getZ(),
				tangent.getX(), tangent.getY(), tangent.getZ(), point);
		Location spark = boltPoint(eye, point, 0);
		if (allowed(spark)) visual.flash(spark, getCurrentTick());
		return true;
	}

	private boolean loadedCatchPath(final Location from, final Location to) {
		int[] chunks = new int[4];
		if (!BloodRules.bolt_catch(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(),
				castWorld.getMinHeight(), castWorld.getMaxHeight(), chunks)) return false;
		for (int x = chunks[0]; x <= chunks[1]; x++) {
			for (int z = chunks[2]; z <= chunks[3]; z++) if (!castWorld.isChunkLoaded(x, z)) return false;
		}
		return true;
	}

	private boolean blockedLine(Location from, Location to) {
		Vector delta = to.toVector().subtract(from.toVector());
		double distance = delta.length();
		var decision778 = BloodGate.Lightning_blockedLine_decision1.observe(distance > Conduction.Circuit.sightThreshold);
		if (decision778.probe == 2) decision778 = decision778.observe(from.getWorld().rayTraceBlocks(from, delta.normalize(), distance, org.bukkit.FluidCollisionMode.NEVER, true) != null);
		return decision778.accept();
	}

	@Override
	public void progress() {
		var liveBranch472 = BloodGate.Lightning_progress_branch1.observe(player.isOnline());
		if (liveBranch472.probe == 2) liveBranch472 = liveBranch472.observe(player.isDead());
		if (liveBranch472.probe == 3) liveBranch472 = liveBranch472.observe(allowOnFireJet);
		if (liveBranch472.probe == 4) liveBranch472 = liveBranch472.observe(CoreAbility.hasAbility(player, FireJet.class));
		if (liveBranch472.probe == 5) liveBranch472 = liveBranch472.observe(state == State.START ? !bPlayer.canBendIgnoreBinds(this) : !bPlayer.canBendIgnoreBindsCooldowns(this));
		if (liveBranch472.probe == 6) liveBranch472 = liveBranch472.observe(this.castWorld != player.getWorld());
		if (liveBranch472.accept()) {
			remove();
			return;
		}

		visual.begin();
		try {
			retireEffects();
			locations.clear();
			arcs.clear();
			if (frameAction(false, false) == BloodRules.THUNDERBOLTS_OP_CHARGE) {
				progressCharge();
				return;
			}
			progressBolt();
			if (frameAction(true, false) == BloodRules.THUNDERBOLTS_OP_EXPIRE) remove();
		} finally {
			visual.end();
		}
	}

	/** Release the existing charge only after the accepted Sneak-up. */
	public static void release(final Player player) {
		getAbilities(player, Lightning.class).stream().filter(bolt -> bolt.state == State.START)
				.findFirst().ifPresent(Lightning::releaseCharge);
	}

	public static void worldChanged(final Player player) {
		for (int plan = BloodRules.electrocast_worlds(); plan != 0; plan >>>= 8) {
			Class<? extends Lightning> family = switch (plan & 15) {
				case BloodRules.ELECTROCAST_OP_HAND -> Lightning.class;
				case BloodRules.ELECTROCAST_OP_SPAN -> LightningSpan.class;
				default -> throw new IllegalStateException("Unknown lightning family");
			};
			int mismatch = (plan >>> 4) & 15;
			for (Lightning bolt : List.copyOf(getAbilities(player, family))) {
				var effectGate254 = BloodGate.Lightning_worldChanged_effect1.observe(bolt.castWorld != player.getWorld());
				if (effectGate254.probe == 2) effectGate254 = effectGate254.observe(mismatch == BloodRules.ELECTROCAST_OP_REMOVE);
				if (effectGate254.accept()) bolt.remove();
			}
		}
	}

	private boolean canReleaseCharge() {
		var decision779 = BloodGate.Lightning_canReleaseCharge_decision1.observe(state == State.START);
		if (decision779.probe == 2) decision779 = decision779.observe(isRemoved());
		if (decision779.probe == 3) decision779 = decision779.observe(player.isOnline());
		if (decision779.probe == 4) decision779 = decision779.observe(player.isDead());
		if (decision779.probe == 5) decision779 = decision779.observe(player.getWorld() == this.castWorld);
		if (decision779.probe == 6) decision779 = decision779.observe(BloodRules.flash_charge(getRunningTicks(), chargeTime, charged, 2, false, committed) > 0);
		if (decision779.probe == 7) decision779 = decision779.observe(allowOnFireJet);
		if (decision779.probe == 8) decision779 = decision779.observe(CoreAbility.hasAbility(player, FireJet.class));
		if (decision779.probe == 9) decision779 = decision779.observe(bPlayer.canBendIgnoreBinds(this));
		return decision779.accept();
	}

	private boolean isReady(final long age) {
		return BloodRules.flash_charge(age, chargeTime, charged, 1, false, committed) == 1;
	}

	private void releaseCharge() {
		final Location eye = GeneralMethods.getBendingEye(player);
		// A held charge can still catch a bolt off-slot. Only the selected move receives the release.
		int checks = BloodRules.thunderbolts_charge(false, canReleaseCharge(), false);
		if (!acceptCharge(checks, null, eye)) { remove(); return; }
		launch(eye);
	}

	private boolean acceptCharge(int checks, Location from, Location eye) {
		for (; checks != 0; checks >>>= 4) {
			boolean ok = switch (checks & 15) {
				case BloodRules.THUNDERBOLTS_OP_BOUND -> getName().equalsIgnoreCase(bPlayer.getBoundAbilityName());
				case BloodRules.THUNDERBOLTS_OP_READY -> isReady(getRunningTicks());
				case BloodRules.THUNDERBOLTS_OP_FEET -> allowed(player.getLocation());
				case BloodRules.THUNDERBOLTS_OP_EYE -> allowed(eye);
				case BloodRules.THUNDERBOLTS_OP_LOADED -> loadedCatchPath(from, eye);
				case BloodRules.THUNDERBOLTS_OP_VISIBLE -> !blockedLine(from, eye);
				case BloodRules.THUNDERBOLTS_OP_COMMIT -> commit();
				default -> throw new IllegalStateException("Unknown lightning charge check");
			};
			if (!ok) return false;
			if ((checks & 15) == BloodRules.THUNDERBOLTS_OP_COMMIT) return true;
		}
		return false;
	}

	private void progressCharge() {
		long age = getRunningTicks();
		int charge = BloodRules.flash_charge(age, chargeTime, charged, 0, player.isSneaking(), committed);
		if (charge < 0) { remove(); return; }
		charged = charge == 1;
		visual.charge(charged, getCurrentTick());
	}

	private void beginRecovery() {
		if (!BloodRules.thunderbolts_recovery(isStarted(), committed, recoveryStarted)) return;
		recoveryStarted = true;
		bPlayer.addCooldown(this);
	}

	private int frameAction(boolean after, boolean storm) {
		return BloodRules.thunderbolts_frame(after, storm, state == State.START, storm && isRemoved(),
				samples.size(), rods.size(), holds.size(), after && !storm ? tasks.size() : 0);
	}

	private static int[] launchPlan(int kind) {
		int[] launch = new int[4];
		BloodRules.thunderbolts_launch(kind, launch);
		return launch;
	}

	private void launch(final Location eye) {
		state = State.STRIKE;
		origin = eye;
        visualOrigin = DisplayOrigin.body(player);
		if (isRemoved()) return;
		var gate1492 = BloodGate.Lightning_launch_gate2.observe(player.isOnline());
		if (gate1492.probe == 2) gate1492 = gate1492.observe(player.isDead());
		if (gate1492.probe == 3) gate1492 = gate1492.observe(allowed(origin));
		if (gate1492.accept()) {
			remove();
			return;
		}
		destination = selectDestination(origin);
		beginRecovery();
		if (isRemoved()) return;
		origin.getWorld().playSound(origin, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, .6F, 1.6F);
		origin.getWorld().playSound(origin, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, .7F, 1.3F);
		int[] launch = launchPlan(BloodRules.THUNDERBOLTS_OP_HAND);
		queueArc(origin, destination, getCurrentTick() + launch[2], null, launch[1]);
	}

	final void strikeBetween(SurfaceMark first, SurfaceMark second) {
		startMark = first;
		endMark = second;
		state = State.STRIKE;
		origin = first.point().clone();
		destination = second.point().clone();
		if (getConfig().getBoolean("Properties.Fire.PlaySound")) {
			origin.getWorld().playSound(origin, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, .45F, 1.65F);
			origin.getWorld().playSound(destination, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, .6F, 1.4F);
		}
		int[] launch = launchPlan(BloodRules.THUNDERBOLTS_OP_SPAN);
		queueArc(origin, destination, getCurrentTick() + launch[2], null, launch[1]);
	}

	private void touchAnchor(SurfaceMark mark) {
		if (!mark.anchored(this)) return;
		Block block = mark.block();
		boolean wet = Conduction.wet(block, arcOnIce);
		var decision780 = BloodGate.Lightning_touchAnchor_decision1.observe(wet);
		if (decision780.probe == 2) decision780 = decision780.observe(isLightningRod(block));
		boolean rod = decision780.accept();
		var decision781 = BloodGate.Lightning_touchAnchor_decision2.observe(wet);
		if (decision781.probe == 2) decision781 = decision781.observe(rod);
		if (decision781.probe == 3) decision781 = decision781.observe(arcOnCopper);
		if (decision781.probe == 4) decision781 = decision781.observe(isCopper(block));
		boolean copper = decision781.accept();
		Location at = mark.point();
		Vector face = wet || rod || copper ? mark.face().getDirection() : new Vector();
		double[] point = new double[3];
		if (!BloodRules.thunderbolts_anchor(wet, rod, arcOnCopper, copper, at.getX(), at.getY(), at.getZ(),
				face.getX(), face.getY(), face.getZ(), point)) return;
		Location contact = boltPoint(at, point, 0);
		if (contact.getBlock().equals(block)) queueArc(mark.point(), contact, getCurrentTick() + Conduction.Circuit.linkDelay, block, Conduction.Circuit.linkDepth);
	}

	private Location selectDestination(Location start) {
		Vector aim = start.getDirection();
		double[] offsets = new double[512 * 3];
		int count = BloodRules.bolt_trace(false, range, aim.getX(), aim.getY(), aim.getZ(), offsets);
		if (count < 0) throw new IllegalStateException("Lightning aim bounds");
		Location last = start.clone();
		for (int i = 0; i < count; i++) {
			Location next = start.clone().add(offsets[3*i], offsets[3*i+1], offsets[3*i+2]);
			var gate1493 = BloodGate.Lightning_selectDestination_gate1.observe(allowed(next));
			if (gate1493.probe == 2) gate1493 = gate1493.observe(AirShield.blocksAttack(this, next));
			if (gate1493.accept()) break;
			last = next;
			Location target = null;
			double bestDistance = Double.POSITIVE_INFINITY;
			double radius = Conduction.Circuit.targetRadius;
			for (Entity entity : next.getWorld().getNearbyEntities(next, radius, radius, radius)) {
				if (!(entity instanceof LivingEntity living) || !opponent(living)) continue;
				double squared = living.getBoundingBox().getCenter().distanceSquared(next.toVector());
				if (squared < bestDistance) {
					Location position = living.getLocation();
					var gate1494 = BloodGate.Lightning_selectDestination_gate2.observe(allowed(position));
					if (gate1494.probe == 2) gate1494 = gate1494.observe(AirShield.blocksAttack(this, position));
					if (gate1494.accept()) continue;
					target = position;
					bestDistance = squared;
				}
			}
			if (target != null) {
				last = target;
				break;
			}
			var gate1495 = BloodGate.Lightning_selectDestination_gate3.observe(next.getBlock().getType().isSolid());
			if (gate1495.probe == 2) gate1495 = gate1495.observe(next.getBlock().isLiquid());
			if (gate1495.probe == 3) gate1495 = gate1495.observe(isLightningRod(next.getBlock()));
			if (gate1495.accept()) break;
		}
		Block block = last.getBlock();
		Location middle = center(block);
		double[] neighbors = new double[18];
		int faces = BloodRules.thunderbolts_terminal(isCopper(block) || isLightningRod(block),
				middle.getX(), middle.getY(), middle.getZ(), neighbors);
		if (faces < 0) throw new IllegalStateException("Lightning endpoint buffer");
		if (faces == 0) return middle;
		for (int face = 0; face < faces; face++) {
			Location candidate = boltPoint(middle, neighbors, face);
			var gate1496 = BloodGate.Lightning_selectDestination_gate4.observe(allowed(candidate));
			if (gate1496.probe == 2) gate1496 = gate1496.observe(isLightningRod(candidate.getBlock()));
			if (gate1496.probe == 3) gate1496 = gate1496.observe(AirShield.blocksAttack(this, candidate));
			if (gate1496.accept()) return candidate;
		}
		return last;
	}

	private void queueArc(Location from, Location to, long start, Block conductor, int depth) {
		var gate1497 = BloodGate.Lightning_queueArc_gate1.observe(queuedArcs >= MAX_ARCS);
		if (gate1497.probe == 2) gate1497 = gate1497.observe(samples.size() >= MAX_SAMPLES);
		if (gate1497.probe == 3) gate1497 = gate1497.observe(from.getWorld() != to.getWorld());
		if (gate1497.accept()) return;
		Vector delta = to.toVector().subtract(from.toVector());
		double[] fork = new double[9];
		int knots = BloodRules.flash_arc(delta.getX(), delta.getY(), delta.getZ(), startMark != null, cloud != null,
				queuedArcs, depth, subArcChance, range, fork);
		if (knots == 0) return;

		Arc arc = new Arc(from, to);
		if (queuedArcs == 0) mainArc = arc;
		arc.conductor = conductor;
		queuedArcs++;
		// Keep marked paths on the warned line. LightningVisual still draws the jagged strokes.
		ThreadLocalRandom random = ThreadLocalRandom.current();
		double[] points = new double[(knots + 1) * 3];
		points[0] = from.getX();
		points[1] = from.getY();
		points[2] = from.getZ();
		for (int k = 1; k < knots; k++) {
			points[k * 3] = random.nextDouble();
			points[k * 3 + 1] = random.nextDouble();
		}
		points[3 * knots] = to.getX();
		points[3 * knots + 1] = to.getY();
		points[3 * knots + 2] = to.getZ();
		double[] lengths = new double[knots];
		int total = BloodRules.bolt_knots(delta.getX(), delta.getY(), delta.getZ(),
				fork[5], fork[6], fork[7], points, lengths);
		if (total < 0) throw new IllegalStateException("Lightning knot buffer");
		int capacity = Math.min(total, MAX_SAMPLES - samples.size());
		long[] knotTime = new long[knots + 1 + capacity];
		double[] positions = new double[3 * capacity];
		int count = BloodRules.bolt_path(start, points, lengths, knotTime,
				new double[capacity], new int[capacity], positions);
		if (count < 0) throw new IllegalStateException("Lightning sample buffer");
		for (int i = 0; i < count; i++) {
			Location at = boltPoint(from, positions, i);
			samples.add(new Sample(arc, at, knotTime[knots + 1 + i]));
		}
		if (samples.size() < MAX_SAMPLES) samples.add(new Sample(arc, to.clone(), knotTime[knots]));

		double chance = fork[0], branchRange = fork[1];
		double[] branch = new double[5];
		for (int index = 0; index < (int) fork[8] && queuedArcs < MAX_ARCS; index++) {
			if (random.nextDouble() < chance) {
				double angle = Math.toRadians((random.nextDouble() - .5) * maxArcAngle * 2);
				BloodRules.thunderbolts_branch(false, fork[2], fork[3], fork[4], Math.cos(angle), Math.sin(angle),
						random.nextDouble(), branchRange, chance, branch);
				Location joint = index == 0 ? from : index == knots ? to : boltPoint(from, points, index);
				queueArc(joint, joint.clone().add(branch[0], branch[1], branch[2]), knotTime[index], null, depth + 1);
			}
		}
	}

	private static Location boltPoint(Location basis, double[] coordinates, int index) {
		Location at = basis.clone();
		at.setX(coordinates[3 * index]);
		at.setY(coordinates[3 * index + 1]);
		at.setZ(coordinates[3 * index + 2]);
		return at;
	}

	private void progressBolt() {
		long now = getCurrentTick();
		Map<Arc, Integer> strokeEnds = new HashMap<>();
		var frame = List.copyOf(samples);
		if (frame.isEmpty()) return;
		long[] clocks = new long[frame.size()];
		double[] points = new double[frame.size() * 3];
		int[] links = new int[points.length];
		for (int i = 0; i < frame.size(); i++) {
			Sample sample = frame.get(i);
			Location at = sample.at();
			clocks[i] = sample.due();
			links[3*i] = i == 0 || frame.get(i-1).arc() != sample.arc() ? 1 : 0;
			points[3*i] = at.getX();
			points[3*i+1] = at.getY();
			points[3*i+2] = at.getZ();
		}
		int visible = BloodRules.flash_frame(now, VISUAL_FRAMES, points, clocks, links);
		if (visible < 0) throw new IllegalStateException("Lightning frame bounds");
		for (int i = 0; visible > 0 && i < clocks.length; i++) {
			if (isRemoved()) return;
			if (clocks[i] <= 0) continue;
			visible--;
			Sample sample = frame.get(i);
			if (sample.arc().cancelled) continue;
			Location at = sample.at();
			int previous = links[3*i];
			Location previousContact = previous < 0 ? null : frame.get(previous).at();
			var liveBranch473 = BloodGate.Lightning_progressBolt_branch1.observe(allowed(at));
			if (liveBranch473.probe == 2) liveBranch473 = liveBranch473.observe(previousContact == null ? AirShield.blocksAttack(source(), at)
					: AirShield.blocksAttack(source(), previousContact, at));
			if (liveBranch473.accept()) {
				sample.arc().cancel();
				continue;
			}
			int line = links[3*i+1];
			if (line >= 0) {
				drawBolt(frame.get(line).at(), at, now);
				if (isRemoved()) return;
			}
			strokeEnds.put(sample.arc(), i);
			if (clocks[i] >= 2) {
				if (clocks[i] == 3) {
					sample.arc().points.clear();
					arcs.add(sample.arc());
				}
				sample.arc().points.add(at);
				locations.add(at);
				contact(sample, previousContact == null ? at : previousContact, true);
				if (isRemoved()) return;
			}
		}
		strokeEnds.forEach((arc, end) -> {
			int tail = links[3*end+2];
			if (tail >= 0) drawBolt(frame.get(tail).at(), frame.get(end).at(), now);
		});
		if (samples.isEmpty()) return;
		int[] slots = new int[samples.size()];
		for (int i = 0; i < slots.length; i++) slots[i] = samples.get(i).arc().cancelled ? 1 : 0;
		int kept = BloodRules.flash_survivors(clocks, slots);
		for (int i = 0; i < kept; i++) {
			if (slots[i] != i) samples.set(i, samples.get(slots[i]));
		}
		samples.subList(kept, samples.size()).clear();
	}

    private void drawBolt(Location from, Location to, long now) {
        // Only the launch sample touches the caster. The tail and chained arcs stay in the world.
        visual.line(from, to, now, origin != null && from.distanceSquared(origin) < Conduction.Circuit.anchorSquared ? visualOrigin : null);
    }

	boolean intercepted(Location from, Location at) {
		var policy = BloodGate.Lightning_intercepted;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> cloud != null;
		        case 2 -> FireShield.isWithinShield(at, player);
		        case 3 -> cloud.owner.reactAt(at, ElementalPart.ELECTRIC, at.toVector().subtract(from.toVector()));
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	double arcRadius() { return ARC_RADIUS; }

	private void contact(Sample sample, Location from, boolean advancing) {
		Location at = sample.at();
		Block block = at.getBlock();
		if (intercepted(from, at)) {
			sample.arc().cancel();
			return;
		}
		if (cloud == null ? Conduction.redirect(this, at) : Conduction.redirect(cloud.owner, at, cloud.enemy)) {
			for (Sample other : samples) other.arc().cancel();
			return;
		}
		// Only a front that reached its mark may energize the supporting block.
		var liveBranch474 = BloodGate.Lightning_contact_branch1.observe(startMark != null);
		if (liveBranch474.probe == 2) liveBranch474 = liveBranch474.observe(sample.arc() == mainArc);
		if (liveBranch474.accept()) {
			if (at.distanceSquared(origin) < Conduction.Circuit.anchorSquared) touchAnchor(startMark);
			else if (at.distanceSquared(destination) < Conduction.Circuit.anchorSquared) touchAnchor(endMark);
		}
		boolean passable = canTravel(block);
		var decision782 = BloodGate.Lightning_contact_decision1.observe(passable);
		if (decision782.probe == 2) decision782 = decision782.observe(isCopper(block));
		boolean metal = decision782.accept();
		boolean rod = isLightningRod(block);
		var decision783 = BloodGate.Lightning_contact_decision2.observe(passable);
		if (decision783.probe == 2) decision783 = decision783.observe(metal);
		if (decision783.probe == 3) decision783 = decision783.observe(rod);
		boolean blocked = decision783.accept();
		int plan = BloodRules.finalthunderhead_front(passable, metal, rod,
				blocked && selfHitClose ? player.getLocation().distanceSquared(at) : 0, selfHitClose,
				cloud == null && getClass() == Lightning.class, advancing, sample.arc() == mainArc,
				sample.arc().conductor != null, block.equals(sample.arc().conductor));
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.THUNDERBOLTS_OP_BACKLASH -> hitSelf();
				case BloodRules.THUNDERBOLTS_OP_WALL -> {
					var gate1498 = BloodGate.Lightning_contact_gate1.observe(sample.arc() == mainArc);
					if (gate1498.probe == 2) gate1498 = gate1498.observe(sample.arc().cancelled);
					if (gate1498.probe == 3) gate1498 = gate1498.observe(hitWater);
					if (gate1498.probe == 4) gate1498 = gate1498.observe(hitCopper);
					if (gate1498.accept()) {
						if (cloud == null) FireBlast.wallImpact(this, block, from, at);
						else playLightningbendingHitSound(from);
					}
				}
				case BloodRules.THUNDERBOLTS_OP_CANCEL -> sample.arc().cancel();
				case BloodRules.THUNDERBOLTS_OP_POWER -> Conduction.power(this, block, chainLightningRods, rods);
				case BloodRules.THUNDERBOLTS_OP_GROUND -> {
					if (Conduction.grounded(block)) { sample.arc().cancel(); return; }
				}
				case BloodRules.THUNDERBOLTS_OP_CONDUCT -> conduct(block);
				case BloodRules.THUNDERBOLTS_OP_TORRENT -> {
					var gate1499 = BloodGate.Lightning_contact_gate2.observe(at.distanceSquared(origin) > Conduction.Circuit.anchorSquared);
					if (gate1499.probe == 2) gate1499 = gate1499.observe(TeamContact.sample(this, at));
					if (gate1499.accept()) { remove(); return; }
				}
				case BloodRules.THUNDERBOLTS_OP_SPREAD -> {
					var gate1500 = BloodGate.Lightning_contact_gate3.observe(isRemoved());
					if (gate1500.probe == 2) gate1500 = gate1500.observe(spread(sample, block, at));
					if (gate1500.accept()) return;
				}
				case BloodRules.THUNDERBOLTS_OP_BODIES -> {
					if (!strikeBodies(sample, from, at)) return;
				}
				case BloodRules.THUNDERBOLTS_OP_SELF -> {
					var effectGate255 = BloodGate.Lightning_contact_effect1.observe(isRemoved());
					if (effectGate255.probe == 2) effectGate255 = effectGate255.observe(player.getWorld() == castWorld);
					if (effectGate255.accept()) checkConductedSelfHit(at);
				}
				default -> throw new IllegalStateException("Unknown lightning front action");
			}
		}
	}

	private boolean spread(Sample sample, Block block, Location at) {
		var gate1501 = BloodGate.Lightning_spread_gate1.observe(hitWater);
		if (gate1501.probe == 2) gate1501 = gate1501.observe(Conduction.wet(block, arcOnIce));
		if (gate1501.probe == 3) gate1501 = gate1501.observe(visitedWater.add(block));
		if (gate1501.accept()) {
			hitWater = true;
			hitIce |= isIce(block);
			branchThroughWater(at);
		} else {
			var liveBranch475 = BloodGate.Lightning_spread_branch1.observe(arcOnCopper);
			if (liveBranch475.probe == 2) liveBranch475 = liveBranch475.observe(isCopper(block));
			if (liveBranch475.probe == 3) liveBranch475 = liveBranch475.observe(BloodRules.flash_conduction(false, true, sample.arc().conductor != null,
						block.equals(sample.arc().conductor), hitCopper, waterArcs, MAX_ARCS - queuedArcs) < 0);
			if (liveBranch475.accept()) {
			hitCopper = true;
			checkConductedSelfHit(at);
			conduct(block);
			sample.arc().cancel();
			return false;
		}
		}
		return true;
	}

	private boolean strikeBodies(Sample sample, Location from, Location at) {
		// A nearby opponent must touch a rendered arc. Water and body chains create their own arcs.
		for (Entity entity : ProjectileContact.between(source(), from, at, arcRadius())) {
			var decision784 = BloodGate.Lightning_strikeBodies_decision1.observe(isRemoved());
			if (decision784.probe == 2) decision784 = decision784.observe(player.getWorld() != castWorld);
			if (decision784.probe == 3) decision784 = decision784.observe(cloud != null);
			if (decision784.probe == 4) decision784 = decision784.observe(BloodRules.thunderbolts_budget(BloodRules.THUNDERBOLTS_OP_VICTIM, struck.size(), 0));
			if (decision784.accept()) return false;
			if (!(entity instanceof LivingEntity target)) continue;
			var liveBranch476 = BloodGate.Lightning_strikeBodies_branch1.observe(opponent(target));
			if (liveBranch476.probe == 2) liveBranch476 = liveBranch476.observe(affectedEntities.contains(target));
			if (liveBranch476.probe == 3) liveBranch476 = liveBranch476.observe(struck.add(target.getUniqueId()));
			if (liveBranch476.accept()) continue;
			affectedEntities.add(target);
			if (damageTarget(target, BloodRules.thunderbolts_damage(cloud != null, sample.arc() == mainArc, damage))) {
				var effectGate256 = BloodGate.Lightning_strikeBodies_effect1.observe(cloud == null);
				if (effectGate256.probe == 2) effectGate256 = effectGate256.observe(target.isDead());
				if (effectGate256.accept()) transformMobs(target);
				var effectGate257 = BloodGate.Lightning_strikeBodies_effect2.observe(isRemoved());
				if (effectGate257.probe == 2) effectGate257 = effectGate257.observe(target.getWorld() == castWorld);
				if (effectGate257.probe == 3) effectGate257 = effectGate257.observe(allowed(target.getLocation()));
				if (effectGate257.accept()) chainFrom(target);
			}
		}
		return true;
	}

	private void checkConductedSelfHit(Location at) {
		var gate1502 = BloodGate.Lightning_checkConductedSelfHit_gate1.observe(selfHitWater);
		if (gate1502.probe == 2) gate1502 = gate1502.observe(hitIce);
		if (gate1502.probe == 3) gate1502 = gate1502.observe(hitCopper);
		if (gate1502.probe == 4) gate1502 = gate1502.observe(hitWater);
		if (gate1502.accept()) return;
		var decision785 = BloodGate.Lightning_checkConductedSelfHit_decision1.observe(hitIce);
		if (decision785.probe == 2) decision785 = decision785.observe(hitCopper);
		if (decision785.probe == 3) decision785 = decision785.observe(hitWater);
		if (decision785.probe == 4) decision785 = decision785.observe(isWater(player.getLocation().getBlock()));
		boolean immersed = decision785.accept();
		double squared = hitIce || hitCopper || immersed ? player.getLocation().distanceSquared(at) : Double.POSITIVE_INFINITY;
		if (BloodRules.thunderbolts_shock(hitIce, hitCopper, hitWater, immersed, squared)) hitSelf();
	}

	private void hitSelf() {
		if (!struck.add(player.getUniqueId())) return;
		affectedEntities.add(player);
		damageTarget(player, damage);
	}

	private void branchThroughWater(Location hit) {
		int budget = BloodRules.flash_conduction(true, false, false, false, hitCopper, waterArcs, MAX_ARCS - queuedArcs) - 1;
		for (var edge : Conduction.connected(this, hit.getBlock(), arcOnIce, waterArcRange, budget)) {
			visitedWater.add(edge.to());
			queueArc(edge.start(), edge.end(), getCurrentTick() + Conduction.Circuit.linkDelay, null, Conduction.Circuit.linkDepth);
		}
	}

	private void chainFrom(LivingEntity target) {
		if (!BloodRules.thunderbolts_budget(BloodRules.THUNDERBOLTS_OP_CHAIN, bodyChains, maxChainArcs)) return;
		double range = BloodRules.storm_chain(ThreadLocalRandom.current().nextDouble(), chainArcChance, chainRange);
		if (range < 0) return;
		Location hit = target.getLocation();
		var nearby = hit.getWorld().getNearbyEntities(hit, range, range, range);
		var targets = new ArrayList<LivingEntity>();
		double[] positions = new double[nearby.size() * 3];
		int used = 0;
		for (Entity entity : nearby) {
			if (!(entity instanceof LivingEntity living)) continue;
			var liveBranch477 = BloodGate.Lightning_chainFrom_branch1.observe(opponent(living));
			if (liveBranch477.probe == 2) liveBranch477 = liveBranch477.observe(struck.contains(living.getUniqueId()));
			if (liveBranch477.accept()) continue;
			Location point = living.getLocation();
			positions[used++] = point.getX();
			positions[used++] = point.getY();
			positions[used++] = point.getZ();
			targets.add(living);
		}
		if (targets.isEmpty()) return;
		int choice = BloodRules.bolt_chain_target(hit.getX(), hit.getY(), hit.getZ(), range, positions, used);
		LivingEntity next = choice < 0 ? null : targets.get(choice);
		if (next != null) {
			bodyChains++;
			queueArc(target.getBoundingBox().getCenter().toLocation(hit.getWorld()),
					next.getBoundingBox().getCenter().toLocation(hit.getWorld()), getCurrentTick() + Conduction.Circuit.bodyDelay, null, Conduction.Circuit.bodyDepth);
		}
	}

	private void conduct(Block start) {
		var decision786 = BloodGate.Lightning_conduct_decision1.observe(BloodRules.thunderbolts_budget(BloodRules.THUNDERBOLTS_OP_COPPER, visitedConductors.size(), maxCopperArcs));
		if (decision786.probe == 2) decision786 = decision786.observe(visitedConductors.add(start));
		if (decision786.accept()) return;
		state = State.CHAIN;
		Block next = Conduction.next(this, start, visitedConductors, arcOnCopper, arcOnIce, conductivityRange);
		if (next == null) return;
		Location entry = start.getLocation(), exit = next.getLocation();
		double[] points = new double[6];
		BloodRules.thunderbolts_link(entry.getX(), entry.getY(), entry.getZ(), exit.getX(), exit.getY(), exit.getZ(), points);
		queueArc(boltPoint(entry, points, 0), boltPoint(exit, points, 1), getCurrentTick() + Conduction.Circuit.linkDelay, next, Conduction.Circuit.linkDepth);
	}

	private void retireEffects() {
		long now = getCurrentTick();
		Conduction.retire(this, rods, false);
		if (holds.isEmpty()) return;
		long[] expiry = new long[holds.size()];
		for (int i = 0; i < holds.size(); i++) expiry[i] = holds.get(i).expires();
		BloodRules.finalthunderhead_expire(now, expiry);
		int[] cursor = {0};
		holds.removeIf(effect -> {
			LivingEntity target = effect.target();
			var liveBranch478 = BloodGate.Lightning_retireEffects_branch1.observe(expiry[cursor[0]++] == 0);
			if (liveBranch478.probe == 2) liveBranch478 = liveBranch478.observe(target.equals(player));
			if (liveBranch478.probe == 3) liveBranch478 = liveBranch478.observe(opponent(target));
			if (liveBranch478.probe == 4) liveBranch478 = liveBranch478.observe(effect.hold().progress());
			if (liveBranch478.accept()) {
				if (target instanceof Player victim) ChatUtil.sendActionBar(Element.LIGHTNING.getColor() + "* Electrocuted *", victim);
				return false;
			}
			effect.hold().close();
			return true;
		});
	}

	public static void unloadRodPulses(Chunk chunk) {
		LightningRodPulses.unload(chunk);
	}

	private boolean isCopper(Block block) {
		return Conduction.copper(block);
	}

	private boolean isLightningRod(Block block) {
		return Conduction.rod(block);
	}

	private static Location center(Block block) {
		return block.getLocation().add(.5, .5, .5);
	}

	private void transformMobs(LivingEntity entity) {
		var gate1503 = BloodGate.Lightning_transformMobs_gate1.observe(opponent(entity));
		if (gate1503.probe == 2) gate1503 = gate1503.observe(entity.getPersistentDataContainer().getKeys().isEmpty());
		if (gate1503.accept()) return;
		if (entity instanceof Creeper creeper) {
			var liveBranch479 = BloodGate.Lightning_transformMobs_branch1.observe(chargeCreeper);
			if (liveBranch479.probe == 2) liveBranch479 = liveBranch479.observe(creeper.isPowered());
			if (liveBranch479.accept()) {
			CreeperPowerEvent event = new CreeperPowerEvent(creeper, CreeperPowerEvent.PowerCause.SET_ON);
			Bukkit.getPluginManager().callEvent(event);
			var effectGate258 = BloodGate.Lightning_transformMobs_effect1.observe(event.isCancelled());
			if (effectGate258.probe == 2) effectGate258 = effectGate258.observe(opponent(creeper));
			if (effectGate258.accept()) creeper.setPowered(true);
		}
		}
		EntityType kind = transformMobs ? entity.getType() : null;
		int action = BloodRules.thunderbolts_transform(transformMobs, kind == EntityType.MOOSHROOM,
				kind == EntityType.VILLAGER, kind == EntityType.PIG, kind == EntityType.TURTLE);
		switch (action) {
			case BloodRules.THUNDERBOLTS_OP_MUSHROOM -> {
				MushroomCow cow = (MushroomCow) entity;
				cow.setVariant(cow.getVariant() == MushroomCow.Variant.RED ? MushroomCow.Variant.BROWN : MushroomCow.Variant.RED);
			}
			case BloodRules.THUNDERBOLTS_OP_WITCH, BloodRules.THUNDERBOLTS_OP_PIGLIN -> {
				EntityType type = action == BloodRules.THUNDERBOLTS_OP_PIGLIN ? EntityType.ZOMBIFIED_PIGLIN : EntityType.WITCH;
				Entity replacement = entity.getWorld().spawnEntity(entity.getLocation(), type);
				EntityTransformEvent event = new EntityTransformEvent(entity, List.of(replacement),
						EntityTransformEvent.TransformReason.LIGHTNING);
				Bukkit.getPluginManager().callEvent(event);
				var gate1504 = BloodGate.Lightning_transformMobs_gate2.observe(event.isCancelled());
				if (gate1504.probe == 2) gate1504 = gate1504.observe(replacement.isValid());
				if (gate1504.probe == 3) gate1504 = gate1504.observe(opponent(entity));
				if (gate1504.accept()) {
					replacement.remove();
				} else {
					replacement.setCustomName(entity.getCustomName());
					entity.remove();
				}
			}
			case BloodRules.THUNDERBOLTS_OP_BOWL -> {
				entity.getWorld().dropItem(entity.getLocation(), new ItemStack(Material.BOWL, 1));
				entity.setHealth(0);
			}
			default -> { }
		}
	}

	@Override
	public void handleCollision(Collision collision) {
		if (!collision.isRemovingFirst()) return;
		Location at = collision.getLocationFirst();
		if (at == null) {
			remove();
			return;
		}
		if (arcs.isEmpty()) return;
		int[] ends = new int[arcs.size()];
		int size = 0;
		for (Arc arc : arcs) size += arc.points.size();
		double[] points = new double[size * 3];
		int used = 0;
		for (int i = 0; i < arcs.size(); i++) {
			for (Location point : arcs.get(i).points) {
				if (point.getWorld() != at.getWorld()) continue;
				points[used++] = point.getX();
				points[used++] = point.getY();
				points[used++] = point.getZ();
			}
			ends[i] = used;
		}
		if (used == 0) return;
		int hits = BloodRules.bolt_collision(at.getX(), at.getY(), at.getZ(), points, ends);
		if (hits < 0) throw new IllegalStateException("Lightning collision buffer");
		for (int i = 0; hits > 0 && i < ends.length; i++) {
			if (ends[i] == 0) continue;
			arcs.get(i).cancel();
			hits--;
		}
	}

	public void removeWithTasks() {
		remove();
	}

	@Override
	public void remove() {
		int plan = BloodRules.thunderbolts_clear(cloud != null, cloud == null && isRemoved());
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.THUNDERBOLTS_OP_CLOSE -> cloud.close();
				case BloodRules.THUNDERBOLTS_OP_TASKS -> {
					for (BukkitRunnable task : List.copyOf(tasks)) {
						try {
							task.cancel();
						} catch (IllegalStateException ignored) {
							// Addons can attach a task before scheduling it.
						}
					}
					tasks.clear();
				}
				case BloodRules.THUNDERBOLTS_OP_SAMPLES -> {
					samples.clear();
					arcs.clear();
					locations.clear();
				}
				case BloodRules.THUNDERBOLTS_OP_FORGET -> Conduction.forget(player, this);
				case BloodRules.THUNDERBOLTS_OP_EFFECTS -> releaseEffects();
				case BloodRules.THUNDERBOLTS_OP_REMOVE -> super.remove();
				case BloodRules.THUNDERBOLTS_OP_COOLDOWN -> beginRecovery();
				default -> throw new IllegalStateException("Unknown lightning cleanup step");
			}
		}
	}

	private void releaseEffects() {
		Conduction.retire(this, rods, true);
		for (TimedHold hold : holds) hold.hold().close();
		holds.clear();
		visual.close();
	}

	/**
	 * Represents a Lightning Arc Point particle animation. This basically just
	 * holds a location and counts the amount of times that a particle has been
	 * animated.
	 **/
	public class AnimationLocation {
		private Location location;
		private int animationCounter;


		public AnimationLocation(final Location loc, final int animationCounter) {
			this.location = loc;
			this.animationCounter = animationCounter;
		}

		public int getAnimCounter() {
			return this.animationCounter;
		}

		public Location getLocation() {
			return this.location;
		}

		public void setAnimationCounter(final int animationCounter) {
			this.animationCounter = animationCounter;
		}

		public void setLocation(final Location location) {
			this.location = location;
		}
	}

	/**
	 * An Arc represents a Lightning arc for the specific ability. These Arcs
	 * contain a list of Particles that are used to display the entire arc. Arcs
	 * can also generate a list of subarcs that chain off of their own instance.
	 **/
	public class Arc {
        private boolean cancelled;
        private Block conductor;
		private int animationCounter;

		private Vector direction;
		private final ArrayList<Location> points;
		private final ArrayList<AnimationLocation> animationLocations;
		private final ArrayList<LightningParticle> particles;
		private final ArrayList<Arc> subArcs;

		public Arc(final Location startPoint, final Location endPoint) {
			this.points = new ArrayList<>();
			this.points.add(startPoint.clone());
			this.points.add(endPoint.clone());
			this.direction = GeneralMethods.getDirection(startPoint, endPoint);
			this.particles = new ArrayList<>();
			this.subArcs = new ArrayList<>();
			this.animationLocations = new ArrayList<>();
			this.animationCounter = 0;
		}

		/**
		 * Stops this Arc from further animating or doing damage.
		 */
		public void cancel() {
			cancelled = true;
			for (LightningParticle particle : List.copyOf(particles)) particle.cancel();
			for (Arc subArc : subArcs) subArc.cancel();
		}

		/**
		 * Randomly generates subarcs off of this arc.
		 *
		 * @param chance The chance that an arc will be generated for each
		 *            specific point in the arc. Note: if you generate a lot of
		 *            points then chance will need to be lowered.
		 * @param range The length of each subarc.
		 *
		 **/
		public ArrayList<Arc> generateArcs(final double chance, final double range, final double maxArcAngle) {
			final ArrayList<Arc> arcs = new ArrayList<>();

			for (int i = 0; i < this.animationLocations.size(); i++) {
				if (ThreadLocalRandom.current().nextDouble() < chance) {
					final Location loc = this.animationLocations.get(i).getLocation();
					final double angle = (ThreadLocalRandom.current().nextDouble() - 0.5) * maxArcAngle * 2;
					final Vector dir = GeneralMethods.rotateXZ(this.direction.clone(), angle);
					double[] branch = new double[5];
					BloodRules.thunderbolts_branch(true, dir.getX(), dir.getY(), dir.getZ(), 1, 0,
							ThreadLocalRandom.current().nextDouble(), range, chance, branch);
					final Location loc2 = loc.clone().add(branch[0], branch[1], branch[2]);
					final Arc arc = new Arc(loc, loc2);

					this.subArcs.add(arc);
					arc.setAnimationCounter(this.animationLocations.get(i).getAnimCounter());
					arc.generatePoints(POINT_GENERATION);
					arcs.add(arc);
					arcs.addAll(arc.generateArcs(branch[3], branch[4], maxArcAngle));
				}
			}
			return arcs;
		}

		/**
		 * Runs an arc generation algorithm by first creating two points, the
		 * starting point and the ending point. Next, it creates a point in the
		 * middle that has an offset relative to the beginning and end points.
		 * Now that the arc is split into 3 points, we continue this processes
		 * by generating middle points in the two halfs of this arc. This
		 * process continues the amount of times specified.
		 *
		 * @param times The amount of times that the arc will be split in half
		 *            causes O(n^2) complexity
		 **/
		public void generatePoints(final int times) {
			var random = ThreadLocalRandom.current();
			for (int pass = 0; pass < times && points.size() > 1; pass++) {
				int count = points.size() - 1;
				double[] angles = new double[count];
				double[] segments = new double[count * 7];
				for (int i = 0; i < count; i++) {
					Location a = points.get(i), b = points.get(i + 1);
					int p = 7 * i;
					segments[p] = a.getX();
					segments[p+1] = a.getY();
					segments[p+2] = a.getZ();
					if (a.getWorld().equals(b.getWorld())) segments[p+3] = a.distance(b);
					angles[i] = random.nextDouble();
					segments[p+6] = random.nextDouble();
				}
				BloodRules.flash_angles(Lightning.this.maxArcAngle, angles);
				for (int i = 0; i < count; i++) {
					double angle = Math.toRadians(angles[i]);
					segments[7*i+4] = Math.cos(angle);
					segments[7*i+5] = Math.sin(angle);
				}
				BloodRules.flash_midpoints(direction.getX(), direction.getY(), direction.getZ(), segments);
				var expanded = new ArrayList<Location>(count * 2 + 1);
				for (int i = 0; i < count; i++) {
					Location a = points.get(i);
					expanded.add(a);
					Location middle = a.clone();
					middle.setX(segments[7*i]);
					middle.setY(segments[7*i+1]);
					middle.setZ(segments[7*i+2]);
					expanded.add(middle);
				}
				expanded.add(points.getLast());
				points.clear();
				points.addAll(expanded);
			}
			for (int i = 0; i < this.points.size(); i++) {
				this.animationLocations.add(new AnimationLocation(this.points.get(i), this.animationCounter));
				this.animationCounter++;
			}
		}

		public int getAnimationCounter() {
			return this.animationCounter;
		}

		public void setAnimationCounter(final int animationCounter) {
			this.animationCounter = animationCounter;
		}

		public Vector getDirection() {
			return this.direction;
		}

		public void setDirection(final Vector direction) {
			this.direction = direction;
		}

		public ArrayList<Location> getPoints() {
			return this.points;
		}

		public ArrayList<AnimationLocation> getAnimationLocations() {
			return this.animationLocations;
		}

		public ArrayList<LightningParticle> getParticles() {
			return this.particles;
		}

		public ArrayList<Arc> getSubArcs() {
			return this.subArcs;
		}

	}

	/**
	 * A Runnable Particle that continuously displays itself until it reaches a
	 * certain time limit.
	 *
	 * These LightningParticles do the actual checking for player collision and
	 * handle damaging any entities. These Runnables also check to see if they
	 * reach water, in which case they will generate subarcs to branch out.
	 **/
	public class LightningParticle extends BukkitRunnable {
		private boolean selfHitWater;
		private int count = 0;
		private int waterArcs;
		private Arc arc;
		private Location location;

		public LightningParticle(final Arc arc, final Location location, final boolean selfHitWater, final int waterArcs) {
			this.arc = arc;
			this.location = location;
			this.selfHitWater = selfHitWater;
			this.waterArcs = waterArcs;
			arc.particles.add(this);
		}

		/** Cancels this Runnable **/
		@Override
		public void cancel() {
			try {
				super.cancel();
			} catch (IllegalStateException ignored) {
				// A legacy particle can be cancelled before it is scheduled.
			}
			arc.particles.remove(this);
			Lightning.this.tasks.remove(this);
		}

		@Override
		public void run() {
			int action = BloodRules.thunderbolts_particle(!isRemoved() && !arc.cancelled && allowed(location), count, VISUAL_FRAMES);
			if (action == 0) { cancel(); return; }
			count++;
			if (action == 2) contact(new Sample(arc, location, getCurrentTick()), location, false);
			playLightningbendingParticle(location, 0F, 0F, 0F);
		}

		public boolean isSelfHitWater() {
			return this.selfHitWater;
		}

		public void setSelfHitWater(final boolean selfHitWater) {
			this.selfHitWater = selfHitWater;
		}

		public int getCount() {
			return this.count;
		}

		public void setCount(final int count) {
			this.count = count;
		}

		public int getWaterArcs() {
			return this.waterArcs;
		}

		public void setWaterArcs(final int waterArcs) {
			this.waterArcs = waterArcs;
		}

		public Arc getArc() {
			return this.arc;
		}

		public void setArc(final Arc arc) {
			this.arc = arc;
		}

		public Location getLocation() {
			return this.location;
		}

		public void setLocation(final Location location) {
			this.location = location;
		}
	}

	@Override
	public String getName() {
		return "Lightning";
	}

	@Override
	public Location getLocation() {
		return origin != null ? origin : player == null ? null : player.getLocation();
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Lightning.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Lightning.isHarmlessAbility;
	}

	@Override
	public boolean isCollidable() {
		var policy = BloodGate.Lightning_isCollidable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> locations != null;
		        case 2 -> locations.isEmpty();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override
	public List<Location> getLocations() {
		return this.locations;
	}

	public boolean isCharged() {
		return this.charged;
	}

	public void setCharged(final boolean charged) {
		this.charged = charged;
	}

	public boolean isHitWater() {
		return this.hitWater;
	}

	public void setHitWater(final boolean hitWater) {
		this.hitWater = hitWater;
	}

	public boolean isHitIce() {
		return this.hitIce;
	}

	public void setHitIce(final boolean hitIce) {
		this.hitIce = hitIce;
	}
	
	public boolean isHitCopper() {
		return this.hitCopper;
	}
	
	public void setHitCopper(final boolean hitCopper) {
		this.hitCopper = hitCopper;
	}
	
	public boolean isTransformMobs() {
		return this.transformMobs;
	}
	
	public void setTransformMobs(final boolean transformMobs) {
		this.transformMobs = transformMobs;
	}
	
	public boolean isChargeCreeper() {
		return this.chargeCreeper;
	}
	
	public void setChargeCreeper(final boolean chargeCreeper) {
		this.chargeCreeper = chargeCreeper;
	}
	
	public boolean isChainLightningRods() {
		return this.chainLightningRods;
	}
	
	public void setChainLightningRods(final boolean chainLightningRods) {
		this.chainLightningRods = chainLightningRods;
	}

	public boolean isSelfHitWater() {
		return this.selfHitWater;
	}

	public void setSelfHitWater(final boolean selfHitWater) {
		this.selfHitWater = selfHitWater;
	}

	public boolean isSelfHitClose() {
		return this.selfHitClose;
	}

	public void setSelfHitClose(final boolean selfHitClose) {
		this.selfHitClose = selfHitClose;
	}

	public boolean isArcOnIce() {
		return this.arcOnIce;
	}

	public void setArcOnIce(final boolean arcOnIce) {
		this.arcOnIce = arcOnIce;
	}
	
	public boolean isArcOnCopper() {
		return this.arcOnCopper;
	}
	
	public void setArcOnCopper(final boolean arcOnCopper) {
		this.arcOnCopper = arcOnCopper;
	}

	public int getWaterArcs() {
		return this.waterArcs;
	}

	public void setWaterArcs(final int waterArcs) {
		this.waterArcs = waterArcs;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getChargeTime() {
		return this.chargeTime;
	}

	public void setChargeTime(final double chargeTime) {
		this.chargeTime = chargeTime;
	}

	public double getSubArcChance() {
		return this.subArcChance;
	}

	public void setSubArcChance(final double subArcChance) {
		this.subArcChance = subArcChance;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getMaxChainArcs() {
		return this.maxChainArcs;
	}

	public void setMaxChainArcs(final double maxChainArcs) {
		this.maxChainArcs = maxChainArcs;
	}

	public double getChainRange() {
		return this.chainRange;
	}

	public void setChainRange(final double chainRange) {
		this.chainRange = chainRange;
	}

	public double getWaterArcRange() {
		return this.waterArcRange;
	}

	public void setWaterArcRange(final double waterArcRange) {
		this.waterArcRange = waterArcRange;
	}

	public double getChainArcChance() {
		return this.chainArcChance;
	}

	public void setChainArcChance(final double chainArcChance) {
		this.chainArcChance = chainArcChance;
	}

	public double getStunChance() {
		return this.stunChance;
	}

	public void setStunChance(final double stunChance) {
		this.stunChance = stunChance;
	}

	public double getStunDuration() {
		return this.stunDuration;
	}

	public void setStunDuration(final double stunDuration) {
		this.stunDuration = stunDuration;
	}

	public double getMaxArcAngle() {
		return this.maxArcAngle;
	}

	public void setMaxArcAngle(final double maxArcAngle) {
		this.maxArcAngle = maxArcAngle;
	}

	public double getParticleRotation() {
		return visual.rotation();
	}

	public void setParticleRotation(final double particleRotation) {
		visual.rotation(particleRotation);
	}

	public State getState() {
		return this.state;
	}

	public void setState(final State state) {
		this.state = state;
	}

	public Location getOrigin() {
		return origin != null ? origin : player == null ? null : player.getLocation();
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Location getDestination() {
		return this.destination;
	}

	public void setDestination(final Location destination) {
		this.destination = destination;
	}

	public static int getPointGeneration() {
		return POINT_GENERATION;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public ArrayList<Arc> getArcs() {
		return this.arcs;
	}

	public ArrayList<BukkitRunnable> getTasks() {
		return this.tasks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
