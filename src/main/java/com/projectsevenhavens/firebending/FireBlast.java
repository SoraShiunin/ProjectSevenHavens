package com.projectsevenhavens.firebending;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.LinkedHashMap;
import java.util.Map;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.FluidCollisionMode;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;

public class FireBlast extends FireAbility {

	private static final int MAX_TICKS = 10000;

	@Attribute("PowerFurnace")
	private boolean powerFurnace;
	private boolean showParticles;
	private boolean dissipate;
	private boolean isFireBurst = false;
	private boolean fireBurstIgnite;
	private int ticks;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private double speedFactor;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double collisionRadius;
	@Attribute(Attribute.FIRE_TICK) @DayNightFactor
	private double fireTicks;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	private double flameRadius;
	private Random random;
	private Location location;
	private Location origin;
	private Vector direction;
	private List<Block> safeBlocks;
	private Map<Block, TempBlock> drying = new LinkedHashMap<>();
	private BurstGroup group;
	private long visibleAfter = Long.MAX_VALUE;
	private boolean retiring;

	/** The last live ray retires terrain borrowed by this burst, including earlier rays. */
	static final class BurstGroup {
		final Map<Block, TempBlock> drying = new LinkedHashMap<>();
		int live;
		int ignitions;
	}

	static long blastCapacityUsed() {
		return getAbilities(FireBlastCharged.class).size() + getAbilities(FireBlast.class).stream()
				.filter(ray -> !ray.isFireBurst).limit(256).count();
	}

	static long activeBursts() {
		return getAbilities(FireBlast.class).stream().map(ray -> ray.group)
				.filter(java.util.Objects::nonNull).distinct().limit(128).count();
	}

	void joinBurst(BurstGroup group) {
		this.group = group;
		drying = group.drying;
		group.live++;
		collisionRadius = Math.clamp(collisionRadius, .05, 8);
	}

	void showAfter(long age) {
		visibleAfter = age;
	}

	@Override
	public boolean consumesSustainedStamina() {
		return !isFireBurst;
	}

	public FireBlast(final Location location, final Vector direction, final Player player, final double damage, final List<Block> safeBlocks) {
		super(player);

		if (bPlayer == null || !loaded(location) || player.getWorld() != location.getWorld() || immersed(location.getBlock())) {
			return;
		}

		this.setFields(true);
		this.safeBlocks = safeBlocks;
		this.damage = damage;
		this.location = location.clone();
		this.origin = location.clone();
		this.direction = direction.clone().normalize();

		// The following code determines the total additive modifier between Blue Fire & Day Modifiers
		//this.applyModifiers(this.damage, this.range);

		this.start(false);
	}
	
	public FireBlast(final Player player) {
		super(player);

		if (this.bPlayer == null || this.bPlayer.isOnCooldown("FireBlast") || FireBlastCharged.isCharging(player)
				|| blastCapacityUsed() >= 256) return;
		final Location eye = player.getEyeLocation();
		if (!loaded(eye) || immersed(eye.getBlock()) || RegionProtection.isRegionProtected(this, eye)) return;

		this.setFields(false);
		this.isFireBurst = false;
		this.safeBlocks = new ArrayList<>();
		this.location = eye.clone();
		this.origin = eye.clone();
		this.direction = eye.getDirection().normalize();
		// Sweep the opening offset on the first tick, before any target behind it can be hit.

		this.start();
		if (isStarted() && !isRemoved()) this.bPlayer.addCooldown("FireBlast", this.cooldown);
	}

	private void setFields(boolean burst) {
		this.isFireBurst = burst;
		this.powerFurnace = true;
		this.showParticles = true;
		this.fireBurstIgnite = getConfig().getBoolean("Abilities.Fire.FireBurst.Ignite");
		this.dissipate = getConfig().getBoolean("Abilities.Fire.FireBlast.Dissipate");
		String base = "Abilities.Fire.FireBlast.";
		String mode = burst ? "Abilities.Fire.FireBurst." : base;
		this.cooldown = getConfig().getLong(base + "Cooldown");
		this.range = getConfig().getDouble(mode + "Range", getConfig().getDouble(base + "Range"));
		this.speed = getConfig().getDouble(mode + "Speed", getConfig().getDouble(base + "Speed"));
		this.collisionRadius = getConfig().getDouble(mode + "CollisionRadius", getConfig().getDouble(base + "CollisionRadius"));
		this.fireTicks = getConfig().getDouble(mode + "FireTicks", getConfig().getDouble(base + "FireTicks"));
		this.knockback = getConfig().getDouble(mode + "Knockback", getConfig().getDouble(base + "Knockback"));
		this.flameRadius = getConfig().getDouble(mode + "FlameParticleRadius", getConfig().getDouble(base + "FlameParticleRadius"));
		this.damage = getConfig().getDouble(mode + "Damage");
		this.random = new Random();
	}

