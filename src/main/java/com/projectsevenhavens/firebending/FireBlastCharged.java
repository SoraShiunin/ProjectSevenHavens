package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
	private final long[] kick = {-1, 0, 0};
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
	private final long[] chargeClock = new long[1];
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

		var gate1191 = BloodGate.FireBlastCharged_FireBlastCharged_gate1.observe(this.bPlayer == null);
		if (gate1191.probe == 2) gate1191 = gate1191.observe(this.bPlayer.canBend(this));
		if (gate1191.probe == 3) gate1191 = gate1191.observe(isCharging(player));
		if (gate1191.probe == 4) gate1191 = gate1191.observe(FireBlast.blastCapacityUsed() >= 256);
		if (gate1191.accept()) {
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
		double collision = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.CollisionRadius");
        this.chargedSpeed = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.Speed", BloodTuning.Read_Fire_FireBlast_Charged_Speed);
		this.minDamage = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.MinimumDamage");
		this.maxDamage = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.MaximumDamage");
		this.range = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.Range");
		double damage = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.DamageRadius");
		this.explosionRadius = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.ExplosionRadius");
		this.fireTicks = getConfig().getDouble("Abilities.Fire.FireBlast.Charged.FireTicks");
		double[] radii = new double[3];
		BloodRules.flare_charge_radius(collision, damage, radii);
		collisionRadius = radii[0];
		damageRadius = radii[1];
		innerRadius = radii[2];

		if (hasLaunchClearance(player.getEyeLocation())) {
			this.start(false);
		}
	}

	public static boolean annihilateBlasts(final Location location, final double radius, final Player source) {
		return resolveNearby(location, radius, source, true);
	}

	private static boolean resolveNearby(Location location, double radius, Player source, boolean annihilate) {
		final int checks = BloodRules.firecharge_search(true, annihilate);
		boolean broke = false;
		shots: for (final FireBlastCharged blast : getAbilities(FireBlastCharged.class)) {
			Location shot = null;
			for (int plan = checks; plan != 0; plan >>>= 4) {
				switch (plan & 15) {
					case BloodRules.FIRECHARGE_OP_LAUNCHED -> { if (!blast.launched) continue shots; }
					case BloodRules.FIRECHARGE_OP_WORLD -> {
						shot = blast.location;
						if (!location.getWorld().equals(shot.getWorld())) continue shots;
					}
					case BloodRules.FIRECHARGE_OP_FOREIGN -> { if (source.equals(blast.player)) continue shots; }
					case BloodRules.FIRECHARGE_OP_NEAR -> { if (!FireBlast.withinRadius(location, shot, radius)) continue shots; }
					case BloodRules.FIRECHARGE_OP_REMOVE -> blast.remove();
					case BloodRules.FIRECHARGE_OP_DETONATE -> {
						blast.explode();
						broke = true;
					}
					default -> throw new IllegalStateException("Unknown charged blast scan operation");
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
			var effectGate207 = BloodGate.FireBlastCharged_clearExplosions_effect1.observe(EXPLOSIONS.remove(entity, cast));
			if (effectGate207.probe == 2) effectGate207 = effectGate207.observe(entity.isValid());
			if (effectGate207.accept()) entity.remove();
		});
	}

	/** A second slot bound to FireBlast is still a different preparation owner. */
	public static void slotChanged(final Player player, final int newSlot) {
		for (final FireBlastCharged charge : getAbilities(player, FireBlastCharged.class)) {
			if (charge.acceptsInput(0, newSlot)) charge.remove();
		}
	}

	private boolean acceptsInput(int event, int slot) {
		return BloodRules.combustionflight_input(event, launched, event != 0 && !launched && isRemoved(),
				preparedSlot, slot, kick[0]);
	}

	public static void release(final Player player) {
		for (final FireBlastCharged charge : getAbilities(player, FireBlastCharged.class)) {
			if (charge.acceptsInput(1, 0)) charge.releaseCharge();
		}
	}

	/** Keep this exact preparation pending for the already-matched FireKick combo task. */
	public static FireBlastCharged reserveForKick(final Player player) {
		for (FireBlastCharged charge : getAbilities(player, FireBlastCharged.class)) {
			var gate1192 = BloodGate.FireBlastCharged_reserveForKick_gate1.observe(charge.acceptsInput(2, 0));
			if (gate1192.probe == 2) gate1192 = gate1192.observe(charge.preparedEligible());
			if (gate1192.accept()) {
				BloodRules.flare_kick(0, getCurrentTick(), false, false, charge.kick);
				return charge;
			}
		}
		return null;
	}

	public void completeKickReservation(final boolean kickStarted) {
		resolveKick(BloodRules.flare_kick(2, 0, kickStarted, launched || isRemoved(), kick));
	}

	private void resolveKick(int resolution) {
		if (resolution < 0) {
			this.charged = false;
			this.remove();
		} else if (resolution > 0) {
			this.releaseCharge();
		}
	}

	public static boolean isCharging(final Player player) {
		for (final FireBlastCharged chargedBlast : getAbilities(player, FireBlastCharged.class)) {
			if (chargedBlast.acceptsInput(1, 0)) {
				return true;
			}
		}
		return false;
	}

	public static void removeFireballsAroundPoint(final Location location, final double radius) {
		resolveNearby(location, radius, null, false);
	}

	// Splash from a real detonation is separate from selecting a body during flight.
	private boolean splashDamage(Entity target, double amount) {
		if (target.equals(player)) return DamageHandler.damageSelf(this, amount, false);
		if (target instanceof LivingEntity living) return DamageHandler.damageEntityConfirmed(living, amount, this);
		DamageHandler.damageEntity(target, amount, this);
		return false;
	}

	public void dealDamage(final Entity entity) {
		// Earlier explosion listeners may have moved the victim out of this world.
		final TNTPrimed blast = this.explosion;
		if (blast == null || entity.getWorld() != blast.getWorld()) {
			return;
		}

		double distance = entity.getLocation().distance(blast.getLocation());
		double[] amount = new double[1];
		int zone = BloodRules.blaze_detonation(distance, innerRadius, damageRadius, maxDamage, minDamage, amount);
		if (zone == 0) return;
		if (!splashDamage(entity, amount[0]) || zone == 1 || entity.getWorld() != blast.getWorld()) return;
		AirAbility.breakBreathbendingHold(entity);
	}

	public void explode() {
		explode(java.util.Set.of());
	}

	private void explode(java.util.Set<LivingEntity> touching) {
		var gate1193 = BloodGate.FireBlastCharged_explode_gate1.observe(isRemoved());
		if (gate1193.probe == 2) gate1193 = gate1193.observe(player.getWorld() != preparedWorld);
		if (gate1193.probe == 3) gate1193 = gate1193.observe(location.getWorld() != preparedWorld);
		if (gate1193.accept()) return;
		double[] radii = new double[2];
		var decision652 = BloodGate.FireBlastCharged_explode_decision1.observe(BloodRules.blaze_bounds(damageRadius, collisionRadius, explosionRadius, radii));
		if (decision652.probe == 2) decision652 = decision652.observe(FireBlast.hasLoadedPath(location.clone().subtract(radii[1], radii[1], radii[1]), location.clone().add(radii[1], radii[1], radii[1])));
		if (decision652.accept()) {
			remove();
			return;
		}
		boolean explode = true;
		for (final Block block : GeneralMethods.getBlocksAroundPoint(this.location, radii[0])) {
			if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
				explode = false;
				break;
			}
		}

		int mode = BloodRules.flare_explosion(!explode, canDamageBlocks, explosionRadius);
		int[] effects = new int[5];
		int action = BloodRules.combustionflight_detonate(mode, mode == 2 && canFireGrief(), effects);
		if (action != 0) {
			if (action == 2) {
				this.explosion = preparedWorld.spawn(this.location, TNTPrimed.class, tnt -> {
					tnt.setPersistent(false);
					tnt.setFuseTicks(effects[0]);
					tnt.setYield((float) explosionRadius);
				});
				boolean removed = isRemoved();
				var decision653 = BloodGate.FireBlastCharged_explode_decision2.observe(removed);
				if (decision653.probe == 2) decision653 = decision653.observe(explosion.isValid());
				boolean valid = decision653.accept();
				var decision654 = BloodGate.FireBlastCharged_explode_decision3.observe(valid);
				if (decision654.probe == 2) decision654 = decision654.observe(explosion.getWorld() == preparedWorld);
				boolean inside = decision654.accept();
				int spawn = BloodRules.combustionflight_spawn(removed, valid, inside, inside && player.getWorld() == preparedWorld);
				if (spawn <= 0) {
					explosion.remove();
					var effectGate208 = BloodGate.FireBlastCharged_explode_effect1.observe(spawn < 0);
					if (effectGate208.probe == 2) effectGate208 = effectGate208.observe(isRemoved());
					if (effectGate208.accept()) remove();
					return;
				}
				EXPLOSIONS.put(this.explosion, this);
			} else {
				final var entities = preparedWorld.getNearbyEntities(location, damageRadius, damageRadius, damageRadius, LivingEntity.class::isInstance);
				int seen = 0;
				for (final Entity entity : entities) {
					var liveBranch430 = BloodGate.FireBlastCharged_explode_branch1.observe(isRemoved());
					if (liveBranch430.probe == 2) liveBranch430 = liveBranch430.observe(player.getWorld() != preparedWorld);
					if (liveBranch430.probe == 3) liveBranch430 = liveBranch430.observe(++seen > effects[0]);
					if (liveBranch430.accept()) break;
					if (entity instanceof LivingEntity living) {
						var liveBranch431 = BloodGate.FireBlastCharged_explode_branch2.observe(ProjectileContact.overlapsSphere(location, damageRadius, living.getBoundingBox()));
						if (liveBranch431.probe == 2) liveBranch431 = liveBranch431.observe(living.equals(player));
						if (liveBranch431.probe == 3) liveBranch431 = liveBranch431.observe(canAffectTarget(this, living));
						if (liveBranch431.accept()) {
						boolean sameWorld = entity.getWorld().equals(location.getWorld());
						double distance = sameWorld ? entity.getLocation().distance(location) : 0;
						double damage = BloodRules.fire_splash(distance, sameWorld, false, innerRadius, damageRadius, maxDamage, minDamage);

						double before = living.getHealth() + living.getAbsorptionAmount();
						boolean hit = sameWorld && splashDamage(living, damage);
						var gate1194 = BloodGate.FireBlastCharged_explode_gate2.observe(isRemoved());
						if (gate1194.probe == 2) gate1194 = gate1194.observe(player.getWorld() != preparedWorld);
						if (gate1194.accept()) return;
						var gate1195 = BloodGate.FireBlastCharged_explode_gate3.observe(living.getWorld() != preparedWorld);
						if (gate1195.probe == 2) gate1195 = gate1195.observe(living.equals(player));
						if (gate1195.probe == 3) gate1195 = gate1195.observe(canAffectTarget(this, living));
						if (gate1195.probe == 4) gate1195 = gate1195.observe(ProjectileContact.overlapsSphere(location, damageRadius, living.getBoundingBox()));
						if (gate1195.accept()) continue;
						if (hit && BloodRules.flare_hit(true, before, living.getHealth() + living.getAbsorptionAmount()) > 0) {
							AirAbility.breakBreathbendingHold(living);
							var gate1196 = BloodGate.FireBlastCharged_explode_gate4.observe(touching.contains(living));
							if (gate1196.probe == 2) gate1196 = gate1196.observe(fireTicks > 0);
							if (gate1196.accept()) {
								com.projectsevenhavens.firebending.util.FireDamageTimer.ignite(this, living,
										BloodRules.fire_burn_ticks(fireTicks));
							}
						}
					}
					}
				}
				this.location.getWorld().playSound(this.location, Sound.ENTITY_GENERIC_EXPLODE, effects[1], effects[2]);
				this.location.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, this.location, effects[3], 0, 0, 0, 0, null, effects[4] != 0);
				com.projectsevenhavens.interaction.ExplosionDebris.burst(this, this.location, org.bukkit.Material.OCHRE_FROGLIGHT);
			}
		}

		var effectGate209 = BloodGate.FireBlastCharged_explode_effect2.observe(action != 0);
		if (effectGate209.probe == 2) effectGate209 = effectGate209.observe(isRemoved());
		if (effectGate209.probe == 3) effectGate209 = effectGate209.observe(player.getWorld() == preparedWorld);
		if (effectGate209.accept()) this.ignite(this.location);
		if (!isRemoved()) this.remove();
	}

	@Override
	public boolean isExplosiveAbility() {
		return isCanDamageBlocks();
	}

	private static final class HeatPulse {
		static final int[] NODES = new int[12];
		static final double[] SETTINGS = new double[4];
		static final int FIRST = BloodRules.firecharge_cells(false, NODES, SETTINGS);
	}

	private void executeFireball() {
		for (final Block block : GeneralMethods.getBlocksAroundPoint(this.location, this.collisionRadius)) {
			int cursor = HeatPulse.FIRST;
			double[] settings = HeatPulse.SETTINGS;
			while (cursor != 0) {
				int node = HeatPulse.NODES[cursor];
				boolean ok = true;
				switch (node & 15) {
					case BloodRules.FIRECHARGE_OP_PATH -> ok = FireBlast.hasLoadedPath(location, block.getLocation());
					case BloodRules.FIRECHARGE_OP_PROTECTION -> ok = !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation());
					case BloodRules.FIRECHARGE_OP_PARTICLES -> playFirebendingParticles(block.getLocation(),
							(int) settings[1], settings[2], settings[2], settings[2]);
					case BloodRules.FIRECHARGE_OP_LIGHT -> emitFirebendingLight(block.getLocation());
					case BloodRules.FIRECHARGE_OP_ROLL -> ok = java.util.concurrent.ThreadLocalRandom.current().nextInt((int) settings[3]) == 0;
					case BloodRules.FIRECHARGE_OP_SOUND -> playFirebendingSound(block.getLocation());
					case BloodRules.FIRECHARGE_OP_DRY -> dryProjectileBlock(block, location, drying);
					case BloodRules.FIRECHARGE_OP_NEIGHBORS -> {
						for (var face : FireBlast.HeatTrail.CHARGED) {
							Block neighbor = block.getRelative(face);
							var liveBranch432 = BloodGate.FireBlastCharged_executeFireball_branch1.observe(FireBlast.hasLoadedPath(location, neighbor.getLocation().add(settings[0], settings[0], settings[0])));
							if (liveBranch432.probe == 2) liveBranch432 = liveBranch432.observe(TerrainReactions.snow(neighbor.getType()));
							if (liveBranch432.accept())
								dryProjectileBlock(neighbor, location, drying);
						}
					}
					default -> throw new IllegalStateException("Unknown charged fire trail operation");
				}
				cursor = (node >>> (ok ? 4 : 8)) & 15;
			}
		}
	}

	private void ignite(final Location location) {
		for (final Block block : GeneralMethods.getBlocksAroundPoint(location, this.collisionRadius)) {
			var gate1197 = BloodGate.FireBlastCharged_ignite_gate1.observe(FireBlast.safeToInspectFire(block.getLocation()));
			if (gate1197.probe == 2) gate1197 = gate1197.observe(isIgnitable(block));
			if (gate1197.probe == 3) gate1197 = gate1197.observe(com.projectsevenhavens.util.TempBlock.isTempBlock(block));
			if (gate1197.probe == 4) gate1197 = gate1197.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
			if (gate1197.accept()) {
				createTempFire(block.getLocation());
			}
		}
	}

	private boolean preparedEligible() {
		var decision655 = BloodGate.FireBlastCharged_preparedEligible_decision1.observe(BloodRules.fire_charge_valid(getRunningTicks(), chargeTime));
		if (decision655.probe == 2) decision655 = decision655.observe(player.isOnline());
		if (decision655.probe == 3) decision655 = decision655.observe(player.isDead());
		if (decision655.probe == 4) decision655 = decision655.observe(player.getWorld() == this.preparedWorld);
		if (decision655.probe == 5) decision655 = decision655.observe(player.getInventory().getHeldItemSlot() == this.preparedSlot);
		if (decision655.probe == 6) decision655 = decision655.observe(bPlayer != null);
		if (decision655.probe == 7) decision655 = decision655.observe(getName().equalsIgnoreCase(bPlayer.getBoundAbilityName()));
		if (decision655.probe == 8) decision655 = decision655.observe(bPlayer.canBendIgnoreBinds(this));
		return decision655.accept();
	}

	private int releaseMode(boolean deferred) {
		boolean owner = preparedEligible();
		return BloodRules.flare_release(owner, charged, getRunningTicks(), chargeTime, deferred);
	}

	private boolean hasLaunchClearance(Location eye) {
		final World world = eye.getWorld();
		var gate1198 = BloodGate.FireBlastCharged_hasLaunchClearance_gate1.observe(world != this.preparedWorld);
		if (gate1198.probe == 2) gate1198 = gate1198.observe(eye.getBlockY() < world.getMinHeight());
		if (gate1198.probe == 3) gate1198 = gate1198.observe(eye.getBlockY() >= world.getMaxHeight());
		if (gate1198.probe == 4) gate1198 = gate1198.observe(!world.isChunkLoaded(eye.getBlockX() >> 4, eye.getBlockZ() >> 4));
		if (gate1198.accept()) return false;
		final Block cell = eye.getBlock();
		var decision656 = BloodGate.FireBlastCharged_hasLaunchClearance_decision1.observe(cell.isLiquid());
		if (decision656.probe == 2) decision656 = decision656.observe(isWater(cell.getBlockData()));
		if (decision656.probe == 3) decision656 = decision656.observe(GeneralMethods.isRegionProtectedFromBuild(this, eye));
		return decision656.accept();
	}

	private void releaseCharge() {
		int edge = BloodRules.flare_kick(1, getCurrentTick(), false, false, kick);
		if (edge == 0) return;
		if (edge == 1) {
			int mode = releaseMode(true);
			var decision657 = BloodGate.FireBlastCharged_releaseCharge_decision1.observe(mode == 1);
			if (decision657.probe == 2) decision657 = decision657.observe(hasLaunchClearance(player.getEyeLocation()));
			boolean clear = decision657.accept();
			BloodRules.combustionflight_commit(true, mode, clear, false, false, kick);
			return;
		}
		if (edge == 2) {
			completeKickReservation(false);
			return;
		}
		final Location eye = GeneralMethods.getBendingEye(player);
		int mode = releaseMode(false);
		var decision658 = BloodGate.FireBlastCharged_releaseCharge_decision2.observe(mode == 2);
		if (decision658.probe == 2) decision658 = decision658.observe(hasLaunchClearance(eye));
		boolean clear = decision658.accept();
		var decision659 = BloodGate.FireBlastCharged_releaseCharge_decision3.observe(clear);
		if (decision659.probe == 2) decision659 = decision659.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
		boolean paid = decision659.accept();
		int commit = BloodRules.combustionflight_commit(false, mode, clear, paid, paid && isRemoved(), kick);
		if (commit < 0) {
			this.charged = false;
			remove();
			return;
		}
		if (commit == 0) return;
		this.charged = true;
		this.launched = true;
		this.location = eye;
		this.origin = eye.clone();
		Vector muzzle = eye.getDirection();
		double[] heading = new double[3];
		BloodRules.combustionflight_muzzle(false, range, muzzle.getX(), muzzle.getY(), muzzle.getZ(), heading);
		this.direction = muzzle.setX(heading[0]).setY(heading[1]).setZ(heading[2]);
		steering = new FireBlast.Steering();
		this.bPlayer.addCooldown(this);
	}

	@Override
	public void progress() {
		if (BloodRules.combustionflight_input(3, launched, false, preparedSlot, 0, kick[0])) {
			resolveKick(BloodRules.flare_kick(3, getCurrentTick(), false, launched || isRemoved(), kick));
			if (isRemoved()) return;
		}
		boolean eligible = launched ? player.getWorld() == preparedWorld && bPlayer.canBendIgnoreBindsCooldowns(this)
				: preparedEligible();
		int phase = BloodRules.blaze_charge(launched, eligible, eligible && !launched && player.isSneaking(),
				kick[1] != 0, charged, getRunningTicks(), chargeTime, lastStep, interval, chargeClock);
		if (phase < 0) { remove(); return; }
		if (phase == 0) return;
		if ((phase & 3) != 3) {
			charged = (phase & 3) == 2;
			ChargeParticles.gather(GeneralMethods.pointAhead(player, 1).subtract(0, .35, 0), getRunningTicks(),
					chargeClock[0], charged, 5, at -> playFirebendingParticles(at, 1, .01, .01, .01));
		}

		int pulse = BloodRules.combustionflight_pulse(phase, launched, charged, (phase & 4) != 0 ? getRunningTicks() : 0, chargeClock);
		if (pulse != 0) {
			lastStep = chargeClock[0];
			if (pulse == 3) {
				var gate1199 = BloodGate.FireBlastCharged_progress_gate1.observe(FireBlast.hasLoadedPath(this.location, this.location));
				if (gate1199.probe == 2) gate1199 = gate1199.observe(GeneralMethods.isRegionProtectedFromBuild(this, this.location));
				if (gate1199.accept()) {
					this.remove();
					return;
				}
			}

			this.time = System.currentTimeMillis();

			if (!this.launched) {
				var effectGate210 = BloodGate.FireBlastCharged_progress_effect1.observe(pulse == 2);
				if (effectGate210.probe == 2) effectGate210 = effectGate210.observe(pulse == 3);
				if (effectGate210.probe == 3) effectGate210 = effectGate210.observe(charged);
				if (effectGate210.accept()) emitFirebendingLight(GeneralMethods.pointAhead(player, 1));
				return;
			}

			var effectGate211 = BloodGate.FireBlastCharged_progress_effect2.observe(steering != null);
			if (effectGate211.probe == 2) effectGate211 = effectGate211.observe(getName().equalsIgnoreCase(bPlayer.getBoundAbilityName()));
			if (effectGate211.accept())
				direction = steering.step(player, direction);
			double[] stride = new double[8];
			stride[4] = BloodRules.blaze_stride(chargedSpeed, true, direction.getX(), direction.getY(), direction.getZ(), stride);
			while (stride[4] > 0) {
				Location next = FireBlast.advanceSample(location, origin, range, stride);
				var decision660 = BloodGate.FireBlastCharged_progress_decision1.observe(next == null);
				if (decision660.probe == 2) decision660 = decision660.observe(GeneralMethods.isRegionProtectedFromBuild(this, next));
				if (decision660.probe == 3) decision660 = decision660.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, next));
				if (decision660.probe == 4) decision660 = decision660.observe(FireShield.isWithinShield(next, player));
				if (decision660.probe == 5) decision660 = decision660.observe(BlockSource.liquidStopsFire(next.getBlock()));
				boolean blocked = decision660.accept();
				Block obstacle = blocked ? null : BlockSource.fireObstacle(location, direction, stride[3]);
				boolean intercepted = false;
				java.util.Set<LivingEntity> touching = java.util.Set.of();
				int probe = BloodRules.combustionflight_probe(blocked, obstacle != null, false);
				if (probe == 1) {
					var decision661 = BloodGate.FireBlastCharged_progress_decision2.observe(FireBlast.touchesEarthBlast(this, obstacle, location, direction, stride[3]));
					if (decision661.probe == 2) decision661 = decision661.observe(isRemoved());
					if (decision661.probe == 3) decision661 = decision661.observe(obstacle.isLiquid());
					if (decision661.probe == 4) decision661 = decision661.observe(TerrainReactions.thaw(this, obstacle));
					intercepted = decision661.accept();
				} else if (probe == 2) {
					var decision662 = BloodGate.FireBlastCharged_progress_decision3.observe(TeamContact.sample(this, next));
					if (decision662.probe == 2) decision662 = decision662.observe(reactAt(next, direction));
					intercepted = decision662.accept();
					if (!intercepted) {
						location = next;
						touching = contacts();
					}
				}
				switch (BloodRules.flare_impact(blocked, obstacle != null, intercepted, touching.size(), stride[4])) {
					case -1 -> { remove(); return; }
					case 2 -> {
						if (obstacle != null) explode();
						else explode(touching);
						return;
					}
					case 1 -> { executeFireball(); return; }
				}
			}
			this.executeFireball();
		}
	}

	private java.util.Set<LivingEntity> contacts() {
		var touching = new java.util.HashSet<LivingEntity>();
		for (Entity entity : location.getWorld().getNearbyEntities(location, collisionRadius, collisionRadius, collisionRadius)) {
			if (entity instanceof LivingEntity living) {
				var liveBranch433 = BloodGate.FireBlastCharged_contacts_branch1.observe(ProjectileContact.overlapsSphere(location, collisionRadius, living.getBoundingBox()));
				if (liveBranch433.probe == 2) liveBranch433 = liveBranch433.observe(canAffectTarget(this, living));
				if (liveBranch433.accept()) touching.add(living);
			}
		}
		return touching;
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
		return com.projectsevenhavens.util.BloodCatalog.FireBlastCharged.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireBlastCharged.isHarmlessAbility;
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
		lastStep = BloodRules.flare_clock(System.currentTimeMillis(), time, getRunningTicks());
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
