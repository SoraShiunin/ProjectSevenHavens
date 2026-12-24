package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.ProjectileContact;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.BlueFireAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;

public class FireBlastCharged extends FireAbility {

	private static final Map<Entity, FireBlastCharged> EXPLOSIONS = new ConcurrentHashMap<>();

	private boolean charged;
	private boolean launched;
	private long kickReservationUntil = -1;
	private boolean deferredKickRelease;
	private boolean deferredKickReleaseReady;
	private int preparedSlot;
	private World preparedWorld;
	private boolean canDamageBlocks;
	private boolean dissipate;
	private long time;
	@Attribute(Attribute.CHARGE_DURATION) @DayNightFactor(invert = true)
	private long chargeTime;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private long interval;
	private long lastStep;
	@Attribute("Min" + Attribute.DAMAGE) @DayNightFactor
	private double minDamage;
	@Attribute("Max" + Attribute.DAMAGE) @DayNightFactor
	private double maxDamage;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	private double collisionRadius;
    @Attribute(Attribute.SPEED) private double chargedSpeed;
	@Attribute(Attribute.DAMAGE + Attribute.RADIUS) @DayNightFactor
	private double damageRadius;
	@Attribute("Explosion" + Attribute.RADIUS) @DayNightFactor
	private double explosionRadius;
	private double innerRadius;
	@Attribute(Attribute.FIRE_TICK) @DayNightFactor
	private double fireTicks;
	private TNTPrimed explosion;
	private Location origin;
	private Location location;
	private Vector direction;
	private FireBlast.Steering steering;
    private final java.util.Map<Block, com.projectsevenhavens.util.TempBlock> drying = new java.util.LinkedHashMap<>();

	public FireBlastCharged(final Player player) {
		super(player);

		if (this.bPlayer == null || !this.bPlayer.canBend(this) || isCharging(player)
				|| FireBlast.blastCapacityUsed() >= 256) {
			return;
		}

		this.charged = false;
		this.launched = false;
		this.preparedSlot = player.getInventory().getHeldItemSlot();
		this.preparedWorld = player.getWorld();
		this.canDamageBlocks = getConfig().getBoolean("Abilities.Fire.FireBlast.Charged.DamageBlocks");
		this.dissipate = getConfig().getBoolean("Abilities.Fire.FireBlast.Dissipate");
		this.chargeTime = (long) getConfig().getLong("Abilities.Fire.FireBlast.Charged.ChargeTime");
		this.cooldown = getConfig().getLong("Abilities.Fire.FireBlast.Charged.Cooldown");
		this.time = System.currentTimeMillis();
		this.interval = 25;
		this.collisionRadius = Math.clamp(getConfig().getDouble("Abilities.Fire.FireBlast.Charged.CollisionRadius"), .1, 6);
        this.chargedSpeed = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.Speed", 2);
		this.minDamage = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.MinimumDamage");
		this.maxDamage = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.MaximumDamage");
		this.range = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.Range");
		this.damageRadius = Math.clamp(getConfig().getDouble("Abilities.Fire.FireBlast.Charged.DamageRadius"), .1, 8);
		this.explosionRadius = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.ExplosionRadius");
		this.fireTicks = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.FireTicks");
		this.innerRadius = this.damageRadius / 2;


		//this.applyModifiers();

		if (hasLaunchClearance(player.getEyeLocation())) {
			this.start(false);
		}
	}

	public static boolean annihilateBlasts(final Location location, final double radius, final Player source) {
		boolean broke = false;
		for (final FireBlastCharged chargedBlast : getAbilities(FireBlastCharged.class)) {
			if (!chargedBlast.launched) {
				continue;
			}

			final Location fireBlastLocation = chargedBlast.location;
			if (location.getWorld().equals(fireBlastLocation.getWorld()) && !source.equals(chargedBlast.player)) {
				if (location.distanceSquared(fireBlastLocation) <= radius * radius) {
					chargedBlast.explode();
					broke = true;
				}
			}
		}
		return broke;
	}

	public static FireBlastCharged getFireball(final Entity entity) {
		return entity != null ? EXPLOSIONS.get(entity) : null;
	}

