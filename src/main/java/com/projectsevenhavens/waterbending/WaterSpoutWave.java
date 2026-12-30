package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.combo.IceWave;

import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public class WaterSpoutWave extends WaterAbility {

	public enum AbilityType {
		CLICK, SHIFT, RELEASE
	}

	public enum AnimateState {
		RISE, TOWARD_PLAYER, CIRCLE, SHRINK
	}

	private static final Map<Block, TempBlock> FROZEN_BLOCKS = new ConcurrentHashMap<>();
	private static final int ICE_FORMATION_TICKS = BloodTuning.Constant_WaterSpoutWave_ICE_FORMATION_TICKS;

	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double radius;
	private boolean charging;
	private boolean missingSource, shortSupply;
	private IceWave iceOwner;
	private record Frozen(TempBlock layer, boolean sphere) {}
	private final Map<Block, Frozen> frozen = new LinkedHashMap<>();
	private final java.util.Set<Block> pendingIceTrail = new java.util.HashSet<>();
	private record IceFootprint(Block center, double radius, long deadline) {}
	private final Map<LivingEntity, IceFootprint> pendingIceSpheres = new LinkedHashMap<>();
	private boolean iceOnly;
	private boolean moving;
	private boolean plant;
	private boolean collidable;
	private boolean revertIceSphere;
	private int progressCounter;
	private long lastProgressTick = Long.MIN_VALUE;
	private long time;
	private long chargeTick;
	private final long[] chargeWindow = new long[2];
	private final double[] contraction = new double[1];
	private int preparedSlot;
	private World castWorld;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private long revertSphereTime;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	@Attribute(Attribute.SPEED) @DayNightFactor(factor = 1.35F)
	private double speed;
	@Attribute(Attribute.CHARGE_DURATION) @DayNightFactor(invert = true)
	private double chargeTime;
	@Attribute("Flight" + Attribute.DURATION) @DayNightFactor
	private double flightDuration;
	@Attribute("Wave" + Attribute.RADIUS)
	private double waveRadius;
	@Attribute("IceSphere" + Attribute.RADIUS) @DayNightFactor
	private double iceSphereRadius;
	@Attribute("Thaw" + Attribute.RADIUS)
	private double thawRadius;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	private double animationSpeed;
	private long trailRevertTime;
	private AbilityType type;
	private int rideTicks;
	private final int[] trailCells = new int[7 * 7 * 7 * 3];
	private AnimateState animation;
	private Block sourceBlock;
	private WaterSourceVolume.Selection selected;
	private Vector direction;
	private Location origin;
	private Location location;
	private ArrayList<Entity> affectedEntities;
	private ArrayList<BukkitRunnable> tasks;
	private ConcurrentHashMap<Block, TempBlock> affectedBlocks;

	public WaterSpoutWave(final Player player, final AbilityType type) {
		super(player);

		this.charging = false;
		this.iceOnly = false;
		this.collidable = false;
		this.plant = getConfig().getBoolean("Abilities.Water.WaterSpout.Wave.AllowPlantSource");
		double ringSize = getConfig().getDouble("Abilities.Water.WaterSpout.Wave.Radius");
		double rideSize = getConfig().getDouble("Abilities.Water.WaterSpout.Wave.WaveRadius");
		this.thawRadius = getConfig().getDouble("Abilities.Water.IceWave.ThawRadius");
		double rate = getConfig().getDouble("Abilities.Water.WaterSpout.Wave.AnimationSpeed");
		double[] settings = {ringSize, rideSize, rate};
		BloodRules.gales_config(settings);
		this.radius = settings[0];
		this.waveRadius = settings[1];
		this.animationSpeed = settings[2];
		this.selectRange = getConfig().getDouble("Abilities.Water.WaterSpout.Wave.SelectRange");
		this.speed = getConfig().getDouble("Abilities.Water.WaterSpout.Wave.Speed");
		this.damage = getConfig().getDouble("Abilities.Water.IceWave.Damage");
		this.chargeTime = getConfig().getLong("Abilities.Water.WaterSpout.Wave.ChargeTime");
		this.flightDuration = getConfig().getLong("Abilities.Water.WaterSpout.Wave.FlightDuration");
		this.cooldown = getConfig().getLong("Abilities.Water.WaterSpout.Wave.Cooldown");
		this.revertSphereTime = getConfig().getLong("Abilities.Water.IceWave.RevertSphereTime");
		this.revertIceSphere = getConfig().getBoolean("Abilities.Water.IceWave.RevertSphere");
		this.iceSphereRadius = getConfig().getDouble("Abilities.Water.IceWave.IceSphereRadius");
		this.trailRevertTime = getConfig().getLong("Abilities.Water.WaterSpout.Wave.TrailRevertTime");
		this.affectedBlocks = new ConcurrentHashMap<>();
		this.affectedEntities = new ArrayList<>();
		this.tasks = new ArrayList<>();

		if (this.bPlayer == null) return;
		for (long plan = BloodRules.gales_launch(type == AbilityType.CLICK); plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.GALES_OP_BEND -> { if (!bPlayer.canBend(this)) return; }
				case BloodRules.GALES_OP_READY -> { if (bPlayer.isOnCooldown("WaterSpoutWave")) return; }
				case BloodRules.GALES_OP_PREPARE -> {
					this.time = System.currentTimeMillis();
					this.type = type;
					this.castWorld = player.getWorld();
					this.preparedSlot = player.getInventory().getHeldItemSlot() + 1;
				}
				case BloodRules.GALES_OP_CONFLICT -> {
					if (CoreAbility.getAbility(player, WaterSpoutWave.class) != null) {
						WaterSpoutWave wave = CoreAbility.getAbility(player, WaterSpoutWave.class);
						if (BloodRules.gales_busy(wave.type == null ? -1 : wave.type.ordinal())) {
							remove();
							return;
						}
					}
				}
				case BloodRules.GALES_OP_START -> start(false);
				case BloodRules.GALES_OP_IMMEDIATE -> { var liveBranch838 = BloodGate.WaterSpoutWave_open_branch1.observe(isStarted());
				if (liveBranch838.probe == 2) liveBranch838 = liveBranch838.observe(isRemoved());
				if (liveBranch838.accept()) progress(); }
				default -> throw new IllegalStateException("Unknown wave launch action");
			}
		}
	}

	@Override
	public void progress() {
		// The click constructor selects immediately and may also start a held pull.
		// The normal tick dispatcher must not advance that first frame a second time.
		if (!BloodRules.gales_frame(lastProgressTick, getCurrentTick())) return;
		lastProgressTick = getCurrentTick();
		this.progressCounter++;
		boolean valid = ownsWave();
		int action = BloodRules.spout_stage(0, valid, -1, -1, charging, false, valid && !charging ? getRunningTicks() : 0);
		while (action != 0) {
			switch (action) {
				case BloodRules.SPOUT_OP_CLEAR -> {
					if (CoreAbility.hasAbility(player, WaterSpout.class)) {
						CoreAbility.getAbility(player, WaterSpout.class).remove();
					}
					action = waveStage(action, true);
				}
				case BloodRules.SPOUT_OP_SELECT -> {
					if (!selectSource()) return;
					boolean supplied = WaterSourceVolume.canDraw(this, sourceBlock, WaterSourceVolume.LARGE_DRAW_UNITS);
					action = BloodRules.spout_stage(action, supplied, -1, -1, charging, player.isSneaking(), getRunningTicks());
				}
				case BloodRules.SPOUT_OP_SHORT -> {
					shortSupply = true;
					remove();
					return;
				}
				case BloodRules.SPOUT_OP_FOCUS -> {
					playFocusWaterEffect(player, selected);
					return;
				}
				case BloodRules.SPOUT_OP_HOLD -> {
					// Claim the click first so a blocked pull cannot charge for a column.
					setType(AbilityType.SHIFT);
					return;
				}
				case BloodRules.SPOUT_OP_PULL -> {
					setType(AbilityType.SHIFT);
					action = waveStage(action, true);
				}
				case BloodRules.SPOUT_OP_GATHER -> {
					removeOldType(player, AbilityType.CLICK);
					var gate2635 = BloodGate.WaterSpoutWave_progress_gate1.observe(charging);
					if (gate2635.probe == 2) gate2635 = gate2635.observe(advanceGathering());
					if (gate2635.accept()) return;
					action = waveStage(action, !isRemoved());
				}
				case BloodRules.SPOUT_OP_RING -> {
					drawCircle(120, 5);
					action = waveStage(action, !isRemoved());
				}
				case BloodRules.SPOUT_OP_GLOW -> {
					boolean ready = chargeReady();
					var particle = isIceWave() ? org.bukkit.Particle.SNOWFLAKE : org.bukkit.Particle.SPLASH;
					ChargeParticles.gather(player.getLocation().add(0, .85, 0), chargeWindow[0], chargeWindow[1], ready,
							6, at -> at.getWorld().spawnParticle(particle, at, 1, 0, 0, 0, 0));
					return;
				}
				case BloodRules.SPOUT_OP_CONTRACT -> { contractRing(); return; }
				case BloodRules.SPOUT_OP_RIDE -> { advanceRide(); return; }
				case BloodRules.SPOUT_OP_END -> { if (!isRemoved()) remove(); return; }
				default -> throw new IllegalStateException("Unknown wave action " + action);
			}
		}
	}

	private boolean selectSource() {
		if (checkSource(BloodRules.gales_source(origin == null))) return true;
		remove();
		return false;
	}

	private boolean validSelection() {
		return checkSource(BloodRules.gales_source(false));
	}

	private boolean checkSource(long plan) {
		Block above = null;
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.GALES_OP_REPLACE -> removeOldType(player, AbilityType.CLICK);
				case BloodRules.GALES_OP_LOOKUP -> {
					sourceBlock = com.projectsevenhavens.util.BlockSource.recentWater(player, selectRange, plant);
					sourceBlock = WaterSourceVolume.followUp(this, sourceBlock, selectRange, WaterSourceVolume.LARGE_DRAW_UNITS,
							cell -> (iceOnly ? isIcebendable(cell) || isSnow(cell) : plant || !isPlantSource(cell.getType()))
									&& cell.getY() + 1 < cell.getWorld().getMaxHeight()
									&& (cell.getRelative(BlockFace.UP).isPassable() || isWaterbendable(cell.getRelative(BlockFace.UP))));
					if (sourceBlock == null) {
						missingSource = BloodRules.gales_plant_miss(plant, iceOnly);
						return false;
					}
				}
				case BloodRules.GALES_OP_LOADED -> {
					above = sourceBlock.getRelative(BlockFace.UP);
					if (!loaded(sourceBlock.getLocation()) || !loaded(above.getLocation())) return false;
				}
				case BloodRules.GALES_OP_OPEN -> { var liveBranch839 = BloodGate.WaterSpoutWave_checkSource_branch1.observe(above.isPassable());
				if (liveBranch839.probe == 2) liveBranch839 = liveBranch839.observe(isWaterbendable(above));
				if (liveBranch839.accept()) return false; }
				case BloodRules.GALES_OP_CAPTURE -> {
					origin = sourceBlock.getLocation();
					selected = WaterSourceVolume.Selection.capture(sourceBlock);
				}
				case BloodRules.GALES_OP_SOURCE -> { if (!isSource(player, sourceBlock)) return false; }
				case BloodRules.GALES_OP_BUILD -> { if (GeneralMethods.isRegionProtectedFromBuild(this, origin)) return false; }
				case BloodRules.GALES_OP_COLD -> { var liveBranch840 = BloodGate.WaterSpoutWave_checkSource_branch2.observe(iceOnly);
				if (liveBranch840.probe == 2) liveBranch840 = liveBranch840.observe(isIcebendable(sourceBlock));
				if (liveBranch840.probe == 3) liveBranch840 = liveBranch840.observe(isSnow(sourceBlock));
				if (liveBranch840.accept()) return false; }
				case BloodRules.GALES_OP_MATCH -> { var liveBranch841 = BloodGate.WaterSpoutWave_checkSource_branch3.observe(origin == null);
				if (liveBranch841.probe == 2) liveBranch841 = liveBranch841.observe(loaded(origin));
				if (liveBranch841.probe == 3) liveBranch841 = liveBranch841.observe(selected == null);
				if (liveBranch841.probe == 4) liveBranch841 = liveBranch841.observe(selected.matches(sourceBlock));
				if (liveBranch841.accept()) return false; }
				case BloodRules.GALES_OP_REACH -> { if (!BloodRules.found_within(player.getLocation().distanceSquared(origin), selectRange, true)) return false; }
				case BloodRules.GALES_OP_PLANT -> { var liveBranch842 = BloodGate.WaterSpoutWave_checkSource_branch4.observe(plant);
				if (liveBranch842.probe == 2) liveBranch842 = liveBranch842.observe(isPlantSource(sourceBlock.getType()));
				if (liveBranch842.accept()) return false; }
				default -> throw new IllegalStateException("Unknown wave source action");
			}
		}
		return true;
	}

	private void contractRing() {
		contraction[0] = radius;
		int firstTick = BloodRules.surge_shrink(isIceWave(), Math.round(flightDuration / 50.0), contraction);
		radius = contraction[0];
		this.drawCircle(360, 15);

		if (firstTick >= 0) {
			this.revertBlocks();
			this.time = System.currentTimeMillis();
			this.animation = null;
			this.rideTicks = firstTick;
		}
	}

	private void advanceRide() {
		this.moving = true;
		this.collidable = true;
		Vector look = GeneralMethods.getBendingEye(player).getDirection();
		double[] ride = new double[4];
		if (!BloodRules.spout_ride_frame(rideTicks, Math.round(flightDuration / 50.0), player.isSneaking(),
				speed, isIceWave(),
				look.getX(), look.getY(), look.getZ(), ride)) {
			this.remove();
			return;
		}
		rideTicks = (int) ride[3];
		Vector velocity = new Vector(ride[0], ride[1], ride[2]);
		if (!allowedRideMotion(velocity) || !GeneralMethods.tryDirectMotion(this, player, velocity,
				(target, motion) -> target == player && allowedRideMotion(motion))) {
			if (!isRemoved()) remove();
			return;
		}
		var gate2636 = BloodGate.WaterSpoutWave_isIceWave_gate1.observe(isRemoved());
		if (gate2636.probe == 2) gate2636 = gate2636.observe(player.getWorld() != castWorld);
		if (gate2636.accept()) return;
		player.setFallDistance(0f);
		final Location feet = player.getLocation();
		double[] angles = new double[20];
		int count = BloodRules.spout_arcs(true, progressCounter, rideTicks, false, Math.PI, angles);
		if (count > 0) {
			final org.bukkit.Particle particle = isIceWave() ? org.bukkit.Particle.SNOWFLAKE : org.bukkit.Particle.SPLASH;
			double frameRadius = waveRadius;
			double[] points = arcOffsets(angles, count, true, frameRadius);
			for (int i = 0; i < points.length; i += 3) {
				if (Double.doubleToRawLongBits(waveRadius) != Double.doubleToRawLongBits(frameRadius)) {
					frameRadius = waveRadius;
					points = arcOffsets(angles, count, true, frameRadius);
				}
				feet.getWorld().spawnParticle(particle, feet.getX() + points[i],
						feet.getY() + points[i + 1], feet.getZ() + points[i + 2], 1, .02, .02, .02, 0);
			}
		}
		placeRideTrail(feet.clone().subtract(0, 1, 0));
		var gate2637 = BloodGate.WaterSpoutWave_isIceWave_gate2.observe(isRemoved());
		if (gate2637.probe == 2) gate2637 = gate2637.observe(player.getWorld() != castWorld);
		if (gate2637.accept()) return;

		final IceWave owner = iceOwner;
		var liveBranch843 = BloodGate.WaterSpoutWave_advanceRide_branch1.observe(owner != null);
		if (liveBranch843.probe == 2) liveBranch843 = liveBranch843.observe(owner.ownsRide(this));
		if (liveBranch843.accept()) {
			double[] bounds = new double[1];
			if (!BloodRules.spout_wake(owner.getRunningTicks(), waveRadius, bounds)) return;
			final Location wake = feet.clone().add(0, -1, 0);
			for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(owner, wake, bounds[0])) {
				if (entity instanceof LivingEntity living) {
					var liveBranch844 = BloodGate.WaterSpoutWave_advanceRide_branch2.observe(iceTarget(owner, living));
					if (liveBranch844.probe == 2) liveBranch844 = liveBranch844.observe(this.affectedEntities.contains(entity));
					if (liveBranch844.probe == 3) liveBranch844 = liveBranch844.observe(BloodRules.spout_hit(living.getLocation().distanceSquared(wake), waveRadius,
								affectedEntities.size(), iceSphereRadius, bounds));
					if (liveBranch844.accept()) {
					var gate2638 = BloodGate.WaterSpoutWave_isIceWave_gate3.observe(iceOwner != owner);
					if (gate2638.probe == 2) gate2638 = gate2638.observe(owner.ownsRide(this));
					if (gate2638.accept()) return;
					// Damage callbacks can move the victim or end the ride. Pin the contact first.
					final Block contact = living.getLocation().getBlock();
					final double radius = bounds[0];
					// Reserve during the damage callbacks; only a confirmed hit keeps its slot.
					this.affectedEntities.add(entity);
					boolean confirmed = false;
					try {
						confirmed = DamageHandler.damageEntityConfirmed(living, this.damage, owner);
					} finally {
						var effectGate501 = BloodGate.WaterSpoutWave_isIceWave_effect1.observe(confirmed);
						if (effectGate501.probe == 2) effectGate501 = effectGate501.observe(iceOwner == owner);
						if (effectGate501.accept()) this.affectedEntities.remove(entity);
					}
					var gate2639 = BloodGate.WaterSpoutWave_isIceWave_gate4.observe(iceOwner != owner);
					if (gate2639.probe == 2) gate2639 = gate2639.observe(owner.ownsIce(this));
					if (gate2639.accept()) return;
					var gate2640 = BloodGate.WaterSpoutWave_isIceWave_gate5.observe(confirmed);
					if (gate2640.probe == 2) gate2640 = gate2640.observe(Double.isFinite(radius));
					if (gate2640.probe == 3) gate2640 = gate2640.observe(iceTarget(owner, living));
					if (gate2640.accept()) {
						var footprint = new IceFootprint(contact, radius, BloodRules.gales_deadline(getCurrentTick(), ICE_FORMATION_TICKS));
						pendingIceSpheres.put(living, footprint);
						markIceFootprint(footprint);
					}
					if (isRemoved()) return;
				}
				}
			}
		}
	}

    @Override
    public boolean consumesSustainedStamina() { return BloodGate.WaterSpoutWave_consumesSustainedStamina.observe(charging).accept();
    }

	private int waveStage(int after, boolean valid) {
		var decision1262 = BloodGate.WaterSpoutWave_waveStage_decision1.observe(after == BloodRules.SPOUT_OP_CLEAR);
		if (decision1262.probe == 2) decision1262 = decision1262.observe(after == BloodRules.SPOUT_OP_PULL);
		boolean readInput = decision1262.accept();
		return BloodRules.spout_stage(after, valid, type == null ? -1 : type.ordinal(),
				animation == null ? -1 : animation.ordinal(), charging,
				readInput && type == AbilityType.SHIFT && player.isSneaking(), 0);
	}

	private boolean allowedRideMotion(final Vector motion) {
		final double lengthSquared = motion.lengthSquared();
		boolean valid = BloodRules.spout_ride_valid(lengthSquared, type == AbilityType.RELEASE, animation == AnimateState.SHRINK);
		double[] limits = new double[3];
		long plan = BloodRules.gales_motion(valid, limits);
		if (plan == 0) return false;
		Location feet = null, eyes = null, destination = null;
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.GALES_OP_CHECK_ACTIVE -> { if (isRemoved()) return false; }
				case BloodRules.GALES_OP_CHECK_PLAYER -> { var liveBranch845 = BloodGate.WaterSpoutWave_allowedRideMotion_branch1.observe(player.isOnline());
				if (liveBranch845.probe == 2) liveBranch845 = liveBranch845.observe(player.isDead());
				if (liveBranch845.accept()) return false; }
				case BloodRules.GALES_OP_CHECK_WORLD -> { if (player.getWorld() != castWorld) return false; }
				case BloodRules.GALES_OP_AIM -> {
					feet = player.getLocation();
					eyes = player.getEyeLocation();
					destination = feet.clone().add(motion);
				}
				case BloodRules.GALES_OP_DESTINATION -> { if (!loaded(eyes) || !loaded(destination)) return false; }
				case BloodRules.GALES_OP_PERMISSION_TO_MOVE -> { if (RegionProtection.isRegionProtected(this, destination)) return false; }
				case BloodRules.GALES_OP_EYES -> { if (!WaterSpout.clearTravelPath(eyes, motion, limits[0])) return false; }
				case BloodRules.GALES_OP_FEET -> { if (!WaterSpout.clearTravelPath(feet.clone().add(0, limits[1], 0), motion, limits[2])) return false; }
				default -> throw new IllegalStateException("Unknown wave movement action");
			}
		}
		return true;
	}

	private void placeRideTrail(final Location center) {
		long[] delay = new long[1];
		long frame = BloodRules.gales_trail(waveRadius, iceOwner != null, delay);
		var gate2641 = BloodGate.WaterSpoutWave_placeRideTrail_gate1.observe(frame == 0);
		if (gate2641.probe == 2) gate2641 = gate2641.observe(center.getWorld() != castWorld);
		if (gate2641.accept()) return;
		final IceWave owner = iceOwner;
		int size = BloodRules.torrent_trail(center.getBlockX(), center.getBlockY(), center.getBlockZ(),
				castWorld.getMinHeight(), castWorld.getMaxHeight(), waveRadius, owner != null, trailCells);
		cells: for (int i = 0; i < size; i += 3) {
			int x = trailCells[i], y = trailCells[i + 1], z = trailCells[i + 2];
			var gate2642 = BloodGate.WaterSpoutWave_placeRideTrail_gate2.observe(isRemoved());
			if (gate2642.probe == 2) gate2642 = gate2642.observe(player.getWorld() != castWorld);
			if (gate2642.accept()) return;
			final Location point = new Location(castWorld, x, y, z);
			if (!loaded(point)) continue;
			final Block block = point.getBlock();
			for (long plan = frame; plan != 0; plan >>>= 4) {
				switch ((int) (plan & 15)) {
					case BloodRules.GALES_OP_EMPTY -> { if (!ElementalAbility.isAir(block.getType())) continue cells; }
					case BloodRules.GALES_OP_QUENCH -> { var liveBranch846 = BloodGate.WaterSpoutWave_placeRideTrail_branch1.observe(ElementalAbility.isAir(block.getType()));
					if (liveBranch846.probe == 2) liveBranch846 = liveBranch846.observe(isFire(block));
					if (liveBranch846.accept()) continue cells; }
					case BloodRules.GALES_OP_PERMITTED -> {
						var gate2643 = BloodGate.WaterSpoutWave_placeRideTrail_gate3.observe(RegionProtection.isRegionProtected(this, point));
						if (gate2643.probe == 2) gate2643 = gate2643.observe(isRemoved());
						if (gate2643.probe == 3) gate2643 = gate2643.observe(player.getWorld() != castWorld);
						if (gate2643.probe == 4) gate2643 = gate2643.observe(loaded(point));
						if (gate2643.accept()) continue cells;
					}
					case BloodRules.GALES_OP_WATCH -> { var liveBranch847 = BloodGate.WaterSpoutWave_placeRideTrail_branch2.observe(owner != iceOwner);
					if (liveBranch847.probe == 2) liveBranch847 = liveBranch847.observe(owner != null);
					if (liveBranch847.probe == 3) liveBranch847 = liveBranch847.observe(owner.ownsRide(this));
					if (liveBranch847.accept()) return; }
					case BloodRules.GALES_OP_TRAIL_ICE -> createBlockDelay(block, Material.ICE, delay[0]);
					case BloodRules.GALES_OP_TRAIL_WATER -> createBlock(block, Material.WATER);
					default -> throw new IllegalStateException("Unknown wave trail action");
				}
			}
		}
	}

    private boolean loaded(Location point) {
        final var world = point.getWorld();
        final int y = point.getBlockY();
        return world == this.castWorld && y >= world.getMinHeight() && y < world.getMaxHeight()
                && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

	/** Rise out of the selected cell, then join the forward edge of the first ring. */
	private boolean advanceGathering() {
		var gate2644 = BloodGate.WaterSpoutWave_advanceGathering_gate1.observe(validSelection());
		if (gate2644.probe == 2) gate2644 = gate2644.observe(bPlayer.isOnCooldown("WaterSpoutWave"));
		if (gate2644.accept()) {
			remove();
			return false;
		}
		if (animation == null) {
			animation = AnimateState.RISE;
			chargeTick = getRunningTicks();
		}
		boolean rising = animation == AnimateState.RISE;
		Location goal = rising ? origin.clone() : GeneralMethods.getBendingEye(player);
		double[] offset = new double[3];
		if (!rising) {
			goal.setPitch(0);
			direction = goal.getDirection();
			offset[0] = direction.getX();
			offset[1] = direction.getY();
			offset[2] = direction.getZ();
		}
		boolean forward = BloodRules.gales_pull(rising, radius, offset);
		goal.add(offset[0], offset[1], offset[2]);

		var status = WaterIntake.step(this, sourceBlock, goal, forward);
		int phase = BloodRules.surge_intake(status == WaterIntake.Status.BLOCKED, isRemoved(),
				status == WaterIntake.Status.MOVING, rising);
		if (phase < 0) {
			remove();
			return false;
		}
		if (phase == 0) {
			location = WaterIntake.head(this);
			return false;
		}
		location = goal;
		if (phase == 1) {
			animation = AnimateState.TOWARD_PLAYER;
			return false;
		}

		// Hold time can accrue during the pull, but only a paid ring can release into a ride.
		boolean drawn = ownsWave() && validSelection()
				&& WaterSourceVolume.draw(this, sourceBlock, WaterSourceVolume.LARGE_DRAW_UNITS,
						this::spendForWave);
		if (BloodRules.spout_commit(drawn, drawn && !isRemoved(), false) == BloodRules.SPOUT_OP_CANCEL) {
			remove();
			return false;
		}
		charging = true;
		time = System.currentTimeMillis();
		animation = AnimateState.CIRCLE;
		return true;
	}

	public void drawCircle(final double theta, final double increment) {
		final double rotateSpeed = 45;
		final var nextFrame = new LinkedHashSet<Block>();
		this.direction = GeneralMethods.rotateXZ(this.direction, rotateSpeed);
		double[] offsets = new double[48];
		double[] window = new double[25];
		int points;
		while ((points = BloodRules.gales_ring_window(theta, increment, window)) != 0) {
			if (points < 0) return;
			for (int p = 0; p < points; p++) {
				double radians = Math.toRadians(window[p + 1]);
				offsets[p * 2] = Math.cos(radians);
				offsets[p * 2 + 1] = Math.sin(radians);
			}
			BloodRules.surge_ring(direction.getX(), direction.getY(), direction.getZ(), radius, offsets, points * 2);
			for (int i = 0; i < points * 2; i += 2) {
				final Location ringPoint = this.player.getEyeLocation().add(offsets[i], 0, offsets[i+1]);
				if (!loaded(ringPoint)) continue;
				final Block block = ringPoint.getBlock();
				this.location = block.getLocation();
				if (GeneralMethods.isRegionProtectedFromBuild(this, this.location)) continue;
				final TempBlock retained = affectedBlocks.get(block);
				if (retained != null ? exposedRingWater(block, retained)
						: ElementalAbility.isAir(block.getType()) && !TempBlock.isTempBlock(block)) {
					nextFrame.add(block);
				}
			}
		}

		// Expire the difference only. A cell shared with the last frame never has to become air again.
		for (final var entry : affectedBlocks.entrySet()) {
			if (!nextFrame.contains(entry.getKey())) releaseBlock(entry.getKey(), entry.getValue());
		}
		for (final Block block : nextFrame) {
			// Ring water is owned by the current frame. The moving trail still uses its configured expiry.
			var liveBranch848 = BloodGate.WaterSpoutWave_drawCircle_branch1.observe(loaded(block.getLocation()));
			if (liveBranch848.probe == 2) liveBranch848 = liveBranch848.observe(ElementalAbility.isAir(block.getType()));
			if (liveBranch848.accept()) createOwnedBlock(block, Material.WATER, 0);
		}
	}

	private boolean exposedRingWater(Block block, TempBlock lease) {
		var policy = BloodGate.WaterSpoutWave_exposedRingWater;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> lease.isReverted();
		        case 2 -> TempBlock.get(block) == lease;
		        case 3 -> lease.getBlockData().getMaterial() == Material.WATER;
		        case 4 -> block.getBlockData().equals(lease.getBlockData());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		if (iceOwner != null) iceOwner.detachRide(this);
		super.remove();
		for (long plan = BloodRules.gales_cleanup(charging); plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.GALES_OP_PENALTY -> bPlayer.addCooldown("WaterSpoutWave", getCooldown());
				case BloodRules.GALES_OP_REVERT -> revertBlocks();
				case BloodRules.GALES_OP_CANCEL -> cancelPendingTrail();
				case BloodRules.GALES_OP_CLEAR_HITS -> affectedEntities.clear();
				default -> throw new IllegalStateException("Unknown wave cleanup action");
			}
		}
	}

	private void cancelPendingTrail() {
		for (final BukkitRunnable task : tasks) task.cancel();
		tasks.clear();
		pendingIceTrail.clear();
	}

	public void createBlockDelay(final Block block, final Material mat, final long delay) {
		final IceWave owner = iceOwner;
		var decision1263 = BloodGate.WaterSpoutWave_createBlockDelay_decision1.observe(owner == null);
		if (decision1263.probe == 2) decision1263 = decision1263.observe(owner.ownsRide(this));
		if (decision1263.probe == 3) decision1263 = decision1263.observe(loaded(block.getLocation()));
		if (decision1263.probe == 4) decision1263 = decision1263.observe(BloodRules.gales_pending(pendingIceTrail.size()));
		if (decision1263.probe == 5) decision1263 = decision1263.observe(pendingIceTrail.add(block));
		if (decision1263.accept()) return;
		var original = block.getBlockData();
		final BukkitRunnable br = new BukkitRunnable() {
			@Override
			public void run() {
				pendingIceTrail.remove(block);
				tasks.remove(this);
				var gate2645 = BloodGate.WaterSpoutWave_run_gate1.observe(iceOwner == owner);
				if (gate2645.probe == 2) gate2645 = gate2645.observe(owner.ownsRide(WaterSpoutWave.this));
				if (gate2645.probe == 3) gate2645 = gate2645.observe(loaded(block.getLocation()));
				if (gate2645.probe == 4) gate2645 = gate2645.observe(block.getBlockData().equals(original));
				if (gate2645.probe == 5) gate2645 = gate2645.observe(block.getType().isAir());
				if (gate2645.accept()) {
					Material material = BloodRules.gales_trail_solid(block.getLocation().distance(player.getLocation())) ? mat : Material.WATER;
					freeze(owner, block, material, false);
				}
			}
		};
		br.runTaskLater(ProjectSevenHavens.plugin, delay);
		this.tasks.add(br);
	}

	public void createBlock(final Block block, final Material mat) {
		createOwnedBlock(block, mat, this.trailRevertTime);
	}

	private void createOwnedBlock(final Block block, final Material mat, final long lifetime) {
		if (!loaded(block.getLocation())) return;
		long plan = BloodRules.gales_water(affectedBlocks.size(), mat == Material.WATER, mat == Material.ICE);
		TempBlock placed = null;
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.GALES_OP_UNIQUE -> { if (affectedBlocks.containsKey(block)) return; }
				case BloodRules.GALES_OP_PASSABLE -> { var liveBranch849 = BloodGate.WaterSpoutWave_createOwnedBlock_branch1.observe(block.isPassable());
				if (liveBranch849.probe == 2) liveBranch849 = liveBranch849.observe(block.getState() instanceof org.bukkit.block.TileState);
				if (liveBranch849.accept()) return; }
				case BloodRules.GALES_OP_REGION -> { if (RegionProtection.isRegionProtected(this, block.getLocation())) return; }
				case BloodRules.GALES_OP_CONTACT -> { if (!contactWater(block)) return; }
				case BloodRules.GALES_OP_TEMPORARY -> { if (TempBlock.isTempBlock(block)) return; }
				case BloodRules.GALES_OP_CREATE -> placed = new TempBlock(block, mat.createBlockData(), lifetime, this).setBendableSource(false);
				case BloodRules.GALES_OP_GLAZE -> placed.surface(ElementalPart.ICE, null);
				case BloodRules.GALES_OP_RETAIN -> {
					var gate2646 = BloodGate.WaterSpoutWave_createOwnedBlock_gate1.observe(isRemoved());
					if (gate2646.probe == 2) gate2646 = gate2646.observe(placed.isExposed());
					if (gate2646.accept()) {
						WaterSourceVolume.releaseLayer(placed);
						return;
					}
				}
				default -> throw new IllegalStateException("Unknown water placement action");
			}
		}
		if (placed == null) return;
		final TempBlock tb = placed;
		tb.setRevertTask(() -> this.affectedBlocks.remove(block, tb));
		this.affectedBlocks.put(block, tb);
	}

	public void revertBlocks() {
		for (final var entry : affectedBlocks.entrySet()) releaseBlock(entry.getKey(), entry.getValue());
	}

	private void releaseBlock(Block block, TempBlock lease) {
		if (!affectedBlocks.remove(block, lease)) return;
		WaterSourceVolume.releaseLayer(lease);
	}

	private boolean iceTarget(IceWave owner, LivingEntity target) {
		Player other = target instanceof Player p ? p : null;
		for (long plan = BloodRules.gales_victim(other != null); plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.GALES_OP_OWNER -> { var liveBranch850 = BloodGate.WaterSpoutWave_iceTarget_branch1.observe(iceOwner != owner);
				if (liveBranch850.probe == 2) liveBranch850 = liveBranch850.observe(owner.ownsIce(this));
				if (liveBranch850.accept()) return false; }
				case BloodRules.GALES_OP_TARGET -> { var liveBranch851 = BloodGate.WaterSpoutWave_iceTarget_branch2.observe(target == player);
				if (liveBranch851.probe == 2) liveBranch851 = liveBranch851.observe(target.isValid());
				if (liveBranch851.probe == 3) liveBranch851 = liveBranch851.observe(target.isDead());
				if (liveBranch851.accept()) return false; }
				case BloodRules.GALES_OP_DIMENSION -> { if (target.getWorld() != castWorld) return false; }
				case BloodRules.GALES_OP_NEARBY -> { if (!BloodRules.gales_in_range(target.getLocation().distanceSquared(player.getLocation()))) return false; }
				case BloodRules.GALES_OP_IMMUNE -> { var liveBranch852 = BloodGate.WaterSpoutWave_iceTarget_branch3.observe(target instanceof org.bukkit.entity.ArmorStand);
				if (liveBranch852.probe == 2) liveBranch852 = liveBranch852.observe(target.hasMetadata("BendingImmunity"));
				if (liveBranch852.accept()) return false; }
				case BloodRules.GALES_OP_PROTECT -> { if (iceProtected(owner, target.getLocation())) return false; }
				case BloodRules.GALES_OP_ONLINE -> { if (!other.isOnline()) return false; }
				case BloodRules.GALES_OP_CREATIVE -> { if (other.getGameMode() == org.bukkit.GameMode.CREATIVE) return false; }
				case BloodRules.GALES_OP_SPECTATOR -> { if (other.getGameMode() == org.bukkit.GameMode.SPECTATOR) return false; }
				case BloodRules.GALES_OP_VISIBLE -> { if (!player.canSee(other)) return false; }
				case BloodRules.GALES_OP_PVP -> { if (!other.getWorld().getPVP()) return false; }
				case BloodRules.GALES_OP_ALLIED -> { if (BendingBoardManager.isTeammate(player, other)) return false; }
				case BloodRules.GALES_OP_INVINCIBLE -> { if (Commands.invincible.contains(other.getName())) return false; }
				default -> throw new IllegalStateException("Unknown ice targeting action");
			}
		}
		return true;
	}

    private boolean occupiedIce(Block block) {
        Location center = block.getLocation().add(.5, .5, .5);
        var bounds = org.bukkit.util.BoundingBox.of(block);
        return center.getWorld().getNearbyEntities(center, .5, .5, .5, entity ->
                entity instanceof LivingEntity && entity.getBoundingBox().overlaps(bounds)).size() > 0;
    }

	private boolean iceProtected(IceWave owner, Location point) {
		var policy = BloodGate.WaterSpoutWave_iceProtected;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> RegionProtection.isRegionProtected(this, point);
		        case 2 -> RegionProtection.isRegionProtected(owner, point);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** IceWave keeps ticking after dismount. Only installed leases and confirmed victims follow it. */
	public boolean maintainIceSpheres() {
		final IceWave owner = iceOwner;
		var gate2647 = BloodGate.WaterSpoutWave_maintainIceSpheres_gate1.observe(owner == null);
		if (gate2647.probe == 2) gate2647 = gate2647.observe(owner.ownsIce(this));
		if (gate2647.accept()) return false;
		for (var entry : List.copyOf(frozen.entrySet())) {
			var gate2648 = BloodGate.WaterSpoutWave_maintainIceSpheres_gate2.observe(iceOwner != owner);
			if (gate2648.probe == 2) gate2648 = gate2648.observe(owner.ownsIce(this));
			if (gate2648.accept()) return false;
			Block block = entry.getKey();
			Frozen cell = entry.getValue();
			boolean exposed = cell.layer().isExposed();
			double distance2 = exposed && cell.sphere() ? block.getLocation().distanceSquared(player.getLocation()) : 0;
			var decision1264 = BloodGate.WaterSpoutWave_maintainIceSpheres_decision1.observe(BloodRules.gales_thaw(exposed, cell.sphere(), distance2, thawRadius));
			if (decision1264.probe == 2) decision1264 = decision1264.observe(iceProtected(owner, block.getLocation()));
			if (decision1264.accept()) {
				releaseFrozen(block, cell);
			}
		}
		var pending = List.copyOf(pendingIceSpheres.entrySet());
		if (pending.isEmpty()) return !frozen.isEmpty() || !pendingIceSpheres.isEmpty();
		long[] deadlines = new long[pending.size()];
		long tick = getCurrentTick();
		for (int i = 0; i < pending.size(); i++) deadlines[i] = pending.get(i).getValue().deadline();
		long[] scheduled = deadlines.clone();
		int count = BloodRules.sea_deadlines(tick, ICE_FORMATION_TICKS, deadlines);
		for (int i = 0; i < count; i++) {
			var entry = pending.get(i);
			var gate2649 = BloodGate.WaterSpoutWave_maintainIceSpheres_gate3.observe(iceOwner != owner);
			if (gate2649.probe == 2) gate2649 = gate2649.observe(owner.ownsIce(this));
			if (gate2649.accept()) return false;
			final LivingEntity target = entry.getKey();
			final IceFootprint footprint = entry.getValue();
			var gate2650 = BloodGate.WaterSpoutWave_maintainIceSpheres_gate4.observe(loaded(footprint.center().getLocation()));
			if (gate2650.probe == 2) gate2650 = gate2650.observe(iceTarget(owner, target));
			if (gate2650.probe == 3) gate2650 = gate2650.observe(iceProtected(owner, footprint.center().getLocation()));
			if (gate2650.accept()) {
				pendingIceSpheres.remove(target, footprint);
				continue;
			}
			// A protection hook may have replaced a later entry during traversal.
			var liveBranch853 = BloodGate.WaterSpoutWave_maintainIceSpheres_branch1.observe(scheduled[i] != footprint.deadline());
			if (liveBranch853.probe == 2) liveBranch853 = liveBranch853.observe(tick != getCurrentTick());
			if (liveBranch853.accept()) {
				long[] updated = {footprint.deadline()};
				BloodRules.sea_deadlines(getCurrentTick(), ICE_FORMATION_TICKS, updated);
				deadlines[i] = updated[0];
			}
			if (deadlines[i] == 1) markIceFootprint(footprint);
			else {
				var liveBranch854 = BloodGate.WaterSpoutWave_maintainIceSpheres_branch2.observe(deadlines[i] == 2);
				if (liveBranch854.probe == 2) liveBranch854 = liveBranch854.observe(pendingIceSpheres.remove(target, footprint));
				if (liveBranch854.accept()) {
				closeIceSphere(owner, target, footprint.center(), footprint.radius());
			}
			}
		}
		return !frozen.isEmpty() || !pendingIceSpheres.isEmpty();
	}

	private void markIceFootprint(IceFootprint footprint) {
		final Location center = footprint.center().getLocation().add(.5, .15, .5);
		double[] angles = new double[20];
		int count = BloodRules.spout_arcs(false, 0, 0, false, Math.PI, angles);
		double[] points = arcOffsets(angles, count, false, footprint.radius());
		for (int i = 0; i < points.length; i += 3) {
			Location point = center.clone().add(points[i], points[i+1], points[i+2]);
			if (loaded(point)) castWorld.spawnParticle(org.bukkit.Particle.SNOWFLAKE, point, 1, 0, 0, 0, 0);
		}
	}

	private static double[] arcOffsets(double[] angles, int count, boolean ride, double radius) {
		double[] points = new double[count * 3];
		for (int i = 0; i < count; i++) {
			points[3*i] = Math.cos(angles[i]);
			if (ride) points[3*i+1] = Math.sin(angles[i] * 2);
			points[3*i+2] = Math.sin(angles[i]);
		}
		BloodRules.gales_offsets(ride, radius, points);
		return points;
	}

	public void createIceSphere(Player player, Entity entity, double radius) {
		final IceWave owner = iceOwner;
		if (player != this.player || owner == null || !(entity instanceof LivingEntity living) || !iceTarget(owner, living)) return;
		closeIceSphere(owner, living, living.getLocation().getBlock(), BloodRules.gales_radius(radius));
	}

	private void closeIceSphere(IceWave owner, LivingEntity target, Block center, double radius) {
		final Location origin = center.getLocation();
		int capacity = BloodRules.gales_cells(radius);
		var gate2651 = BloodGate.WaterSpoutWave_closeIceSphere_gate1.observe(capacity == 0);
		if (gate2651.probe == 2) gate2651 = gate2651.observe(loaded(origin));
		if (gate2651.probe == 3) gate2651 = gate2651.observe(target.getWorld() != castWorld);
		if (gate2651.accept()) return;
		int[] graph = new int[capacity];
		int root = BloodRules.sea_footprint(center.getX(), center.getY(), center.getZ(), radius,
				target.getLocation().getBlock().getLocation().distanceSquared(origin), graph);
		var gate2652 = BloodGate.WaterSpoutWave_closeIceSphere_gate2.observe(root < 0);
		if (gate2652.probe == 2) gate2652 = gate2652.observe(openToIce(owner, center));
		if (gate2652.accept()) return;

		// Probe the ordered graph without loading chunks. A temporarily unloaded
		// neighbor remains eligible if encountered again from another branch.
		int[] seen = new int[graph.length / 9];
		int[] queue = new int[seen.length + 1];
		int[] probes = new int[30];
		var reachable = new ArrayList<Block>();
		queue[0] = 1;
		queue[1] = root;
		reachable.add(center);
		int prior = 0;
		for (int i = 0; i < reachable.size(); i++) {
			var gate2653 = BloodGate.WaterSpoutWave_closeIceSphere_gate3.observe(owner != iceOwner);
			if (gate2653.probe == 2) gate2653 = gate2653.observe(owner.ownsIce(this));
			if (gate2653.accept()) return;
			prior = BloodRules.gales_frontier(i, prior, graph, seen, queue, probes);
			if (prior < 0) return;
			for (int p = 0; p < prior * 5; p += 5) {
				Location point = new Location(castWorld, probes[p+1], probes[p+2], probes[p+3]);
				if (!loaded(point)) continue;
				Block next = point.getBlock();
				boolean open = openToIce(owner, next);
				probes[p+4] = open ? 1 : 0;
				if (open) reachable.add(next);
			}
		}
		var gate2654 = BloodGate.WaterSpoutWave_closeIceSphere_gate4.observe(iceTarget(owner, target));
		if (gate2654.probe == 2) gate2654 = gate2654.observe(reachable.contains(target.getLocation().getBlock()));
		if (gate2654.accept()) return;
		for (Block block : reachable) {
			var gate2655 = BloodGate.WaterSpoutWave_closeIceSphere_gate5.observe(owner != iceOwner);
			if (gate2655.probe == 2) gate2655 = gate2655.observe(owner.ownsIce(this));
			if (gate2655.accept()) return;
			freeze(owner, block, Material.ICE, true);
		}
	}

	private boolean openToIce(IceWave owner, Block block) {
		var policy = BloodGate.WaterSpoutWave_openToIce;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> block.getType() == Material.WATER;
		        case 2 -> block.isPassable();
		        case 3 -> iceProtected(owner, block.getLocation());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private void freeze(IceWave owner, Block block, Material material, boolean sphere) {
		long plan = BloodRules.gales_freeze(material == Material.ICE, material == Material.WATER,
				sphere, frozen.size(), FROZEN_BLOCKS.size());
		WaterSourceVolume.Selection selection = null;
		TempBlock placed = null;
		for (; plan != 0; plan >>>= 4) {
			boolean valid = true;
			switch ((int) (plan & 15)) {
				case BloodRules.GALES_OP_VACANT -> valid = loaded(block.getLocation()) && !frozen.containsKey(block) && !TempBlock.isTempBlock(block);
				case BloodRules.GALES_OP_DRY -> valid = block.getType().isAir();
				case BloodRules.GALES_OP_WET -> {
					Material before = block.getType();
					var decision1265 = BloodGate.WaterSpoutWave_freeze_decision1.observe(before.isAir());
					if (decision1265.probe == 2) decision1265 = decision1265.observe(before == Material.WATER);
					valid = decision1265.accept();
				}
				case BloodRules.GALES_OP_SNAPSHOT -> selection = WaterSourceVolume.Selection.capture(block);
				case BloodRules.GALES_OP_ALLOWED -> valid = !iceProtected(owner, block.getLocation());
				case BloodRules.GALES_OP_LEADER -> valid = owner == iceOwner && owner.ownsIce(this);
				case BloodRules.GALES_OP_MOUNTED -> valid = owner.ownsRide(this);
				case BloodRules.GALES_OP_UNCHANGED -> valid = selection.matches(block);
				case BloodRules.GALES_OP_CLEAR -> valid = !occupiedIce(block);
				case BloodRules.GALES_OP_PLACE -> placed = new TempBlock(block, material.createBlockData(), owner)
						.setCanSuffocate(false).setBendableSource(false);
				case BloodRules.GALES_OP_SURFACE -> placed.surface(ElementalPart.ICE, null);
				case BloodRules.GALES_OP_EXPOSED -> valid = placed.isExposed();
				case BloodRules.GALES_OP_CLAIM -> valid = FROZEN_BLOCKS.putIfAbsent(block, placed) == null;
				default -> throw new IllegalStateException("Unknown ice placement action");
			}
			if (!valid) {
				if (placed != null) WaterSourceVolume.releaseLayer(placed);
				return;
			}
		}
		if (placed == null) return;
		final TempBlock layer = placed;
		Frozen cell = new Frozen(layer, sphere);
		frozen.put(block, cell);
		layer.setRevertTask(() -> {
			frozen.remove(block, cell);
			FROZEN_BLOCKS.remove(block, layer);
		});
		long jitter = sphere && revertIceSphere ? ThreadLocalRandom.current().nextLong(-500, 500) : 0;
		long lifetime = BloodRules.spout_lease(sphere, revertIceSphere, trailRevertTime, revertSphereTime, jitter);
		if (lifetime > 0) layer.setRevertTime(lifetime);
	}

	private void releaseFrozen(Block block, Frozen cell) {
		if (!frozen.remove(block, cell)) return;
		FROZEN_BLOCKS.remove(block, cell.layer());
		WaterSourceVolume.releaseLayer(cell.layer());
	}

	/** Consume the accepted Sneak-up gesture for this owner's gathering wave. */
	public static void releaseCharge(final Player player) {
		for (final WaterSpoutWave wave : java.util.List.copyOf(getAbilities(player, WaterSpoutWave.class))) {
			var effectGate502 = BloodGate.WaterSpoutWave_releaseCharge_effect1.observe(wave.type == AbilityType.SHIFT);
			if (effectGate502.probe == 2) effectGate502 = effectGate502.observe(wave.isRemoved());
			if (effectGate502.accept()) wave.releaseHeldWave();
		}
	}

	private boolean ownsWave() {
		return authorize(BloodRules.gales_access(false, false));
	}

	private boolean spendForWave() {
		return authorize(BloodRules.gales_access(true, type == AbilityType.SHIFT));
	}

	private boolean authorize(long plan) {
		if (plan == 0) return false;
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.GALES_OP_SNEAK -> { if (BloodGate.WaterSpoutWave_sneakEdge.observe(player.isSneaking()).accept()) return false; }
				case BloodRules.GALES_OP_ACTIVE -> { if (isRemoved()) return false; }
				case BloodRules.GALES_OP_ALIVE -> { var liveBranch855 = BloodGate.WaterSpoutWave_authorize_branch1.observe(player.isOnline());
				if (liveBranch855.probe == 2) liveBranch855 = liveBranch855.observe(player.isDead());
				if (liveBranch855.accept()) return false; }
				case BloodRules.GALES_OP_WORLD -> { if (player.getWorld() != castWorld) return false; }
				case BloodRules.GALES_OP_PERMISSION -> { if (!player.hasPermission("bending.ability.WaterSpout.Wave")) return false; }
				case BloodRules.GALES_OP_SLOT -> { if (!getName().equalsIgnoreCase(bPlayer.getAbilities().get(preparedSlot))) return false; }
				case BloodRules.GALES_OP_BENDING -> { if (!bPlayer.canBendIgnoreBindsCooldowns(this)) return false; }
				case BloodRules.GALES_OP_COOLDOWN -> { if (bPlayer.isOnCooldown("WaterSpoutWave")) return false; }
				case BloodRules.GALES_OP_PAY -> { return Stamina.spend(this, false); }
				default -> throw new IllegalStateException("Unknown wave access action");
			}
		}
		return true;
	}

	static void slotChanged(Player player, int newSlot) {
		for (WaterSpoutWave wave : java.util.List.copyOf(getAbilities(player, WaterSpoutWave.class))) {
			if (BloodRules.gales_slot(false, wave.type == AbilityType.CLICK, wave.charging, wave.preparedSlot, newSlot)) wave.remove();
		}
	}

	static void bindingChanged(Player player, int editedSlot) {
		for (WaterSpoutWave wave : java.util.List.copyOf(getAbilities(player, WaterSpoutWave.class))) {
			var effectGate503 = BloodGate.WaterSpoutWave_bindingChanged_effect1.observe(BloodRules.gales_slot(true, false, false, wave.preparedSlot, editedSlot));
			if (effectGate503.probe == 2) effectGate503 = effectGate503.observe(wave.isRemoved());
			if (effectGate503.accept()) wave.remove();
		}
	}

	private boolean chargeReady() {
		return BloodRules.surge_charge(getRunningTicks(), chargeTick,
				WaterPace.UTILITY.ticks(Math.round(chargeTime / 50.0)), charging,
				animation == AnimateState.CIRCLE, chargeWindow);
	}

	private void releaseHeldWave() {
		for (long plan = BloodRules.gales_release(); plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.GALES_OP_VERIFY -> { if (!ownsWave()) { if (!isRemoved()) remove(); return; } }
				case BloodRules.GALES_OP_CHARGED -> { if (!chargeReady()) { if (!isRemoved()) remove(); return; } }
				case BloodRules.GALES_OP_FACE -> {
					final Location look = GeneralMethods.getBendingEye(player);
					look.setPitch(0);
					direction = look.getDirection();
				}
				case BloodRules.GALES_OP_RELEASE -> type = AbilityType.RELEASE;
				case BloodRules.GALES_OP_SHRINK -> animation = AnimateState.SHRINK;
				default -> throw new IllegalStateException("Unknown wave release action");
			}
		}
	}

	/** A gathering or shrinking wave owns foreign bending punches, not vanilla hits. */
	public static WaterSpoutWave preparingForeignPunch(final Player player, final String boundName) {
		if ("WaterSpout".equalsIgnoreCase(boundName)) return null;
		for (final WaterSpoutWave wave : getAbilities(player, WaterSpoutWave.class)) {
			if (!wave.ownsWave()) continue;
			if (BloodRules.spout_gesture(wave.type == null ? -1 : wave.type.ordinal(),
					wave.animation == AnimateState.SHRINK, wave.iceOwner == null, false) != 0) return wave;
		}
		return null;
	}

	/** Both the shrinking ring and the moving ride accept an immediate IceWave attachment. */
	public boolean acceptsIceWave(Player caster) {
		return BloodRules.surge_attach(player == caster, isStarted(), charging, iceOwner == null,
				type == AbilityType.RELEASE, animation == null ? -1 : animation.ordinal(),
				rideTicks, Math.round(flightDuration / 50.0)) && ownsWave();
	}

	public boolean attachIceWave(IceWave owner) {
		var gate2656 = BloodGate.WaterSpoutWave_attachIceWave_gate1.observe(owner == null);
		if (gate2656.probe == 2) gate2656 = gate2656.observe(acceptsIceWave(owner.getPlayer()));
		if (gate2656.probe == 3) gate2656 = gate2656.observe(iceOwner != null);
		if (gate2656.probe == 4) gate2656 = gate2656.observe(owner.belongsTo(this));
		if (gate2656.probe == 5) gate2656 = gate2656.observe(player.getWorld() != castWorld);
		if (gate2656.probe == 6) gate2656 = gate2656.observe(player != owner.getPlayer());
		if (gate2656.accept()) return false;
		iceOwner = owner;
		return true;
	}

	public void releaseIceWave(IceWave owner) {
		var gate2657 = BloodGate.WaterSpoutWave_releaseIceWave_gate1.observe(owner == null);
		if (gate2657.probe == 2) gate2657 = gate2657.observe(iceOwner != owner);
		if (gate2657.probe == 3) gate2657 = gate2657.observe(owner.isRemoved());
		if (gate2657.accept()) return;
		cancelPendingTrail();
		pendingIceSpheres.clear();
		affectedEntities.clear();
		for (var entry : List.copyOf(frozen.entrySet())) releaseFrozen(entry.getKey(), entry.getValue());
		iceOwner = null;
	}

	public boolean acceptsReservedIceWavePunch(final String boundName) {
		return BloodRules.spout_gesture(type == null ? -1 : type.ordinal(), animation == AnimateState.SHRINK,
				iceOwner == null, "PhaseChange".equalsIgnoreCase(boundName)) == 2;
	}

	public static boolean containsType(final Player player, final AbilityType type) {
		for (final WaterSpoutWave wave : getAbilities(player, WaterSpoutWave.class)) {
			if (wave.type.equals(type)) {
				return true;
			}
		}
		return false;
	}

	public void removeOldType(final Player player, final AbilityType type) {
		for (final WaterSpoutWave wave : getAbilities(player, WaterSpoutWave.class)) {
			var gate2658 = BloodGate.WaterSpoutWave_removeOldType_gate1.observe(wave.type.equals(type));
			if (gate2658.probe == 2) gate2658 = gate2658.observe(wave.equals(this));
			if (gate2658.accept()) {
				wave.remove();
			}
		}
	}

	public static ArrayList<WaterSpoutWave> getType(final Player player, final AbilityType type) {
		final ArrayList<WaterSpoutWave> list = new ArrayList<>();
		for (final WaterSpoutWave wave : getAbilities(player, WaterSpoutWave.class)) {
			if (wave.type.equals(type)) {
				list.add(wave);
			}
		}
		return list;
	}

	public static boolean wasBrokenFor(final Player player, final Block block) {
		final ArrayList<WaterSpoutWave> waves = getType(player, AbilityType.CLICK);
		if (!waves.isEmpty()) {
			final WaterSpoutWave wave = waves.get(0);
			if (wave.origin == null) {
				return false;
			} else if (wave.origin.getBlock().equals(block)) {
				return true;
			}
		}
		return false;
	}

	private static void releaseSphere(Block block, TempBlock ice) {
		if (FROZEN_BLOCKS.remove(block, ice)) WaterSourceVolume.releaseLayer(ice);
	}

	public static void progressAllCleanup() {
		for (var entry : FROZEN_BLOCKS.entrySet()) {
			if (!entry.getValue().isExposed()) releaseSphere(entry.getKey(), entry.getValue());
		}
	}

	public static boolean canThaw(final Block block) {
		TempBlock ice = FROZEN_BLOCKS.get(block);
		var decision1266 = BloodGate.WaterSpoutWave_canThaw_decision1.observe(ice != null);
		if (decision1266.probe == 2) decision1266 = decision1266.observe(ice.isExposed());
		return decision1266.accept();
	}

	public static void thaw(final Block block) {
		TempBlock ice = FROZEN_BLOCKS.get(block);
		var effectGate504 = BloodGate.WaterSpoutWave_thaw_effect1.observe(ice != null);
		if (effectGate504.probe == 2) effectGate504 = effectGate504.observe(ice.isExposed());
		if (effectGate504.accept()) releaseSphere(block, ice);
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		} else {
			return this.origin;
		}
	}

	@Override
	public String getName() {
		return "WaterSpout";
	}

	@Override
	public Element getElement() {
		return this.isIceWave() ? Element.ICE : Element.WATER;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return this.isIceWave();
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterSpoutWave.isHarmlessAbility;
	}

	@Override
	public boolean isCollidable() {
		return this.collidable;
	}

	@Override
	public double getCollisionRadius() {
		return this.getRadius();
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public boolean isCharging() {
		return this.charging;
	}

	public void setCharging(final boolean charging) {
		this.charging = charging;
	}

	public boolean isIceWave() {
		var policy = BloodGate.WaterSpoutWave_isIceWave;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> iceOwner != null;
		        case 2 -> iceOwner.ownsRide(this);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** Freezing requires the paid combo. Existing callers can still end it explicitly. */
	@Deprecated
	public void setIceWave(final boolean iceWave) {
		var effectGate505 = BloodGate.WaterSpoutWave_setIceWave_effect1.observe(iceWave);
		if (effectGate505.probe == 2) effectGate505 = effectGate505.observe(iceOwner != null);
		if (effectGate505.accept()) iceOwner.remove();
	}

	public boolean isIceOnly() {
		return this.iceOnly;
	}

	public void setIceOnly(final boolean iceOnly) {
		this.iceOnly = iceOnly;
	}

	/** A successful column fallback must not display a wave failure. */
	void explainWaveMiss(WaterSpout spout) {
		if (shortSupply) WaterSourceVolume.canSelect(spout, sourceBlock, WaterSourceVolume.LARGE_DRAW_UNITS);
		else if (missingSource) WaterSourceVolume.explainPlantAccess(spout, selectRange);
	}

	@Override
	public Block getSourceBlock() { return this.sourceBlock; }

	@Override
	public boolean isEnabled() {
		return getConfig().getBoolean("Abilities.Water.WaterSpout.Wave.Enabled");
	}

	public boolean isMoving() {
		return this.moving;
	}

	public void setMoving(final boolean moving) {
		this.moving = moving;
	}

	public int getProgressCounter() {
		return this.progressCounter;
	}

	public void setProgressCounter(final int progressCounter) {
		this.progressCounter = progressCounter;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getChargeTime() {
		return this.chargeTime;
	}

	public void setChargeTime(final double chargeTime) {
		this.chargeTime = chargeTime;
	}

	public double getFlightDuration() {
		return this.flightDuration;
	}

	public void setFlightDuration(final double flightDuration) {
		this.flightDuration = flightDuration;
	}

	public double getWaveRadius() {
		return this.waveRadius;
	}

	public void setWaveRadius(final double waveRadius) {
		this.waveRadius = waveRadius;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getAnimationSpeed() {
		return this.animationSpeed;
	}

	public void setAnimationSpeed(final double animationSpeed) {
		this.animationSpeed = animationSpeed;
	}

	public AbilityType getType() {
		return this.type;
	}

	public void setType(final AbilityType type) {
		this.type = type;
	}

	public AnimateState getAnimation() {
		return this.animation;
	}

	public void setAnimation(final AnimateState animation) {
		this.animation = animation;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public static Map<Block, TempBlock> getFrozenBlocks() {
		return FROZEN_BLOCKS;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public ArrayList<BukkitRunnable> getTasks() {
		return this.tasks;
	}

	public ConcurrentHashMap<Block, TempBlock> getAffectedBlocks() {
		return this.affectedBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	@Override
	public boolean allowBreakPlants() {
		return com.projectsevenhavens.util.BloodCatalog.WaterSpoutWave.allowBreakPlants;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return isIceWave() ? ElementalPart.FROST : ElementalPart.WATER;
    }
}
