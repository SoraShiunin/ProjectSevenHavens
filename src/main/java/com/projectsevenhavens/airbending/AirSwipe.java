package com.projectsevenhavens.airbending;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;

public class AirSwipe extends AirAbility {

	// Limiting the entities reduces the risk of crashing.
	private static final int MAX_AFFECTABLE_ENTITIES = 10;

	private int preparedSlots;
	private final java.util.Set<Block> touched = new java.util.HashSet<>();
	private final java.util.Set<Block> scanned = new java.util.HashSet<>();
	private boolean charging;
	private World chargeWorld;
	@Attribute("Arc")
	private int arc;
	private int particles;
	@Attribute("ArcIncrement")
	private int arcIncrement;
	@Attribute(Attribute.CHARGE_DURATION)
	private long maxChargeTime;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.KNOCKBACK)
	private double pushFactor;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.RADIUS)
	private double radius;
	private double maxChargeFactor;
	private Location origin;
	private Random random;
	private Map<Vector, Location> streams;
	private ArrayList<Entity> affectedEntities;

	public AirSwipe(final Player player) {
		this(player, false);
	}

	public AirSwipe(final Player player, final boolean charging) {
		super(player);

		if (CoreAbility.hasAbility(player, AirSwipe.class)) {
			for (final AirSwipe ability : CoreAbility.getAbilities(player, AirSwipe.class)) {
				if (ability.charging) {
					if (!charging) ability.finishCharge();
					return;
				}
			}
		}

		if (bPlayer == null || getAbilities(AirSwipe.class).size() >= 256) return;
		this.preparedSlots = AirInput.slots(this);
		this.charging = charging;
		this.chargeWorld = player.getWorld();
		this.origin = GeneralMethods.getMainHandLocation(player);
		this.particles = getConfig().getInt("Abilities.Air.AirSwipe.Particles");
		this.arc = getConfig().getInt("Abilities.Air.AirSwipe.Arc");
		this.arcIncrement = Math.max(1, getConfig().getInt("Abilities.Air.AirSwipe.StepSize"));
		this.maxChargeTime = getConfig().getLong("Abilities.Air.AirSwipe.MaxChargeTime");
		this.cooldown = getConfig().getLong("Abilities.Air.AirSwipe.Cooldown");
		this.damage = getConfig().getDouble("Abilities.Air.AirSwipe.Damage");
		this.pushFactor = getConfig().getDouble("Abilities.Air.AirSwipe.Push");
		this.speed = getConfig().getDouble("Abilities.Air.AirSwipe.Speed") / 20.0;
		this.range = Math.clamp(getConfig().getDouble("Abilities.Air.AirSwipe.Range"), .1, 128);
		this.radius = Math.clamp(getConfig().getDouble("Abilities.Air.AirSwipe.Radius"), .05, 8);
		this.maxChargeFactor = getConfig().getDouble("Abilities.Air.AirSwipe.ChargeFactor");
		this.random = new Random();
		this.streams = new ConcurrentHashMap<>();
		this.affectedEntities = new ArrayList<>();

		if (this.bPlayer == null || this.bPlayer.isOnCooldown(this) || player.getEyeLocation().getBlock().isLiquid()) {
			this.remove();
			return;
		}

		if (!this.bPlayer.canBend(this)) {
			this.remove();
			return;
		}

		this.start(!charging);
		if (!charging && isStarted() && !isRemoved()) this.launch();
	}

	private long chargeTicks() {
		return Math.max(1L, Math.round(this.maxChargeTime / 50.0));
	}

	private void finishCharge() {
		if (!this.player.isSneaking() || !this.chargeWorld.equals(this.player.getWorld())
				|| getRunningTicks() > 1200 || !AirInput.retains(this, preparedSlots)
				|| !this.bPlayer.canBend(this) || !com.projectsevenhavens.ability.util.Stamina.spend(this, false) || isRemoved()) {
			this.remove();
			return;
		}
		double fraction = Math.clamp(this.getRunningTicks() / (double)this.chargeTicks(), 0, 1);
		double factor = Math.max(1, Math.clamp(this.maxChargeFactor, 1, 16) * fraction);
		this.damage *= factor;
		this.pushFactor *= factor;
		this.charging = false;
		this.launch();
	}

	public static void releaseCharge(final Player player) {
		for (final AirSwipe ability : List.copyOf(getAbilities(player, AirSwipe.class))) {
			if (ability.charging && !ability.isRemoved()) ability.remove();
		}
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean removeSwipesAroundPoint(final Location loc, final double radius) {
		boolean removed = false;
		for (final AirSwipe aswipe : getAbilities(AirSwipe.class)) {
			if (!aswipe.isCollidable()) continue;
			for (var entry : aswipe.streams.entrySet()) {
				Location head = entry.getValue();
				if (head.getWorld() == loc.getWorld() && head.distanceSquared(loc) <= radius * radius
						&& aswipe.streams.remove(entry.getKey(), head)) removed = true;
			}
			if (aswipe.streams.isEmpty()) aswipe.remove();
		}
		return removed;
	}

	private void advanceSwipe() {
        this.affectedEntities.clear();
        scanned.clear();
        for (final var entry : this.streams.entrySet()) {
            final Vector direction = entry.getKey();
            Location from = entry.getValue();
			Location location = from.clone();
            double step = Math.min(this.range - location.distance(this.origin), Math.clamp(this.speed, .05, 8));
            // A rounded endpoint can remain a fraction of a block short forever.
            // Keep the last real segment for contact, then retire it before emitting again.
            if (!(step > 1e-7) || !GeneralMethods.isFinite(direction) || direction.lengthSquared() < 1e-10) {
                this.streams.remove(direction);
                continue;
            }
            int samples = Math.max(1, (int) Math.ceil(step / .2));
            boolean allowed = true;
            for (int i = 0; i < samples; i++) {
				Location previous = location.clone();
				Vector increment = direction.clone().multiply(step / samples);
				location.add(increment);
				if (!AirMovementRoute.loaded(location) || AirShield.blocksAttack(this, previous, location)
						|| !AirMovementRoute.clearGust(this, previous, increment, .01)
						|| ContactFields.intercept(this, location, elementAt(location), direction)
						|| !checkLocation(location.getBlock(), direction) || isRemoved()) {
                    allowed = false;
                    break;
                }
				if (TeamContact.sample(this, location)) {
					remove();
					return;
				}
				if (isRemoved()) return;
            }
            if (!allowed) {
                this.streams.remove(direction);
                continue;
            }
            if (!this.streams.replace(direction, from, location)) continue;
            playAirbendingParticles(location, this.particles, .2F, .2F, 0);
            if (this.random.nextInt(4) == 0) playAirbendingSound(location);
            affectPeople(from, location, direction);
			if (isRemoved()) return;
        }
        if (this.streams.isEmpty()) this.remove();
    }

    @Override
    public void remove() {
        super.remove();
        if (this.streams != null) this.streams.clear();
    }

    public boolean checkLocation(Block block, Vector direction) {
        if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return false;
        if (isLava(block)) {
			if (touched.size() >= 128 || !touched.add(block)) return false;
			if (LavaFlow.isLavaFlowBlock(block)) LavaFlow.removeBlock(block);
			else if (block.getBlockData() instanceof Levelled level && AirMechanisms.mayBreak(this, block)) {
                AirMechanisms.harden(this, block);
            }
            return false;
        }
        if (!block.isPassable() || block.isLiquid() && block.getType() != Material.WATER) return false;
		if (touched.size() < 128 && scanned.size() < 128 && scanned.add(block)) {
			double extent = Math.clamp(radius, .05, 8);
			int span = (int) Math.ceil(extent);
			for (int dx = -span; dx <= span; dx++) for (int dy = -span; dy <= span; dy++) for (int dz = -span; dz <= span; dz++) {
				if (dx * dx + dy * dy + dz * dz > extent * extent) continue;
				Location at = block.getLocation().add(dx, dy, dz);
				if (!AirMovementRoute.loaded(at)) continue;
				Block nearby = at.getBlock();
				if (!FireAbility.isFire(nearby.getType()) || !touched.add(nearby)) continue;
				AirMechanisms.extinguish(this, nearby);
				if (isRemoved()) return false;
				if (touched.size() >= 128) return true;
			}
		}
		if (block.getType() != Material.WATER && isPlant(block.getType()) && touched.size() < 128
				&& touched.add(block) && AirMechanisms.mayHarvest(this, block)) {
			return !block.breakNaturally();
        }
        return true;
    }

    private void affectPeople(Location from, Location location, Vector direction) {
        final List<Entity> targets = ProjectileContact.between(this, from, location, ProjectileContact.radius(radius, .4)).stream()
                .filter(entity -> entity != this.player && !entity.isDead() && (entity instanceof LivingEntity
                        || entity instanceof org.bukkit.entity.Item || entity instanceof org.bukkit.entity.FallingBlock))
                .filter(entity -> !(entity instanceof LivingEntity living) || AirWallImpact.allowed(this, living))
                .filter(entity -> !GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()))
                .filter(entity -> !(entity instanceof Player target) || !Commands.invincible.contains(target.getName()))
                .filter(entity -> {
                    Vector path = entity.getBoundingBox().getCenter().subtract(location.toVector());
                    return path.lengthSquared() <= .000001 || AirMovementRoute.clear(this, location, path, .01);
                })
                .limit(128).toList();
        for (Entity target : targets) {
			if (isRemoved()) return;
            if (target instanceof LivingEntity living) {
                if (!this.affectedEntities.contains(target)) {
                    this.affectedEntities.add(target);
                    if (this.damage > 0) DamageHandler.damageEntity(target, this.damage, this);
					if (isRemoved()) return;
					if (AirWallImpact.allowed(this, living)) breakBreathbendingHold(target);
				}
				if (targets.size() < MAX_AFFECTABLE_ENTITIES && AirWallImpact.allowed(this, living)) push(target, direction);
            } else {
                push(target, direction);
            }
        }
    }

    private void push(Entity target, Vector direction) {
        Vector impulse = direction.clone().multiply(Math.clamp(pushFactor, 0, 8));
        if (impulse.lengthSquared() < 1e-10 || !(target instanceof LivingEntity) && impulse.lengthSquared() > 9) return;
        GeneralMethods.trySetVelocity(this, target, impulse, (affected, actual) -> {
            if (affected != target || isRemoved() || !target.isValid() || target.isDead() || target.hasMetadata("BendingImmunity")
                    || player.getWorld() != chargeWorld || target.getWorld() != chargeWorld
                    || !AirMovementRoute.permitsImpulse(this, target, actual)) return false;
            if (target instanceof LivingEntity living) return AirWallImpact.allowed(this, living);
			return AirMovementRoute.loose(this, target, actual);
        });
    }

    private void launch() {
		this.bPlayer.addCooldown("AirSwipe", this.cooldown);
		this.origin = GeneralMethods.getBendingEye(this.player);
		Vector forward = this.origin.getDirection().normalize();
        Vector right = new Vector(-forward.getZ(), 0, forward.getX());
        if (right.lengthSquared() < .00001) right.setX(1);
        right.normalize();
        int halfArc = Math.clamp(this.arc, 0, 90);
        for (double offset = -halfArc; offset <= halfArc && this.streams.size() < 64; offset += this.arcIncrement) {
            double angle = Math.toRadians(offset);
            Vector ray = forward.clone().multiply(Math.cos(angle)).add(right.clone().multiply(Math.sin(angle))).normalize();
            this.streams.put(ray, this.origin);
        }
    }

    @Override
	public void progress() {
		if (player.getWorld() != chargeWorld || !this.bPlayer.canBendIgnoreBindsCooldowns(this)
				|| charging && (getRunningTicks() > 1200 || !AirInput.retains(this, preparedSlots))) {
			this.remove();
			return;
		}

		if (this.player.isDead() || !this.player.isOnline()) {
			this.remove();
			return;
		}

		if (!this.charging) {
			if (this.streams.isEmpty()) {
				this.remove();
				return;
			}
			this.advanceSwipe();
		} else {
			if (!this.player.isSneaking() || !this.chargeWorld.equals(this.player.getWorld())) {
				this.remove();
			} else {
				long age = getRunningTicks();
				long duration = chargeTicks();
				ChargeParticles.gather(GeneralMethods.pointAhead(player, 1).subtract(0, .35, 0),
						age, duration, age >= duration, particles, at -> playAirbendingParticles(at, 1, .02, .02, .02));
			}
		}
	}

	@Override
	public String getName() {
		return "AirSwipe";
	}

	@Override
	public Location getLocation() {
		return this.streams.size() != 0 ? this.streams.values().iterator().next() : null;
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

	/** A collision only retires the contacted ray. Other parts of the arc keep travelling. */
	@Override
	public void handleCollision(Collision collision) {
		if (!collision.isRemovingFirst() || !isCollidable()) return;
		Location hit = collision.getLocationFirst();
		if (hit == null) return;
		for (var entry : streams.entrySet()) {
			Location head = entry.getValue();
			if (head.getWorld() == hit.getWorld() && head.distanceSquared(hit) < .000001) {
				streams.remove(entry.getKey(), head);
				break;
			}
		}
		if (streams.isEmpty()) super.handleCollision(collision);
	}

	@Override
	public boolean isCollidable() {
		return !charging && !isRemoved() && this.streams != null && !this.streams.isEmpty();
	}

	@Override
	public double getCollisionRadius() {
		return this.getRadius();
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final Location swipeLoc : this.streams.values()) {
			locations.add(swipeLoc);
		}
		return locations;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public boolean isCharging() {
		return this.charging;
	}

	public void setCharging(final boolean charging) {
		this.charging = charging;
	}

	public int getArc() {
		return this.arc;
	}

	public void setArc(final int arc) {
		this.arc = arc;
	}

	public int getParticles() {
		return this.particles;
	}

	public void setParticles(final int particles) {
		this.particles = particles;
	}

	public static int getMaxAffectableEntities() {
		return MAX_AFFECTABLE_ENTITIES;
	}

	public long getMaxChargeTime() {
		return this.maxChargeTime;
	}

	public void setMaxChargeTime(final long maxChargeTime) {
		this.maxChargeTime = maxChargeTime;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getPushFactor() {
		return this.pushFactor;
	}

	public void setPushFactor(final double pushFactor) {
		this.pushFactor = pushFactor;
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

	public double getMaxChargeFactor() {
		return this.maxChargeFactor;
	}

	public void setMaxChargeFactor(final double maxChargeFactor) {
		this.maxChargeFactor = maxChargeFactor;
	}

	public Map<Vector, Location> getElements() {
		return this.streams;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public int getArcIncrement() {
		return this.arcIncrement;
	}

	public void setArcIncrement(final int arcIncrement) {
		this.arcIncrement = arcIncrement;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return isCollidable() ? ElementalPart.AIR_SHOT : ElementalPart.NONE;
    }
}