	// The cast ends before TNT ticks. Keep its damage attribution through detonation.
	public static void cleanupExplosions() {
		EXPLOSIONS.keySet().removeIf(entity -> !entity.isValid());
	}

	public static void clearExplosions() {
		EXPLOSIONS.forEach((entity, cast) -> {
			if (EXPLOSIONS.remove(entity, cast) && entity.isValid()) entity.remove();
		});
	}

	/** A second slot bound to FireBlast is still a different preparation owner. */
	public static void slotChanged(final Player player, final int newSlot) {
		for (final FireBlastCharged charge : getAbilities(player, FireBlastCharged.class)) {
			if (!charge.launched && charge.preparedSlot != newSlot) charge.remove();
		}
	}

	public static void release(final Player player) {
		for (final FireBlastCharged charge : getAbilities(player, FireBlastCharged.class)) {
			if (!charge.launched && !charge.isRemoved()) charge.releaseCharge();
		}
	}

	/** Keep this exact preparation pending for the already-matched FireKick combo task. */
	public static FireBlastCharged reserveForKick(final Player player) {
		for (FireBlastCharged charge : getAbilities(player, FireBlastCharged.class)) {
			if (!charge.launched && !charge.isRemoved() && charge.kickReservationUntil < 0 && charge.preparedEligible()) {
				charge.kickReservationUntil = getCurrentTick() + 2;
				return charge;
			}
		}
		return null;
	}

	public void completeKickReservation(final boolean kickStarted) {
		if (this.kickReservationUntil < 0) return;
		this.kickReservationUntil = -1;
		boolean resume = this.deferredKickRelease;
		boolean wasReady = this.deferredKickReleaseReady;
		this.deferredKickRelease = false;
		this.deferredKickReleaseReady = false;
		if (this.launched || this.isRemoved()) return;
		if (kickStarted || (resume && !wasReady)) {
			this.charged = false;
			this.remove();
		} else if (resume) {
			this.releaseCharge();
		}
	}

	public static boolean isCharging(final Player player) {
		for (final FireBlastCharged chargedBlast : getAbilities(player, FireBlastCharged.class)) {
			if (!chargedBlast.launched && !chargedBlast.isRemoved()) {
				return true;
			}
		}
		return false;
	}

	public static void removeFireballsAroundPoint(final Location location, final double radius) {
		for (final FireBlastCharged fireball : getAbilities(FireBlastCharged.class)) {
			if (!fireball.launched) {
				continue;
			}
			final Location fireblastlocation = fireball.location;
			if (location.getWorld().equals(fireblastlocation.getWorld())) {
				if (location.distanceSquared(fireblastlocation) <= radius * radius) {
					fireball.remove();
				}
			}
		}
	}

	// Splash from a real detonation is separate from selecting a body during flight.
	private void splashDamage(Entity target, double amount) {
		if (target.equals(player)) DamageHandler.damageSelf(this, amount, false);
		else DamageHandler.damageEntity(target, amount, this);
	}

	public void dealDamage(final Entity entity) {
		if (this.explosion == null) {
			return;
		}

		double distance = 0;
		if (entity.getWorld().equals(this.explosion.getWorld())) {
			distance = entity.getLocation().distance(this.explosion.getLocation());
		}
		if (distance > this.damageRadius) {
			return;
		} else if (distance < this.innerRadius) {
			splashDamage(entity, this.maxDamage);
			return;
		}

		final double slope = -(this.maxDamage * .5) / (this.damageRadius - this.innerRadius);
		double damage = slope * (distance - this.innerRadius) + this.maxDamage;
		if (damage < this.minDamage) {
			damage = this.minDamage;
		}

		splashDamage(entity, damage);
		AirAbility.breakBreathbendingHold(entity);
	}

	public void explode() {
		explode(java.util.Set.of());
	}

	private void explode(java.util.Set<LivingEntity> touching) {
		if (isRemoved() || player.getWorld() != preparedWorld || location.getWorld() != preparedWorld) return;
		double bounds = Math.max(3, Math.max(damageRadius, Math.max(collisionRadius + 1, explosionRadius)));
		if (!Double.isFinite(bounds) || bounds > 128 || !FireBlast.hasLoadedPath(
				location.clone().subtract(bounds, bounds, bounds), location.clone().add(bounds, bounds, bounds))) {
			remove();
			return;
		}
		boolean explode = true;
		for (final Block block : GeneralMethods.getBlocksAroundPoint(this.location, Math.max(3, this.damageRadius))) {
			if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
				explode = false;
				break;
			}
		}

