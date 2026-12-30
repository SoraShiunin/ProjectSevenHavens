package com.projectsevenhavens.airbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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

		var gate326 = BloodGate.AirSweep_AirSweep_gate1.observe(this.bPlayer == null);
		if (gate326.probe == 2) gate326 = gate326.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate326.accept()) {
			return;
		}

		var decision225 = BloodGate.AirSweep_AirSweep_decision1.observe(this.bPlayer.isOnCooldown(this));
		if (decision225.probe == 2) decision225 = decision225.observe(BloodTuning.Quota_AirSweepCasts.admit(getAbilities(AirSweep.class).size()));
		if (decision225.accept()) {
			return;
		}

		this.damage = getConfig().getDouble("Abilities.Air.AirSweep.Damage");
		double[] limits = {getConfig().getDouble("Abilities.Air.AirSweep.Range"),
				getConfig().getDouble("Abilities.Air.AirSweep.Speed")};
		this.range = BloodRules.currents_sweep_limits(limits);
		this.speed = limits[1];
		this.knockback = getConfig().getDouble("Abilities.Air.AirSweep.Knockback");
		this.cooldown = getConfig().getLong("Abilities.Air.AirSweep.Cooldown");
		this.radius = getConfig().getDouble("Abilities.Air.AirSweep.Radius");

		this.start();
		var gate327 = BloodGate.AirSweep_AirSweep_gate2.observe(isStarted());
		if (gate327.probe == 2) gate327 = gate327.observe(isRemoved());
		if (gate327.accept()) {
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
			final double collisionDistanceSquared = BloodRules.vortexes_collision_radius(getCollisionRadius(), collision.getAbilitySecond().getCollisionRadius());
			// Remove all of the streams that are by this specific ourLocation.
			// Don't just do a single stream at a time or this algorithm becomes O(n^2) with Collision's detection algorithm.
			for (final BukkitRunnable task : this.getTasks()) {
				if (task instanceof FireComboStream) {
					final FireComboStream stream = (FireComboStream) task;
					boolean launched = hasLaunched(stream);
					if (!BloodRules.airstream_collision(launched,
							launched ? stream.getLocation().distanceSquared(collision.getLocationSecond()) : 0,
							collisionDistanceSquared)) {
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
		int launchTick = BloodRules.currents_sweep_phase(this.progressCounter, player.isDead(), player.isOnline());
		var gate328 = BloodGate.AirSweep_progress_gate1.observe(launchTick < 0);
		if (gate328.probe == 2) gate328 = gate328.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate328.probe == 3) gate328 = gate328.observe(this.origin != null);
		if (gate328.probe == 4) gate328 = gate328.observe(this.origin.getWorld() != player.getWorld());
		if (gate328.accept()) {
			this.remove();
			return;
		} else {
			var liveBranch44 = BloodGate.AirSweep_progress_branch1.observe(this.currentLoc != null);
			if (liveBranch44.probe == 2) liveBranch44 = liveBranch44.observe(GeneralMethods.isRegionProtectedFromBuild(this, this.currentLoc));
			if (liveBranch44.accept()) {
			this.remove();
			return;
		}
		}

		if (this.origin == null) {
			Vector gaze = GeneralMethods.getBendingEye(this.player).getDirection();
			double[] aim = new double[6];
			BloodRules.currents_anchor(gaze.getX(), gaze.getY(), gaze.getZ(), aim);
			this.direction = new Vector(aim[0], aim[1], aim[2]);
			this.origin = GeneralMethods.getMainHandLocation(player).add(aim[3], aim[4], aim[5]);
		}
		int phase = BloodRules.airstream_phase(progressCounter, launchTick, destination != null);
		if (phase == BloodRules.AIRSTREAM_OP_WAIT) return;
		if (phase == BloodRules.AIRSTREAM_OP_FAN) {
			Location pivot = GeneralMethods.getMainHandLocation(player);
			Vector gaze = GeneralMethods.getMainHandLocation(player).getDirection();
			double[] aim = new double[6];
			BloodRules.currents_anchor(gaze.getX(), gaze.getY(), gaze.getZ(), aim);
			this.destination = pivot.add(aim[3], aim[4], aim[5]);
			final Location hand = GeneralMethods.getMainHandLocation(player);
			final int[] schedule = new int[90];
			final double[] paths = new double[90];
			int scheduledAt = progressCounter;
			int count = BloodRules.vortexes_fan(scheduledAt, origin.getX(), origin.getY(), origin.getZ(),
					destination.getX(), destination.getY(), destination.getZ(), hand.getX(), hand.getY(), hand.getZ(),
					java.util.Objects.equals(hand.getWorld(), origin.getWorld()), schedule, paths);
			for (int i = 0; i < count; i++) {
				final Vector vec = new Vector(paths[i * 3], paths[i * 3 + 1], paths[i * 3 + 2]);

				final FireComboStream fs = new FireComboStream(this.player, this, vec, hand, this.range, this.speed);
				fs.setDensity(1);
				fs.setSpread(0F);
				fs.setUseNewParticles(true);
				fs.setParticle(Particle.CLOUD, null);
				fs.setCollides(false);
				int delay = schedule[i * 2];
				if (scheduledAt != progressCounter) {
					scheduledAt = progressCounter;
					BloodRules.vortexes_reschedule(scheduledAt, i, count, schedule);
				}
				launches.put(fs, new Launch(schedule[60 + i], schedule[i * 2 + 1]));
                fs.runTaskTimer(ProjectSevenHavens.plugin, delay, 1L);
				this.tasks.add(fs);
			}
		}
		this.manageAirVectors();
	}

	private boolean hasLaunched(FireComboStream stream) {
        Launch launch = launches.get(stream);
        var decision226 = BloodGate.AirSweep_hasLaunched_decision1.observe(launch != null);
        if (decision226.probe == 2) decision226 = decision226.observe(BloodRules.vortexes_launched(progressCounter, launch.tick(), stream.isCancelled()));
        return decision226.accept();
    }

    private boolean loaded(final Location at) {
        World world = at.getWorld();
        return world != null && world == this.player.getWorld() && world.getWorldBorder().isInside(at)
                && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean allowedPath(final Location from, final Vector motion, final boolean solids, final boolean shields) {
        if (!loaded(from) || !GeneralMethods.isFinite(motion)) return false;
        final int samples = BloodRules.currents_samples(motion.lengthSquared(), 1);
        if (samples < 0) return false;
        final double[] path = new double[4 + (samples + 1) * 3];
        final int end = BloodRules.vortexes_route(1, samples, 0, motion.getX(), motion.getY(), motion.getZ(), path);
        final Location at = from.clone();
        int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
        for (int i = 4; i < end; i += 3) {
            at.setX(from.getX() + path[i]);
            at.setY(from.getY() + path[i+1]);
            at.setZ(from.getZ() + path[i+2]);
            if (!loaded(at)) return false;
            int x = at.getBlockX(), y = at.getBlockY(), z = at.getBlockZ();
            var gate329 = BloodGate.AirSweep_allowedPath_gate1.observe(x != lastX);
            if (gate329.probe == 2) gate329 = gate329.observe(y != lastY);
            if (gate329.probe == 3) gate329 = gate329.observe(z != lastZ);
            if (gate329.accept()) {
                if (GeneralMethods.isRegionProtectedFromBuild(this, at)) return false;
                lastX = x;
                lastY = y;
                lastZ = z;
            }
        }
        var gate330 = BloodGate.AirSweep_allowedPath_gate2.observe(shields);
        if (gate330.probe == 2) gate330 = gate330.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, from, at));
        if (gate330.probe == 3) gate330 = gate330.observe(com.projectsevenhavens.firebending.FireShield.isWithinShield(at, this.player));
        if (gate330.accept()) return false;
        var decision227 = BloodGate.AirSweep_allowedPath_decision1.observe(solids);
        if (decision227.probe == 2) decision227 = decision227.observe(path[0] < .001);
        if (decision227.probe == 3) decision227 = decision227.observe(from.getWorld().rayTraceBlocks(from, new Vector(path[1], path[2], path[3]), path[0], FluidCollisionMode.NEVER, true) == null);
        return decision227.accept();
    }

    /** The compatibility stream delegates AirSweep-only contact before touching the world. */
    public boolean canAdvanceStream(final Location from, final Vector motion) {
        var policy = BloodGate.AirSweep_canAdvanceStream;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> this.isRemoved();
                case 2 -> loaded(from.clone().add(0, 1, 0));
                case 3 -> com.projectsevenhavens.airbending.AirMovementRoute.clearGust(this, from, motion, .05);
                case 4 -> com.projectsevenhavens.airbending.AirShield.blocksAttack(this, from, from.clone().add(motion));
                case 5 -> com.projectsevenhavens.firebending.FireShield.isWithinShield(from.clone().add(motion), player);
                case 6 -> reactAlong(from, motion);
                case 7 -> meetsSpout(from, motion);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean meetsSpout(Location from, Vector motion) {
        if (TeamLinks.partner(player.getUniqueId()) == null) return false;
        double[] travel = {motion.getX(), motion.getY(), motion.getZ()};
        int samples = BloodRules.currents_trace(true, false, travel);
        Vector step = new Vector(travel[0], travel[1], travel[2]);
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
        double[] travel = new double[3];
        double[] path = new double[8 * 3];
        int end = BloodRules.airstream_clouds(from.getX(), from.getY(), from.getZ(),
                to.getX(), to.getY(), to.getZ(), endpoint, travel, path);
        if (end == 0) return;
        Location point = from.clone();
        for (int i = 0; i < end; i += 3) {
            point.setX(path[i]);
            point.setY(path[i+1]);
            point.setZ(path[i+2]);
            to.getWorld().spawnParticle(Particle.CLOUD, point, 1, 0, 0, 0, 0);
        }
    }

    public void manageAirVectors() {
        this.tasks.removeIf(task -> {
            FireComboStream stream = (FireComboStream) task;
            boolean cancelled = stream.isCancelled();
            var decision228 = BloodGate.AirSweep_manageAirVectors_decision1.observe(cancelled);
            if (decision228.probe == 2) decision228 = decision228.observe(hasLaunched(stream));
            boolean launched = decision228.accept();
            var decision229 = BloodGate.AirSweep_manageAirVectors_decision2.observe(launched);
            if (decision229.probe == 2) decision229 = decision229.observe(Bukkit.getScheduler().isQueued(stream.getTaskId()));
            boolean queued = decision229.accept();
            int action = BloodRules.vortexes_task(cancelled, launched, queued);
            if (action == 0) return false;
            if (action == 2) stream.cancel();
            launches.remove(stream);
            return true;
        });
        if (this.tasks.isEmpty()) {
            remove();
            return;
        }

        for (BukkitRunnable task : this.tasks) {
            FireComboStream stream = (FireComboStream) task;
            Launch launch = launches.get(stream);
            var decision230 = BloodGate.AirSweep_manageAirVectors_decision3.observe(launch == null);
            if (decision230.probe == 2) decision230 = decision230.observe(BloodRules.currents_sweep_contact(progressCounter, launch.tick(), launch.index(), stream.isCancelled()));
            if (decision230.accept()) continue;
            Location at = stream.getLocation();
            var gate331 = BloodGate.AirSweep_manageAirVectors_gate1.observe(loaded(at));
            if (gate331.probe == 2) gate331 = gate331.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
            if (gate331.accept()) {
                stream.remove();
                continue;
            }
            Location from = stream.getPreviousLocation();
            traceGust(from, at, stream.isSweepEndpoint());
            double[] query = new double[1];
            int budget = BloodRules.airstream_sweep(radius, query);
            int checked = 0;
            for (Entity entity : ProjectileContact.between(this, from, at, query[0])) {
                if (++checked > budget) break;
                if (!(entity instanceof LivingEntity living)) continue;
                var liveBranch45 = BloodGate.AirSweep_manageAirVectors_branch1.observe(living == player);
                if (liveBranch45.probe == 2) liveBranch45 = liveBranch45.observe(living.isValid());
                if (liveBranch45.probe == 3) liveBranch45 = liveBranch45.observe(living.hasMetadata("BendingImmunity"));
                if (liveBranch45.probe == 4) liveBranch45 = liveBranch45.observe(AirWallImpact.allowed(this, living));
                if (liveBranch45.accept()) continue;
                GameMode mode = living instanceof Player other ? other.getGameMode() : null;
                boolean creative = mode == GameMode.CREATIVE, spectator = mode == GameMode.SPECTATOR;
                Location center = creative || spectator ? null : living.getBoundingBox().getCenter().toLocation(living.getWorld());
                double[] offset = new double[3];
                if (!BloodRules.airstream_contact(creative, spectator, at.getX(), at.getY(), at.getZ(),
                        center == null ? 0 : center.getX(), center == null ? 0 : center.getY(),
                        center == null ? 0 : center.getZ(), offset)) continue;
                Vector contact = new Vector(offset[0], offset[1], offset[2]);
                var gate332 = BloodGate.AirSweep_manageAirVectors_gate2.observe(center.getWorld() != at.getWorld());
                if (gate332.probe == 2) gate332 = gate332.observe(allowedPath(at, contact, true, true));
                if (gate332.accept()) continue;
                double[] blow = new double[3];
                if (knockback > 0) {
                    Vector heading = stream.getDirection();
                    blow[0] = heading.getX();
                    blow[1] = heading.getY();
                    blow[2] = heading.getZ();
                }
                if (BloodRules.airstream_sweep_impulse(knockback, blow)) {
                    Vector force = new Vector(blow[0], blow[1], blow[2]);
                    if (allowedPath(living.getLocation(), force, false, false)) {
                        if (GeneralMethods.trySetVelocity(this, living, force, (affected, actual) ->
                                affected == living && !isRemoved() && living.isValid() && !living.hasMetadata("BendingImmunity")
                                        && AirWallImpact.allowed(this, living) && BloodRules.vortexes_force(actual.lengthSquared(),
                                                living.getBoundingBox().getCenter().distanceSquared(center.toVector()))
                                        && com.projectsevenhavens.airbending.AirMovementRoute.permitsImpulse(this, living, actual))) {
                            AirWallImpact.track(this, living, living.getVelocity(), 0);
                            living.setFallDistance(0);
                        }
                    }
                }
                if (isRemoved()) return;
                if (!AirWallImpact.allowed(this, living)) continue;
                int hit = BloodRules.currents_sweep_hit(living.getBoundingBox().getCenter().distanceSquared(center.toVector()),
                        affectedEntities.size(), damage);
                var gate333 = BloodGate.AirSweep_manageAirVectors_gate3.observe(hit != 0);
                if (gate333.probe == 2) gate333 = gate333.observe(affectedEntities.contains(living));
                if (gate333.accept()) {
                    affectedEntities.add(living);
                    if (hit == 2) DamageHandler.damageEntity(living, damage, this);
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
		return com.projectsevenhavens.util.BloodCatalog.AirSweep.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirSweep.isHarmlessAbility;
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
