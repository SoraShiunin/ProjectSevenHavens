package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
	private final double[] ribbonPlan = new double[10];
	private double traveled;
	private double kickAngle;
	private Vector ribbonAim;

	public void setKickHeading(Vector aim, double angle) {
		this.ribbonAim = aim;
		this.kickAngle = angle;
	}

	static boolean ribbonAvailable() {
		return BloodTuning.Quota_FireKickAndSpinCasts.admit(CoreAbility.getAbilities(FireKick.class).size() + CoreAbility.getAbilities(FireSpin.class).size());
	}

	// Evaluate all overlapping branches together. Preserve task order and stop
	// at the same invalid world boundary as Bukkit Location.distanceSquared.
	static java.util.ArrayList<BukkitRunnable> survivors(java.util.ArrayList<BukkitRunnable> tasks,
			double first, double second, Location point) {
		var kept = new java.util.ArrayList<BukkitRunnable>();
		double[] xyz = new double[tasks.size() * 3];
		int end = 0;
		for (BukkitRunnable task : tasks) {
			if (task instanceof FireComboStream stream) {
				Location here = stream.getLocation();
				if (point == null || here.getWorld() == null || here.getWorld() != point.getWorld()) break;
				xyz[3*end] = here.getX();
				xyz[3*end+1] = here.getY();
				xyz[3*end+2] = here.getZ();
			}
			end++;
		}
		var gate1393 = BloodGate.FireComboStream_survivors_gate1.observe(end > 0);
		if (gate1393.probe == 2) gate1393 = gate1393.observe(point != null);
		if (gate1393.accept()) {
			BloodRules.combojet_cull(first, second, point.getX(), point.getY(), point.getZ(), xyz);
		}
		for (int i = 0; i < tasks.size(); i++) {
			BukkitRunnable task = tasks.get(i);
			if (task instanceof FireComboStream stream) {
				if (i >= end) stream.getLocation().distanceSquared(point);
				if (xyz[i] != 0) { stream.cancel(); continue; }
			}
			kept.add(task);
		}
		return kept;
	}

	private void advanceRibbon() {
		final boolean kick = coreAbility instanceof FireKick;
		var gate1394 = BloodGate.FireComboStream_advanceRibbon_gate1.observe(coreAbility.isRemoved());
		if (gate1394.probe == 2) gate1394 = gate1394.observe(player.isOnline());
		if (gate1394.probe == 3) gate1394 = gate1394.observe(player.isDead());
		if (gate1394.probe == 4) gate1394 = gate1394.observe(player.getWorld() != initialLocation.getWorld());
		if (gate1394.probe == 5) gate1394 = gate1394.observe(isLoadedRibbonSweep(initialLocation, initialLocation, 0));
		if (gate1394.probe == 6) gate1394 = gate1394.observe(RegionProtection.isRegionProtected(player, initialLocation, coreAbility));
		if (gate1394.accept()) {
			remove();
			return;
		}
		Vector aim = kick ? ribbonAim : direction;
		int count = BloodRules.combojet_ribbon(++ribbonAge, kick, speed, distance, traveled,
				aim.getX(), aim.getY(), aim.getZ(), kick ? Math.cos(kickAngle) : 1, kick ? Math.sin(kickAngle) : 0,
				Math.cos(Math.toRadians(35)), Math.sin(Math.toRadians(35)), ribbonPlan);
		Vector heading = new Vector(ribbonPlan[4], ribbonPlan[5], ribbonPlan[6]);
		double step = ribbonPlan[1];
		int actions = (int) ribbonPlan[3];
		Vector delta = new Vector(ribbonPlan[7], ribbonPlan[8], ribbonPlan[9]);
		for (int i = 0; i < count; i++) {
			Location next = location.clone().add(delta);
			var gate1395 = BloodGate.FireComboStream_advanceRibbon_gate2.observe(isLoadedRibbonSweep(location, next, .08));
			if (gate1395.probe == 2) gate1395 = gate1395.observe(RegionProtection.isRegionProtected(player, next, coreAbility));
			if (gate1395.probe == 3) gate1395 = gate1395.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(coreAbility, location, next));
			if (gate1395.probe == 4) gate1395 = gate1395.observe(com.projectsevenhavens.firebending.FireShield.isWithinShield(next, player));
			if (gate1395.accept()) {
				remove();
				return;
			}
			var obstacle = BlockSource.fireObstacle(location, heading, ribbonPlan[2]);
			if (obstacle != null) {
				TerrainReactions.touch(coreAbility, obstacle.getLocation());
				remove();
				return;
			}
			var gate1396 = BloodGate.FireComboStream_advanceRibbon_gate3.observe(BlockSource.liquidStopsFire(next.getBlock()));
			if (gate1396.probe == 2) gate1396 = gate1396.observe(next.getBlock().isPassable());
			if (gate1396.probe == 3) gate1396 = gate1396.observe(coreAbility.reactAt(next, heading));
			if (gate1396.accept()) {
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
				double[] sight = new double[4];
				var decision744 = BloodGate.FireComboStream_advanceRibbon_decision1.observe(BloodRules.fires_vector(4, line.getX(), line.getY(), line.getZ(), 1, sight));
				if (decision744.probe == 2) decision744 = decision744.observe(location.getWorld().rayTraceBlocks(location, new Vector(sight[0], sight[1], sight[2]), sight[3], FluidCollisionMode.NEVER, true) != null);
				if (decision744.accept()) continue;
				if ((kick ? ((FireKick) coreAbility).getAffectedEntities() : ((FireSpin) coreAbility).getAffectedEntities()).contains(living)) continue;
				if (coreAbility.reactAt(center, heading)) { remove(); return; }
				collision(living, heading, coreAbility);
				var gate1397 = BloodGate.FireComboStream_advanceRibbon_gate4.observe(isCancelled());
				if (gate1397.probe == 2) gate1397 = gate1397.observe(coreAbility.isRemoved());
				if (gate1397.accept()) return;
			}
		}
		traveled += step;
		var liveBranch411 = BloodGate.FireComboStream_advanceRibbon_branch1.observe((actions & 1) != 0);
		if (liveBranch411.probe == 2) liveBranch411 = liveBranch411.observe(isLoadedRibbonSweep(location, location, 1.2));
		if (liveBranch411.accept()) for (Block block : GeneralMethods.getBlocksAroundPoint(location, 0.65))
			FireAbility.dryContactedBlock(block, location, coreAbility);
		if ((actions & 2) != 0) ((FireAbility) coreAbility).playFirebendingParticles(location.clone().subtract(heading.multiply(.25)), 1, .1, .1, .1);
		if ((actions & 4) != 0) remove();
	}
	@Override
	public void run() {
		var gate1398 = BloodGate.FireComboStream_run_gate1.observe(coreAbility instanceof FireSpin);
		if (gate1398.probe == 2) gate1398 = gate1398.observe(coreAbility instanceof FireKick);
		if (gate1398.probe == 3) gate1398 = gate1398.observe(ribbonAim != null);
		if (gate1398.accept()) {
			advanceRibbon();
			return;
		}
		double step = this.speed;
		if (this.coreAbility instanceof AirSweep sweep) {
			// Check only the distance still in range. Leave the endpoint for the owner's
			// next contact pass, then retire it before a zero-length step can repeat.
			double[] stride = new double[4];
			var decision745 = BloodGate.FireComboStream_run_decision1.observe(BloodRules.combojet_sweep(speed, distance, traveled, direction.getX(), direction.getY(), direction.getZ(), stride));
			if (decision745.probe == 2) decision745 = decision745.observe(sweep.canAdvanceStream(location, new Vector(stride[0], stride[1], stride[2])));
			if (decision745.accept()) {
				remove();
				return;
			}
			step = stride[3];
			traveled += step;
		}
		final Block block = this.location.getBlock();

		if (RegionProtection.isRegionProtected(this.player, this.location, coreAbility)) {
			this.remove();
			return;
		}

		var gate1399 = BloodGate.FireComboStream_run_gate2.observe(coreAbility instanceof AirSweep);
		if (gate1399.probe == 2) gate1399 = gate1399.observe(ElementalAbility.isAir(block.getRelative(BlockFace.UP).getType()));
		if (gate1399.probe == 3) gate1399 = gate1399.observe(ElementalAbility.isPlant(block));
		if (gate1399.accept()) {
			this.remove();
			return;
		}

		// A count of zero means directional motion on the wire, so a disabled emitter
		// must send nothing. Legacy world effects do not support a particle count.
		var liveBranch412 = BloodGate.FireComboStream_run_branch1.observe(useNewParticles);
		if (liveBranch412.probe == 2) liveBranch412 = liveBranch412.observe(density > 0);
		if (liveBranch412.accept()) {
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
		double[] ray = new double[4];
		var decision746 = BloodGate.FireComboStream_run_decision2.observe(coreAbility instanceof AirSweep);
		if (decision746.probe == 2) decision746 = decision746.observe(BloodRules.fires_vector(1, direction.getX(), direction.getY(), direction.getZ(), speed, ray));
		if (decision746.probe == 3) decision746 = decision746.observe(GeneralMethods.checkDiagonalWall(location, new Vector(ray[0], ray[1], ray[2])));
		if (decision746.accept()) {
			remove();
			return;
		}

		previousLocation = location.clone();
		BloodRules.fires_vector(2, direction.getX(), direction.getY(), direction.getZ(), step, ray);
		direction.setX(ray[0]).setY(ray[1]).setZ(ray[2]);
		location.add(direction);

		try {
			this.location.checkFinite();
		} catch (IllegalArgumentException e) {
			this.remove();
			return;
		}
		
		boolean sweep = coreAbility instanceof AirSweep;
		double distance2 = sweep || !Double.isFinite(collisionRadius) ? 0 : initialLocation.distanceSquared(location);
		int contact = BloodRules.combojet_stream(sweep, distance2, distance, collisionRadius, collides, checkCollisionCounter, checkCollisionDelay);
		if (contact == -2) throw new ArithmeticException("/ by zero");
		if (contact < 0) { remove(); return; }
		if (contact > 0) {
			for (final Entity entity : ProjectileContact.between(coreAbility, previousLocation, location, ProjectileContact.radius(collisionRadius, .4))) {
				var gate1400 = BloodGate.FireComboStream_run_gate3.observe(entity instanceof LivingEntity);
				if (gate1400.probe == 2) gate1400 = gate1400.observe(entity.equals(this.coreAbility.getPlayer()));
				if (gate1400.probe == 3) gate1400 = gate1400.observe(entity.isDead());
				if (gate1400.accept()) {
					this.collision((LivingEntity) entity, this.direction, this.coreAbility);
				}
			}
			for (Block b : GeneralMethods.getBlocksAroundPoint(this.location, this.collisionRadius)) {
				FireAbility.dryWetBlocks(b, this.coreAbility, ThreadLocalRandom.current().nextInt(5) == 0);
			}
		}

		int[] frame = new int[1];
		boolean retire = BloodRules.fires_endpoint(distance, traveled, false, singlePoint, checkCollisionCounter, frame);
		checkCollisionCounter = frame[0];
		if (retire) {
			this.remove();
		}
	}

	public void collision(final LivingEntity entity, final Vector direction, final CoreAbility coreAbility) {
		entity.getLocation().getWorld().playSound(entity.getLocation(), Sound.ENTITY_VILLAGER_HURT, 0.3f, 0.3f);

		if (coreAbility instanceof FireKick fireKick) {

			var gate1401 = BloodGate.FireComboStream_collision_gate1.observe(fireKick.isRemoved());
			if (gate1401.probe == 2) gate1401 = gate1401.observe(fireKick.getAffectedEntities().contains(entity));
			if (gate1401.accept()) {
				double before = entity.getHealth() + entity.getAbsorptionAmount();
				if (!DamageHandler.damageEntityConfirmed(entity, this.damage, coreAbility)) return;
				if (BloodRules.combojet_contact(false, before, entity.getHealth() + entity.getAbsorptionAmount(), 0) >= 0) fireKick.getAffectedEntities().add(entity);
			}
		} else if (coreAbility instanceof FireSpin fireSpin) {
			if (fireSpin.isRemoved() || !FireAbility.canAffectTarget(fireSpin, entity)
					|| entity instanceof Player other && (other.getGameMode() == GameMode.CREATIVE
						|| other.getGameMode() == GameMode.SPECTATOR)
					|| fireSpin.getAffectedEntities().contains(entity)) return;
			final double newKnockback = this.knockback;
			double healthBefore = entity.getHealth() + entity.getAbsorptionAmount();
			final Location contact = entity.getLocation();
			if (!DamageHandler.damageEntityConfirmed(entity, this.damage, fireSpin)) return;
			var gate1402 = BloodGate.FireComboStream_collision_gate2.observe(fireSpin.isRemoved());
			if (gate1402.probe == 2) gate1402 = gate1402.observe(this.isCancelled());
			if (gate1402.accept()) return;
			double push = BloodRules.combojet_contact(true, healthBefore, entity.getHealth() + entity.getAbsorptionAmount(), newKnockback);
			if (push < 0) return;
			fireSpin.getAffectedEntities().add(entity);
			var gate1403 = BloodGate.FireComboStream_collision_gate3.observe(push > 0);
			if (gate1403.probe == 2) gate1403 = gate1403.observe(entity.hasMetadata("BendingImmunity"));
			if (gate1403.accept()) {
				double[] impulse = new double[4];
				BloodRules.fires_vector(3, direction.getX(), direction.getY(), direction.getZ(), push, impulse);
				Vector motion = new Vector(impulse[0], impulse[1], impulse[2]);
				if (canApplySpinImpulse(fireSpin, entity, contact, motion)) {
					GeneralMethods.trySetVelocity(fireSpin, entity, motion, (affected, applied) ->
							affected == entity && !fireSpin.isRemoved() && !isCancelled()
									&& canApplySpinImpulse(fireSpin, entity, contact, applied));
				}
			}
		} else if (coreAbility instanceof JetBlaze jetBlaze && CoreAbility.getAbility(player, JetBlaze.class) == jetBlaze) {
			ignite(entity, jetBlaze, false, jetBlaze.getAffectedEntities());
		} else if (coreAbility instanceof FireWheel fireWheel && CoreAbility.getAbility(player, FireWheel.class) == fireWheel) {
			ignite(entity, fireWheel, true, fireWheel.getAffectedEntities());
		}
	}

	private void ignite(LivingEntity entity, CoreAbility owner, boolean wheel, java.util.List<LivingEntity> affected) {
		if (owner.isRemoved() || isCancelled() || affected.contains(entity)) return;
		Location contact = entity.getLocation();
		if (!DamageHandler.damageEntityConfirmed(entity, damage, owner)) return;
		affected.add(entity);
		if (owner.isRemoved() || isCancelled() || !FireAbility.canAffectTarget(owner, entity)) return;
		Location current = entity.getLocation();
		if (current.getWorld() != contact.getWorld() || !BloodRules.speed_still(false, current.distanceSquared(contact))) return;
		int[] plan = new int[1];
		boolean retire = BloodRules.fires_ignite(wheel, fireTicks, plan);
		entity.setFireTicks(plan[0]);
		new FireDamageTimer(entity, player, owner);
		if (retire) remove();
	}

	private static boolean isLoadedRibbonSweep(final Location from, final Location to, final double margin) {
		final World world = from.getWorld();
		if (world == null || world != to.getWorld()) return false;
		int[] chunks = new int[4];
		if (!BloodRules.fires_loaded(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), margin,
				world.getMinHeight(), world.getMaxHeight(), chunks)) return false;
		for (int x = chunks[0]; x <= chunks[1]; x++) {
			for (int z = chunks[2]; z <= chunks[3]; z++) if (!world.isChunkLoaded(x, z)) return false;
		}
		return true;
	}

	private boolean canApplySpinImpulse(final FireSpin spin, final LivingEntity target, final Location contact, final Vector motion) {
		var gate1404 = BloodGate.FireComboStream_canApplySpinImpulse_gate1.observe(FireAbility.canAffectTarget(spin, target));
		if (gate1404.probe == 2) gate1404 = gate1404.observe(player.getWorld() != initialLocation.getWorld());
		if (gate1404.probe == 3) gate1404 = gate1404.observe(target.getWorld() != initialLocation.getWorld());
		if (gate1404.accept()) return false;
		final Location from = target.getLocation();
		if (from.getWorld() != contact.getWorld() || !BloodRules.speed_still(false, from.distanceSquared(contact))) return false;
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
		var decision747 = BloodGate.FireComboStream_isSweepEndpoint_decision1.observe(coreAbility instanceof AirSweep);
		if (decision747.probe == 2) decision747 = decision747.observe(BloodRules.fires_endpoint(distance, traveled, true, false, 0, new int[0]));
		return decision747.accept();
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

		var gate1405 = BloodGate.FireComboStream_emitFirebendingLight_gate1.observe(brightness < 1);
		if (gate1405.probe == 2) gate1405 = gate1405.observe(brightness > 15);
		if (gate1405.accept()) {
			throw new IllegalArgumentException("Properties.Fire.DynamicLight.Brightness must be between 1 and 15.");
		}

		LightManager.createLight(location).brightness(brightness).timeUntilFadeout(keepAlive).emit();
	}

	@Override
	public String toString() {
		return ToStringBuilder.reflectionToString(this, ToStringStyle.MULTI_LINE_STYLE);
	}
}
