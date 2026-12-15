package com.projectsevenhavens.airbending.combo;

import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirMovementRoute;

import java.util.ArrayList;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.ProjectileContact;

public class AirStream extends AirAbility implements ComboAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private long time;
	private long firstCapture = -1;
	private boolean closed;
	private static final double RING_RADIUS = .5;
	private double captureRadius;
	private record Ring(Location center, Vector side, Vector up, long born) {}
	private final java.util.Deque<Ring> rings = new java.util.ArrayDeque<>();
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute("EntityCarry" + Attribute.HEIGHT)
	private double airStreamMaxEntityHeight;
	@Attribute("EntityCarry" + Attribute.DURATION)
	private double airStreamEntityCarryDuration;
	private Location origin;
	private Location currentLoc;
	private Location destination;
	private Vector direction;
	private ArrayList<Entity> affectedEntities;
	private ArrayList<BukkitRunnable> tasks;

	public AirStream(final Player player) {
		super(player);

		this.affectedEntities = new ArrayList<>();
		this.tasks = new ArrayList<>();

		if (bPlayer == null || !player.isSneaking() || hasAbility(player, AirStream.class)
				|| getAbilities(AirStream.class).size() >= 128 || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
			return;
		}

		if (this.bPlayer.isOnCooldown(this)) {
			return;
		}

		this.range = getConfig().getDouble("Abilities.Air.AirStream.Range");
		this.speed = getConfig().getDouble("Abilities.Air.AirStream.Speed");
		this.cooldown = getConfig().getLong("Abilities.Air.AirStream.Cooldown");
		this.airStreamMaxEntityHeight = getConfig().getDouble("Abilities.Air.AirStream.EntityCarry.Height");
		this.airStreamEntityCarryDuration = getConfig().getLong("Abilities.Air.AirStream.EntityCarry.Duration");

		captureRadius = Math.clamp(getConfig().getDouble("Abilities.Air.AirStream.CaptureRadius", 2.8), 0, 4);
		origin = player.getEyeLocation();
		currentLoc = origin.clone();
		if (!allowedCarryPoint(origin)) return;
		this.start();
		if (isStarted() && !isRemoved()) {
			AirShield.release(player);
			if (!isRemoved()) this.bPlayer.addCooldown(this);
		}
	}

	@Override
	public String getName() {
		return "AirStream";
	}

	@Override
	public boolean isCollidable() {
		return true;
	}

	@Override
	public void progress() {
		long age = getRunningTicks();
		double reach = Math.clamp(range, 0, 128);
		double stride = Math.clamp(speed, 0, 4);
		if (closed || age > 1200 || !validChannel() || !(reach > 0) || !(stride > 0)
				|| !allowedCarryPoint(currentLoc) || firstCapture >= 0 && (age - firstCapture) * 50L >= airStreamEntityCarryDuration) {
			remove();
			return;
		}

		destination = aimedDestination(reach);
		direction = destination.toVector().subtract(currentLoc.toVector());
		if (direction.lengthSquared() < 1e-12) {
			remove();
			return;
		}
		Vector step = direction.normalize().clone().multiply(stride);
		Location next = currentLoc.clone().add(step);
		if (next.distanceSquared(player.getLocation()) > reach * reach
				|| next.getY() - origin.getY() > Math.min(64, airStreamMaxEntityHeight)
				|| !allowedCarryPoint(next) || !AirMovementRoute.clear(this, currentLoc, step, .05)
				|| AirShield.blocksAttack(this, currentLoc, next)) {
			remove();
			return;
		}
		if (reactAlong(currentLoc, step)) { remove(); return; }
		Location from = currentLoc;
		currentLoc = next;

		affectedEntities.removeIf(entity -> !canCarry(entity));
		for (Entity entity : ProjectileContact.between(this, from, currentLoc, ProjectileContact.radius(captureRadius, RING_RADIUS))) {
			if (affectedEntities.size() >= 64) break;
			if (canCarry(entity) && !affectedEntities.contains(entity)) {
				affectedEntities.add(entity);
				if (firstCapture < 0) {
					firstCapture = age;
					time = System.currentTimeMillis(); // Legacy API timestamp only.
				}
			}
		}
		for (final Entity body : java.util.List.copyOf(affectedEntities)) {
			if (!canCarry(body)) continue;
			final Vector force = GeneralMethods.getDirection(body.getLocation(), this.currentLoc);
			if (force.lengthSquared() <= 1e-10) continue;
			final Vector impulse = force.normalize().multiply(Math.clamp(this.speed, 0, 4));
			if (!allowedImpulse(body.getLocation(), impulse)) continue;
			final boolean applied = GeneralMethods.trySetVelocity(this, body, impulse, (target, motion) ->
					target == body && validChannel() && motion.lengthSquared() > 1e-10 && canCarry(body)
							&& AirMovementRoute.permitsImpulse(this, body, motion));
			if (isRemoved()) return;
			if (applied && body instanceof LivingEntity living && canCarry(living)) living.setFallDistance(0F);
		}
		if (!closed) mist(age);
	}

	private boolean validChannel() {
		return !closed && player.isOnline() && !player.isDead() && player.isSneaking()
				&& player.getWorld() == origin.getWorld() && currentLoc.getWorld() == origin.getWorld()
				&& bPlayer.canBendIgnoreBindsCooldowns(this);
	}

	private Location aimedDestination(double reach) {
		Location eye = GeneralMethods.getBendingEye(player);
		Vector aim = eye.getDirection();
		Location target = null;
		double nearest = reach * reach;
		for (Entity body : eye.getWorld().getNearbyEntities(eye, reach, reach, reach)) {
			if (!(body instanceof LivingEntity living) || living == player || !living.isValid() || living.isDead()
					|| living instanceof Player other && (other.getGameMode() == GameMode.SPECTATOR || !player.canSee(other))) continue;
			var bounds = living.getBoundingBox();
			Vector offset = bounds.getCenter().subtract(eye.toVector());
			double distance = offset.lengthSquared();
			if (distance > nearest) continue;
			double width = Math.max(.8, bounds.getWidthX() / 2);
			Vector projected = aim.clone().multiply(Math.clamp(offset.dot(aim), 0, reach));
			if (offset.distanceSquared(projected) > width * width || !AirMovementRoute.clear(this, eye, offset, .05)) continue;
			nearest = distance;
			target = living.getLocation();
		}
		if (target != null && currentLoc.distanceSquared(target) > 49) return target;
		for (double d = .5; d <= reach; d += .5) {
			Location at = eye.clone().add(aim.clone().multiply(d));
			if (!allowedCarryPoint(at) || at.getBlock().getType().isSolid() || at.getBlock().isLiquid()) return at;
		}
		return eye.add(aim.multiply(reach));
	}

	private void mist(long age) {
		Vector side = direction.clone().crossProduct(new Vector(0, 1, 0));
		if (side.lengthSquared() < 1e-9) side = new Vector(1, 0, 0);
		else side.normalize();
		rings.addLast(new Ring(currentLoc.clone(), side, side.clone().crossProduct(direction).normalize(), age));
		while (!rings.isEmpty() && age - rings.getFirst().born() > 18) rings.removeFirst();
		for (Ring ring : rings) {
			if ((age - ring.born()) % 2 != 0) continue;
			for (int angle = -180; angle <= 180; angle += 45) {
				double rad = Math.toRadians(angle);
				Location point = ring.center().clone().add(ring.side().clone().multiply(RING_RADIUS * Math.cos(rad)))
						.add(ring.up().clone().multiply(RING_RADIUS * Math.sin(rad)));
				if (allowedCarryPoint(point)) playAirbendingParticles(point, 1, 0F, 0F, 0F);
			}
		}
	}

	private boolean canCarry(final Entity entity) {
		if (entity == player || entity.hasMetadata("BendingImmunity") || !entity.isValid() || entity.isDead() || entity.getWorld() != player.getWorld()
				|| entity.getLocation().distanceSquared(player.getLocation()) > 128 * 128
				|| entity.isInsideVehicle() || !entity.getPassengers().isEmpty()
				|| entity instanceof org.bukkit.entity.Display || entity instanceof org.bukkit.entity.Interaction
				|| !allowedCarryPoint(entity.getLocation())) return false;
		if (entity instanceof LivingEntity living) {
			return (!(living instanceof Player target) || target.getGameMode() != GameMode.SPECTATOR)
					&& com.projectsevenhavens.airbending.AirWallImpact.allowed(this, living);
		}
        if (entity instanceof Projectile projectile) {
            return com.projectsevenhavens.airbending.AirWallImpact.opposingProjectile(this, projectile);
        }
		return true;
	}

	private boolean allowedImpulse(final Location from, final Vector motion) {
		final double lengthSquared = motion.lengthSquared();
		if (!Double.isFinite(lengthSquared)) return false;
		final int steps = Math.max(1, (int) Math.ceil(Math.sqrt(lengthSquared) / .2));
		for (int i = 0; i <= steps; i++) {
			if (!allowedCarryPoint(from.clone().add(motion.clone().multiply((double) i / steps)))) return false;
		}
		return true;
	}

	private boolean allowedCarryPoint(final Location point) {
		final var world = point.getWorld();
		return world == player.getWorld() && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, point);
	}
	public static void stop(Player player) {
		for (var stream : java.util.List.copyOf(getAbilities(player, AirStream.class))) stream.remove();
	}

	@Override
	public void remove() {
		if (closed) return;
		closed = true;
		rings.clear();
		affectedEntities.clear();
		try {
			for (final BukkitRunnable task : this.tasks) task.cancel();
			tasks.clear();
		} finally {
			super.remove();
		}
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
		return this.currentLoc;
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new AirStream(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Air.AirStream.Combination"));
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

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
		firstCapture = time <= 0 ? -1 : Math.max(0, getRunningTicks() - Math.max(0, System.currentTimeMillis() - time) / 50L);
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

	public double getAirStreamMaxEntityHeight() {
		return this.airStreamMaxEntityHeight;
	}

	public void setAirStreamMaxEntityHeight(final double airStreamMaxEntityHeight) {
		this.airStreamMaxEntityHeight = airStreamMaxEntityHeight;
	}

	public double getAirStreamEntityCarryDuration() {
		return this.airStreamEntityCarryDuration;
	}

	public void setAirStreamEntityCarryDuration(final double airStreamEntityCarryDuration) {
		this.airStreamEntityCarryDuration = airStreamEntityCarryDuration;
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

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WIND;
    }
}