	private void advanceLocation(java.util.Collection<Entity> candidates) {
		if (this.isFireBurst) {
			this.flameRadius += 0.06;
		}

		if (this.showParticles) {
			playFirebendingParticles(this.location, 6, this.flameRadius, this.flameRadius, this.flameRadius);
		}

		emitFirebendingLight(this.location);

		sweep(candidates, speedFactor);
		if (!isRemoved() && this.random.nextInt(4) == 0) playFirebendingSound(this.location);
	}

	private void sweep(java.util.Collection<Entity> candidates, double distance) {
		int steps = Math.max(1, (int) Math.ceil(distance / .2));
		Vector step = direction.clone().multiply(distance / steps);
		Block previousCell = null;
		for (int i = 0; i < steps; i++) {
			Location next = location.clone().add(step);
			if (!hasLoadedPath(location, next)
					|| next.distanceSquared(origin) > range * range || RegionProtection.isRegionProtected(this, next)
					|| com.projectsevenhavens.airbending.AirShield.blocksAttack(this, next) || FireShield.isWithinShield(next, player)) {
				remove();
				return;
			}
			var ray = location.getWorld().rayTraceBlocks(location, direction, step.length(), FluidCollisionMode.ALWAYS, true);
			Block contact = ray == null ? next.getBlock() : ray.getHitBlock();
			if (contact != null && !contact.equals(previousCell) && !checkLocation(contact)) return;
			if (isRemoved()) return;
			previousCell = contact;
			location = next;
			checkTargets(candidates);
			if (isRemoved()) return;
		}
	}

	public boolean checkLocation(Block block) {
		if (!loaded(block.getLocation()) || immersed(block) || RegionProtection.isRegionProtected(this, block.getLocation())) {
			this.remove();
			return false;
		}
		dryProjectileBlock(block, location, drying);
		for (org.bukkit.block.BlockFace face : java.util.List.of(org.bukkit.block.BlockFace.UP, org.bukkit.block.BlockFace.DOWN,
				org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.WEST, org.bukkit.block.BlockFace.EAST)) {
			Block neighbor = block.getRelative(face);
			if (hasLoadedPath(location, neighbor.getLocation().add(.5, .5, .5))
					&& isSnow(neighbor)) dryProjectileBlock(neighbor, location, drying);
		}
		if (!block.isPassable()) {
			if (this.powerFurnace && block.getState() instanceof Furnace furnace) {
				String ability = this.isFireBurst ? "FireBurst" : "FireBlast";
				int heat = getConfig().getInt("Abilities.Fire." + ability + ".FurnaceHeatTicks", 800);
				if (heat > 0) {
					furnace.setBurnTime((short)Math.min(1200, heat));
					furnace.update();
				}
			} else if (block.getBlockData() instanceof Campfire campfire) {
				if(!campfire.isLit()) {
					if(block.getType() != Material.SOUL_CAMPFIRE || bPlayer.canUseSubElement(SubElement.BLUE_FIRE)) {
						campfire.setLit(true);
						block.setBlockData(campfire);
					}
				}
			} else if (safeToInspectFire(this.location) && isIgnitable(this.location.getBlock())) {
				if (!this.isFireBurst || this.fireBurstIgnite) {
					this.ignite(this.location);
				}
			} else if (block.getType() == Material.WET_SPONGE) {
				dryContactedBlock(block, this.location, this);
			}
			this.remove();
			return false;
		}
		return true;
	}
	@Override
	public void remove() {
		if (retiring || isRemoved()) return;
		retiring = true;
		try {
			if (group == null || --group.live == 0) revertProjectileDrying(drying);
		} finally {
			super.remove();
		}
	}
	private void checkTargets(java.util.Collection<Entity> candidates) {
        if (com.projectsevenhavens.airbending.AirShield.blocksAttack(this, location) || FireShield.isWithinShield(location, player)) {
            remove();
            return;
        }
		LivingEntity nearest = null;
		double nearestDistance = Double.POSITIVE_INFINITY;
		var contact = org.bukkit.util.BoundingBox.of(location.toVector(), collisionRadius, collisionRadius, collisionRadius);
        for (Entity entity : candidates) {
			if (!(entity instanceof LivingEntity living) || !contact.overlaps(living.getBoundingBox())) continue;
			if (!loaded(living.getLocation()) || living instanceof Player target
					&& (target.getGameMode() == GameMode.CREATIVE || target.getGameMode() == GameMode.SPECTATOR)) continue;
			if (!canAffectTarget(this, living)) continue;
			Vector center = living.getBoundingBox().getCenter();
			Vector delta = center.subtract(location.toVector());
			double distance = delta.lengthSquared();
			if (!hasLoadedPath(location, location.clone().add(delta))) continue;
			if (distance >= nearestDistance || distance > .0001 && location.getWorld().rayTraceBlocks(location,
					delta.clone().normalize(), Math.sqrt(distance), FluidCollisionMode.NEVER, true) != null) continue;
			nearest = living;
			nearestDistance = distance;
		}
		if (nearest == null) return;
		double before = nearest.getHealth() + nearest.getAbsorptionAmount();
		DamageHandler.damageEntity(nearest, damage, this);
		if (before > nearest.getHealth() + nearest.getAbsorptionAmount()) {
			if (isRemoved()) return;
			if (!loaded(nearest.getLocation()) || nearest.getWorld() != location.getWorld() || !canAffectTarget(this, nearest)) {
				remove();
				return;
			}
			double push = bPlayer.isAvatarState() ? AvatarState.getValue(knockback) : knockback;
			final Vector impulse = direction.clone().multiply(Math.min(5, push));
			final LivingEntity target = nearest;
			GeneralMethods.trySetVelocity(this, target, impulse, (affected, applied) -> {
				Location feet = target.getLocation();
				Location destination = feet.clone().add(applied);
				return affected == target && !isRemoved() && feet.getWorld() == location.getWorld()
						&& canAffectTarget(this, target) && hasLoadedPath(feet, destination)
						&& !RegionProtection.isRegionProtected(this, destination);
			});
			if (isRemoved()) return;
			if (target.getWorld() != location.getWorld() || !canAffectTarget(this, target)) { remove(); return; }
			AirAbility.breakBreathbendingHold(nearest);
			if (fireTicks > 0) {
				nearest.setFireTicks(Math.max(nearest.getFireTicks(), Math.clamp((int) (fireTicks * 20), 1, 1200)));
				new FireDamageTimer(nearest, player, this);
			}
		}
		remove();
	}
	static boolean safeToInspectFire(Location point) {
		return hasLoadedPath(point.clone().subtract(1, 1, 1), point.clone().add(1, 1, 1));
	}