		if (explode) {
			if (this.canDamageBlocks && this.explosionRadius > 0 && canFireGrief()) {
				this.explosion = preparedWorld.spawn(this.location, TNTPrimed.class, tnt -> {
					tnt.setPersistent(false);
					tnt.setFuseTicks(0);
					tnt.setYield((float) explosionRadius);
				});
				if (isRemoved() || !explosion.isValid() || explosion.getWorld() != preparedWorld
						|| player.getWorld() != preparedWorld) {
					explosion.remove();
					if (!isRemoved()) remove();
					return;
				}
				EXPLOSIONS.put(this.explosion, this);
			} else {
				final var entities = preparedWorld.getNearbyEntities(location, damageRadius, damageRadius, damageRadius, LivingEntity.class::isInstance);
				int seen = 0;
				for (final Entity entity : entities) {
					if (isRemoved() || player.getWorld() != preparedWorld || ++seen > 512) break;
					if (entity instanceof LivingEntity living
							&& ProjectileContact.overlapsSphere(location, damageRadius, living.getBoundingBox())
							&& (living.equals(player) || canAffectTarget(this, living))) {
						final double slope = -(this.maxDamage * .5) / (this.damageRadius - this.innerRadius);
						double damage = 0;
						if (entity.getWorld().equals(this.location.getWorld())) {
							damage = slope * (entity.getLocation().distance(this.location) - this.innerRadius) + this.maxDamage;
						}
						if (damage < this.minDamage) {
							damage = this.minDamage;
						}

						double before = living.getHealth() + living.getAbsorptionAmount();
						splashDamage(living, damage);
						if (isRemoved() || player.getWorld() != preparedWorld) return;
						if (living.getWorld() != preparedWorld || !living.equals(player) && !canAffectTarget(this, living)
								|| !ProjectileContact.overlapsSphere(location, damageRadius, living.getBoundingBox())) continue;
						if (living.getHealth() + living.getAbsorptionAmount() < before) {
							AirAbility.breakBreathbendingHold(living);
							if (touching.contains(living) && fireTicks > 0) {
								com.projectsevenhavens.firebending.util.FireDamageTimer.ignite(this, living,
										Math.clamp((int) (fireTicks * 20), 1, 1200));
							}
						}
					}
				}
				this.location.getWorld().playSound(this.location, Sound.ENTITY_GENERIC_EXPLODE, 5, 1);
				this.location.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, this.location, 1, 0, 0, 0, 0, null, true);
				com.projectsevenhavens.interaction.ExplosionDebris.burst(this, this.location, org.bukkit.Material.OCHRE_FROGLIGHT);
			}
		}

		if (explode && !isRemoved() && player.getWorld() == preparedWorld) this.ignite(this.location);
		if (!isRemoved()) this.remove();
	}

	@Override
	public boolean isExplosiveAbility() {
		return isCanDamageBlocks();
	}

	private void executeFireball() {
		for (final Block block : GeneralMethods.getBlocksAroundPoint(this.location, this.collisionRadius)) {
			if (!FireBlast.hasLoadedPath(location, block.getLocation())
					|| GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) continue;
			playFirebendingParticles(block.getLocation(), 5, 0.5, 0.5, 0.5);
			emitFirebendingLight(block.getLocation());

			if (java.util.concurrent.ThreadLocalRandom.current().nextInt(4) == 0) playFirebendingSound(block.getLocation());
			dryProjectileBlock(block, location, drying);
			for (var face : java.util.List.of(org.bukkit.block.BlockFace.UP, org.bukkit.block.BlockFace.DOWN,
					org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH,
					org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST)) {
				Block neighbor = block.getRelative(face);
				if (FireBlast.hasLoadedPath(location, neighbor.getLocation().add(.5, .5, .5))
						&& TerrainReactions.snow(neighbor.getType())) dryProjectileBlock(neighbor, location, drying);
			}
		}
	}
	private void ignite(final Location location) {
		for (final Block block : GeneralMethods.getBlocksAroundPoint(location, this.collisionRadius)) {
			if (FireBlast.safeToInspectFire(block.getLocation()) && isIgnitable(block) && !com.projectsevenhavens.util.TempBlock.isTempBlock(block)
                    && !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
				createTempFire(block.getLocation());
			}
		}
	}

	private boolean preparedEligible() {
		return getRunningTicks() <= Math.max(1200L, chargeTime / 50 + 20L)
				&& player.isOnline() && !player.isDead() && player.getWorld() == this.preparedWorld
				&& player.getInventory().getHeldItemSlot() == this.preparedSlot
				&& bPlayer != null && getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())
				&& bPlayer.canBendIgnoreBinds(this);
	}

	private boolean hasReachedCharge() {
		// The existing milliseconds use a strict elapsed > charge comparison.
		return this.charged || getRunningTicks() >= Math.max(1L, this.chargeTime / 50 + 1);
	}

	private boolean hasLaunchClearance(Location eye) {
		final World world = eye.getWorld();
		if (world != this.preparedWorld || eye.getBlockY() < world.getMinHeight() || eye.getBlockY() >= world.getMaxHeight()
				|| !world.isChunkLoaded(eye.getBlockX() >> 4, eye.getBlockZ() >> 4)) return false;
		final Block cell = eye.getBlock();
		return !cell.isLiquid() && !isWater(cell.getBlockData()) && !GeneralMethods.isRegionProtectedFromBuild(this, eye);
	}

	private void releaseCharge() {
		if (this.kickReservationUntil >= getCurrentTick()) {
			if (!this.deferredKickRelease) {
				this.deferredKickRelease = true;
				this.deferredKickReleaseReady = this.preparedEligible() && this.hasReachedCharge()
						&& this.hasLaunchClearance(player.getEyeLocation());
			}
			return;
		}
		if (this.kickReservationUntil >= 0 && this.deferredKickRelease) {
			this.completeKickReservation(false);
			return;
		}
		this.kickReservationUntil = -1;
		this.deferredKickRelease = false;
		this.deferredKickReleaseReady = false;
		final Location eye = GeneralMethods.getBendingEye(player);
		if (!preparedEligible() || !hasReachedCharge() || !hasLaunchClearance(eye)
				|| !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
			this.charged = false;
			remove();
			return;
		}
		if (isRemoved()) return;
		this.charged = true;
		this.launched = true;
		this.location = eye;
		this.origin = eye.clone();
		this.direction = eye.getDirection().normalize();
		steering = new FireBlast.Steering();
		this.bPlayer.addCooldown(this);
	}

	@Override
	public void progress() {
		if (this.kickReservationUntil >= 0 && getCurrentTick() > this.kickReservationUntil) {
			this.completeKickReservation(false);
			if (this.isRemoved()) return;
		}
		if (!this.launched) {
			if (!preparedEligible()) {
				remove();
				return;
			}
			if (!this.player.isSneaking()) {
				// Only the accepted release event may launch or reserve a charged shot.
				if (!deferredKickRelease) remove();
				return;
			} else if (hasReachedCharge()) {
				this.charged = true;
			}
			ChargeParticles.gather(GeneralMethods.pointAhead(player, 1).subtract(0, .35, 0), getRunningTicks(),
					Math.max(1L, chargeTime / 50 + 1), charged, 5,
					at -> playFirebendingParticles(at, 1, .01, .01, .01));
		} else if (player.getWorld() != this.preparedWorld || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
			remove();
			return;
		}

		if (getRunningTicks() - lastStep > Math.max(0L, interval) / 50) {
			lastStep = getRunningTicks();
			if (this.launched) {
				if (!FireBlast.hasLoadedPath(this.location, this.location) || GeneralMethods.isRegionProtectedFromBuild(this, this.location)) {
					this.remove();
					return;
				}
			}

			this.time = System.currentTimeMillis();

			if (!this.launched) {
				if (charged) emitFirebendingLight(GeneralMethods.pointAhead(player, 1));
				return;
			}

			if (steering != null && getName().equalsIgnoreCase(bPlayer.getBoundAbilityName()))
				direction = steering.step(player, direction);
			double speed = Math.clamp(chargedSpeed, .1, 6);
			int steps = (int) Math.ceil(speed / .2);
			Vector step = direction.clone().multiply(speed / steps);
			for (int i = 0; i < steps; i++) {
				Location next = location.clone().add(step);
				if (!FireBlast.hasLoadedPath(location, next) || next.distanceSquared(origin) > range * range || GeneralMethods.isRegionProtectedFromBuild(this, next)
						|| com.projectsevenhavens.airbending.AirShield.blocksAttack(this, next) || FireShield.isWithinShield(next, player) || BlockSource.liquidStopsFire(next.getBlock())) {
					remove();
					return;
				}
				var obstacle = BlockSource.fireObstacle(location, direction, step.length());
				if (obstacle != null) {
					if (FireBlast.touchesEarthBlast(this, obstacle, location, direction, step.length())
							|| isRemoved() || obstacle.isLiquid() || TerrainReactions.thaw(this, obstacle)) remove();
					else explode();
					return;
				}
				if (TeamContact.sample(this, next) || reactAt(next, direction)) { remove(); return; }
				location = next;
				java.util.Set<LivingEntity> touching = new java.util.HashSet<>();
				for (Entity entity : location.getWorld().getNearbyEntities(location, collisionRadius, collisionRadius, collisionRadius)) {
					if (entity instanceof LivingEntity living && ProjectileContact.overlapsSphere(location, collisionRadius, living.getBoundingBox())
							&& canAffectTarget(this, living)) touching.add(living);
				}
				if (!touching.isEmpty()) {
					explode(touching);
					return;
				}
			}
			this.executeFireball();
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		revertProjectileDrying(drying);
		super.remove();
	}
	@Override
	public String getName() {
		return "FireBlast";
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
	public boolean isCollidable() {
		return this.launched;
	}

	@Override
	public double getCollisionRadius() {
		return this.collisionRadius;
	}

	public boolean isCharged() {
		return this.charged;
	}

	public void setCharged(final boolean charged) {
		this.charged = charged;
	}

	public boolean isLaunched() {
		return this.launched;
	}

	public void setLaunched(final boolean launched) {
		this.launched = launched;
	}

	public boolean isCanDamageBlocks() {
		return this.canDamageBlocks;
	}

	public void setCanDamageBlocks(final boolean canDamageBlocks) {
		this.canDamageBlocks = canDamageBlocks;
	}

	public boolean isDissipate() {
		return this.dissipate;
	}

	public void setDissipate(final boolean dissipate) {
		this.dissipate = dissipate;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
		lastStep = getRunningTicks() - (System.currentTimeMillis() - Math.max(0L, time)) / 50;
	}

	public long getChargeTime() {
		return this.chargeTime;
	}

	public void setChargeTime(final long chargeTime) {
		this.chargeTime = chargeTime;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getMaxDamage() {
		return this.maxDamage;
	}

	public void setMaxDamage(final double maxDamage) {
		this.maxDamage = maxDamage;
	}

	public double getMinDamage() {
		return this.minDamage;
	}

	public void setMinDamage(final double minDamage) {
		this.minDamage = minDamage;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public void setCollisionRadius(final double collisionRadius) {
		this.collisionRadius = collisionRadius;
	}

	public double getDamageRadius() {
		return this.damageRadius;
	}

	public void setDamageRadius(final double damageRadius) {
		this.damageRadius = damageRadius;
	}

	public double getExplosionRadius() {
		return this.explosionRadius;
	}

	public void setExplosionRadius(final double explosionRadius) {
		this.explosionRadius = explosionRadius;
	}

	public double getInnerRadius() {
		return this.innerRadius;
	}

	public void setInnerRadius(final double innerRadius) {
		this.innerRadius = innerRadius;
	}

	public double getFireTicks() {
		return this.fireTicks;
	}

	public void setFireTicks(final double fireTicks) {
		this.fireTicks = fireTicks;
	}

	public TNTPrimed getExplosion() {
		return this.explosion;
	}

	public void setExplosion(final TNTPrimed explosion) {
		this.explosion = explosion;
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
		steering = null;
		this.direction = direction;
	}

	public static Map<Entity, FireBlastCharged> getExplosions() {
		return EXPLOSIONS;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return isLaunched() ? ElementalPart.FIRE_SHOT : ElementalPart.NONE;
    }
}
