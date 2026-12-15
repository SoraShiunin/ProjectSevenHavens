package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.airbending.combo.AirSweep;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.LightManager;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

/***
 * Is only here for legacy purposes. All fire combos used to use a form of this
 * stream for all their progress methods. If someone else was reliant on that,
 * they can use this ability instead.
 */
@Deprecated
public class FireComboStream extends BukkitRunnable {
	private boolean useNewParticles;
	private boolean cancelled;
	private boolean collides;
	private boolean singlePoint;
	private int density;
	private int checkCollisionDelay;
	private int checkCollisionCounter;
	private float spread;
	private double collisionRadius;
	private final double speed;
	private final double distance;
	private double damage;
	private double fireTicks;
	private double knockback;
	Particle particle;
	Object particleData;
	private final Player player;
	private final BendingPlayer bPlayer;
	private final CoreAbility coreAbility;
	private final Vector direction;
	private final Location initialLocation;
	private Location previousLocation;
	private final Location location;

	public FireComboStream(final Player player, final CoreAbility coreAbility, final Vector direction, final Location location, final double distance, final double speed) {
		this.useNewParticles = false;
		this.cancelled = false;
		this.collides = true;
		this.singlePoint = false;
		this.density = 1;
		this.checkCollisionDelay = 1;
		this.checkCollisionCounter = 0;
		this.spread = 0;
		this.collisionRadius = 2;
		this.player = player;
		this.bPlayer = BendingPlayer.getBendingPlayer(player);
		this.particle = bPlayer.canUseSubElement(SubElement.BLUE_FIRE) ? Particle.SOUL_FIRE_FLAME : Particle.FLAME;
		this.particleData = null;
		this.coreAbility = coreAbility;
		this.direction = direction;
		this.speed = speed;
		this.initialLocation = location.clone();
		this.location = location.clone();
		this.distance = distance;
	}

	private int ribbonAge;
	private double traveled;
	private double kickAngle;
	private Vector ribbonAim;

	public void setKickHeading(Vector aim, double angle) {
		this.ribbonAim = aim;
		this.kickAngle = angle;
	}

	static boolean ribbonAvailable() {
		return CoreAbility.getAbilities(FireKick.class).size() + CoreAbility.getAbilities(FireSpin.class).size() < 128;
	}

