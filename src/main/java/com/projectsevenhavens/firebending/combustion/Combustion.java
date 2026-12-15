package com.projectsevenhavens.firebending.combustion;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.CombustionAbility;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.firebending.passive.FieryCalm;
import com.projectsevenhavens.interaction.BeamRope;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;

public class Combustion extends CombustionAbility {

	private static final int MAX_TICKS = 10000;
	private static final int MAX_SEGMENTS = 24;
	private static final double TRAIL_LENGTH = 14;
	private static final double BEAM_RADIUS = .12;
	private record Knot(Location at, double distance) {}
	private record Stride(Location from, Location to, Vector heading, double length, double end) {
		// Hermite interpolation with a shared tangent at each flown turn. Keep the
		// centerline inside the swept tip even on a server with very sharp turns.
		Location sample(double t, Vector incoming, Vector outgoing) {
			if (t == 0) return from;
			Vector bend = incoming.clone().subtract(heading).multiply(1 - t)
					.add(heading.clone().subtract(outgoing).multiply(t)).multiply(.5 * length * t * (1 - t));
			if (bend.lengthSquared() > BEAM_RADIUS * BEAM_RADIUS / 4) bend.normalize().multiply(BEAM_RADIUS / 2);
			return from.clone().add(heading.clone().multiply(t * length)).add(bend);
		}
	}
	private final ArrayDeque<Stride> trail = new ArrayDeque<>();
	private BeamRope rope;

	private boolean breakBlocks;
	private int ticks;
	private int preparedSlot;
	private int minimumCharge;
	private int maximumCharge;
	private long pendingRecovery;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute("ExplosivePower") @DayNightFactor
	private float explosivePower;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double radius;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	private double speedFactor;
	private Location location;
	private Location origin;
    private Location visualOrigin;
	private Vector direction;

	private double particleAngle = Math.PI * 3;
	private long detonateAt = -1;
	private double traveled;
	private static final String CONFIG = "Abilities.Fire.Combustion.";
	private static final java.util.Set<String> IMMUTABLE = java.util.Set.of("BEDROCK", "OBSIDIAN", "BARRIER",
			"REINFORCED_DEEPSLATE", "END_PORTAL_FRAME", "NETHER_PORTAL", "END_PORTAL",
			"SPAWNER", "TRIAL_SPAWNER", "VAULT", "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK",
			"REPEATING_COMMAND_BLOCK", "STRUCTURE_BLOCK", "JIGSAW");
	private boolean launched;
	private boolean resolving;
	private boolean unstable;
	private long launchedAt;
	private Vector launchDirection;
	private Vector curveStart;
	private Vector curveControl;
	private Vector curveEnd;
	private double curveLength;
	private double curveProgress;

	private Vector curvePoint(double t) {
		double u = 1 - t;
		return curveStart.clone().multiply(u * u).add(curveControl.clone().multiply(2 * t * u)).add(curveEnd.clone().multiply(t * t));
	}

	private Vector turnTowards(Vector forward, Vector aim) {
		double cosine = Math.clamp(forward.dot(aim), -1, 1);
		double turn = Math.min(steering, Math.acos(cosine));
		if (turn < 1E-8) return forward.clone();
		Vector tangent = aim.clone().subtract(forward.clone().multiply(cosine));
		if (tangent.lengthSquared() < 1E-10) {
			Vector axis = Math.abs(forward.getY()) < .9 ? new Vector(0, 1, 0) : new Vector(1, 0, 0);
			tangent = forward.clone().crossProduct(axis);
		}
		return forward.clone().multiply(Math.cos(turn)).add(tangent.normalize().multiply(Math.sin(turn))).normalize();
	}

