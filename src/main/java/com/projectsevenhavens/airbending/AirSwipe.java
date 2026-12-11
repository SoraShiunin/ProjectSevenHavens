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
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

public class AirSwipe extends AirAbility {

	// Limiting the entities reduces the risk of crashing.
	private static final int MAX_AFFECTABLE_ENTITIES = 10;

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
		this.speed = getConfig().getDouble("Abilities.Air.AirSwipe.Speed") * (ProjectSevenHavens.time_step / 1000.0);
		this.range = getConfig().getDouble("Abilities.Air.AirSwipe.Range");
		this.radius = getConfig().getDouble("Abilities.Air.AirSwipe.Radius");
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
		if (!charging && isStarted()) this.launch();
	}

	private long chargeTicks() {
		return Math.max(1L, Math.round(this.maxChargeTime / 50.0));
	}

	private void finishCharge() {
		if (!this.player.isSneaking() || !this.chargeWorld.equals(this.player.getWorld())
				|| !this.bPlayer.canBend(this) || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
			this.remove();
			return;
		}
		double fraction = Math.clamp(this.getRunningTicks() / (double)this.chargeTicks(), 0, 1);
		double factor = Math.max(1, this.maxChargeFactor * fraction);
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
			for (final Vector vec : aswipe.streams.keySet()) {
				final Location vectorLoc = aswipe.streams.get(vec);
				if (vectorLoc != null && vectorLoc.getWorld().equals(loc.getWorld())) {
					if (vectorLoc.distanceSquared(loc) <= radius * radius) {
						aswipe.remove();
						removed = true;
					}
				}
			}
		}
		return removed;
	}

	private void advanceSwipe() {
        this.affectedEntities.clear();
        for (final var entry : this.streams.entrySet()) {
            final Vector direction = entry.getKey();
            Location location = entry.getValue().clone();
            double step = Math.min(Math.max(0, this.range - location.distance(this.origin)), Math.clamp(this.speed, .05, 8));
            if (step <= 0) {
                this.streams.remove(direction);
                continue;
            }
            int samples = Math.max(1, (int) Math.ceil(step / .2));
            boolean allowed = true;
            for (int i = 0; i < samples; i++) {
                location.add(direction.clone().multiply(step / samples));
                if (AirShield.blocksAttack(this, location) || !checkLocation(location.getBlock(), direction)) {
                    allowed = false;
                    break;
                }
            }
            if (!allowed) {
                this.streams.remove(direction);
                continue;
            }
            this.streams.put(direction, location);
            playAirbendingParticles(location, this.particles, .2F, .2F, 0);
            if (this.random.nextInt(4) == 0) playAirbendingSound(location);
            affectPeople(location, direction);
        }
        if (this.streams.isEmpty()) this.remove();
    }

    public boolean checkLocation(Block block, Vector direction) {
        if (GeneralMethods.checkDiagonalWall(block.getLocation(), direction)
                || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return false;
        if (isLava(block)) {
            if (LavaFlow.isLavaFlowBlock(block)) LavaFlow.removeBlock(block);
            else if (!TempBlock.isTempBlock(block) && block.getBlockData() instanceof Levelled level) {
                new TempBlock(block, level.getLevel() == 0 ? Material.OBSIDIAN : Material.COBBLESTONE)
                        .setRevertTime(4000);
            }
            return false;
        }
        if (!block.isPassable() || block.isLiquid()) return false;
        for (Block nearby : GeneralMethods.getBlocksAroundPoint(block.getLocation(), this.radius)) {
            if (FireAbility.isFire(nearby.getType())
                    && !GeneralMethods.isRegionProtectedFromBuild(this, nearby.getLocation())) nearby.setType(Material.AIR);
        }
        if (isPlant(block.getType())) {
            block.breakNaturally();
            return false;
        }
        return true;
    }

    private void affectPeople(Location location, Vector direction) {
        final List<Entity> targets = GeneralMethods.getEntitiesAroundPoint(location, this.radius).stream()
                .filter(entity -> entity != this.player && !entity.isDead())
                .filter(entity -> !(entity instanceof LivingEntity living) || AirWallImpact.allowed(this, living))
                .filter(entity -> !GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()))
                .filter(entity -> !(entity instanceof Player target) || !Commands.invincible.contains(target.getName()))
                .filter(entity -> {
                    Vector path = entity.getBoundingBox().getCenter().subtract(location.toVector());
                    return path.lengthSquared() <= .000001 || location.getWorld().rayTraceBlocks(location, path,
                            path.length(), org.bukkit.FluidCollisionMode.NEVER, true) == null;
                })
                .limit(128).toList();
        for (Entity target : targets) {
            if (target instanceof LivingEntity) {
                if (targets.size() < MAX_AFFECTABLE_ENTITIES) {
                    GeneralMethods.setVelocity(this, target, direction.clone().multiply(Math.min(8, this.pushFactor)));
                }
                if (!this.affectedEntities.contains(target)) {
                    this.affectedEntities.add(target);
                    if (this.damage > 0) DamageHandler.damageEntity(target, this.damage, this);
                    breakBreathbendingHold(target);
                }
            } else {
                GeneralMethods.setVelocity(this, target, direction.clone().multiply(Math.min(8, this.pushFactor)));
            }
        }
    }

    private void launch() {
		this.bPlayer.addCooldown("AirSwipe", this.cooldown);
		this.origin = this.player.getEyeLocation();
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
		if (!this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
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
			} else if (this.getRunningTicks() >= this.chargeTicks()) {
				playAirbendingParticles(this.player.getEyeLocation(), this.particles);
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

	@Override
	public boolean isCollidable() {
		return this.origin != null;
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

}