	private void advanceRibbon() {
		final boolean kick = coreAbility instanceof FireKick;
		if (coreAbility.isRemoved() || !player.isOnline() || player.isDead()
				|| player.getWorld() != initialLocation.getWorld()
				|| !isLoadedRibbonSweep(initialLocation, initialLocation, 0)
				|| RegionProtection.isRegionProtected(player, initialLocation, coreAbility)) {
			remove();
			return;
		}
		Vector heading = direction.clone().normalize();
		if (kick) {
			Vector right = new Vector(0, 1, 0).crossProduct(ribbonAim);
			if (right.lengthSquared() < 0.0001) right = new Vector(1, 0, 0);
			right.normalize();
			Vector up = ribbonAim.clone().crossProduct(right).normalize();
			Vector diagonal = right.multiply(Math.cos(Math.toRadians(35))).add(up.clone().multiply(Math.sin(Math.toRadians(35))));
			heading = ribbonAim.clone().multiply(Math.cos(kickAngle)).add(diagonal.multiply(Math.sin(kickAngle))).add(up.multiply(0.1)).normalize();
		}
		double t = Math.min(1, ++ribbonAge / 6.0);
		double limit = Math.max(0.1, Math.min(64, distance));
		double step = Math.min(limit - traveled, Math.clamp(speed * (kick ? 0.42 : 0.75), 0.08, 2.5) * (0.4 + 0.6 * t * t * (3 - 2 * t)));
		int count = Math.max(1, (int) Math.ceil(step / 0.24));
		Vector delta = heading.clone().multiply(step / count);
		for (int i = 0; i < count; i++) {
			Location next = location.clone().add(delta);
			if (!isLoadedRibbonSweep(location, next, .08) || RegionProtection.isRegionProtected(player, next, coreAbility)
					|| com.projectsevenhavens.airbending.AirShield.blocksAttack(coreAbility, location, next)
					|| com.projectsevenhavens.firebending.FireShield.isWithinShield(next, player)) {
				remove();
				return;
			}
			var obstacle = BlockSource.fireObstacle(location, heading, step / count);
			if (obstacle != null) {
				TerrainReactions.touch(coreAbility, obstacle.getLocation());
				remove();
				return;
			}
			if (BlockSource.liquidStopsFire(next.getBlock()) || !next.getBlock().isPassable() || coreAbility.reactAt(next, heading)) {
				remove();
				return;
			}
			Location previous = location.clone();
			location.add(delta);
			((FireAbility) coreAbility).playFirebendingParticles(location, 1, 0.055, 0.055, 0.055);
			if (!isLoadedRibbonSweep(location, location, .65)) continue;
			for (Entity entity : ProjectileContact.between(coreAbility, previous, location, .3)) {
				if (!(entity instanceof LivingEntity living) || !FireAbility.canAffectTarget(coreAbility, living)) continue;
				Location center = living.getBoundingBox().getCenter().toLocation(living.getWorld());
				if (living instanceof Player other
						&& (other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR)
						|| !isLoadedRibbonSweep(location, center, .05) || RegionProtection.isRegionProtected(player, center, coreAbility)) continue;
				Vector line = center.toVector().subtract(location.toVector());
				if (line.lengthSquared() > 0.0001 && location.getWorld().rayTraceBlocks(location, line.clone().normalize(),
						line.length(), org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
				if ((kick ? ((FireKick) coreAbility).getAffectedEntities() : ((FireSpin) coreAbility).getAffectedEntities()).contains(living)) continue;
				if (coreAbility.reactAt(center, heading)) { remove(); return; }
				collision(living, heading, coreAbility);
				if (isCancelled() || coreAbility.isRemoved()) return;
			}
		}
		traveled += step;
		if (ribbonAge % 2 == 0 && isLoadedRibbonSweep(location, location, 1.2)) for (Block block : GeneralMethods.getBlocksAroundPoint(location, 0.65))
			FireAbility.dryContactedBlock(block, location, coreAbility);
		if (ribbonAge % 3 == 0) ((FireAbility) coreAbility).playFirebendingParticles(location.clone().subtract(heading.multiply(.25)), 1, .1, .1, .1);
		if (traveled >= limit || ribbonAge >= 160) remove();
	}
	@Override
	public void run() {
		if (coreAbility instanceof FireSpin || coreAbility instanceof FireKick && ribbonAim != null) {
			advanceRibbon();
			return;
		}
		double step = this.speed;
		if (this.coreAbility instanceof AirSweep sweep) {
			// Check only the distance still in range. Leave the endpoint for the owner's
			// next contact pass, then retire it before a zero-length step can repeat.
			step = Math.min(step, this.distance - traveled);
			if (!(step > 1e-7) || this.direction.lengthSquared() < 1e-10
					|| !sweep.canAdvanceStream(this.location, this.direction.clone().normalize().multiply(step))) {
				this.remove();
				return;
			}
			traveled += step;
		}
		final Block block = this.location.getBlock();

		if (RegionProtection.isRegionProtected(this.player, this.location, coreAbility)) {
			this.remove();
			return;
		}

		if (!(coreAbility instanceof AirSweep)
				&& !ElementalAbility.isAir(block.getRelative(BlockFace.UP).getType()) && !ElementalAbility.isPlant(block)) {
			this.remove();
			return;
		}

		// A count of zero means directional motion on the wire, so a disabled emitter
		// must send nothing. Legacy world effects do not support a particle count.
		if (useNewParticles && density > 0) {
			var data = particle == Particle.EFFECT || particle == Particle.INSTANT_EFFECT
					? new Particle.Spell(Color.WHITE, 1.0f) : null;
			location.getWorld().spawnParticle(particle, location, density, spread, spread, spread, 0, data, true);
		} else if (!useNewParticles) {
			for (int i = 0; i < density; i++) location.getWorld().playEffect(location, Effect.MOBSPAWNER_FLAMES, 0, 15);
		}

		if (this.coreAbility.getElement() == Element.FIRE) {
			emitFirebendingLight(this.location);
		}

		// AirSweep already checked each crossed corner along the entire step in canAdvanceStream.
		if (!(coreAbility instanceof AirSweep)
				&& (this.direction.lengthSquared() < 1e-10
				|| GeneralMethods.checkDiagonalWall(this.location, this.direction.clone().normalize().multiply(this.speed)))) {
			this.remove();
			return;
		}

		previousLocation = this.location.clone();
		this.location.add(this.direction.normalize().multiply(step));
		
		try {
			this.location.checkFinite();
		} catch (IllegalArgumentException e) {
			this.remove();
			return;
		}
		
		if (!Double.isFinite(this.collisionRadius)
				|| !(coreAbility instanceof AirSweep) && this.initialLocation.distanceSquared(this.location) > this.distance * this.distance) {
			this.remove();
			return;
		} else if (this.collides && this.checkCollisionCounter % this.checkCollisionDelay == 0) {
			for (final Entity entity : ProjectileContact.between(coreAbility, previousLocation, location, ProjectileContact.radius(collisionRadius, .4))) {
				if (entity instanceof LivingEntity && !entity.equals(this.coreAbility.getPlayer()) && !entity.isDead()) {
					this.collision((LivingEntity) entity, this.direction, this.coreAbility);
				}
			}
			for (Block b : GeneralMethods.getBlocksAroundPoint(this.location, this.collisionRadius)) {
				FireAbility.dryWetBlocks(b, this.coreAbility, ThreadLocalRandom.current().nextInt(5) == 0);
			}
		}

		this.checkCollisionCounter++;
		if (this.singlePoint) {
			this.remove();
		}
	}

	public void collision(final LivingEntity entity, final Vector direction, final CoreAbility coreAbility) {
		entity.getLocation().getWorld().playSound(entity.getLocation(), Sound.ENTITY_VILLAGER_HURT, 0.3f, 0.3f);

		if (coreAbility instanceof FireKick fireKick) {

			if (!fireKick.isRemoved() && !fireKick.getAffectedEntities().contains(entity)) {
				double before = entity.getHealth() + entity.getAbsorptionAmount();
				DamageHandler.damageEntity(entity, this.damage, coreAbility);
				if (entity.getHealth() + entity.getAbsorptionAmount() < before) fireKick.getAffectedEntities().add(entity);
			}
		} else if (coreAbility instanceof FireSpin fireSpin) {
			if (fireSpin.isRemoved() || !FireAbility.canAffectTarget(fireSpin, entity)
					|| entity instanceof Player other && (other.getGameMode() == GameMode.CREATIVE
						|| other.getGameMode() == GameMode.SPECTATOR)
					|| fireSpin.getAffectedEntities().contains(entity)) return;
			final double newKnockback = this.knockback;
			double healthBefore = entity.getHealth() + entity.getAbsorptionAmount();
			DamageHandler.damageEntity(entity, this.damage, fireSpin);
			if (fireSpin.isRemoved() || this.isCancelled() || entity.getHealth() + entity.getAbsorptionAmount() >= healthBefore) return;
			fireSpin.getAffectedEntities().add(entity);
			if (Double.isFinite(newKnockback) && newKnockback > 0 && !entity.hasMetadata("BendingImmunity")) {
				Vector motion = direction.clone().normalize().multiply(Math.min(4, newKnockback));
				if (canApplySpinImpulse(fireSpin, entity, motion)) {
					GeneralMethods.trySetVelocity(fireSpin, entity, motion, (affected, applied) ->
							affected == entity && !fireSpin.isRemoved() && canApplySpinImpulse(fireSpin, entity, applied));
				}
			}
		} else if (coreAbility.getName().equalsIgnoreCase("JetBlaze")) {
			final JetBlaze jetBlaze = CoreAbility.getAbility(this.player, JetBlaze.class);

			if (!jetBlaze.getAffectedEntities().contains(entity)) {
				jetBlaze.getAffectedEntities().add(entity);
				DamageHandler.damageEntity(entity, this.damage, coreAbility);
				entity.setFireTicks((int) (this.fireTicks * 20));
				new FireDamageTimer(entity, this.player, coreAbility);
			}
		} else if (coreAbility.getName().equalsIgnoreCase("FireWheel")) {
			final FireWheel fireWheel = CoreAbility.getAbility(this.player, FireWheel.class);

			if (!fireWheel.getAffectedEntities().contains(entity)) {
				fireWheel.getAffectedEntities().add(entity);
				DamageHandler.damageEntity(entity, this.damage, coreAbility);
				entity.setFireTicks((int) (this.fireTicks * 20));
				new FireDamageTimer(entity, this.player, coreAbility);
				this.remove();
			}
		}
	}

	private static boolean isLoadedRibbonSweep(final Location from, final Location to, final double margin) {
		final World world = from.getWorld();
		if (world == null || world != to.getWorld()
				|| Math.min(from.getY(), to.getY()) - margin < world.getMinHeight()
				|| Math.max(from.getY(), to.getY()) + margin >= world.getMaxHeight()) return false;
		final int minX = Location.locToBlock(Math.min(from.getX(), to.getX()) - margin) >> 4;
		final int maxX = Location.locToBlock(Math.max(from.getX(), to.getX()) + margin) >> 4;
		final int minZ = Location.locToBlock(Math.min(from.getZ(), to.getZ()) - margin) >> 4;
		final int maxZ = Location.locToBlock(Math.max(from.getZ(), to.getZ()) + margin) >> 4;
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) if (!world.isChunkLoaded(x, z)) return false;
		}
		return true;
	}

