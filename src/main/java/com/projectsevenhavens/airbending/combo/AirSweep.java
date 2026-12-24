package com.projectsevenhavens.airbending.combo;

import java.util.ArrayList;
import java.util.List;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.airbending.AirWallImpact;
import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.firebending.combo.FireComboStream;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;

public class AirSweep extends AirAbility implements ComboAbility {

	private int progressCounter;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	private Location origin;
	private Location currentLoc;
	private Location destination;
	private Vector direction;
	private ArrayList<Entity> affectedEntities;
	private ArrayList<BukkitRunnable> tasks;
	private double radius;
    private record Launch(int tick, int index) {}
    private final java.util.Map<FireComboStream, Launch> launches = new java.util.IdentityHashMap<>();

	public AirSweep(final Player player) {
		super(player);

		this.affectedEntities = new ArrayList<>();
		this.tasks = new ArrayList<>();

		if (this.bPlayer == null || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			return;
		}

		if (this.bPlayer.isOnCooldown(this) || getAbilities(AirSweep.class).size() >= 256) {
			return;
		}

		this.damage = getConfig().getDouble("Abilities.Air.AirSweep.Damage");
		this.range = Math.clamp(getConfig().getDouble("Abilities.Air.AirSweep.Range"), 0, 128);
		this.speed = Math.clamp(getConfig().getDouble("Abilities.Air.AirSweep.Speed"), 0, 8);
		this.knockback = getConfig().getDouble("Abilities.Air.AirSweep.Knockback");
		this.cooldown = getConfig().getLong("Abilities.Air.AirSweep.Cooldown");
		this.radius = getConfig().getDouble("Abilities.Air.AirSweep.Radius");

		this.start();
		if (isStarted() && !isRemoved()) {
			com.projectsevenhavens.airbending.AirBurst.discardCharge(player);
			this.bPlayer.addCooldown(this);
		}
	}

	@Override
	public String getName() {
		return "AirSweep";
	}

	@Override
	public boolean isCollidable() {
		return !isRemoved();
	}

