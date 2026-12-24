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
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;

public class AirSpout extends AirAbility {

	private Location previousFeet;
	private final Vector sway = new Vector();
	private long lastDraw;

	private int angle;
	private long animTime;
	private boolean controlledHover;
	private boolean ceilingLimited;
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
        if (isStarted() && !isRemoved() && !controlledHover) this.flightHandler.createInstance(player, this.getName());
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

	static boolean waterLike(Block block) {
		if (ElementalAbility.isWater(block) || block.getBlockData() instanceof Waterlogged wet && wet.isWaterlogged()) return true;
		return switch (block.getType()) {
			case WET_SPONGE, MUD, MUDDY_MANGROVE_ROOTS, WATER_CAULDRON -> true;
			default -> false;
		};
	}

	private Block getGround() {
		return getGround(player.getLocation());
	}

	private Block getGround(Location feet) {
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
		if (!world.getWorldBorder().isInside(eye) || RegionProtection.isRegionProtected(this, this.player.getLocation())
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
		if (isRemoved()) return;
		if (isStarted() && !controlledHover) this.flightHandler.removeInstance(this.player, this.getName());
		super.remove();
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
		Location feet = GeneralMethods.getBendingPosition(player);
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
		ceilingLimited = false;
		if (input.isJump() && motion.getY() > 0 && !limitAscent(motion)) return false;
		return allowsColumnMotion(player, motion)
				&& GeneralMethods.tryDirectMotion(this, player, motion, this::allowsColumnMotion);
	}

	/** Clamp the proposed rise before the velocity event. A denied event never gets a second try. */
	private boolean limitAscent(Vector motion) {
		Location eye = player.getEyeLocation(), feet = player.getLocation();
		if (!AirMovementRoute.permitted(this, feet, motion) || !AirMovementRoute.permitted(this, eye, motion))
			return false;
		Vector horizontal = motion.clone().setY(0);
		double head = Math.max(eye.getY() + .3, player.getBoundingBox().getMaxY());
		double rise = motion.getY();
		int samples = Math.max(1, (int) Math.ceil(motion.length() / .2));
		for (int i = 0; i <= samples; i++) {
			Location at = eye.clone().add(horizontal.clone().multiply(i / (double) samples));
			double left = at.getX() - .3, right = at.getX() + .3;
			double back = at.getZ() - .3, front = at.getZ() + .3;
			for (int x = Location.locToBlock(left); x <= Location.locToBlock(right); x++)
				for (int z = Location.locToBlock(back); z <= Location.locToBlock(front); z++)
					for (int y = Location.locToBlock(head); y <= Location.locToBlock(head + motion.getY() + .1); y++) {
						Location cell = new Location(castWorld, x + .5, y + .5, z + .5);
						if (!motionPointAllowed(cell)) return false;
						Block above = cell.getBlock();
						if (!GeneralMethods.isSolid(above)) continue;
						for (var box : above.getCollisionShape().getBoundingBoxes()) {
							if (x + box.getMaxX() <= left || x + box.getMinX() >= right
									|| z + box.getMaxZ() <= back || z + box.getMinZ() >= front) continue;
							double underside = y + box.getMinY();
							if (underside >= head - .00001) rise = Math.min(rise, Math.max(0, underside - head - .1));
						}
					}
		}
		if (rise >= motion.getY()) return true;
		Block support = getGround(feet.clone().add(horizontal));
		if (!isWithinMaxSpoutHeight(support, 2) || !motionPointAllowed(support.getLocation())
				|| !allowsColumnMotion(player, horizontal)) return false;
		motion.setY(rise);
		targetY = feet.getY() + rise;
		ceilingLimited = true;
		return true;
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
		return world != null && world == castWorld && world.getWorldBorder().isInside(at)
				&& at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
				&& !RegionProtection.isRegionProtected(this, at);
	}

	/** The column bends visually with travel. Movement and collisions stay on the true shaft. */
	private void rotateAirColumn(final Block support) {
		Location feet = player.getLocation();
		if (previousFeet == null || previousFeet.getWorld() != feet.getWorld() || previousFeet.distanceSquared(feet) > 16) {
			sway.zero();
		} else {
			Vector trail = previousFeet.toVector().subtract(feet.toVector()).setY(0).multiply(2);
			if (trail.lengthSquared() > .36) trail.normalize().multiply(.6);
			sway.multiply(.72).add(trail.multiply(.28));
			if (sway.lengthSquared() < 1e-8) sway.zero();
		}
		previousFeet = feet;
		double ground = support.getY() + 1;
		double lift = feet.getY() - ground;
		long age = getRunningTicks();
		if (lift < .1 || age - lastDraw < Math.max(1L, CastTiming.ticksFromMillis(interval))) return;
		lastDraw = age;
		animTime = System.currentTimeMillis(); // Compatibility timestamp. Draw cadence uses game ticks.
		for (int layer = 0; layer < 10; layer++) {
			double fraction = (layer + .5) / 10;
			double radius = .75 + 1.25 * Math.pow(1 - fraction, 1.15);
			if (controlledHover && ceilingLimited && layer >= 8) radius *= .58;
			Location center = new Location(castWorld, feet.getX(), ground + (lift + .9) * fraction, feet.getZ())
					.add(sway.clone().multiply(Math.sin(Math.PI * fraction)));
			if (motionPointAllowed(center) && reactAt(center)) return;
			for (int arm = 0; arm < 4; arm++) {
				double theta = age * .11 + Math.toRadians(angle) + fraction * 1.1 + arm * Math.PI / 2;
				Location point = center.clone().add(radius * Math.cos(theta), 0, radius * Math.sin(theta));
				if (motionPointAllowed(point)) playAirbendingParticles(point, 1, .09, .09, .09);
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
		long elapsed = Math.max(0, System.currentTimeMillis() - animTime);
		this.lastDraw = getRunningTicks() - elapsed / 50;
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


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WIND;
    }
}
