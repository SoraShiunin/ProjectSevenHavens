package com.projectsevenhavens.airbending;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.region.RegionProtection;

public class AirSpout extends AirAbility {

	private static final Integer[] DIRECTIONS = { 0, 1, 2, 3, 5, 6, 7, 8 };

	private int angle;
	private long animTime;
	private boolean controlledHover;
	private double targetY;
	private World castWorld;
	private int preparedSlots;
	private int hoverTicks;
	private long interval;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.HEIGHT)
	private double height;

	public AirSpout(final Player player) {
		super(player);

		final AirSpout spout = getAbility(player, AirSpout.class);
		if (spout != null) {
			spout.remove();
			return;
		}

		if (this.bPlayer == null || getAbilities(AirSpout.class).size() >= 256
				|| hasAbility(player, com.projectsevenhavens.waterbending.WaterSpout.class) || !this.bPlayer.canBend(this)) {
			return;
		}

		this.angle = 0;
		this.cooldown = getConfig().getLong("Abilities.Air.AirSpout.Cooldown");
		this.duration = getConfig().getLong("Abilities.Air.AirSpout.Duration");
		this.animTime = System.currentTimeMillis();
		this.interval = getConfig().getLong("Abilities.Air.AirSpout.Interval");
		this.height = Math.clamp(getConfig().getDouble("Abilities.Air.AirSpout.Height"), .15, 24);

		final double heightRemoveThreshold = 2;
		if (!Double.isFinite(this.height) || RegionProtection.isRegionProtected(this, player.getLocation())
				|| !this.isWithinMaxSpoutHeight(this.getGround(), heightRemoveThreshold)) {
			return;
		}

		this.controlledHover = getConfig().getBoolean("Abilities.Air.AirSpout.ControlledHover", true);
		this.targetY = player.getLocation().getY();
		this.castWorld = player.getWorld();
		this.preparedSlots = AirInput.slots(this);
		this.start();
        if (isStarted() && !controlledHover) this.flightHandler.createInstance(player, this.getName());
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean removeSpouts(Location loc0, final double radius, final Player sourceplayer) {
		boolean removed = false;
		for (final AirSpout spout : getAbilities(AirSpout.class)) {
			if (!spout.player.equals(sourceplayer)) {
				final Location loc1 = spout.player.getLocation().getBlock().getLocation();
				loc0 = loc0.getBlock().getLocation();
				final double dx = loc1.getX() - loc0.getX();
				final double dy = loc1.getY() - loc0.getY();
				final double dz = loc1.getZ() - loc0.getZ();

				final double distance = Math.sqrt(dx * dx + dz * dz);

				if (distance <= radius && dy > 0 && dy < spout.height) {
					spout.remove();
					removed = true;
				}
			}
		}
		return removed;
	}

	private void allowFlight() {
		if (!this.player.getAllowFlight()) {
			this.player.setAllowFlight(true);
		}
		if (!this.player.isFlying()) {
			this.player.setFlying(true);
		}
	}

	private void removeFlight() {
		if (this.player.isFlying()) {
			this.player.setFlying(false);
		}
		if (this.player.getAllowFlight()) {
			this.player.setAllowFlight(false);
		}
	}

	private boolean isWithinMaxSpoutHeight(final Block ground, final double threshold) {
		return ground != null && this.player.getLocation().getY() - ground.getY() <= this.height + threshold;
	}

	private static boolean waterLike(Block block) {
		if (ElementalAbility.isWater(block) || block.getBlockData() instanceof Waterlogged wet && wet.isWaterlogged()) return true;
		return switch (block.getType()) {
			case WET_SPONGE, MUD, MUDDY_MANGROVE_ROOTS, WATER_CAULDRON -> true;
			default -> false;
		};
	}

	private Block getGround() {
		final Location feet = this.player.getLocation();
		final World world = feet.getWorld();
		final int x = feet.getBlockX(), z = feet.getBlockZ();
		if (!world.isChunkLoaded(x >> 4, z >> 4)) return null;
		final int startY = feet.getBlockY();
		final int supportDepth = Math.min(32, (int) Math.min(24, this.height) + 5);
		final int lowY = Math.max(world.getMinHeight(), startY - supportDepth);
		for (int y = Math.min(startY, world.getMaxHeight() - 1); y >= lowY; y--) {
			final Block block = world.getBlockAt(x, y, z);
			if (GeneralMethods.isSolid(block) || waterLike(block)) {
				return block;
			}
		}
		return null;
	}

	@Override
	public void progress() {
		if (this.player.isDead() || !this.player.isOnline() || this.player.getWorld() != this.castWorld
				|| !AirInput.retains(this, preparedSlots)
				|| !this.bPlayer.canBendIgnoreBindsCooldowns(this) || !this.bPlayer.canBind(this)) {
			this.remove();
			return;
		} else if (this.duration > 0 && getRunningTicks() >= CastTiming.ticksFromMillis(this.duration)) {
			this.bPlayer.addCooldown(this);
			this.remove();
			return;
		}

		final Block support = this.getGround();
		final double heightRemoveThreshold = 2;
		if (!this.isWithinMaxSpoutHeight(support, heightRemoveThreshold)) {
			this.bPlayer.addCooldown(this);
			this.remove();
			return;
		}

		final Location eye = this.player.getEyeLocation();
		final World world = eye.getWorld();
		if (RegionProtection.isRegionProtected(this, this.player.getLocation())
				|| eye.getBlockY() < world.getMinHeight() || eye.getBlockY() >= world.getMaxHeight()
				|| !world.isChunkLoaded(eye.getBlockX() >> 4, eye.getBlockZ() >> 4)) {
			this.remove();
			return;
		}
		final Block eyeBlock = eye.getBlock();
		if (waterLike(eyeBlock) || GeneralMethods.isSolid(eyeBlock)) {
			this.remove();
			return;
		}

		final double dy = this.player.getLocation().getY() - support.getY();
		if (controlledHover) {
			if (!moveColumn(support)) {
				remove();
				return;
			}
		} else if (dy > this.height) {
			this.removeFlight();
		} else {
			this.allowFlight();
		}
		this.player.setFallDistance(0);
		if (!this.bPlayer.isAvatarState()) //Enforce this only when they aren't in the avatarstate
			this.player.setSprinting(false);
		if (++hoverTicks % 12 == 0 && getConfig().getBoolean("Properties.Air.PlaySound")) {
			player.getWorld().playSound(player.getLocation(), org.bukkit.Sound.ENTITY_BREEZE_IDLE_AIR, .5f, 1f);
		}

		this.rotateAirColumn(support);
	}

	@Override
	public void remove() {
        if (!isStarted()) { super.remove(); return; }
		super.remove();
		if (!controlledHover) this.flightHandler.removeInstance(this.player, this.getName());
	}

	private boolean moveColumn(Block floor) {
		org.bukkit.Input input;
        try {
            input = player.getCurrentInput();
        } catch (LinkageError unavailable) {
            flightHandler.createInstance(player, getName());
            controlledHover = false;
            allowFlight();
            return true;
        }
		Location feet = player.getLocation();
		double ground = floor.getY() + 1;
		targetY = Math.clamp(targetY + (input.isJump() ? .2 : 0) - (input.isSneak() ? .2 : 0),
				ground + .15, ground + Math.clamp(height, .15, 24));
		double forward = (input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0);
		double left = (input.isLeft() ? 1 : 0) - (input.isRight() ? 1 : 0);
		double yaw = Math.toRadians(feet.getYaw());
		Vector motion = new Vector(
				left * Math.cos(yaw) - forward * Math.sin(yaw), 0,
				forward * Math.cos(yaw) + left * Math.sin(yaw));
		if (motion.lengthSquared() > 0) motion.normalize().multiply(.2);
		motion.setY(Math.clamp((targetY - feet.getY()) * .5, -.4, .4));
		return allowsColumnMotion(player, motion)
				&& GeneralMethods.trySetVelocity(this, player, motion, this::allowsColumnMotion);
	}

	private boolean allowsColumnMotion(final Entity affected, final Vector motion) {
		final double distance = motion.length();
		if (affected != player || !controlledHover || isRemoved() || !player.isOnline() || player.isDead()
				|| player.getWorld() != castWorld || !Double.isFinite(distance)
				|| !AirInput.retains(this, preparedSlots)
				|| !bPlayer.canBendIgnoreBindsCooldowns(this) || !bPlayer.canBind(this)) return false;
		final Location feet = player.getLocation();
		final Location eye = player.getEyeLocation();
		if (!motionPointAllowed(eye) || waterLike(eye.getBlock()) || GeneralMethods.isSolid(eye.getBlock())) return false;
		final int steps = Math.max(1, (int) Math.ceil(distance / .2));
		for (int step = 0; step <= steps; step++) {
			if (!motionPointAllowed(feet.clone().add(motion.clone().multiply(step / (double) steps)))) return false;
		}
		return AirMovementRoute.clear(this, eye, motion, .3);
	}

	private boolean motionPointAllowed(final Location at) {
		final World world = at.getWorld();
		return world != null && world == castWorld
				&& at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
				&& !RegionProtection.isRegionProtected(this, at);
	}

	private void rotateAirColumn(final Block block) {
		if (!this.player.getWorld().equals(block.getWorld())) {
			return;
		}
		if (System.currentTimeMillis() >= this.animTime + this.interval) {
			this.animTime = System.currentTimeMillis();
			Location location = block.getLocation();
			final Location playerloc = this.player.getLocation();
			location = new Location(location.getWorld(), playerloc.getX(), location.getY(), playerloc.getZ());

			int index = this.angle;
			final double dy = Math.min(playerloc.getY() - block.getY(), this.height);
			this.angle = this.angle >= DIRECTIONS.length ? 0 : this.angle + 1;

			for (int i = 1; i <= dy; i++) {
				index = index >= DIRECTIONS.length ? 0 : index + 1;
				final Location effectloc2 = new Location(location.getWorld(), location.getX(), block.getY() + i, location.getZ());
				if (!GeneralMethods.isRegionProtectedFromBuild(this, effectloc2)) playAirbendingParticles(effectloc2, 3, .4F, .4F, .4F);
			}
		}
	}

	@Override
	public String getName() {
		return "AirSpout";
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
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
	}

	@Override
	public boolean isCollidable() {
		return true;
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		final Location topLoc = this.player.getLocation().getBlock().getLocation();
		final double ySpacing = 3;
		for (double i = 0; i <= this.height; i += ySpacing) {
			locations.add(topLoc.clone().add(0, -i, 0));
		}
		return locations;
	}

	public int getAngle() {
		return this.angle;
	}

	public void setAngle(final int angle) {
		this.angle = angle;
	}

	public long getAnimTime() {
		return this.animTime;
	}

	public void setAnimTime(final long animTime) {
		this.animTime = animTime;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getHeight() {
		return this.height;
	}

	public void setHeight(final double height) {
		this.height = height;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