	private boolean canApplySpinImpulse(final FireSpin spin, final LivingEntity target, final Vector motion) {
		if (!FireAbility.canAffectTarget(spin, target) || player.getWorld() != initialLocation.getWorld()
				|| target.getWorld() != initialLocation.getWorld()) return false;
		final Location from = target.getLocation();
		if (!isLoadedRibbonSweep(from, from.clone().add(motion), 0)) return false;
		return com.projectsevenhavens.airbending.AirMovementRoute.permitsImpulse(spin, target, motion);
	}

	@Override
	public void cancel() {
		this.remove();
	}

	public Vector getDirection() {
		return this.direction.clone();
	}

	public boolean isSweepEndpoint() {
		return coreAbility instanceof AirSweep && distance - traveled <= 1e-7;
	}

	public Location getPreviousLocation() {
		return previousLocation == null ? location : previousLocation;
	}

	public Location getLocation() {
		return this.location;
	}

	@Override
	public boolean isCancelled() {
		return this.cancelled;
	}

	public void remove() {
		super.cancel();
		this.cancelled = true;
	}

	public CoreAbility getAbility() {
		return this.coreAbility;
	}

	public void setCheckCollisionDelay(final int delay) {
		this.checkCollisionDelay = delay;
	}

	public void setCollides(final boolean b) {
		this.collides = b;
	}

