package com.projectsevenhavens.airbending;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.waterbending.WaterSpout;

public class AirSuction extends AirAbility {

	private final List<Block> affectedDoors = new ArrayList<>();

	private boolean progressing;
	private int flightTicks;
	private int particleCount;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.RADIUS)
	private double radius;
	@Attribute(Attribute.KNOCKBACK)
	private double pushFactor;
	@Attribute(Attribute.KNOCKBACK + "Others")
	private double pushFactorForOthers;
	private Random random;
	private Location location;
	private Location origin;
	private Vector direction;
	private boolean canAffectSelf;
	private int preparedSlot;
    private final java.util.Set<java.util.UUID> damaged = new java.util.HashSet<>();

	public AirSuction(final Player player) {
        this(player, true);
    }

    private AirSuction(final Player player, boolean selectOrigin) {
		super(player);

		if (this.bPlayer == null || !this.bPlayer.canBend(this)) {
			return;
		} else if (!loaded(player.getEyeLocation()) || player.getEyeLocation().getBlock().isLiquid()) {
			return;
		} else if (hasAbility(player, AirSpout.class) || hasAbility(player, WaterSpout.class)) {
			return;
		}

		if (hasAbility(player, AirSuction.class)) {
			final AirSuction suc = getAbility(player, AirSuction.class);
			if (suc.isProgressing()) return;
			if (!suc.ownsSelection()) {
				suc.remove();
			} else {
				final Location loc = suc.getTargetLocation();
				if (!RegionProtection.isRegionProtected(player, loc, this.getName())) suc.setOrigin(loc);
				return;
			}
		}

		this.progressing = false;
		this.preparedSlot = player.getInventory().getHeldItemSlot() + 1;
		this.particleCount = getConfig().getInt("Abilities.Air.AirSuction.Particles");
		this.speed = getConfig().getDouble("Abilities.Air.AirSuction.Speed");
		this.range = Math.clamp(getConfig().getDouble("Abilities.Air.AirSuction.Range"), .25, 128);
		this.radius = Math.clamp(getConfig().getDouble("Abilities.Air.AirSuction.Radius"), .05, 3);
		this.pushFactor = getConfig().getDouble("Abilities.Air.AirSuction.Push.Self");
		this.pushFactorForOthers = getConfig().getDouble("Abilities.Air.AirSuction.Push.Others");
		this.cooldown = getConfig().getLong("Abilities.Air.AirSuction.Cooldown");
		this.random = new Random();
		this.origin = selectOrigin ? this.getTargetLocation() : player.getEyeLocation();
		this.canAffectSelf = selectOrigin;

		if (RegionProtection.isRegionProtected(player, this.origin, this.getName())) {
			return;
		}

		this.location = null;

		this.start(false);
	}

	private static boolean loaded(Location at) {
		final var world = at.getWorld();
		return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	static void selectionChanged(Player player, int slot, boolean rebinding) {
		for (var selected : java.util.List.copyOf(getAbilities(player, AirSuction.class))) {
			if (!selected.isProgressing() && (selected.preparedSlot == slot) == rebinding) selected.remove();
		}
	}

	private boolean ownsSelection() {
		return this.origin != null && loaded(this.origin) && this.origin.getWorld() == player.getWorld()
				&& getRunningTicks() <= 600 && origin.distanceSquared(player.getEyeLocation()) <= range * range
				&& !RegionProtection.isRegionProtected(this, origin)
				&& this.preparedSlot == player.getInventory().getHeldItemSlot() + 1
				&& getName().equalsIgnoreCase(bPlayer.getAbilities().get(preparedSlot));
	}

	private boolean eligibleTarget(Entity entity) {
		return entity.isValid() && (entity instanceof LivingEntity living && AirWallImpact.allowed(this, living)
				|| entity instanceof org.bukkit.entity.Item || entity instanceof org.bukkit.entity.FallingBlock);
	}

	private boolean permitsPullContact(Entity target, Location struckAt) {
		final var world = struckAt.getWorld();
		if (world == null || !this.progressing || this.isRemoved() || this.location == null
				|| !this.player.isOnline() || this.player.isDead() || this.player.getWorld() != world
				|| this.location.getWorld() != world || target.getWorld() != world
				|| !target.isValid() || target.isDead() || target.getLocation().distanceSquared(struckAt) > .000001
				|| !loaded(struckAt) || !world.getWorldBorder().isInside(struckAt)
				|| RegionProtection.isRegionProtected(this, struckAt)) return false;
		return (target == this.player ? this.canAffectSelf : eligibleTarget(target))
				&& (!(target instanceof Player pulled) || !Commands.invincible.contains(pulled.getName()));
	}

	private boolean permitsPullRoute(Entity target, Location struckAt, Vector impulse) {
		final double length = impulse.length();
		if (!Double.isFinite(length) || !permitsPullContact(target, struckAt)) return false;
		final var world = struckAt.getWorld();
		final int samples = Math.max(1, (int) Math.ceil(length / .2));
		for (int i = 1; i <= samples; i++) {
			final Location at = struckAt.clone().add(impulse.clone().multiply(i / (double) samples));
			if (!loaded(at) || !world.getWorldBorder().isInside(at)
					|| RegionProtection.isRegionProtected(this, at)) return false;
		}
		return target instanceof LivingEntity || length <= .001
				|| world.rayTraceBlocks(struckAt, impulse, length, org.bukkit.FluidCollisionMode.NEVER, true) == null;
	}

	private boolean clearLoadedPath(Location from, Vector path, boolean verifyProtection) {
		final double length = path.length();
		if (length <= .001) return true;
		final int samples = Math.max(1, (int) Math.ceil(length / .2));
		for (int i = 1; i <= samples; i++) {
			Location at = from.clone().add(path.clone().multiply(i / (double) samples));
			if (!loaded(at) || verifyProtection && RegionProtection.isRegionProtected(this, at)) return false;
		}
		return from.getWorld().rayTraceBlocks(from, path, length,
				org.bukkit.FluidCollisionMode.NEVER, true) == null;
	}

	private Location aimed(double reach) {
		final Location eye = player.getEyeLocation();
		final Vector aim = eye.getDirection();
		Location last = eye;
		final double max = Math.clamp(reach, .25, 128);
		for (double d = .2; d <= max; d += .2) {
			final Location next = eye.clone().add(aim.clone().multiply(d));
			if (!loaded(next) || RegionProtection.isRegionProtected(player, next, getName())
					|| last.getWorld().rayTraceBlocks(last, aim, .2, org.bukkit.FluidCollisionMode.ALWAYS, true) != null) break;
			last = next;
		}
		return last;
	}

	private void advanceLocation() {
		playAirbendingParticles(this.location, this.particleCount, 0.275F, 0.275F, 0.275F);
		if (this.random.nextInt(4) == 0) {
			playAirbendingSound(this.location);
		}
		final double speedFactor = Math.clamp(this.speed * (ProjectSevenHavens.time_step / 1000.), .05, 8);
		int samples = Math.max(1, (int) Math.ceil(speedFactor / .2));
        for (int i = 0; i < samples; i++) {
            Location next = this.location.clone().add(this.direction.clone().multiply(speedFactor / samples));
            if (!loaded(next) || next.distanceSquared(this.origin) <= 1
                    || RegionProtection.isRegionProtected(player, next, getName())) {
                remove();
                return;
            }
            final Block block = next.getBlock();
            if (getConfig().getBoolean("Abilities.Air.AirSuction.CanOpenDoors", true)
                    && (Arrays.asList(AirBlast.DOORS).contains(block.getType()) || Arrays.asList(AirBlast.TDOORS).contains(block.getType()))
                    && !this.affectedDoors.contains(block)) AirMechanisms.activate(this, block, affectedDoors, true, false, false);
            if (block.isLiquid() || (!block.isPassable() && !this.affectedDoors.contains(block))) {
                remove();
                return;
            }
            if (next.getWorld().rayTraceBlocks(this.location, direction, speedFactor / samples,
                    org.bukkit.FluidCollisionMode.NEVER, true) != null) { remove(); return; }
            this.location = next;
        }
    }

    	private Location getTargetLocation() {
		return aimed(Math.min(64, getSelectRange()));
	}

	@Override
	public void progress() {
		if (this.player.isDead() || !this.player.isOnline()) {
			this.remove();
			return;
		}

		if (this.progressing) {
			if (++this.flightTicks > 400 || this.player.getWorld() != this.location.getWorld() || !loaded(this.location)
					|| !this.bPlayer.canBendIgnoreBindsCooldowns(this)
					|| RegionProtection.isRegionProtected(this.player, this.location, "AirSuction")) {
				this.remove();
				return;
			} else if (!this.location.getWorld().equals(this.origin.getWorld()) || this.location.distanceSquared(this.origin) > this.range * this.range || this.location.distanceSquared(this.origin) <= 1) {
				this.remove();
				return;
			}

			final BoundingBox contact = BoundingBox.of(this.location, this.radius, this.radius, this.radius);
			int visited = 0;
			for (final Entity entity : this.location.getWorld().getNearbyEntities(this.location, this.radius, this.radius, this.radius)) {
				if (++visited > 128) break;
				if (!(entity == this.player || eligibleTarget(entity)) || !contact.overlaps(entity.getBoundingBox())) continue;
				if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) || ((entity instanceof Player) && Commands.invincible.contains(((Player) entity).getName()))) {
					continue;
				}
				if ((entity.getEntityId() == this.player.getEntityId()) && !this.canAffectSelf) {
					continue;
				}
				
                Vector path = entity.getBoundingBox().getCenter().subtract(this.location.toVector());
                if (!clearLoadedPath(this.location, path, true)) continue;
                double knockback = Math.clamp(this.pushFactor, 0, 6);
				
				if (entity.getEntityId() != player.getEntityId()) {
					knockback = Math.clamp(this.pushFactorForOthers, 0, 6);
				}
				
				final Vector push = this.direction.clone();
                if (this.location.getWorld().equals(this.origin.getWorld())) {
					knockback *= 1 - this.location.distance(this.origin) / (2 * this.range);
				}
				
				if (!Double.isFinite(knockback) || knockback <= 0 || push.lengthSquared() <= .000001) continue;
				push.normalize().multiply(knockback);
				final Vector motion = entity.getVelocity();
				if (Math.abs(motion.dot(push)) > knockback) {
					final Vector mixed = this.direction.clone().normalize().add(motion);
					if (mixed.lengthSquared() > .000001) push.copy(mixed.normalize().multiply(knockback));
				}
				if (!(entity instanceof LivingEntity) && (push.lengthSquared() > 9
						|| entity.getLocation().distanceSquared(player.getLocation()) > 64 * 64
						|| !clearLoadedPath(entity.getLocation(), push, true))) continue;
				final Location struckAt = entity.getLocation();
				final boolean moved = permitsPullContact(entity, struckAt)
						&& GeneralMethods.trySetVelocity(this, entity, push, (affected, actual) ->
								affected == entity && permitsPullRoute(affected, struckAt, actual));
				
				if (entity instanceof LivingEntity living && entity != this.player) {
                    if (moved) AirWallImpact.track(this, living, living.getVelocity(), 0);
                    double damage = getConfig().getDouble("Abilities.Air.AirSuction.Damage", 0);
                    if (damage > 0 && damaged.size() < 128 && damaged.add(living.getUniqueId())) {
                        com.projectsevenhavens.util.DamageHandler.damageEntity(living, damage, this);
                    }
                }
				if (moved) entity.setFallDistance(0);

				if (entity != this.player && entity.getFireTicks() > 0) {
					entity.getWorld().playEffect(entity.getLocation(), Effect.EXTINGUISH, 0);
					entity.setFireTicks(0);
				}
				breakBreathbendingHold(entity);
			}

			this.advanceLocation();
		} else {
			if (bPlayer == null || player.isDead() || !player.isOnline()) {
				return;
			} else if (!origin.getWorld().equals(player.getWorld())) {
				remove();
				return;
			} else if (!ownsSelection() || !bPlayer.canBendIgnoreCooldowns(this)) {
				remove();
				return;
			}

			playAirbendingParticles(this.origin, getConfig().getInt("Abilities.Air.AirSuction.SelectParticles", 6), 0.5, 0.5, 0.5);
		}
	}

	public void shoot() {
		if (progressing || isRemoved() || AirInput.gustLimitReached()) return;
		Location eye = player.getEyeLocation();
        if (!loaded(eye) || eye.getBlock().isLiquid() || !bPlayer.canBend(this)) {
            remove();
            return;
        }
        Location target = aimed(this.range);
        double reach = eye.distance(target);
        var hit = reach <= .001 ? null : player.getWorld().rayTraceEntities(eye, eye.getDirection(), reach, 0,
                entity -> entity != player && eligibleTarget(entity));
        if (hit != null && hit.getHitEntity() != null) target = hit.getHitEntity().getLocation();

        if (!loaded(target) || !loaded(origin) || target.getWorld() != origin.getWorld() || target.distanceSquared(origin) < 1e-8
                || origin.distanceSquared(eye) > range * range
                || RegionProtection.isRegionProtected(player, origin, getName())
				|| RegionProtection.isRegionProtected(player, target, getName())
				|| !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
			remove();
			return;
		}
		this.location = target.clone();
		this.direction = GeneralMethods.getDirection(this.location, this.origin).normalize();
		this.progressing = true;
		com.projectsevenhavens.util.ChatUtil.castStarted(this);
		this.bPlayer.addCooldown(this);
	}

	public static void shoot(final Player player) {
		if (AirInput.gustLimitReached()) return;
		AirSuction suc = null;

		if (CoreAbility.hasAbility(player, AirSuction.class)) {
			suc = CoreAbility.getAbility(player, AirSuction.class);
			if (suc.isProgressing()) return;
			if (!suc.ownsSelection()) { suc.remove(); suc = null; }
		}
		if (suc == null) {
			suc = new AirSuction(player, false);
			suc.setOrigin(player.getEyeLocation().clone());
			suc.setCanEffectSelf(false);
		}

		if (suc.isStarted() && suc.getOrigin() != null) {
			suc.shoot();
		}
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean removeAirSuctionsAroundPoint(final Location location, final double radius) {
		boolean removed = false;
		for (final AirSuction airSuction : getAbilities(AirSuction.class)) {
			final Location airSuctionlocation = airSuction.location;
			if (airSuctionlocation != null && location.getWorld() == airSuctionlocation.getWorld()) {
				if (location.distanceSquared(airSuctionlocation) <= radius * radius) {
					airSuction.remove();
				}
				removed = true;
			}
		}
		return removed;
	}

	@Override
	public String getName() {
		return "AirSuction";
	}

	@Override
	public Location getLocation() {
		return this.location;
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
		return this.getRadius();
	}

	public boolean isProgressing() {
		return this.progressing;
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

	public int getParticleCount() {
		return this.particleCount;
	}

	public void setParticleCount(final int particleCount) {
		this.particleCount = particleCount;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getPushFactor() {
		return this.pushFactor;
	}

	public void setPushFactor(final double pushFactor) {
		this.pushFactor = pushFactor;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setCanEffectSelf(final boolean affect) {
		this.canAffectSelf = affect;
	}

	public static int getSelectParticles() {
		return getConfig().getInt("Abilities.Air.AirSuction.SelectParticles");
	}

	public static double getSelectRange() {
		return getConfig().getDouble("Abilities.Air.AirSuction.SelectRange");
	}

}
