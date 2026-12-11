package com.projectsevenhavens.airbending.combo;

import com.projectsevenhavens.airbending.AirShield;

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
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.ClickType;

public class AirStream extends AirAbility implements ComboAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private long time;
	private int age;
	private double captureRadius;
	private record Ring(Location center, Vector direction, int born) {}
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

		if (!this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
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

		captureRadius = Math.clamp(getConfig().getDouble("Abilities.Air.AirStream.CaptureRadius", 2.8), .1, 4);
		this.start();
		if (isStarted()) this.bPlayer.addCooldown(this);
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
		if (++age > 1200 || this.player.isDead() || !this.player.isOnline() || currentLoc != null && currentLoc.getWorld() != player.getWorld()) {
			this.remove();
			return;
		} else if (this.currentLoc != null && GeneralMethods.isRegionProtectedFromBuild(this, this.currentLoc)) {
			this.remove();
			return;
		}

		if (this.destination == null) {
			this.origin = this.player.getEyeLocation();
			this.currentLoc = this.origin.clone();
		}
		final Entity target = GeneralMethods.getTargetedEntity(this.player, this.range);

		if (target != null && target.getLocation().distanceSquared(this.currentLoc) > 49) {
			this.destination = target.getLocation();
		} else {
			this.destination = GeneralMethods.getTargetedLocation(this.player, this.range, getTransparentMaterials());
		}

		if (GeneralMethods.locationEqualsIgnoreDirection(this.currentLoc, this.destination)) {
			this.remove();
			return;
		}

		this.direction = GeneralMethods.getDirection(this.currentLoc, this.destination).normalize();
		Location next = currentLoc.clone().add(direction.clone().multiply(Math.clamp(speed, 0, 4)));
        if (speed <= 0 || AirShield.blocksAttack(this, currentLoc, next) || currentLoc.getWorld().rayTraceBlocks(currentLoc, direction, Math.clamp(speed, 0, 4), org.bukkit.FluidCollisionMode.ALWAYS, true) != null) {
			remove();
			return;
		}
		this.currentLoc.add(this.direction.clone().multiply(Math.clamp(this.speed, 0, 4)));

		if (this.player.getWorld() != this.currentLoc.getWorld()) {
			this.remove();
			return;
		} else if (!this.player.isSneaking()) {
			this.remove();
			return;
		} else if (this.player.getWorld().equals(this.currentLoc.getWorld()) && Math.abs(this.player.getLocation().distanceSquared(this.currentLoc)) > this.range * this.range) {
			this.remove();
			return;
		} else if (this.time > 0 && System.currentTimeMillis() - this.time >= this.airStreamEntityCarryDuration) {
			this.remove();
			return;
		} else if (!this.isTransparent(this.currentLoc.getBlock())) {
			this.remove();
			return;
		} else if (this.currentLoc.getY() - this.origin.getY() > this.airStreamMaxEntityHeight) {
			this.remove();
			return;
		} else if (GeneralMethods.isRegionProtectedFromBuild(this, this.currentLoc)) {
			this.remove();
			return;
		} else if (!this.isTransparent(this.currentLoc.getBlock())) {
			this.currentLoc.subtract(this.direction.clone().multiply(Math.clamp(this.speed, 0, 4)));
		}

		rings.addLast(new Ring(currentLoc.clone(), direction.clone(), age));
		while (!rings.isEmpty() && age - rings.getFirst().born() > 18) rings.removeFirst();
		for (Ring ring : rings) {
			if ((age - ring.born()) % 2 != 0) continue;
			for (int angle = -180; angle <= 180; angle += 45) {
				Location point = ring.center().clone().add(GeneralMethods.getOrthogonalVector(ring.direction().clone(), angle, .5));
				if (!GeneralMethods.isRegionProtectedFromBuild(this, point)) playAirbendingParticles(point, 1, 0F, 0F, 0F);
			}
		}

		affectedEntities.removeIf(entity -> !canCarry(entity));
		for (Entity entity : currentLoc.getWorld().getNearbyEntities(currentLoc, captureRadius, captureRadius, captureRadius)) {
			if (affectedEntities.size() >= 64) break;
			if (canCarry(entity) && !affectedEntities.contains(entity)) {
				affectedEntities.add(entity);
				if (time == 0) time = System.currentTimeMillis();
			}
		}
		for (final Entity body : java.util.List.copyOf(affectedEntities)) {
			if (!canCarry(body)) continue;
			final Vector force = GeneralMethods.getDirection(body.getLocation(), this.currentLoc);
			if (force.lengthSquared() <= 1e-10) continue;
			final Vector impulse = force.normalize().multiply(Math.clamp(this.speed, 0, 4));
			if (!allowedImpulse(body.getLocation(), impulse)) continue;
			final boolean applied = GeneralMethods.trySetVelocity(this, body, impulse, (target, motion) ->
					target == body && !isRemoved() && motion.lengthSquared() > 1e-10 && canCarry(body) && allowedImpulse(body.getLocation(), motion));
			if (isRemoved()) return;
			if (applied && body instanceof LivingEntity living && canCarry(living)) living.setFallDistance(0F);
		}
	}

	private boolean canCarry(final Entity entity) {
		if (entity == player || !entity.isValid() || entity.isDead() || entity.getWorld() != player.getWorld()
				|| entity.getLocation().distanceSquared(player.getLocation()) > 128 * 128
				|| entity.isInsideVehicle() || !entity.getPassengers().isEmpty()
				|| entity instanceof org.bukkit.entity.Display || entity instanceof org.bukkit.entity.Interaction
				|| !allowedCarryPoint(entity.getLocation())) return false;
		if (entity instanceof LivingEntity living) {
			return (!(living instanceof Player target) || target.getGameMode() != GameMode.SPECTATOR)
					&& com.projectsevenhavens.airbending.AirWallImpact.allowed(this, living);
		}
		if (entity instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
			final var team = player.getServer().getScoreboardManager().getMainScoreboard().getEntryTeam(player.getName());
			return !player.getUniqueId().equals(shooter.getUniqueId()) && player.getWorld().getPVP()
					&& (team == null || !team.hasEntry(shooter.getName())) && !Commands.invincible.contains(shooter.getName());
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
	@Override
	public void remove() {
		rings.clear();
		super.remove();
		for (final BukkitRunnable task : this.tasks) {
			task.cancel();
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
}