	public void setCollisionRadius(final double radius) {
		this.collisionRadius = radius;
	}

	public void setDensity(final int density) {
		this.density = density;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public void setKnockback(final double knockback) {
		this.knockback = knockback;
	}

	public void setFireTicks(final double fireTicks) {
		this.fireTicks = fireTicks;
	}

	public void setParticle(final Particle effect) {
		this.particle = effect;
		this.particleData = null;
	}

	public void setParticle(final Particle effect, final Object data) {
		this.particle = effect;
		this.particleData = data;
	}

	public void setSinglePoint(final boolean b) {
		this.singlePoint = b;
	}

	public void setSpread(final float spread) {
		this.spread = spread;
	}

	public void setUseNewParticles(final boolean b) {
		this.useNewParticles = b;
	}

	public void emitFirebendingLight(final Location location) {
		if (!ConfigManager.defaultConfig.get().getBoolean("Properties.Fire.DynamicLight.Enabled")) return;

		int brightness = ConfigManager.defaultConfig.get().getInt("Properties.Fire.DynamicLight.Brightness");
		long keepAlive = ConfigManager.defaultConfig.get().getLong("Properties.Fire.DynamicLight.KeepAlive");

		if (brightness < 1 || brightness > 15) {
			throw new IllegalArgumentException("Properties.Fire.DynamicLight.Brightness must be between 1 and 15.");
		}

		LightManager.createLight(location).brightness(brightness).timeUntilFadeout(keepAlive).emit();
	}

	@Override
	public String toString() {
		return ToStringBuilder.reflectionToString(this, ToStringStyle.MULTI_LINE_STYLE);
	}
}