	private void ignite(final Location location) {
		for (final Block block : GeneralMethods.getBlocksAroundPoint(location, this.collisionRadius)) {
			if (group != null && group.ignitions >= 1024) return;
			if (safeToInspectFire(block.getLocation())
					&& (!isFireBurst || player.getWorld() == location.getWorld()
							&& player.getLocation().distanceSquared(block.getLocation()) > 4)
					&& isIgnitable(block) && !this.safeBlocks.contains(block) && !TempBlock.isTempBlock(block)
                    && !RegionProtection.isRegionProtected(this, block.getLocation())) {
				if (canFireGrief()) { //Regrow the plant or snow LATER since the fire destroys the block
					if (isPlant(block) || isSnow(block)) {
						block.setType(Material.AIR);
						new PlantRegrowth(this.player, block);
					}
				}
				createTempFire(block.getLocation());
				if (group != null && TempBlock.isTempBlock(block)) group.ignitions++;	
			}
		}
	}

	private static boolean immersed(Block block) {
		return block.isLiquid() || isWater(block.getBlockData());
	}

	private static boolean loaded(Location point) {
		final var world = point.getWorld();
		return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
	}

	/** Guard every chunk touched by a short ray, including corners between the sampled endpoints. */
	static boolean hasLoadedPath(Location from, Location to) {
		final var world = from.getWorld();
		if (world != to.getWorld() || !loaded(from) || !loaded(to)) return false;
		final int minX = Math.min(from.getBlockX(), to.getBlockX()) >> 4;
		final int maxX = Math.max(from.getBlockX(), to.getBlockX()) >> 4;
		final int minZ = Math.min(from.getBlockZ(), to.getBlockZ()) >> 4;
		final int maxZ = Math.max(from.getBlockZ(), to.getBlockZ()) >> 4;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				if (!world.isChunkLoaded(x, z)) return false;
			}
		}
		return true;
	}

	@Override
	public void progress() {
		if (!loaded(this.location) || player.getWorld() != this.location.getWorld()
				|| !this.bPlayer.canBendIgnoreBindsCooldowns(this) || RegionProtection.isRegionProtected(this, this.location)) {
			this.remove();
			return;
		}

		if (!Double.isFinite(speed) || !Double.isFinite(range) || !Double.isFinite(collisionRadius)) {
			remove();
			return;
		}
		range = Math.clamp(range, .1, 128);
		collisionRadius = Math.clamp(collisionRadius, .05, 8);
		this.speedFactor = Math.clamp(this.speed / 20.0, .05, 8);
		this.ticks++;

		if (isFireBurst && getRunningTicks() >= visibleAfter) showParticles = true;
		if (this.ticks > MAX_TICKS || isFireBurst && getRunningTicks() > 1200) {
			this.remove();
			return;
		}

		if (this.location.distanceSquared(this.origin) > this.range * this.range) {
			this.remove();
			return;
		}

		boolean opening = !isFireBurst && ticks == 1;
		double scanRadius = collisionRadius + speedFactor + (opening ? 1 : 0);
		var candidates = location.getWorld().getNearbyEntities(location, scanRadius, scanRadius, scanRadius);
		if (opening) sweep(candidates, 1);
		else checkTargets(candidates);
		if (isRemoved()) return;
		this.advanceLocation(candidates);
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean annihilateBlasts(final Location location, final double radius, final Player source) {
		boolean broke = false;
		for (final FireBlast blast : getAbilities(FireBlast.class)) {
			final Location fireBlastLocation = blast.location;
			if (location.getWorld().equals(fireBlastLocation.getWorld()) && !blast.player.equals(source)) {
				if (location.distanceSquared(fireBlastLocation) <= radius * radius) {
					blast.remove();
					broke = true;
				}
			}
		}
		if (FireBlastCharged.annihilateBlasts(location, radius, source)) {
			broke = true;
		}
		return broke;
	}

	public static ArrayList<FireBlast> getAroundPoint(final Location location, final double radius) {
		final ArrayList<FireBlast> list = new ArrayList<FireBlast>();
		for (final FireBlast fireBlast : getAbilities(FireBlast.class)) {
			final Location fireblastlocation = fireBlast.location;
			if (location.getWorld().equals(fireblastlocation.getWorld())) {
				if (location.distanceSquared(fireblastlocation) <= radius * radius) {
					list.add(fireBlast);
				}
			}
		}
		return list;
	}

	public static void removeFireBlastsAroundPoint(final Location location, final double radius) {
		for (final FireBlast fireBlast : getAbilities(FireBlast.class)) {
			final Location fireBlastLocation = fireBlast.location;
			if (location.getWorld().equals(fireBlastLocation.getWorld())) {
				if (location.distanceSquared(fireBlastLocation) <= radius * radius) {
					fireBlast.remove();
				}
			}
		}
		FireBlastCharged.removeFireballsAroundPoint(location, radius);
	}

	@Override
	public String getName() {
		return this.isFireBurst ? "FireBurst" : "FireBlast";
	}

	@Override
	public Location getLocation() {
		return this.location != null ? this.location : this.origin;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public double getCollisionRadius() {
		return this.collisionRadius;
	}

	public boolean isPowerFurnace() {
		return this.powerFurnace;
	}

	public void setPowerFurnace(final boolean powerFurnace) {
		this.powerFurnace = powerFurnace;
	}

	public boolean isShowParticles() {
		return this.showParticles;
	}

	public void setShowParticles(final boolean showParticles) {
		this.showParticles = showParticles;
	}

	public boolean isDissipate() {
		return this.dissipate;
	}

	public void setDissipate(final boolean dissipate) {
		this.dissipate = dissipate;
	}

	public int getTicks() {
		return this.ticks;
	}

	public void setTicks(final int ticks) {
		this.ticks = ticks;
	}

	public double getSpeedFactor() {
		return this.speedFactor;
	}

	public void setSpeedFactor(final double speedFactor) {
		this.speedFactor = speedFactor;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public void setCollisionRadius(final double collisionRadius) {
		this.collisionRadius = collisionRadius;
	}

	public double getFireTicks() {
		return this.fireTicks;
	}

	public void setFireTicks(final double fireTicks) {
		this.fireTicks = fireTicks;
	}

	public double getPushFactor() {
		return this.knockback;
	}

	public void setPushFactor(final double pushFactor) {
		this.knockback = pushFactor;
	}

	public Random getRandom() {
		return this.random;
	}

	public void setRandom(final Random random) {
		this.random = random;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public static int getMaxTicks() {
		return MAX_TICKS;
	}

	public List<Block> getSafeBlocks() {
		return this.safeBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public boolean isFireBurst() {
		return this.isFireBurst;
	}

	public void setFireBurst(final boolean isFireBurst) {
		this.isFireBurst = isFireBurst;
	}

}
