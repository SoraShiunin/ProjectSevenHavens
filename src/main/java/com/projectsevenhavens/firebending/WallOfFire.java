package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.BlueFireAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.TerrainReactions;

public class WallOfFire extends FireAbility implements ContactFields.Receiver {

	private int damageTick;
	private int targetBudget;
	private int intervalTick;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.HEIGHT) @DayNightFactor
	private double height;
	@Attribute(Attribute.WIDTH) @DayNightFactor
	private double width;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private long damageInterval;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long duration;
	private long time;
	private long interval;
	@Attribute(Attribute.FIRE_TICK) @DayNightFactor
	private double fireTicks;
	private double maxAngle;
	private Random random;
	private Location origin;
	private List<Block> blocks;
	private final List<Block> pending = new ArrayList<>();
	private EffectTravel.Flight spark;
	private long openedAt;
	private final double[] wallSettings = new double[2];

	public WallOfFire(final Player player) {
		super(player);

		this.maxAngle = getConfig().getDouble("Abilities.Fire.WallOfFire.MaxAngle");
		this.interval = getConfig().getLong("Abilities.Fire.WallOfFire.Interval");
		this.range = getConfig().getDouble("Abilities.Fire.WallOfFire.Range");
		this.height = getConfig().getDouble("Abilities.Fire.WallOfFire.Height");
		this.width = getConfig().getDouble("Abilities.Fire.WallOfFire.Width");
		this.damage = getConfig().getDouble("Abilities.Fire.WallOfFire.Damage");
		this.cooldown = getConfig().getLong("Abilities.Fire.WallOfFire.Cooldown");
		this.damageInterval = getConfig().getLong("Abilities.Fire.WallOfFire.DamageInterval");
		this.duration = getConfig().getLong("Abilities.Fire.WallOfFire.Duration");
		this.fireTicks = getConfig().getDouble("Abilities.Fire.WallOfFire.FireTicks");
		this.random = new Random();
		this.blocks = new ArrayList<>();

		var decision732 = BloodGate.WallOfFire_WallOfFire_decision1.observe(this.bPlayer == null);
		if (decision732.probe == 2) decision732 = decision732.observe(bPlayer.canBend(this));
		if (decision732.probe == 3) decision732 = decision732.observe(hasAbility(player, WallOfFire.class));
		if (decision732.probe == 4) decision732 = decision732.observe(BloodTuning.Quota_WallOfFireCasts.admit(getAbilities(WallOfFire.class).size()));
		if (decision732.accept()) {
			return;
		} else if (this.bPlayer.isOnCooldown(this)) {
			return;
		}

		this.origin = GeneralMethods.getBendingEye(player);
		if (!allowedWallPoint(this.origin)) return;
		Vector facing = origin.getDirection();
		double[] march = new double[4 + 161];
		double plannedRange = range;
		int end = BloodRules.oven_aim(0, plannedRange, facing.getX(), facing.getY(), facing.getZ(), march);
		for (int i = 4; i < end; i++) {
			Location next = origin.clone().add(march[0], march[1], march[2]);
			var gate1374 = BloodGate.WallOfFire_WallOfFire_gate1.observe(allowedWallPoint(next));
			if (gate1374.probe == 2) gate1374 = gate1374.observe(next.getBlock().getType().isAir());
			if (gate1374.probe == 3) gate1374 = gate1374.observe(origin.getWorld().rayTraceBlocks(origin, facing, march[3], org.bukkit.FluidCollisionMode.ALWAYS, true) != null);
			if (gate1374.accept()) break;
			origin = next;
			if (range != plannedRange) {
				plannedRange = range;
				end = BloodRules.oven_aim(march[i], plannedRange, facing.getX(), facing.getY(), facing.getZ(), march);
				i = 3;
			}
		}

		this.time = System.currentTimeMillis();
		var gate1375 = BloodGate.WallOfFire_WallOfFire_gate2.observe(allowedWallPoint(this.origin));
		if (gate1375.probe == 2) gate1375 = gate1375.observe(loadedWallPoint(this.origin));
		if (gate1375.accept()) return;
		final Block block = this.origin.getBlock();
		var gate1376 = BloodGate.WallOfFire_WallOfFire_gate3.observe(block.isLiquid());
		if (gate1376.probe == 2) gate1376 = gate1376.observe(isWater(block.getBlockData()));
		if (gate1376.probe == 3) gate1376 = gate1376.observe(GeneralMethods.isSolid(block));
		if (gate1376.accept()) {
			return;
		}

		boolean horizontal = player.isSneaking();
		if (!BloodRules.fury_cast(horizontal, horizontal ? 0 : player.getEyeLocation().getPitch(), maxAngle, wallSettings)) return;

		this.recalculateAttributes();
		this.initializeBlocks();
		if (this.blocks.isEmpty()) return;
		pending.addAll(blocks);
		blocks.clear();
		spark = new EffectTravel.Flight(GeneralMethods.getBendingEye(player), wallSettings[0]);
		this.start();
	}

	private void publishCells() {
		var gate1377 = BloodGate.WallOfFire_publishCells_gate1.observe(isStarted());
		if (gate1377.probe == 2) gate1377 = gate1377.observe(isRemoved());
		if (gate1377.accept()) return;
		ContactFields.publish(this, blocks.stream().map(b -> b.getLocation().add(.5,.5,.5)).toList(), wallSettings[1]);
	}

	@Override public ElementalPart elementAt(Location point) { return ElementalPart.FLAME; }

	@Override public boolean accepts(Reaction reaction, com.projectsevenhavens.ability.CoreAbility source, Location where) {
		Block cell = where.getBlock();
		var decision733 = BloodGate.WallOfFire_accepts_decision1.observe(wallReaction(reaction) != 0);
		if (decision733.probe == 2) decision733 = decision733.observe(blocks.contains(cell));
		if (decision733.probe == 3) decision733 = decision733.observe(availableCell(cell));
		if (decision733.probe == 4) decision733 = decision733.observe(cell.isPassable());
		if (decision733.probe == 5) decision733 = decision733.observe(cell.isLiquid());
		return decision733.accept();
	}

	private static int wallReaction(Reaction reaction) {
		return BloodRules.fury_reaction(reaction == Reaction.FIRE_ABSORPTION, reaction == Reaction.WATER_EXTINGUISHES_FIRE,
				reaction == Reaction.AIR_EXTINGUISHES_FIRE);
	}

	@Override public boolean receive(Reaction reaction, com.projectsevenhavens.ability.CoreAbility source, Location where) {
		if (!blocks.remove(where.getBlock())) return false;
		if (wallReaction(reaction) == 2)
			where.getWorld().spawnParticle(org.bukkit.Particle.CLOUD, where, 6, .2, .2, .2, .015);
		if (blocks.isEmpty()) remove();
		else publishCells();
		return true;
	}

	private boolean loadedWallPoint(final Location point) {
		final World world = point.getWorld();
		var decision734 = BloodGate.WallOfFire_loadedWallPoint_decision1.observe(world != null);
		if (decision734.probe == 2) decision734 = decision734.observe(world == player.getWorld());
		if (decision734.probe == 3) decision734 = decision734.observe(point.getBlockY() >= world.getMinHeight());
		if (decision734.probe == 4) decision734 = decision734.observe(point.getBlockY() < world.getMaxHeight());
		if (decision734.probe == 5) decision734 = decision734.observe(world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
		return decision734.accept();
	}

	private boolean allowedWallPoint(final Location point) {
		var policy = BloodGate.WallOfFire_allowedWallPoint;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> loadedWallPoint(point);
		        case 2 -> GeneralMethods.isRegionProtectedFromBuild(this, point);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean availableCell(final Block block) {
		final Location point = block.getLocation();
		var decision735 = BloodGate.WallOfFire_availableCell_decision1.observe(allowedWallPoint(point));
		if (decision735.probe == 2) decision735 = decision735.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, point));
		if (decision735.probe == 3) decision735 = decision735.observe(FireShield.isWithinShield(point, player));
		return decision735.accept();
	}

	private boolean clearWallContact(final Location end) {
		var gate1378 = BloodGate.WallOfFire_clearWallContact_gate1.observe(end.getWorld() != origin.getWorld());
		if (gate1378.probe == 2) gate1378 = gate1378.observe(loadedWallPoint(origin));
		if (gate1378.probe == 3) gate1378 = gate1378.observe(loadedWallPoint(end));
		if (gate1378.accept()) return false;
		final Vector delta = end.toVector();
		final Vector startPoint = origin.toVector();
		double[] ray = new double[5 + 64 * 3];
		int start = 1;
		do {
			int endIndex = BloodRules.finalburning_trace(delta.getX(), delta.getY(), delta.getZ(),
					startPoint.getX(), startPoint.getY(), startPoint.getZ(), start, ray);
			if (endIndex <= 0) return endIndex == 0;
			for (int i = 5; i < endIndex; i += 3)
				if (!loadedWallPoint(origin.clone().add(ray[i], ray[i + 1], ray[i + 2]))) return false;
			start = (int) ray[4];
		} while (start != 0);
		delta.setX(ray[1]).setY(ray[2]).setZ(ray[3]);
		return origin.getWorld().rayTraceBlocks(origin, delta, ray[0], org.bukkit.FluidCollisionMode.NEVER, true) == null;
	}

	private void affect(final LivingEntity target) {
		final Location eyes = target.getEyeLocation();
		if (!loadedWallPoint(eyes)) return;
		final Location contact = target.getLocation();
		final Block block = eyes.getBlock();
		var gate1379 = BloodGate.WallOfFire_affect_gate1.observe(TempBlock.isTempBlock(block));
		if (gate1379.probe == 2) gate1379 = gate1379.observe(isIce(block));
		if (gate1379.accept()) return;
		final double healthBefore = target.getHealth(), extraBefore = target.getAbsorptionAmount();
		if (!DamageHandler.damageEntityConfirmed(target, damage, this)) return;
		var gate1380 = BloodGate.WallOfFire_affect_gate2.observe(isRemoved());
		if (gate1380.probe == 2) gate1380 = gate1380.observe(loadedWallPoint(origin));
		if (gate1380.accept()) return;
		double tolerance = BloodRules.finalburning_hit(healthBefore, extraBefore, target.getHealth(), target.getAbsorptionAmount());
		var gate1381 = BloodGate.WallOfFire_affect_gate3.observe(tolerance < 0);
		if (gate1381.probe == 2) gate1381 = gate1381.observe(canAffectTarget(this, target));
		if (gate1381.probe == 3) gate1381 = gate1381.observe(target.getLocation().distanceSquared(contact) > tolerance);
		if (gate1381.accept()) return;
		if (!target.hasMetadata("BendingImmunity")) {
			GeneralMethods.trySetVelocity(this, target, new Vector(), (affected, applied) ->
					affected == target && !isRemoved() && loadedWallPoint(origin) && canAffectTarget(this, target)
							&& target.getLocation().distanceSquared(contact) < tolerance
							&& com.projectsevenhavens.airbending.AirMovementRoute.permitsImpulse(this, target, applied));
		}
		var gate1382 = BloodGate.WallOfFire_affect_gate4.observe(isRemoved());
		if (gate1382.probe == 2) gate1382 = gate1382.observe(loadedWallPoint(origin));
		if (gate1382.probe == 3) gate1382 = gate1382.observe(canAffectTarget(this, target));
		if (gate1382.probe == 4) gate1382 = gate1382.observe(target.getLocation().distanceSquared(contact) > tolerance);
		if (gate1382.accept()) return;
		AirAbility.breakBreathbendingHold(target);
		FireDamageTimer.ignite(this, target, BloodRules.fire_burn_ticks(fireTicks));
	}

	private void damage(final List<Block> active) {
		var gate1383 = BloodGate.WallOfFire_damage_gate1.observe(active.isEmpty());
		if (gate1383.probe == 2) gate1383 = gate1383.observe(loadedWallPoint(origin));
		if (gate1383.accept()) return;
		double radius = BloodRules.oven_targets(height, width);
		int seen = 0;
		for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this, origin, radius)) {
			if (isRemoved()) return;
			if (entity == player || !(entity instanceof LivingEntity target)) continue;
			if (++seen > targetBudget) break;
			if (!canAffectTarget(this, target)) continue;
			final Location feet = target.getLocation();
			final var body = target.getBoundingBox();
			if (feet.getWorld() != origin.getWorld() || !loadedWallPoint(feet)
					|| active.stream().noneMatch(cell -> body.overlaps(org.bukkit.util.BoundingBox.of(cell)) && availableCell(cell))) continue;
			final Location center = feet.clone().add(0, target.getHeight() / 2, 0);
			if (!clearWallContact(center)) continue;
			affect(target);
		}
	}

	private static final class WallPulse {
		static final int[] NODES = new int[12];
		static final double[] SETTINGS = new double[4];
		static final int FIRST = BloodRules.firecharge_cells(true, NODES, SETTINGS);
	}

	private void display(final List<Block> active) {
		for (final Block block : active) {
			int cursor = WallPulse.FIRST;
			double[] settings = WallPulse.SETTINGS;
			Location contact = null;
			while (cursor != 0) {
				int node = WallPulse.NODES[cursor];
				boolean ok = true;
				switch (node & 15) {
					case BloodRules.FIRECHARGE_OP_LIVE -> ok = !isRemoved();
					case BloodRules.FIRECHARGE_OP_AVAILABLE -> ok = availableCell(block);
					case BloodRules.FIRECHARGE_OP_INTERCEPT -> {
						contact = block.getLocation().add(settings[0], settings[0], settings[0]);
						ContactFields.intercept(this, contact);
					}
					case BloodRules.FIRECHARGE_OP_TOUCH -> TerrainReactions.touch(this, contact);
					case BloodRules.FIRECHARGE_OP_PASSABLE -> ok = block.isPassable();
					case BloodRules.FIRECHARGE_OP_DRY -> dryContactedBlock(block, origin, this);
					case BloodRules.FIRECHARGE_OP_PARTICLES -> playFirebendingParticles(contact,
							(int) settings[1], settings[2], settings[2], settings[2]);
					case BloodRules.FIRECHARGE_OP_LIGHT -> emitFirebendingLight(block.getLocation());
					case BloodRules.FIRECHARGE_OP_ROLL -> ok = this.random.nextInt((int) settings[3]) == 0;
					case BloodRules.FIRECHARGE_OP_SOUND -> playFirebendingSound(block.getLocation());
					case BloodRules.FIRECHARGE_OP_STOP -> { return; }
					default -> throw new IllegalStateException("Unknown fire wall operation");
				}
				cursor = (node >>> (ok ? 4 : 8)) & 15;
			}
		}
	}

	private void initializeBlocks() {
		this.recalculateAttributes();

		final Location facing = GeneralMethods.getBendingEye(this.player);
		facing.setPitch(0);
		final Vector forward = facing.getDirection();
		double[] offsets = new double[33 * 17 * 5];
		int end = BloodRules.oven_layout((int) width, (int) height, forward.getX(), forward.getY(),
				forward.getZ(), player.isSneaking(), offsets);
		for (int i = 0; i < end; i += 5) {
			Location location = origin.clone().add(offsets[i], offsets[i + 1], offsets[i + 2])
					.add(offsets[i + 3], 0, offsets[i + 4]);
			if (!allowedWallPoint(location)) continue;
			final Block block = location.getBlock();
			if (!blocks.contains(block)) blocks.add(block);
		}
	}

	@Override
	public void progress() {
		this.time = System.currentTimeMillis();

		double[] frame = new double[1];
		if (spark != null) {
			var gate1384 = BloodGate.WallOfFire_progress_gate1.observe(maintainWall());
			if (gate1384.probe == 2) gate1384 = gate1384.observe(spark.advance(this, origin));
			if (gate1384.accept()) { remove(); return; }
			playFirebendingParticles(spark.head(), 4, .065, .065, .065);
			if (BloodRules.oven_wall(true, true, spark.arrived(), 0, 0, false, frame) == 0) return;
			openedAt = getRunningTicks();
			spark = null;
		}
		long tick = getRunningTicks(), opened = openedAt;
		long[] clock = new long[1];
		int stage = BloodRules.fury_wall(maintainWall(), tick, opened, duration, !pending.isEmpty(), frame, clock);
		if (stage < 0) { remove(); return; }
		if (stage == 3) {
			int oldSize = blocks.size();
			openPending(frame[0]);
			if (blocks.isEmpty()) { remove(); return; }
			if (oldSize != blocks.size()) publishCells();
			if (isRemoved()) return;
		}
		int[] actions = new int[3];
		if (BloodRules.fury_pulses(clock[0], intervalTick, damageTick, interval, damageInterval, actions) == 0) return;
		final List<Block> active = blocks.stream().filter(this::availableCell).toList();
		if (actions[0] != 0) {
			intervalTick += actions[0];
			display(active);
		}
		var gate1385 = BloodGate.WallOfFire_progress_gate2.observe(actions[1] != 0);
		if (gate1385.probe == 2) gate1385 = gate1385.observe(isRemoved());
		if (gate1385.accept()) {
			targetBudget = actions[2];
			damageTick += actions[1];
			damage(active);
		}
	}

	private boolean maintainWall() {
		var policy = BloodGate.WallOfFire_maintainWall;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> player.isOnline();
		        case 2 -> player.isDead();
		        case 3 -> allowedWallPoint(origin);
		        case 4 -> bPlayer.canBendIgnoreBindsCooldowns(this);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private void openPending(double square) {
		int count = pending.size();
		int[] xyz = new int[3 * count], ready = new int[count];
		int index = 0;
		for (Block block : pending) {
			xyz[index++] = block.getX();
			xyz[index++] = block.getY();
			xyz[index++] = block.getZ();
		}
		double x = origin.getX(), y = origin.getY(), z = origin.getZ();
		BloodRules.oven_open(x, y, z, square, count, xyz, ready);
		index = 0;
		for (var it = pending.iterator(); it.hasNext();) {
			Block block = it.next();
			if (block.getWorld() != origin.getWorld()) throw new IllegalArgumentException("Cannot measure wall distance across worlds");
			var gate1386 = BloodGate.WallOfFire_openPending_gate1.observe(x != origin.getX());
			if (gate1386.probe == 2) gate1386 = gate1386.observe(y != origin.getY());
			if (gate1386.probe == 3) gate1386 = gate1386.observe(z != origin.getZ());
			if (gate1386.accept()) {
				x = origin.getX();
				y = origin.getY();
				z = origin.getZ();
				BloodRules.oven_open(x, y, z, square, count, xyz, ready);
			}
			if (ready[index++] == 0) continue;
			it.remove();
			if (allowedWallPoint(block.getLocation())) blocks.add(block);
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		if (isStarted()) this.bPlayer.addCooldown(this);
	}

	@Override
	public String getName() {
		return "WallOfFire";
	}

	@Override
	public Location getLocation() {
		return spark == null ? this.origin : spark.head();
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WallOfFire.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WallOfFire.isHarmlessAbility;
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final Block block : this.blocks) {
			locations.add(block.getLocation());
		}
		return locations;
	}

	public int getDamageTick() {
		return this.damageTick;
	}

	public void setDamageTick(final int damageTick) {
		this.damageTick = damageTick;
	}

	public int getIntervalTick() {
		return this.intervalTick;
	}

	public void setIntervalTick(final int intervalTick) {
		this.intervalTick = intervalTick;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final int range) {
		this.range = range;
	}

	public double getHeight() {
		return this.height;
	}

	public void setHeight(final int height) {
		this.height = height;
	}

	public double getWidth() {
		return this.width;
	}

	public void setWidth(final int width) {
		this.width = width;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final int damage) {
		this.damage = damage;
	}

	public long getDamageInterval() {
		return this.damageInterval;
	}

	public void setDamageInterval(final long damageInterval) {
		this.damageInterval = damageInterval;
	}

	public long getDuration() {
		return this.duration;
	}

	public void setDuration(final long duration) {
		this.duration = duration;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getFireTicks() {
		return this.fireTicks;
	}

	public void setFireTicks(final double fireTicks) {
		this.fireTicks = fireTicks;
	}

	public double getMaxAngle() {
		return this.maxAngle;
	}

	public void setMaxAngle(final double maxAngle) {
		this.maxAngle = maxAngle;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public List<Block> getBlocks() {
		return this.blocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
