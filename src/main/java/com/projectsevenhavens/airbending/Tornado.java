package com.projectsevenhavens.airbending;

import com.projectsevenhavens.interaction.EffectTravel;
import org.bukkit.block.Block;
import java.util.Map;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.ability.AirAbility;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.interaction.ElementalPart;

public class Tornado extends AirAbility {

	private static final double CEILING_GAP = .1;

	@Attribute(Attribute.COOLDOWN)
	private final long cooldown;
	@Attribute(Attribute.DURATION)
	private final long duration;
	private int numberOfStreams;
	private int particleCount;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.HEIGHT)
	private double maxHeight;
	@Attribute(Attribute.KNOCKBACK)
	private double playerPushFactor;
	@Attribute(Attribute.RADIUS)
	private double radius;
	@Attribute(Attribute.RANGE)
	private double range;
	private double npcPushFactor;
	private double currentHeight;
	private double currentRadius;
	private Location origin;
	private EffectTravel.Flight gust;
	private boolean flightGranted;
	private int age;
	private final Map<Integer, Integer> angles;
	private int preparedSlots;
	private static final java.util.Set<String> WIND_TARGETS = java.util.Set.of("ARROW", "SPECTRAL_ARROW",
			"SNOWBALL", "EGG", "FIREBALL", "SMALL_FIREBALL", "WIND_CHARGE", "BREEZE_WIND_CHARGE", "TRIDENT");

	public Tornado(final Player player) {
		super(player);

		this.cooldown = getConfig().getLong("Abilities.Air.Tornado.Cooldown");
		this.duration = getConfig().getLong("Abilities.Air.Tornado.Duration");
		this.range = getConfig().getDouble("Abilities.Air.Tornado.Range");
		this.maxHeight = getConfig().getDouble("Abilities.Air.Tornado.Height");
		this.playerPushFactor = getConfig().getDouble("Abilities.Air.Tornado.PlayerPushFactor");
		this.radius = getConfig().getDouble("Abilities.Air.Tornado.Radius");
		this.npcPushFactor = getConfig().getDouble("Abilities.Air.Tornado.NpcPushFactor");
		this.speed = getConfig().getDouble("Abilities.Air.Tornado.Speed");
		this.numberOfStreams = 3;
		this.particleCount = 1;
		this.angles = new ConcurrentHashMap<>();
		for (int i = 0; i < this.numberOfStreams; i++) {
			this.angles.put(i, 120 * i);
		}
		if (bPlayer == null || hasAbility(player, Tornado.class) || getAbilities(Tornado.class).size() >= 256) return;
		this.origin = ground();
		if (this.origin == null || !this.bPlayer.canBend(this) || GeneralMethods.isRegionProtectedFromBuild(this, this.origin)) {
			return;
		}

		this.preparedSlots = AirInput.slots(this);
		this.start();
		if (!isStarted() || isRemoved()) return;
		gust = new EffectTravel.Flight(GeneralMethods.getBendingEye(player), 1.6);
	}

	public static void release(Player player) {
		Tornado tornado = getAbility(player, Tornado.class);
		if (tornado == null || tornado.isRemoved()) return;
		tornado.bPlayer.addCooldown(tornado);
		tornado.remove();
	}

	@Override
	public void progress() {
		if (!this.player.getWorld().equals(this.origin.getWorld()) || !AirInput.retains(this, preparedSlots)
				|| !canRead(player.getEyeLocation()) || this.player.getEyeLocation().getBlock().isLiquid()
				|| !this.player.isSneaking() || !this.bPlayer.canBendIgnoreBinds(this)) {
			this.bPlayer.addCooldown(this);
			this.remove();
			return;
		} else if (GeneralMethods.isRegionProtectedFromBuild(this, this.origin)) {
			this.remove();
			return;
		} else if (this.duration != 0) {
			if (getRunningTicks() * 50L >= this.duration) {
				this.bPlayer.addCooldown(this);
				this.remove();
				return;
			}
		}
		if (gust != null) {
			if (!gust.advance(this, origin.clone().add(0, .22, 0))) { remove(); return; }
			GustContact.cloud(gust.head(), 4, .12);
			if (!gust.arrived()) return;
			gust = null;
			this.flightHandler.createInstance(player, getName());
			flightGranted = true;
			player.setAllowFlight(true);
		}
		this.rotateTornado();
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		if (!isStarted()) { super.remove(); return; }
		if (flightGranted) flightHandler.removeInstance(this.player, this.getName());
		super.remove();
	}

	private Location ground() {
		final double reach = Math.clamp(this.range, 1, 64);
		final Location eye = GeneralMethods.getBendingEye(player);
		final Vector direction = eye.getDirection();
		final double reached = loadedRayLength(eye, direction, reach);
		if (reached == 0) return null;

		final var hit = eye.getWorld().rayTraceBlocks(eye, direction, reached,
				org.bukkit.FluidCollisionMode.ALWAYS, false);
		final Block direct = hit == null ? null : hit.getHitBlock();
		if (direct != null && isSupport(direct)
				&& direct.getLocation().add(.5, .5, .5).distanceSquared(player.getLocation()) <= reach * reach) {
			return direct.getLocation().add(.5, 1, .5);
		}

		final Location fallback = eye.clone().add(direction.clone().multiply(Math.min(24, reached)));
		final int depth = (int) Math.min(24, this.maxHeight) + 4;
		for (int offset = 0; offset <= depth; offset++) {
			if (!canRead(fallback)) break;
			final Block floor = fallback.getBlock();
			if (floor.isLiquid() || floor.getType() == Material.BARRIER) break;
			if (isSupport(floor)) {
				final Block airAbove = floor.getRelative(0, 1, 0);
				if (!airAbove.getType().isSolid() && !airAbove.isLiquid()) {
					return floor.getLocation().add(.5, 1, .5);
				}
			}
			fallback.subtract(0, 1, 0);
		}
		return null;
	}

	private static boolean isSupport(final Block floor) {
		return floor.getY() + 1 < floor.getWorld().getMaxHeight()
				&& floor.getType().isSolid() && floor.getType() != Material.BARRIER && !floor.isLiquid();
	}

	private static boolean canRead(final Location at) {
		final var world = at.getWorld();
		return at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private static double loadedRayLength(final Location from, final Vector direction, final double maximum) {
		if (!Double.isFinite(maximum) || maximum <= 0 || !canRead(from)) return 0;
		final var world = from.getWorld();
		final int minY = world.getMinHeight(), maxY = world.getMaxHeight();
		int lastX = from.getBlockX() >> 4;
		int lastZ = from.getBlockZ() >> 4;
		double reached = 0;
		while (reached < maximum) {
			final double probe = Math.min(maximum, reached + 1);
			final int y = Location.locToBlock(from.getY() + direction.getY() * probe);
			if (y < minY || y >= maxY) break;
			final int x = Location.locToBlock(from.getX() + direction.getX() * probe) >> 4;
			final int z = Location.locToBlock(from.getZ() + direction.getZ() * probe) >> 4;
			// A synchronous ray needs to verify each new chunk only on entry.
			if ((x != lastX || z != lastZ) && !world.isChunkLoaded(x, z)) break;
			if (x != lastX && z != lastZ
					&& (!world.isChunkLoaded(lastX, z) || !world.isChunkLoaded(x, lastZ))) break;
			lastX = x;
			lastZ = z;
			reached = probe;
		}
		return reached;
	}

	private boolean clear(Location from, Location to) {
		Vector delta = to.toVector().subtract(from.toVector());
		double distance = delta.length();
		if (!canRead(from) || !canRead(to) || !Double.isFinite(distance)) return false;
		if (distance < .001) return true;
		delta.normalize();
		return loadedRayLength(from, delta, distance) >= distance
				&& from.getWorld().rayTraceBlocks(from, delta, distance, org.bukkit.FluidCollisionMode.NEVER, true) == null;
	}

	/** Find the underside of the first shape crossing the vertical core, including partial blocks. */
	private double clearCoreHeight(double desired) {
		double bottom = origin.getY();
		double clearHeight = desired;
		Location sample = origin.clone();
		double x = origin.getX() - origin.getBlockX(), z = origin.getZ() - origin.getBlockZ();
		for (int y = origin.getBlockY(); y < bottom + clearHeight + CEILING_GAP; y++) {
			sample.setY(Math.max(bottom, y));
			if (!canRead(sample) || GeneralMethods.isRegionProtectedFromBuild(this, sample))
				return Math.max(0, y - bottom - CEILING_GAP);
			Block block = sample.getBlock();
			if (block.isPassable()) continue;
			for (BoundingBox box : block.getCollisionShape().getBoundingBoxes()) {
				if (x < box.getMinX() || x > box.getMaxX() || z < box.getMinZ() || z > box.getMaxZ()
						|| y + box.getMaxY() <= bottom) continue;
				clearHeight = Math.min(clearHeight, y + box.getMinY() - bottom - CEILING_GAP);
			}
		}
		return Math.max(0, clearHeight);
	}

	private void rotateTornado() {
		Location target = age == 0 ? origin : ground();
		if (target == null) {
			remove();
			return;
		}
		Vector step = target.toVector().subtract(origin.toVector());
		double limit = Math.max(0, Math.min(3, speed));
		if (step.length() > limit) step.normalize().multiply(limit);
		Location next = origin.clone().add(step);
		if (!canRead(next) || GeneralMethods.isRegionProtectedFromBuild(this, next)
                || !AirMovementRoute.clear(this, origin.clone().add(0, 1, 0), step, .1)) {
			remove();
			return;
		}
		origin = next;
		double maximum = Math.clamp(maxHeight, 3, 64);
        double scale = Math.min(1, ++age / 20.0);
        // Clip the existing silhouette. A blocked column has no reserve of growth or lift.
        double grownHeight = maximum * scale;
        currentHeight = clearCoreHeight(Math.min(grownHeight, currentHeight + maximum / 20.0));
        currentRadius = Math.clamp(radius, 0, 32) * scale;
        if (currentHeight <= 0 || isRemoved()) return;
        // Sample the core of the funnel, independently of particle density.
        for (double h = .3; h < currentHeight; h += 1) {
            Location at = origin.clone().add(0, h, 0);
            if (TeamContact.sample(this, at) || reactAt(at)) { remove(); return; }
        }
        if (age % 10 == 0 && getConfig().getBoolean("Properties.Air.PlaySound")) {
            origin.getWorld().playSound(origin, "minecraft:entity.breeze.wind_burst", .35F, .8F);
        }
        if (age % 2 == 0) {
            var particle = getAirbendingParticles();
            int amount = Math.clamp(particleCount, 1, 16);
            for (int i = 0; i < 60; i++) {
                double h = (i + .5) / 60 * grownHeight;
                if (h >= currentHeight) break;
                double theta = 1.1 * i + age * .3;
                double spread = .3 + currentRadius * h / Math.max(.1, grownHeight);
                Location point = origin.clone().add(spread * Math.cos(theta), h, spread * Math.sin(theta));
                if (AirMovementRoute.loaded(point) && point.getBlock().isPassable()
                        && !GeneralMethods.isRegionProtectedFromBuild(this, point)) {
                    playAirbendingParticles(particle, point, amount, .03, .03, .03, 0);
                }
            }
        }

        int considered = 0;
        Location center = origin.clone().add(0, currentHeight / 2, 0);
        double reach = Math.max(.5, currentRadius);
        for (Entity entity : origin.getWorld().getNearbyEntities(center, reach, currentHeight / 2 + 1, reach)) {
            if (++considered > 128) break;
            if (entity == player || !(entity instanceof LivingEntity || entity instanceof Projectile)
                    || entity instanceof Projectile projectile && (!WIND_TARGETS.contains(projectile.getType().name())
                    || !AirWallImpact.opposingProjectile(this, projectile))
                    || entity.isDead() || entity.isInsideVehicle()
                    || GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())
                    || entity instanceof LivingEntity living && !AirWallImpact.allowed(this, living)) continue;
            final Location contact = entity.getLocation();
            Vector offset = contact.clone().add(0, entity.getHeight() / 2, 0).toVector().subtract(origin.toVector());
            double y = offset.getY();
            double horizontal = Math.hypot(offset.getX(), offset.getZ());
            double funnel = Math.max(.5, currentRadius * (y + 1) / Math.max(1, grownHeight));
            if (y < -.5 || y > currentHeight || horizontal > funnel
                    || !clear(origin.clone().add(0, Math.max(.2, y), 0), origin.clone().add(offset))
                    || !AirMovementRoute.clear(this, origin.clone().add(0, Math.max(.2, y), 0),
                            offset.clone().subtract(new Vector(0, Math.max(.2, y), 0)), .1)) continue;

            double push = Math.clamp(entity instanceof Player ? playerPushFactor : npcPushFactor, 0, 4);
            final Vector velocity = spin(offset, push);
            if (canPushTarget(entity, velocity) && GeneralMethods.trySetVelocity(this, entity, velocity,
                    (affected, actual) -> affected == entity && contact.getWorld() == affected.getWorld()
                            && affected.getLocation().distanceSquared(contact) < .000001
                            && canPushTarget(affected, actual))) {
                entity.setFallDistance(0);
                breakBreathbendingHold(entity);
            }
		}

        final Vector own = player.getLocation().toVector().subtract(origin.toVector());
        if (own.getY() >= -.5 && own.getY() <= currentHeight
                && own.lengthSquared() < Math.pow(Math.max(1, currentRadius * .6), 2)) {
            moveCaster(new Vector(0, .45, 0));
        } else {
            final double y = own.getY() + player.getHeight() * .5;
            final double funnel = Math.max(.5, currentRadius * (y + 1) / Math.max(1, grownHeight));
            if (y >= -.5 && y <= currentHeight && Math.hypot(own.getX(), own.getZ()) <= funnel
                    && clear(origin.clone().add(0, Math.max(.2, y), 0), player.getLocation().add(0, player.getHeight() * .5, 0))) {
                moveCaster(spin(own, Math.clamp(playerPushFactor, 0, 4)));
            }
        }
	}

    private static Vector spin(final Vector offset, final double push) {
        final double horizontal = Math.hypot(offset.getX(), offset.getZ());
        final Vector tangent = horizontal > .00001
                ? new Vector(-offset.getZ() / horizontal, 0, offset.getX() / horizontal)
                : new Vector();
        final Vector inward = new Vector(-offset.getX(), 0, -offset.getZ());
        if (inward.lengthSquared() > .18 * .18) inward.normalize().multiply(.18);
        return tangent.multiply(.25 * push).add(inward).setY(.35 * push);
    }

    private boolean canPushTarget(final Entity target, final Vector velocity) {
        final double magnitude = velocity.length();
        if (target == player || isRemoved() || origin == null || !player.isOnline() || player.isDead()
                || !player.isSneaking() || !bPlayer.canBendIgnoreBinds(this) || !target.isValid() || target.isDead()
                || target.isInsideVehicle() || target.getWorld() != origin.getWorld()
                || player.getWorld() != origin.getWorld() || !Double.isFinite(magnitude) || magnitude < .00001) {
            return false;
        }
        if (target instanceof LivingEntity living && !AirWallImpact.allowed(this, living)) return false;
        if (target instanceof Projectile projectile && !AirWallImpact.opposingProjectile(this, projectile)) return false;
        return AirMovementRoute.permitsImpulse(this, target, velocity);
    }

    private void moveCaster(final Vector velocity) {
        if (canMoveCaster(player, velocity)
                && GeneralMethods.tryDirectMotion(this, player, velocity, this::canMoveCaster)) {
            player.setFallDistance(0);
        }
    }

    private boolean canMoveCaster(final Entity affected, final Vector velocity) {
        final double magnitude = velocity.length();
        if (affected != player || isRemoved() || origin == null || !player.isOnline() || player.isDead()
                || !player.isSneaking() || player.isInsideVehicle() || player.getWorld() != origin.getWorld()
                || !Double.isFinite(magnitude) || magnitude < .00001) return false;
        final var world = player.getWorld();
        final Location feet = player.getLocation();
        final Location eye = player.getEyeLocation();
        final int steps = Math.max(1, (int) Math.ceil(magnitude / .2));
        for (int step = 0; step <= steps; step++) {
            final Vector delta = velocity.clone().multiply(step / (double) steps);
            final Location footSample = feet.clone().add(delta);
            final Location eyeSample = eye.clone().add(delta);
            final BoundingBox eyeSpace = BoundingBox.of(eyeSample.toVector(), .24, .24, .24);
            if (footSample.getBlockY() < world.getMinHeight() || footSample.getBlockY() >= world.getMaxHeight()
                    || !world.isChunkLoaded(footSample.getBlockX() >> 4, footSample.getBlockZ() >> 4)
                    || Math.floor(eyeSpace.getMinY()) < world.getMinHeight()
                    || Math.floor(eyeSpace.getMaxY()) >= world.getMaxHeight()
                    || GeneralMethods.isRegionProtectedFromBuild(this, footSample)) return false;
            for (int x = (int) Math.floor(eyeSpace.getMinX()); x <= Math.floor(eyeSpace.getMaxX()); x++) {
                for (int z = (int) Math.floor(eyeSpace.getMinZ()); z <= Math.floor(eyeSpace.getMaxZ()); z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                    if (step == 0) continue;
                    for (int y = (int) Math.floor(eyeSpace.getMinY()); y <= Math.floor(eyeSpace.getMaxY()); y++) {
                        final Block block = world.getBlockAt(x, y, z);
                        if (!block.isPassable() && block.getBoundingBox().overlaps(eyeSpace)) return false;
                    }
                }
            }
            if (GeneralMethods.isRegionProtectedFromBuild(this, eyeSample)) return false;
        }
        return true;
    }

	@Override
	public String getName() {
		return "Tornado";
	}

	@Override
	public Location getLocation() {
		return this.player != null ? this.player.getLocation() : null;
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

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public int getNumberOfStreams() {
		return this.numberOfStreams;
	}

	public void setNumberOfStreams(final int numberOfStreams) {
		this.numberOfStreams = numberOfStreams;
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

	public double getMaxHeight() {
		return this.maxHeight;
	}

	public void setMaxHeight(final double maxHeight) {
		this.maxHeight = maxHeight;
	}

	public double getPlayerPushFactor() {
		return this.playerPushFactor;
	}

	public void setPlayerPushFactor(final double playerPushFactor) {
		this.playerPushFactor = playerPushFactor;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getNpcPushFactor() {
		return this.npcPushFactor;
	}

	public void setNpcPushFactor(final double npcPushFactor) {
		this.npcPushFactor = npcPushFactor;
	}

	public double getCurrentHeight() {
		return this.currentHeight;
	}

	public void setCurrentHeight(final double currentHeight) {
		this.currentHeight = currentHeight;
	}

	public double getCurrentRadius() {
		return this.currentRadius;
	}

	public void setCurrentRadius(final double currentRadius) {
		this.currentRadius = currentRadius;
	}

	public Map<Integer, Integer> getAngles() {
		return this.angles;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WIND;
    }
}