	@Override
	public void handleCollision(final Collision collision) {
		if (collision.isRemovingFirst()) {
			final ArrayList<BukkitRunnable> newTasks = new ArrayList<>();
			final double collisionDistanceSquared = Math.pow(this.getCollisionRadius() + collision.getAbilitySecond().getCollisionRadius(), 2);
			// Remove all of the streams that are by this specific ourLocation.
			// Don't just do a single stream at a time or this algorithm becomes O(n^2) with Collision's detection algorithm.
			for (final BukkitRunnable task : this.getTasks()) {
				if (task instanceof FireComboStream) {
					final FireComboStream stream = (FireComboStream) task;
                    if (!hasLaunched(stream)) { newTasks.add(stream); continue; }
					if (stream.getLocation().distanceSquared(collision.getLocationSecond()) > collisionDistanceSquared) {
						newTasks.add(stream);
					} else {
						stream.remove();
                        launches.remove(stream);
					}
				} else {
					newTasks.add(task);
				}
			}
			this.setTasks(newTasks);
		}
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final BukkitRunnable task : this.getTasks()) {
			if (task instanceof FireComboStream) {
				final FireComboStream stream = (FireComboStream) task;
				if (hasLaunched(stream)) locations.add(stream.getLocation());
			}
		}
		return locations;
	}

	@Override
	public void progress() {
		this.progressCounter++;
		if (this.progressCounter > 800 || this.player.isDead() || !this.player.isOnline() || !this.bPlayer.canBendIgnoreBindsCooldowns(this)
				|| this.origin != null && this.origin.getWorld() != player.getWorld()) {
			this.remove();
			return;
		} else if (this.currentLoc != null && GeneralMethods.isRegionProtectedFromBuild(this, this.currentLoc)) {
			this.remove();
			return;
		}

		if (this.origin == null) {
			this.direction = GeneralMethods.getBendingEye(this.player).getDirection().normalize();
			this.origin = GeneralMethods.getMainHandLocation(player).add(this.direction.clone().multiply(10));
		}
		if (this.progressCounter < 8) {
			return;
		}
		if (this.destination == null) {
			this.destination = GeneralMethods.getMainHandLocation(player).add(GeneralMethods.getMainHandLocation(player).getDirection().normalize().multiply(10));
			final Vector origToDest = GeneralMethods.getDirection(this.origin, this.destination);
			final Location hand = GeneralMethods.getMainHandLocation(player);
			for (double i = 0; i < 30; i++) {
				final Location endLoc = this.origin.clone().add(origToDest.clone().multiply(i / 30));
				if (GeneralMethods.locationEqualsIgnoreDirection(hand, endLoc)) {
					continue;
				}
				final Vector vec = GeneralMethods.getDirection(hand, endLoc);

				final FireComboStream fs = new FireComboStream(this.player, this, vec, hand, this.range, this.speed);
				fs.setDensity(1);
				fs.setSpread(0F);
				fs.setUseNewParticles(true);
				fs.setParticle(Particle.CLOUD, null);
				fs.setCollides(false);
				int delay = (int) (i / 2.5);
                launches.put(fs, new Launch(progressCounter + delay + 1, (int) i));
                fs.runTaskTimer(ProjectSevenHavens.plugin, delay, 1L);
				this.tasks.add(fs);
			}
		}
		this.manageAirVectors();
	}

	private boolean hasLaunched(FireComboStream stream) {
        Launch launch = launches.get(stream);
        return launch != null && progressCounter >= launch.tick() && !stream.isCancelled();
    }

    private boolean loaded(final Location at) {
        World world = at.getWorld();
        return world != null && world == this.player.getWorld() && world.getWorldBorder().isInside(at)
                && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean allowedPath(final Location from, final Vector motion, final boolean solids, final boolean shields) {
        if (!loaded(from) || !GeneralMethods.isFinite(motion)) return false;
        final double distance = motion.length();
        if (distance > 128) return false;
        final int samples = Math.max(1, (int) Math.ceil(distance / .2));
        final Location at = from.clone();
        int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
        for (int i = 0; i <= samples; i++) {
            double fraction = (double) i / samples;
            at.setX(from.getX() + motion.getX() * fraction);
            at.setY(from.getY() + motion.getY() * fraction);
            at.setZ(from.getZ() + motion.getZ() * fraction);
            if (!loaded(at)) return false;
            int x = at.getBlockX(), y = at.getBlockY(), z = at.getBlockZ();
            if (x != lastX || y != lastY || z != lastZ) {
                if (GeneralMethods.isRegionProtectedFromBuild(this, at)) return false;
                lastX = x;
                lastY = y;
                lastZ = z;
            }
        }
        if (shields && (com.projectsevenhavens.airbending.AirShield.blocksAttack(this, from, at)
                || com.projectsevenhavens.firebending.FireShield.isWithinShield(at, this.player))) return false;
        return !solids || distance < .001 || from.getWorld().rayTraceBlocks(from, motion.clone().normalize(), distance,
                FluidCollisionMode.NEVER, true) == null;
    }

    /** The compatibility stream delegates AirSweep-only contact before touching the world. */
    public boolean canAdvanceStream(final Location from, final Vector motion) {
        return !this.isRemoved() && loaded(from.clone().add(0, 1, 0))
                && com.projectsevenhavens.airbending.AirMovementRoute.clearGust(this, from, motion, .05)
                && !com.projectsevenhavens.airbending.AirShield.blocksAttack(this, from, from.clone().add(motion))
                && !com.projectsevenhavens.firebending.FireShield.isWithinShield(from.clone().add(motion), player)
                && !reactAlong(from, motion) && !meetsSpout(from, motion);
    }

    private boolean meetsSpout(Location from, Vector motion) {
        if (TeamLinks.partner(player.getUniqueId()) == null) return false;
        int samples = Math.max(1, (int) Math.ceil(motion.length() * 2));
        Vector step = motion.clone().multiply(1.0 / samples);
        Location point = from.clone();
        for (int i = 0; i < samples; i++) {
            if (TeamContact.sample(this, point.add(step))) {
                remove();
                return true;
            }
        }
        return false;
    }

    /** Draw the same cleared span that can hit, even when a gust crosses several cells in one tick. */
    private static void traceGust(Location from, Location to, boolean endpoint) {
        Vector step = to.toVector().subtract(from.toVector());
        if (step.lengthSquared() <= 1 && !endpoint) return;
        int samples = Math.min(8, (int) Math.ceil(step.length()));
        step.multiply(1.0 / samples);
        Location point = from.clone();
        for (int i = 0; i < samples; i++) {
            to.getWorld().spawnParticle(Particle.CLOUD, point.add(step), 1, 0, 0, 0, 0);
        }
    }

    public void manageAirVectors() {
        this.tasks.removeIf(task -> {
            FireComboStream stream = (FireComboStream) task;
            if (!stream.isCancelled()) {
                // Scheduler cancellation bypasses FireComboStream's own flag. Never
                // replay the last segment of a stopped stream on every parent tick.
                if (!hasLaunched(stream) || Bukkit.getScheduler().isQueued(stream.getTaskId())) return false;
                stream.cancel();
            }
            launches.remove(stream);
            return true;
        });
        if (this.tasks.isEmpty()) {
            remove();
            return;
        }

        for (BukkitRunnable task : this.tasks) {
            FireComboStream stream = (FireComboStream) task;
            if (!hasLaunched(stream) || launches.get(stream).index() % 3 != 0) continue;
            Location at = stream.getLocation();
            if (!loaded(at) || GeneralMethods.isRegionProtectedFromBuild(this, at)) {
                stream.remove();
                continue;
            }
            Location from = stream.getPreviousLocation();
            traceGust(from, at, stream.isSweepEndpoint());
            double reach = ProjectileContact.radius(Math.clamp(radius, .05, 4), .5);
            int checked = 0;
            for (Entity entity : ProjectileContact.between(this, from, at, reach)) {
                if (++checked > 128) break;
                if (!(entity instanceof LivingEntity living) || living == player || !living.isValid()
                        || living.hasMetadata("BendingImmunity") || !AirWallImpact.allowed(this, living)
                        || (living instanceof Player other
                            && (other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR))) continue;
                Location center = living.getBoundingBox().getCenter().toLocation(living.getWorld());
                Vector contact = center.toVector().subtract(at.toVector());
                if (center.getWorld() != at.getWorld() || !allowedPath(at, contact, true, true)) continue;
                if (knockback > 0) {
                    Vector force = stream.getDirection().clone().normalize().multiply(Math.clamp(knockback, 0, 32));
                    if (allowedPath(living.getLocation(), force, false, false)) {
                        if (GeneralMethods.trySetVelocity(this, living, force, (affected, actual) ->
                                affected == living && !isRemoved() && living.isValid() && !living.hasMetadata("BendingImmunity")
                                        && AirWallImpact.allowed(this, living) && actual.lengthSquared() > .000001
                                        && living.getBoundingBox().getCenter().distanceSquared(center.toVector()) < .000001
                                        && com.projectsevenhavens.airbending.AirMovementRoute.permitsImpulse(this, living, actual))) {
                            AirWallImpact.track(this, living, living.getVelocity(), 0);
                            living.setFallDistance(0);
                        }
                    }
                }
                if (isRemoved()) return;
                if (!AirWallImpact.allowed(this, living) || living.getBoundingBox().getCenter().distanceSquared(center.toVector()) > .000001) continue;
                if (affectedEntities.size() < 128 && !affectedEntities.contains(living)) {
                    affectedEntities.add(living);
                    if (damage > 0) DamageHandler.damageEntity(living, damage, this);
                    if (isRemoved()) return;
                }
            }
        }
    }

    @Override
	public void remove() {
        if (isRemoved()) return;
        launches.clear();
		for (final BukkitRunnable task : this.tasks) {
			task.cancel();
		}
        this.tasks.clear();
		super.remove();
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
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public Location getLocation() {
		return this.origin;
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new AirSweep(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Air.AirSweep.Combination"));
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Location getCurrentLoc() {
		return this.currentLoc;
	}

	public void setCurrentLoc(final Location currentLoc) {
		this.currentLoc = currentLoc;
	}

	public Location getDestination() {
		return this.destination;
	}

	public void setDestination(final Location destination) {
		this.destination = destination;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public int getProgressCounter() {
		return this.progressCounter;
	}

	public void setProgressCounter(final int progressCounter) {
		this.progressCounter = progressCounter;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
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

	public double getKnockback() {
		return this.knockback;
	}

	public void setKnockback(final double knockback) {
		this.knockback = knockback;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public ArrayList<BukkitRunnable> getTasks() {
		return this.tasks;
	}

	public void setTasks(final ArrayList<BukkitRunnable> tasks) {
		this.tasks = tasks;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.AIR_SHOT;
    }
}