	private double curveStep(double speed) {
		if (curveStart == null) {
			Vector aim = turnTowards(launchDirection, GeneralMethods.getBendingEye(player).getDirection());
			Location cursor = player.getEyeLocation();
			double limit = Math.clamp(range, 1, 128);
			for (int i = 0; i < 256; i++) {
				Location next = cursor.clone().add(aim.clone().multiply(.5));
				if (!loaded(next) || next.distance(origin) > limit || RegionProtection.isRegionProtected(this, next)
						|| cursor.getWorld().rayTraceBlocks(cursor, aim, .5, org.bukkit.FluidCollisionMode.NEVER, true) != null) break;
				cursor = next;
				                LivingEntity aimTarget = null;
                for (Entity entity : cursor.getWorld().getNearbyEntities(cursor, .7, .7, .7)) {
                    if (entity instanceof LivingEntity target && canAffectTarget(this, target)
                            && target.getBoundingBox().getCenter().distanceSquared(cursor.toVector()) < .49) {
                        aimTarget = target;
                        break;
                    }
                }
                if (aimTarget != null) {
                    cursor = aimTarget.getBoundingBox().getCenter().toLocation(cursor.getWorld());
                    break;
                }
			}
			double minimum = Math.clamp(getConfig().getDouble(CONFIG + "MinimumAimRange", 30), 0, limit);
			curveStart = location.toVector();
			curveEnd = cursor.distance(origin) < minimum ? origin.toVector().add(aim.multiply(minimum)) : cursor.toVector();
			curveControl = curveStart.clone().add(launchDirection.clone().multiply(curveStart.distance(curveEnd) * .66));
			Vector previous = curveStart;
			for (int i = 1; i <= 16; i++) {
				Vector point = curvePoint(i / 16.0);
				curveLength += previous.distance(point);
				previous = point;
			}
			location.getWorld().spawnParticle(Particle.POOF, location, 12, .15, .15, .15, 0);
		}
		double t = Math.min(1, curveProgress + speed / Math.max(.01, curveLength));
		Vector delta = curvePoint(t).subtract(location.toVector());
		for (int i = 0; i < 12 && delta.length() > speed + .001; i++) {
			t = (curveProgress + t) / 2;
			delta = curvePoint(t).subtract(location.toVector());
		}
		curveProgress = t;
		double length = delta.length();
		if (length > .000001) direction = delta.multiply(1 / length);
		return length;
	}
	private double steering;

	public void destabilize() {
		if (isPreparing()) unstable = true;
	}

	public Combustion(final Player player) {
		super(player);

		if (this.bPlayer == null || hasAbility(player, Combustion.class) || !this.bPlayer.canBend(this)) {
			return;
		}

		this.ticks = 0;
		this.preparedSlot = player.getInventory().getHeldItemSlot();
		this.minimumCharge = FieryCalm.chargeTicks(this, getConfig().getInt(CONFIG + "MinimumCharge", 10), 1, 1200);
		this.maximumCharge = FieryCalm.chargeTicks(this, getConfig().getInt(CONFIG + "MaximumCharge", 50), minimumCharge, 1200);
		this.breakBlocks = getConfig().getBoolean("Abilities.Fire.Combustion.BreakBlocks");
		this.explosivePower = (float) getConfig().getDouble("Abilities.Fire.Combustion.ExplosivePower");
		this.cooldown = getConfig().getLong("Abilities.Fire.Combustion.Cooldown");
		this.damage = getConfig().getDouble("Abilities.Fire.Combustion.Damage");
		this.radius = getConfig().getDouble("Abilities.Fire.Combustion.Radius");
		this.speed = getConfig().getDouble(CONFIG + "Speed", 31.36);
		this.range = getConfig().getDouble("Abilities.Fire.Combustion.Range");
		this.origin = GeneralMethods.getBendingEye(player);
		this.direction = GeneralMethods.getBendingEye(player).getDirection().normalize();
		this.location = this.origin.clone();
		

		this.recalculateAttributes();

		if (RegionProtection.isRegionProtected(this, this.origin)) {
			return;
		}

		this.start(false);
	}

	public boolean isPreparing() {
		return isStarted() && !isRemoved() && !launched && !resolving && detonateAt < 0;
	}

	private int chargeAge() {
		return (int) Math.clamp(getRunningTicks(), 0L, (long) maximumCharge);
	}

