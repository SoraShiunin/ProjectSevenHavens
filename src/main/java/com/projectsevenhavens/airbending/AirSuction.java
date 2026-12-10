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
    private final java.util.Set<java.util.UUID> damaged = new java.util.HashSet<>();

	public AirSuction(final Player player) {
        this(player, true);
    }

    private AirSuction(final Player player, boolean selectOrigin) {
		super(player);

		if (this.bPlayer == null || !this.bPlayer.canBend(this)) {
			return;
		} else if (player.getEyeLocation().getBlock().isLiquid()) {
			return;
		} else if (hasAbility(player, AirSpout.class) || hasAbility(player, WaterSpout.class)) {
			return;
		}

		if (hasAbility(player, AirSuction.class)) {
			final AirSuction suc = getAbility(player, AirSuction.class);
			if (!suc.isProgressing()) {
				final Location loc = this.getTargetLocation();

				if (!RegionProtection.isRegionProtected(player, loc, this.getName())) {
					suc.setOrigin(loc);
				}
			}
			return;
		}

		this.progressing = false;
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

	private void advanceLocation() {
		playAirbendingParticles(this.location, this.particleCount, 0.275F, 0.275F, 0.275F);
		if (this.random.nextInt(4) == 0) {
			playAirbendingSound(this.location);
		}
		final double speedFactor = Math.clamp(this.speed * (ProjectSevenHavens.time_step / 1000.), .05, 8);
		int samples = Math.max(1, (int) Math.ceil(speedFactor / .2));
        for (int i = 0; i < samples; i++) {
            Location next = this.location.clone().add(this.direction.clone().multiply(speedFactor / samples));
            Block block = next.getBlock();
            if (RegionProtection.isRegionProtected(player, next, getName())) {
                remove();
                return;
            }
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
		return AirBlast.aimed(this.player, getSelectRange());
	}

	@Override
	public void progress() {
		if (this.player.isDead() || !this.player.isOnline()) {
			this.remove();
			return;
		}

		if (this.progressing) {
			if (RegionProtection.isRegionProtected(this.player, this.location, "AirSuction")) {
				this.remove();
				return;
			} else if (!this.location.getWorld().equals(this.origin.getWorld()) || this.location.distanceSquared(this.origin) > this.range * this.range || this.location.distanceSquared(this.origin) <= 1) {
				this.remove();
				return;
			}

			for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this.location, this.radius)) {
				if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) || ((entity instanceof Player) && Commands.invincible.contains(((Player) entity).getName()))) {
					continue;
				}
				if ((entity.getEntityId() == this.player.getEntityId()) && !this.canAffectSelf) {
					continue;
				}
				
				if (entity instanceof LivingEntity living && !AirWallImpact.allowed(this, living)) continue;
                Vector path = entity.getBoundingBox().getCenter().subtract(this.location.toVector());
                if (path.lengthSquared() > .000001 && this.location.getWorld().rayTraceBlocks(this.location, path,
                        path.length(), org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
                double knockback = this.pushFactor;
				
				if (entity.getEntityId() != player.getEntityId()) {
					knockback = this.pushFactorForOthers;
				}
				
				final Vector push = this.direction.clone();
                if (this.location.getWorld().equals(this.origin.getWorld())) {
					knockback *= 1 - this.location.distance(this.origin) / (2 * this.range);
				}
				
				push.normalize().multiply(knockback);
				
				if (Math.abs(entity.getVelocity().dot(push)) > knockback) {
					push.normalize().add(entity.getVelocity()).multiply(knockback);
				}
				GeneralMethods.setVelocity(this, entity, push.normalize().multiply(knockback));
				
				if (entity instanceof LivingEntity living && entity != this.player) {
                    AirWallImpact.track(this, living, push, 0);
                    double damage = getConfig().getDouble("Abilities.Air.AirSuction.Damage", 0);
                    if (damage > 0 && damaged.size() < 128 && damaged.add(living.getUniqueId())) {
                        com.projectsevenhavens.util.DamageHandler.damageEntity(living, damage, this);
                    }
                }
				entity.setFallDistance(0);

				if (entity.getFireTicks() > 0) {
					entity.getWorld().playEffect(entity.getLocation(), Effect.EXTINGUISH, 0);
				}
				entity.setFireTicks(0);
				breakBreathbendingHold(entity);
			}

			this.advanceLocation();
		} else {
			if (bPlayer == null || player.isDead() || !player.isOnline()) {
				return;
			} else if (!origin.getWorld().equals(player.getWorld())) {
				remove();
				return;
			} else if (!bPlayer.canBendIgnoreCooldowns(this)) {
				remove();
				return;
			} else if (getRunningTicks() > 600 || origin.distanceSquared(player.getLocation()) > this.range * this.range) {
				remove();
				return;
			}

			playAirbendingParticles(this.origin, getConfig().getInt("Abilities.Air.AirSuction.SelectParticles", 6), 0.5, 0.5, 0.5);
		}
	}

	public void shoot() {
		Location eye = player.getEyeLocation();
        Location target = AirBlast.aimed(player, this.range);
        double reach = eye.distance(target);
        var hit = reach <= .001 ? null : player.getWorld().rayTraceEntities(eye, eye.getDirection(), reach, 0,
                entity -> entity != player && entity.isValid() && !(entity instanceof org.bukkit.entity.Display)
                        && !(entity instanceof org.bukkit.entity.Interaction)
                        && (!(entity instanceof LivingEntity living) || AirWallImpact.allowed(this, living)));
        if (hit != null && hit.getHitEntity() != null) target = hit.getHitEntity().getLocation();

        if (target.getWorld() != origin.getWorld() || target.distanceSquared(origin) < 1e-8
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
		this.bPlayer.addCooldown(this);
	}

	public static void shoot(final Player player) {
		AirSuction suc = null;

		if (CoreAbility.hasAbility(player, AirSuction.class)) {
			suc = CoreAbility.getAbility(player, AirSuction.class);
			if (suc.isProgressing()) {
				return;
			}
		} else {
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
