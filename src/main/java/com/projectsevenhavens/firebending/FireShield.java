package com.projectsevenhavens.firebending;

import java.util.Random;


import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.util.FireDamageTimer;

public class FireShield extends FireAbility {

	private boolean shield;
	@Attribute("IgniteEntities")
	private boolean ignite;
	@Attribute("Disc" + Attribute.DURATION) @DayNightFactor
	private long discDuration;
	@Attribute("Shield" + Attribute.DURATION) @DayNightFactor
	private long shieldDuration;
	@Attribute("Disc" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long discCooldown;
	@Attribute("Shield" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long shieldCooldown;
	@Attribute("Shield" + Attribute.RADIUS) @DayNightFactor
	private double shieldRadius;
	@Attribute("Disc" + Attribute.RADIUS) @DayNightFactor
	private double discRadius;
	@Attribute("Disc" + Attribute.FIRE_TICK) @DayNightFactor
	private double discFireTicks;
	@Attribute("Shield" + Attribute.FIRE_TICK) @DayNightFactor
	private double shieldFireTicks;
	private Location location;
	private Random random;
	private int increment = 20;

	public FireShield(final Player player) {
		this(player, false);
	}

	public FireShield(final Player player, final boolean shield) {
		super(player);

		this.shield = shield;
		this.ignite = true;
		this.discCooldown = getConfig().getLong("Abilities.Fire.FireShield.Disc.Cooldown");
		this.discDuration = getConfig().getLong("Abilities.Fire.FireShield.Disc.Duration");
		this.discRadius = Math.clamp(getConfig().getDouble("Abilities.Fire.FireShield.Disc.Radius"), .1, 9);
		this.discFireTicks = getConfig().getDouble("Abilities.Fire.FireShield.Disc.FireTicks");
		this.shieldCooldown = getConfig().getLong("Abilities.Fire.FireShield.Shield.Cooldown");
		this.shieldDuration = getConfig().getLong("Abilities.Fire.FireShield.Shield.Duration");
		this.shieldRadius = Math.clamp(getConfig().getDouble("Abilities.Fire.FireShield.Shield.Radius"), .1, 9);
		this.shieldFireTicks = getConfig().getDouble("Abilities.Fire.FireShield.Shield.FireTicks");
		this.random = new Random();

		if (hasAbility(player, FireShield.class) || this.bPlayer.isOnCooldown("FireShield")) {
			return;
		} else if (!player.getEyeLocation().getBlock().isLiquid()) {
			this.start();
			if (isStarted() && !isRemoved() && !shield) {
				this.bPlayer.addCooldown(this);
			}
		}
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean isWithinShield(final Location location) {
		return isWithinShield(location, null);
	}

	public static boolean isWithinShield(final Location location, final Player caster) {
		for (FireShield fireShield : getAbilities(FireShield.class)) {
			Player owner = fireShield.player;
			if (owner.equals(caster) || !owner.getWorld().equals(location.getWorld())
					|| fireShield.shield && !owner.isSneaking()) continue;
			Location center = owner.getEyeLocation();
			if (!fireShield.shield) center.add(center.getDirection().multiply(fireShield.shieldRadius));
			double radius = fireShield.shield ? fireShield.shieldRadius : fireShield.discRadius;
			if (center.distanceSquared(location) <= radius * radius && loaded(center)
					&& !GeneralMethods.isRegionProtectedFromBuild(fireShield, center)) return true;
		}
		return false;
	}

	@Override
	public void progress() {
		if (!this.bPlayer.canBendIgnoreCooldowns(this) || player.getEyeLocation().getBlock().isLiquid()) {
			this.remove();
			return;
		} else if ((!this.player.isSneaking() && this.shield) || (System.currentTimeMillis() > this.getStartTime() + this.shieldDuration && this.shield && this.shieldDuration > 0)) {
			this.remove();
			return;
		} else if (System.currentTimeMillis() > this.getStartTime() + this.discDuration && !this.shield) {
			this.remove();
			return;
		}

		if (this.shield) {
			location = player.getEyeLocation();
			if (GeneralMethods.isRegionProtectedFromBuild(this, location)) { remove(); return; }
			double ring = Math.clamp(shieldRadius, .1, 9) / 1.5;
			for (int theta = 0; theta < 180; theta += increment) {
				double polar = Math.toRadians(theta);
				for (int phi = 0; phi < 360; phi += increment) {
					if (random.nextInt(4) != 0) continue;
					double azimuth = Math.toRadians(phi);
					Location point = location.clone().add(ring * Math.cos(azimuth) * Math.sin(polar),
							ring * Math.cos(polar), ring * Math.sin(azimuth) * Math.sin(polar));
					displayFlame(point, 1, .1);
				}
			}
			increment += 20;
			if (increment >= 70) increment = 20;
			igniteNearby(shieldRadius, shieldFireTicks);
			dryNearby(shieldRadius);
		} else {
			this.location = this.player.getEyeLocation();
            if (GeneralMethods.isRegionProtectedFromBuild(this, location)) { remove(); return; }
			final Vector direction = this.location.getDirection();
			this.location.add(direction.clone().multiply(this.shieldRadius));
			if (GeneralMethods.isRegionProtectedFromBuild(this, location)) { remove(); return; }
			displayFlame(location, 3, .2);
			Vector side = new Vector(direction.getY(), -direction.getX(), 0);
			if (side.lengthSquared() < .01) side = new Vector(1, 0, 0);
			side.normalize();
			Vector up = direction.clone().crossProduct(side).normalize();
			double ring = Math.clamp(discRadius, .1, 9) / 1.5;
			for (int degrees = 0; degrees < 360; degrees += 20) {
				double angle = Math.toRadians(degrees);
				Location point = location.clone().add(side.clone().multiply(Math.cos(angle) * ring))
						.add(up.clone().multiply(Math.sin(angle) * ring));
				displayFlame(point, 2, .3);
			}			this.igniteNearby(this.discRadius + 1, this.discFireTicks);
			dryNearby(discRadius);
		}
	}

	@Override
	public void remove() {
		if (isStarted() && !isRemoved()) bPlayer.addCooldown(this);
		super.remove();
	}
	private void dryNearby(double radius) {
		final int bound = (int) Math.ceil(Math.clamp(radius, .1, 9));
		final double radiusSquared = Math.pow(Math.clamp(radius, .1, 9), 2);
		final var world = location.getWorld();
		final int originX = location.getBlockX(), originY = location.getBlockY(), originZ = location.getBlockZ();
		int seen = 0;
		for (int x = originX - bound; x <= originX + bound; x++) {
			for (int y = Math.max(world.getMinHeight(), originY - bound); y <= Math.min(world.getMaxHeight() - 1, originY + bound); y++) {
				for (int z = originZ - bound; z <= originZ + bound; z++) {
					final Location cell = new Location(world, x + .5, y + .5, z + .5);
					if (location.distanceSquared(cell) > radiusSquared || !loaded(cell)) continue;
					if (++seen > 512) return;
					final Block block = cell.getBlock();
					final var type = block.getType();
					if (type != org.bukkit.Material.WET_SPONGE && type != org.bukkit.Material.SNOW
							&& type != org.bukkit.Material.SNOW_BLOCK && type != org.bukkit.Material.POWDER_SNOW) continue;
					final Vector delta = cell.toVector().subtract(location.toVector());
					if (loadedLine(location, delta)) dryContactedBlock(block, location, this);
				}
			}
		}
	}

	private static boolean loaded(Location at) {
		final var world = at.getWorld();
		return at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private static boolean loadedLine(Location start, Vector delta) {
		final int steps = Math.max(1, (int) Math.ceil(delta.length() / .2));
		for (int i = 1; i <= steps; i++) {
			if (!loaded(start.clone().add(delta.clone().multiply((double) i / steps)))) return false;
		}
		return true;
	}

	private void displayFlame(Location point, int count, double spread) {
		if (GeneralMethods.isRegionProtectedFromBuild(this, point)) return;
		playFirebendingParticles(point, count, spread, spread, spread);
		emitFirebendingLight(point);
		if (random.nextInt(7) == 0) playFirebendingSound(point);
	}
	private void igniteNearby(double radius, double seconds) {
		if (!this.ignite) return;
		
		final double reach = Math.clamp(radius, .1, 10);
		int visited = 0;
		for (Entity entity : this.location.getWorld().getNearbyEntities(this.location, reach, reach, reach)) {
			if (++visited > 128) break;
			if (!(entity instanceof LivingEntity living) || !canAffectTarget(this, living)) continue;
			Vector line = living.getLocation().add(0, living.getHeight() / 2, 0).toVector().subtract(this.location.toVector());
			if (!loadedLine(this.location, line)) continue;
			if (line.lengthSquared() > 0.0001 && this.location.getWorld().rayTraceBlocks(this.location,
					line.clone().normalize(), line.length(), org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
			living.setFireTicks(Math.max(living.getFireTicks(), Math.clamp((int) (seconds * 20), 1, 1200)));
			new FireDamageTimer(living, this.player, this);
		}
	}
	@Override
	public String getName() {
		return "FireShield";
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public long getCooldown() {
		return this.shield ? this.shieldCooldown : this.discCooldown;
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
		return this.shield ? this.shieldRadius : this.discRadius;
	}

	public boolean isShield() {
		return this.shield;
	}

	public void setShield(final boolean shield) {
		this.shield = shield;
	}

	public boolean isIgnite() {
		return this.ignite;
	}

	public void setIgnite(final boolean ignite) {
		this.ignite = ignite;
	}

	public long getDuration() {
		return this.shield ? this.shieldDuration : this.discDuration;
	}

	public void setDiscDuration(final long duration) {
		this.discDuration = duration;
	}

	public void setShieldDuration(final long duration) {
		this.shieldDuration = duration;
	}

	public double getShieldRadius() {
		return this.shieldRadius;
	}

	public void setShieldRadius(final double shieldRadius) {
		this.shieldRadius = shieldRadius;
	}

	public double getDiscRadius() {
		return this.discRadius;
	}

	public void setDiscRadius(final double discRadius) {
		this.discRadius = discRadius;
	}

	public double getFireTicks(final boolean shield) {
		return shield ? this.shieldFireTicks : this.discFireTicks;
	}

	public void setFireTicks(final double fireTicks, final boolean shield) {
		if (shield) {
			this.shieldFireTicks = fireTicks;
		} else {
			this.discFireTicks = fireTicks;
		}
	}

	public void setDiscCooldown(final long cooldown) {
		this.discCooldown = cooldown;
	}

	public void setShieldCooldown(final long cooldown) {
		this.shieldCooldown = cooldown;
	}

}