	public boolean waitsAfterRelease() {
		return isPreparing() && (!getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())
				|| unstable && chargeAge() < maximumCharge);
	}

	/** Ordinary hotbar changes leave the charge active. Only an actual rebind cancels it. */
	@Deprecated
	public void slotChanged(int newSlot) {
	}

	public void bindingChanged(int oneBasedSlot, String replacement) {
		if (isPreparing() && oneBasedSlot == preparedSlot + 1 && !getName().equalsIgnoreCase(replacement)) remove();
	}

	public void release() {
		// Only the selected move receives the release edge. Otherwise progress observes sneak state.
		if (isPreparing() && getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())) resolveCharge(false, false);
	}

	private void resolveCharge(boolean sneaking, boolean showCharge) {
		if (!isPreparing()) return;
		final Location eye = GeneralMethods.getBendingEye(player);
		if (!player.isOnline() || player.isDead() || eye.getWorld() != origin.getWorld() || !loaded(eye)
				|| !getName().equalsIgnoreCase(bPlayer.getAbilities().get(preparedSlot + 1))
				|| !bPlayer.canBendIgnoreBindsCooldowns(this) || RegionProtection.isRegionProtected(this, eye)) {
			remove();
			return;
		}
		direction = eye.getDirection();
		Vector foreheadUp = direction.clone().crossProduct(new Vector(direction.getZ(), 0, -direction.getX()));
		if (foreheadUp.lengthSquared() < .00001) foreheadUp = new Vector(0, 0, 1);
		location = eye.add(direction.clone().multiply(.35)).add(foreheadUp.normalize().multiply(sneaking ? .3 : .4));
		if (!loaded(location) || RegionProtection.isRegionProtected(this, location)) { remove(); return; }
		final int age = chargeAge();
		if (showCharge && !unstable && age >= minimumCharge && (age - minimumCharge) % 5 == 0) {
			double spread = .025 + .055 * age / maximumCharge;
			playFirebendingParticles(location, age == minimumCharge ? 3 : 1, spread, spread, spread);
		}
		if (showCharge && age % 5 == 0) {
			double spread = .02 + .06 * age / maximumCharge;
			location.getWorld().spawnParticle(Particle.SMOKE, location, unstable ? 3 : 1, spread, spread, spread, 0);
			com.projectsevenhavens.util.ChatUtil.sendActionBar(getElement().getColor() + "Combustion: "
                    + UiColors.TITLE + Math.min(100, age * 100 / maximumCharge) + "%"
                    + (unstable ? UiColors.NEGATIVE + " - unstable" : ""), player);
		}
		final var decision = CastTiming.charge(age, minimumCharge, maximumCharge, sneaking, false, unstable);
		if (decision == CastTiming.ChargeDecision.WAIT || !isPreparing()) return;
		resolving = true;
		if (decision == CastTiming.ChargeDecision.CANCEL
				|| !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
		final boolean forfeit = decision == CastTiming.ChargeDecision.FORFEIT;
		pendingRecovery = Math.max(0, cooldown);
		if (forfeit && pendingRecovery > 0) {
			// November caps total misfire recovery at ten times the adjusted base cooldown.
			long limit = pendingRecovery > Long.MAX_VALUE / 10 ? Long.MAX_VALUE : pendingRecovery * 10;
			long penalty = Math.max(0, getConfig().getLong(CONFIG + "ForfeitCooldown", 15000));
			pendingRecovery += Math.min(penalty, limit - pendingRecovery);
		}
		if (isRemoved()) return;
		if (forfeit) {
			prime();
			return;
		}
		origin = location.clone();
        visualOrigin = DisplayOrigin.forehead(player);
		launchDirection = direction.clone();
		steering = Math.clamp((age - minimumCharge) / (double) Math.max(1, maximumCharge - minimumCharge), 0, 1)
				* Math.clamp(getConfig().getDouble(CONFIG + "MaximumTurn", .05), 0, Math.PI / 2);
		launched = true;
		launchedAt = getCurrentTick();
		rope = new BeamRope(this, MAX_SEGMENTS);
		dust(location, org.bukkit.Color.WHITE, .65F, 2);
		location.getWorld().playSound(location, org.bukkit.Sound.ENTITY_ZOMBIE_INFECT, .4F, 1.5F);
	}

	public static void explode(final Player player) {
		final Combustion combustion = getAbility(player, Combustion.class);
		if (combustion != null && combustion.isCollidable() && getConfig().getBoolean("Abilities.Fire.Combustion.ExplodeOnClick")) {
			combustion.prime();
			combustion.location.getWorld().spawnParticle(Particle.POOF, combustion.location, 3, Math.random(), Math.random(), Math.random(), 0, null, true);
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		// A paid shot owns the cast through flight and the five-tick fuse, including a misfire.
		// Consume the pending recovery before calling hooks, while the cast still prevents re-entry.
		long duration = pendingRecovery;
		pendingRecovery = 0;
		try {
			if (duration > 0 && bPlayer.getCooldown(getName()) - System.currentTimeMillis() < duration) {
				bPlayer.addCooldown(getName(), duration);
			}
		} finally {
			try {
				trail.clear();
				if (rope != null) rope.close();
			} finally { super.remove(); }
		}
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean removeAroundPoint(final Location loc, final double radius) {
		for (final Combustion combustion : getAbilities(Combustion.class)) {
			if (combustion.location.getWorld().equals(loc.getWorld())) {
				if (combustion.location.distanceSquared(loc) <= radius * radius) {
					explode(combustion.getPlayer());
					combustion.remove();
					return true;
				}
			}
		}
		return false;
	}

	private void prime() {
		if (detonateAt >= 0 || isRemoved()) return;
		detonateAt = getCurrentTick() + 5;
		trail.clear();
		if (rope != null) rope.clear();
		if (isRemoved()) return;
		location.getWorld().spawnParticle(Particle.FLASH, location, 1, org.bukkit.Color.WHITE);

        smallExplosion();
    }

    private void smallExplosion() {
        playFirebendingBursts(location, 5, 5, .1);
        location.getWorld().playSound(location, org.bukkit.Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1, 1.2F);
	}

	private static double trailRadius(List<Knot> path, int end) {
		double taper = Math.min(1, (path.get(end).distance - path.getFirst().distance) / 2);
		return BEAM_RADIUS * (.3 + .7 * taper);
	}

	/** Sample back from the exact tip so only the tail can drop out of the display budget. */
	private List<Knot> beamPath() {
		var steps = List.copyOf(trail);
		var path = new ArrayList<Knot>(MAX_SEGMENTS + 1);
		path.add(new Knot(steps.getLast().to, traveled));
		for (int i = steps.size() - 1; i >= 0; i--) {
			Stride step = steps.get(i);
			Vector incoming = i > 0 ? steps.get(i - 1).heading : step.heading;
			Vector outgoing = i + 1 < steps.size() ? steps.get(i + 1).heading : step.heading;
			int pieces = (int) Math.ceil(step.length / .7);
			for (int n = pieces - 1; n >= 0; n--) {
				double t = n / (double) pieces;
				double distance = step.end - step.length * (1 - t);
				if (path.size() > MAX_SEGMENTS || traveled - distance > TRAIL_LENGTH) return path.reversed();
				path.add(new Knot(step.sample(t, incoming, outgoing), distance));
			}
		}
		return path.reversed();
	}

	/** Preserve every turn of the swept head. The older end narrows over the last two blocks. */
	private void renderBeam(Location from, Vector right, Vector up) {
		if (!isCollidable()) return;
		// Bound the work even if an external hook relocates the head mid-frame.
		double length = from.getWorld() == location.getWorld() ? from.distance(location) : Double.NaN;
		if (!Double.isFinite(length) || length < .000001 || length > TRAIL_LENGTH) {
			trail.clear();
			rope.clear();
			return;
		}
		if (!trail.isEmpty() && (trail.getLast().to.getWorld() != from.getWorld()
				|| trail.getLast().to.distanceSquared(from) > .000001)) trail.clear();
		// Remember only collision-checked motion. Aim changes never rewrite the shot or its hits.
		Vector heading = location.toVector().subtract(from.toVector()).multiply(1 / length);
		trail.addLast(new Stride(from.clone(), location.clone(), heading, length, traveled));
		while (trail.size() > MAX_SEGMENTS || traveled - trail.getFirst().end > TRAIL_LENGTH) trail.removeFirst();

		var path = beamPath();
        // Once the original knot falls off the moving tail, the shot travels independently.
        if (path.getFirst().distance < .000001) path.set(0, new Knot(visualOrigin, 0));
		rope.begin(path.size() - 1, i -> path.get(i).at, i -> trailRadius(path, i + 1));
		try {
			for (int n = 1; n < path.size() && isCollidable(); n++) {
				Knot a = path.get(n - 1), b = path.get(n);
				if (!rope.segment(a.at, b.at, Material.SEA_LANTERN, Material.LIGHT_GRAY_CONCRETE, Material.GOLD_BLOCK,
						trailRadius(path, n))) {
					// A newly protected or unavailable span must not leave a detached tail.
					trail.clear();
					rope.clear();
					break;
				}
			}
		} finally { rope.end(); }
		if (!isCollidable()) return;
		// A bright crown marks the wider damaging tip. The trailing rope is visual only.
		Vector offset = right.clone().multiply(.2 * Math.cos(particleAngle)).add(up.clone().multiply(.2 * Math.sin(particleAngle)));
		dust(location, org.bukkit.Color.WHITE, .65F, 2);
		dust(location.clone().add(offset), org.bukkit.Color.GRAY, .5F, 1);
		dust(location.clone().subtract(offset), org.bukkit.Color.ORANGE, .5F, 1);
	}

	private void advanceRing(Vector right, Vector up) {
		particleAngle += Math.PI / 20;
		if (particleAngle >= 4 * Math.PI) {
			particleAngle -= 4 * Math.PI;
			double size = getConfig().getDouble(CONFIG + "RingSize", 1.45);
			for (int n = 0; n < 20; n++) {
				double angle = n * Math.PI / 10;
				Vector ray = right.clone().multiply(Math.cos(angle)).add(up.clone().multiply(Math.sin(angle))).add(direction.clone().multiply(3)).normalize();
				location.getWorld().spawnParticle(Particle.CLOUD, location, 0, ray.getX(), ray.getY(), ray.getZ(), .275 * size);
			}
			location.getWorld().playSound(location, org.bukkit.Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, .4F, 1);
		}
	}

    private static boolean loaded(Location at) {
        var world = at.getWorld();
        return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean clearBeamStep(Location next) {
        return GeneralMethods.projectileClear(next.getWorld(), next.toVector(), BEAM_RADIUS);
    }

	private void dust(Location at, org.bukkit.Color color, float size, int count) {
		at.getWorld().spawnParticle(Particle.DUST, at, count, 0, 0, 0, 0, new Particle.DustOptions(color, size));
	}

	private void blast() {
		playFirebendingParticles(location, 45, .5, .5, .5);
		location.getWorld().spawnParticle(Particle.EXPLOSION, location, 2, .2, .2, .2);
		location.getWorld().playSound(location, org.bukkit.Sound.ENTITY_GENERIC_EXPLODE, 1, 1.2F);
		double reach = Math.clamp(radius, 0, 10);
		Location impact = location.getBlock().getLocation();
		boolean wet = GeneralMethods.getBlocksAroundPoint(impact, reach).stream()
				.anyMatch(b -> loaded(b.getLocation()) && b.getType() == org.bukkit.Material.WATER);
		double outer = wet ? Math.clamp(reach + getConfig().getDouble(CONFIG + "WaterExtraRadius", 3.5), reach, 14) : reach;
		if (wet) {
			double spread = Math.min(5, outer);
			if (getConfig().getBoolean(CONFIG + "WaterParticles", true)) location.getWorld().spawnParticle(Particle.SPLASH, location, 30, spread, spread, spread);
			location.getWorld().playSound(location, org.bukkit.Sound.BLOCK_FIRE_EXTINGUISH, 1, .7F);
		}
        int checked = 0;
		for (Entity entity : location.getWorld().getNearbyEntities(location, outer + 1, outer + 1, outer + 1, LivingEntity.class::isInstance)) {
            if (++checked > 128) break;
			if (isRemoved() || player.getWorld() != location.getWorld()) return;
            if (!(entity instanceof LivingEntity target) || !canAffectTarget(this, target)) continue;
			Location center = target.getLocation().add(0, target.getHeight() / 2, 0);
			Vector delta = center.toVector().subtract(location.toVector());
			double length = delta.length();
			if (RegionProtection.isRegionProtected(this, center) || AirShield.blocksAttack(this, center) || com.projectsevenhavens.firebending.FireShield.isWithinShield(center, player)
                    || length > outer + target.getWidth() / 2
					|| length > .001 && location.getWorld().rayTraceBlocks(location, delta.clone().normalize(), length, org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
			boolean direct = length <= reach + target.getWidth() / 2;
			double shock = wet && target.getLocation().getBlock().getType() == org.bukkit.Material.WATER ? getConfig().getDouble(CONFIG + "WaterDamage", 3) : 0;
			if (!direct && shock <= 0) continue;
			double before = target.getHealth() + target.getAbsorptionAmount();
			if (direct) DamageHandler.damageEntity(target, damage, this);
			if (isRemoved() || player.getWorld() != location.getWorld()) return;
			if (direct && before > target.getHealth() + target.getAbsorptionAmount() && canAffectTarget(this, target)
					&& target.getWorld() == location.getWorld()
					&& target.getBoundingBox().getCenter().distanceSquared(center.toVector()) < .000001) {
				com.projectsevenhavens.firebending.util.FireDamageTimer.ignite(this, target,
						Math.clamp(getConfig().getInt(CONFIG + "FireDuration", 80), 1, 1200));
				double push = Math.clamp(getConfig().getDouble(CONFIG + "Push"), 0, 5);
				if (push > 0 && length > .001) GeneralMethods.trySetVelocity(this, target, delta.normalize().multiply(push),
						(affected, velocity) -> affected == target && !isRemoved() && canAffectTarget(this, target)
								&& target.getBoundingBox().getCenter().distanceSquared(center.toVector()) < .000001
								&& com.projectsevenhavens.airbending.AirMovementRoute.permitsImpulse(this, target, velocity));
				if (isRemoved() || !canAffectTarget(this, target)) continue;
				AirAbility.breakBreathbendingHold(target);
			}
			// Water shock is a separate hit. It must not authorize the direct burn or push.
			if (shock > 0 && !isRemoved() && canAffectTarget(this, target)
					&& target.getLocation().getBlock().getType() == org.bukkit.Material.WATER
					&& target.getBoundingBox().getCenter().distance(location.toVector()) <= outer + target.getWidth() / 2) {
				DamageHandler.damageEntity(target, shock, this);
			}
		}
		if (isRemoved() || player.getWorld() != location.getWorld()) return;
		if (unstable) DamageHandler.chargeMisfire(player, getConfig().getDouble(CONFIG + "MisfireDamage", 8.5), this);
		if (isRemoved() || player.getWorld() != location.getWorld()) return;
		var debris = getConfig().getBoolean(CONFIG + "Debris", true)
				? new ExplosionDebris(this, location, Material.OCHRE_FROGLIGHT) : null;
		if (breakBlocks && explosivePower > 0) {
			long restore = 50L * Math.clamp(getConfig().getInt(CONFIG + "RevertTicks", 2400), 1, 12000);
			int changed = 0;
			for (Block block : GeneralMethods.getBlocksAroundPoint(impact, Math.min(6, reach))) {
				if (changed >= 512 || isRemoved()) break;
				if (!loaded(block.getLocation()) || isWater(block.getBlockData())) continue;
				if (!block.getType().isSolid() || block.isPassable() || block.isLiquid() || block.getState() instanceof org.bukkit.block.TileState
						|| block.getState() instanceof org.bukkit.inventory.InventoryHolder || IMMUTABLE.contains(block.getType().name())
						|| TempBlock.isTempBlock(block) || RegionProtection.isRegionProtected(this, block.getLocation())) continue;
				BlockData old = block.getBlockData();
				TempBlock hole = new TempBlock(block, Material.AIR.createBlockData(), restore, this);
				if (!hole.isExposed()) continue;
				if (debris != null) debris.changed(block, old);
				changed++;
			}
		}
		if (debris != null && !isRemoved() && player.getWorld() == location.getWorld()
				&& loaded(location) && !RegionProtection.isRegionProtected(this, location)) debris.emit();
		remove();
	}
	@Override
	public void progress() {
		if (!this.player.isOnline() || this.player.isDead() || player.getWorld() != location.getWorld()) {
			this.remove();
			return;
		} else if (!loaded(location) || !bPlayer.canBendIgnoreBindsCooldowns(this) || RegionProtection.isRegionProtected(this, this.location)) {
			this.remove();
			return;
		}

		if (detonateAt >= 0) {
			if (getCurrentTick() >= detonateAt) blast();
			else playFirebendingParticles(location, 10, .1, .1, .1);
			return;
		}
		this.ticks++;
		if (!launched) {
			resolveCharge(player.isSneaking(), true);
			if (!launched || isRemoved()) return;
		}
		long flightTicks = getCurrentTick() - launchedAt;
		int delay = getConfig().getInt("Abilities.Fire.Combustion.CurveDelay", 1);
		boolean classic = getConfig().getBoolean(CONFIG + "ClassicTargeting", true);
		if (classic && flightTicks >= delay && flightTicks < delay + getConfig().getInt("Abilities.Fire.Combustion.SteeringDuration", 18) && steering > 0) {
			direction = turnTowards(direction, GeneralMethods.getBendingEye(player).getDirection());
		}
		// Native flight advances one extra sample before the next tick.
		double configured = Math.clamp(this.speed / 20, .01, 8);
		double samples = Math.ceil(configured / .1);
		this.speedFactor = configured * (samples + 1) / samples;
		if (!classic && flightTicks >= delay) speedFactor = curveStep(speedFactor);
		Vector right = Math.abs(direction.getY()) < .99 ? direction.clone().crossProduct(new Vector(0, 1, 0)).normalize() : new Vector(1,0,0);
		Vector up = right.clone().crossProduct(direction).normalize();
		Location frameStart = location;
		for (double advanced = 0; advanced < speedFactor; advanced += .1) {
			double step = Math.min(.1, speedFactor - advanced);
			Location next = location.clone().add(direction.clone().multiply(step));
			if (!loaded(next) || RegionProtection.isRegionProtected(this, next) || AirShield.blocksAttack(this, next) || com.projectsevenhavens.firebending.FireShield.isWithinShield(next, player)) { remove(); return; }
			if (!clearBeamStep(next)) { prime(); return; }
			if (reactAt(next, direction)) { remove(); return; }
			Location previous = location;
			location = next;
			traveled += step;
			advanceRing(right, up);
			for (Entity target : ProjectileContact.between(this, previous, location, .25)) {
				if (target instanceof LivingEntity living && canAffectTarget(this, living)) {
                    prime();
                    return;
                }
			}
			if (traveled >= Math.min(128, range)) { prime(); return; }
		}
		if (curveProgress >= 1) { prime(); return; }
		renderBeam(frameStart, right, up);
		int steeringEnd = delay + getConfig().getInt(CONFIG + "SteeringDuration", 18);
		if (isCollidable() && (flightTicks == delay + 1 || flightTicks == steeringEnd + 1)) smallExplosion();
	}

	@Override
	public String getName() {
		return "Combustion";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		}
		return this.origin;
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
		return launched && !isRemoved() && detonateAt < 0;
	}

	@Override
	public double getCollisionRadius() {
		return .7;
	}

	public boolean isBreakBlocks() {
		return this.breakBlocks;
	}

	public void setBreakBlocks(final boolean breakBlocks) {
		this.breakBlocks = breakBlocks;
	}

	public int getTicks() {
		return this.ticks;
	}

	public void setTicks(final int ticks) {
		this.ticks = ticks;
	}

	public float getExplosivePower() {
		return this.explosivePower;
	}

	public void setExplosivePower(final float explosivePower) {
		this.explosivePower = explosivePower;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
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

	public double getSpeedFactor() {
		return this.speedFactor;
	}

	public void setSpeedFactor(final double speedFactor) {
		this.speedFactor = speedFactor;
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

	public static long getMaxTicks() {
		return MAX_TICKS;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return launched ? ElementalPart.COMBUSTION : ElementalPart.NONE;
    }
}
