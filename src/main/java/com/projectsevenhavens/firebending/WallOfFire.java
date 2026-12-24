package com.projectsevenhavens.firebending;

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

		if (this.bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, WallOfFire.class)
				|| getAbilities(WallOfFire.class).size() >= 128) {
			return;
		} else if (this.bPlayer.isOnCooldown(this)) {
			return;
		}

		this.origin = GeneralMethods.getBendingEye(player);
		if (!allowedWallPoint(this.origin)) return;
		Vector facing = origin.getDirection();
		for (double distance = 0; distance < Math.clamp(range, .1, 32); distance += .2) {
			Location next = origin.clone().add(facing.clone().multiply(.2));
			if (!allowedWallPoint(next) || !next.getBlock().getType().isAir()
					|| origin.getWorld().rayTraceBlocks(origin, facing, .2, org.bukkit.FluidCollisionMode.ALWAYS, true) != null) break;
			origin = next;
		}

		this.time = System.currentTimeMillis();
		if (!allowedWallPoint(this.origin) || !loadedWallPoint(this.origin)) return;
		final Block block = this.origin.getBlock();
		if (block.isLiquid() || isWater(block.getBlockData()) || GeneralMethods.isSolid(block)) {
			return;
		}

		if (!player.isSneaking() && Math.abs(player.getEyeLocation().getPitch()) > this.maxAngle) {
			return;
		}

		this.recalculateAttributes();
		this.initializeBlocks();
		if (this.blocks.isEmpty()) return;
		pending.addAll(blocks);
		blocks.clear();
		spark = new EffectTravel.Flight(GeneralMethods.getBendingEye(player), 1.25);
		this.start();
	}

	private void publishCells() {
		if (!isStarted() || isRemoved()) return;
		ContactFields.publish(this, blocks.stream().map(b -> b.getLocation().add(.5,.5,.5)).toList(), .87);
	}

	@Override public ElementalPart elementAt(Location point) { return ElementalPart.FLAME; }

	@Override public boolean accepts(Reaction reaction, com.projectsevenhavens.ability.CoreAbility source, Location where) {
		Block cell = where.getBlock();
		return (reaction == Reaction.FIRE_ABSORPTION || reaction == Reaction.WATER_EXTINGUISHES_FIRE
				|| reaction == Reaction.AIR_EXTINGUISHES_FIRE) && blocks.contains(cell) && availableCell(cell)
				&& cell.isPassable() && !cell.isLiquid();
	}

	@Override public boolean receive(Reaction reaction, com.projectsevenhavens.ability.CoreAbility source, Location where) {
		if (!blocks.remove(where.getBlock())) return false;
		if (reaction == Reaction.WATER_EXTINGUISHES_FIRE)
			where.getWorld().spawnParticle(org.bukkit.Particle.CLOUD, where, 6, .2, .2, .2, .015);
		if (blocks.isEmpty()) remove();
		else publishCells();
		return true;
	}

	private boolean loadedWallPoint(final Location point) {
		final World world = point.getWorld();
		return world != null && world == player.getWorld() && point.getBlockY() >= world.getMinHeight()
				&& point.getBlockY() < world.getMaxHeight() && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
	}

	private boolean allowedWallPoint(final Location point) {
		return loadedWallPoint(point) && !GeneralMethods.isRegionProtectedFromBuild(this, point);
	}

	private boolean availableCell(final Block block) {
		final Location point = block.getLocation();
		return allowedWallPoint(point) && !com.projectsevenhavens.airbending.AirShield.blocksAttack(this, point)
				&& !FireShield.isWithinShield(point, player);
	}

	private boolean clearWallContact(final Location end) {
		if (end.getWorld() != origin.getWorld() || !loadedWallPoint(origin) || !loadedWallPoint(end)) return false;
		final Vector delta = end.toVector().subtract(origin.toVector());
		final double length = delta.length();
		if (!Double.isFinite(length)) return false;
		if (length <= .01) return true;
		final int steps = (int) Math.ceil(length / .2);
		for (int i = 1; i <= steps; i++) {
			if (!loadedWallPoint(origin.clone().add(delta.clone().multiply((double) i / steps)))) return false;
		}
		return origin.getWorld().rayTraceBlocks(origin, delta.normalize(), length, org.bukkit.FluidCollisionMode.NEVER, true) == null;
	}

	private void affect(final LivingEntity target) {
		final Location eyes = target.getEyeLocation();
		if (!loadedWallPoint(eyes)) return;
		final Location contact = target.getLocation();
		final Block block = eyes.getBlock();
		if (TempBlock.isTempBlock(block) && isIce(block)) return;
		final double healthBefore = target.getHealth() + target.getAbsorptionAmount();
		DamageHandler.damageEntity(target, damage, this);
		if (isRemoved() || !loadedWallPoint(origin) || target.getHealth() + target.getAbsorptionAmount() >= healthBefore
				|| !canAffectTarget(this, target) || target.getLocation().distanceSquared(contact) > .000001) return;
		if (!target.hasMetadata("BendingImmunity")) {
			GeneralMethods.trySetVelocity(this, target, new Vector(), (affected, applied) ->
					affected == target && !isRemoved() && loadedWallPoint(origin) && canAffectTarget(this, target)
							&& target.getLocation().distanceSquared(contact) < .000001
							&& com.projectsevenhavens.airbending.AirMovementRoute.permitsImpulse(this, target, applied));
		}
		if (isRemoved() || !loadedWallPoint(origin) || !canAffectTarget(this, target)
				|| target.getLocation().distanceSquared(contact) > .000001) return;
		AirAbility.breakBreathbendingHold(target);
		FireDamageTimer.ignite(this, target, Math.clamp((int) (fireTicks * 20), 1, 1200));
	}

	private void damage(final List<Block> active) {
		if (active.isEmpty() || !loadedWallPoint(origin)) return;
		double radius = Math.max(height, width) + 1;
		int seen = 0;
		for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this, origin, Math.min(40, radius * 2 + 1))) {
			if (isRemoved()) return;
			if (entity == player || !(entity instanceof LivingEntity target)) continue;
			if (++seen > 128) break;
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

	private void display(final List<Block> active) {
		for (final Block block : active) {
			if (isRemoved()) return;
			if (!availableCell(block)) continue;
			Location contact = block.getLocation().add(.5,.5,.5);
			ContactFields.intercept(this, contact);
			TerrainReactions.touch(this, contact);
			if (!block.isPassable()) {
				dryContactedBlock(block, origin, this);
				continue;
			}

			playFirebendingParticles(contact, 3, .25, .25, .25);
			emitFirebendingLight(block.getLocation());
			if (this.random.nextInt(7) == 0) {
				playFirebendingSound(block.getLocation());
			}
		}
	}

	private void initializeBlocks() {
		this.recalculateAttributes();

		final Location facing = GeneralMethods.getBendingEye(this.player);
		facing.setPitch(0);
		final Vector forward = facing.getDirection();
		final Vector ortholr = new Vector(-forward.getZ(), 0, forward.getX());
		final Vector orthoud = this.player.isSneaking() ? forward : new Vector(0, 1, 0);
		final int w = Math.max(0, Math.min(16, (int) this.width));
		final int h = Math.max(0, Math.min(8, (int) this.height));

		for (double i = -w; i <= w; i++) {
			for (double j = -h; j <= h; j++) {
				Location location = this.origin.clone().add(orthoud.clone().multiply(j));
				location = location.add(ortholr.clone().multiply(i));
				if (!allowedWallPoint(location)) {
					continue;
				}
				final Block block = location.getBlock();
				if (!this.blocks.contains(block)) {
					this.blocks.add(block);
				}
			}
		}
	}

	@Override
	public void progress() {
		this.time = System.currentTimeMillis();

		if (spark != null) {
			if (!player.isOnline() || player.isDead() || !allowedWallPoint(origin)
					|| !bPlayer.canBendIgnoreBindsCooldowns(this) || !spark.advance(this, origin)) { remove(); return; }
			playFirebendingParticles(spark.head(), 4, .065, .065, .065);
			if (!spark.arrived()) return;
			openedAt = getRunningTicks();
			spark = null;
		}
		final long age = getRunningTicks() - openedAt + 1;
		if (!player.isOnline() || player.isDead() || !allowedWallPoint(origin)
				|| !bPlayer.canBendIgnoreBindsCooldowns(this) || age > Math.clamp(Math.round(duration / 50.0), 1L, 1200L)) {
			this.remove();
			return;
		}
		if (!pending.isEmpty()) {
			double reach = EffectTravel.reach(age, 1, 32);
			int oldSize = blocks.size();
			for (var it = pending.iterator(); it.hasNext();) {
				Block block = it.next();
				if (block.getLocation().add(.5, .5, .5).distanceSquared(origin) > reach * reach) continue;
				it.remove();
				if (allowedWallPoint(block.getLocation())) blocks.add(block);
			}
			if (blocks.isEmpty()) { remove(); return; }
			if (oldSize != blocks.size()) publishCells();
			if (isRemoved()) return;
		}
		final boolean paint = age > this.intervalTick * Math.clamp(Math.round(this.interval / 50.0), 0L, 1200L);
		final boolean hit = age > this.damageTick * Math.clamp(Math.round(this.damageInterval / 50.0), 0L, 1200L);
		if (!paint && !hit) return;
		final List<Block> active = this.blocks.stream().filter(this::availableCell).toList();
		if (paint) {
			this.intervalTick++;
			this.display(active);
		}
		if (hit && !isRemoved()) {
			this.damageTick++;
			this.damage(active);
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
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
