package com.projectsevenhavens.airbending;

import java.util.ArrayList;

import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;

public class AirScooter extends AirAbility {

	@Attribute(Attribute.SPEED)
	private double speed;
	private double interval;
	@Attribute(Attribute.RADIUS)
	private double radius;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute(Attribute.HEIGHT)
	private double maxHeightFromGround;
	private Block floorblock;
	private double surfaceY, stepLift;
	private boolean waterRide;
	private int rideTicks;
	private int preparedSlots;
	private World ridingWorld;
	private boolean closing;
	private ArrayList<Double> angles;
	private Slime slime;
	private Boolean useslime;

	private double phi = 0;

	public AirScooter(final Player player) {
		super(player);

		if (bPlayer == null || check(player) || player.isInsideVehicle() || player.isOnGround() || !player.isSprinting()) {
			return;
		}
		final Block eye = loadedBlock(player.getEyeLocation());
		final Block below = loadedBlock(player.getLocation().add(0, -.5, 0));
		if (eye == null || below == null || supportsScooter(eye) || GeneralMethods.isSolid(below)
				|| this.bPlayer.isOnCooldown(this)) {
			return;
		}

		this.speed = Math.clamp(getConfig().getDouble("Abilities.Air.AirScooter.Speed"), .05, 3);
		this.stepLift = CastChecks.number("Abilities.Air.AirScooter.StepLift", .25, 0, .25);
		this.interval = getConfig().getDouble("Abilities.Air.AirScooter.Interval");
		this.radius = getConfig().getDouble("Abilities.Air.AirScooter.Radius");
		this.cooldown = getConfig().getLong("Abilities.Air.AirScooter.Cooldown");
		this.duration = getConfig().getLong("Abilities.Air.AirScooter.Duration");
		this.maxHeightFromGround = getConfig().getDouble("Abilities.Air.AirScooter.MaxHeightFromGround");
		this.useslime = getConfig().getBoolean("Abilities.Air.AirScooter.ShowSitting");
		this.preparedSlots = AirInput.slots(this);
		this.getFloor();
		if (this.floorblock == null || !this.bPlayer.canBend(this)) return;
		this.angles = new ArrayList<>();
		this.ridingWorld = player.getWorld();

		this.start();
		if (!isStarted() || isRemoved()) return;
		if (!this.ridingWorld.equals(player.getWorld()) || player.isInsideVehicle() || !AirInput.retains(this, preparedSlots)) {
			this.remove();
			return;
		}
		this.flightHandler.createInstance(player, this.getName());
		player.setAllowFlight(true);
		player.setFlying(true);

		player.setSprinting(false);
		player.setSneaking(false);

		for (int i = 0; i < 5; i++) {
			this.angles.add((double) (60 * i));
		}
		if (player.getWorld().getDifficulty() == Difficulty.PEACEFUL) {
			this.useslime = false;
		}
		if (this.useslime) {
			var seat = player.getWorld().spawnEntity(player.getLocation(), EntityType.SLIME);
			if (!(seat instanceof Slime spawned) || !spawned.isValid() || isRemoved()
					|| player.getWorld() != ridingWorld || player.isInsideVehicle()) {
				seat.remove();
				remove();
				return;
			}
			this.slime = spawned;
			spawned.setPersistent(false);
			spawned.setSize(1);
			spawned.setSilent(true);
			spawned.setInvulnerable(true);
			spawned.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, Integer.MAX_VALUE, 1, true, false));
			if (isRemoved() || !spawned.addPassenger(player) || isRemoved() || player.getVehicle() != spawned) {
				remove();
				return;
			}
		}

	}

	/**
	 * Checks if player has an instance already and removes if they do.
	 *
	 * @param player The player to check
	 * @return false If player doesn't have an instance
	 */
	public static boolean check(final Player player) {
		final AirScooter ride = getAbility(player, AirScooter.class);
		if (ride == null) return false;
		ride.remove();
		return true;
	}

	private static Block loadedBlock(final Location location) {
		final World world = location.getWorld();
		final int y = location.getBlockY();
		if (y < world.getMinHeight() || y >= world.getMaxHeight()
				|| !world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return null;
		return location.getBlock();
	}

	private static boolean supportsScooter(final Block block) {
		return GeneralMethods.isSolid(block) || AirSpout.waterLike(block);
	}

	/*
	 * Looks for a block under the player and sets "floorBlock" to a block under
	 * the player if it within the maximum height
	 */
	private void getFloor() {
		this.floorblock = null;
		Location eye = this.player.getEyeLocation();
		var world = eye.getWorld();
		int x = eye.getBlockX(), y = eye.getBlockY(), z = eye.getBlockZ();
		if (!world.isChunkLoaded(x >> 4, z >> 4)) return;
		for (int i = 0; i <= Math.clamp(this.maxHeightFromGround, 0, 32) && y - i >= world.getMinHeight(); i++) {
			if (y - i >= world.getMaxHeight()) continue;
			final Block block = world.getBlockAt(x, y - i, z);
			this.waterRide = AirSpout.waterLike(block);
			if (!this.waterRide && !GeneralMethods.isSolid(block)) continue;
			this.surfaceY = this.waterRide ? block.getY() + 1 : GeneralMethods.collisionTop(block, eye);
			if (!Double.isFinite(this.surfaceY)) continue;
			this.floorblock = block;
			return;
		}
	}

	private boolean hover(Vector velocity) {
		Location feet = player.getLocation();
		double gap = feet.getY() - surfaceY;
		velocity.setY(gap > 1.75 ? -.25 : gap < 1 ? .25 : 0);
		Vector forward = velocity.clone().setY(0).multiply(1.2);
		if (waterRide) {
			// Retain the original waterline and shoreline transitions.
			Block next = loadedBlock(floorblock.getLocation().add(.5, 0, .5).add(forward));
			if (next == null || next.getY() + 1 >= ridingWorld.getMaxHeight()) return false;
			if (!supportsScooter(next)) velocity.setY(velocity.getY() - .1);
			else if (supportsScooter(next.getRelative(BlockFace.UP))) velocity.setY(velocity.getY() + .7);
			return true;
		}
		Location ahead = feet.clone().add(forward);
		ahead.setY(floorblock.getY());
		if (!CastChecks.permitted(this, ahead) || ahead.getBlockY() + 1 >= ridingWorld.getMaxHeight()) return false;
		Block low = ahead.getBlock(), high = low.getRelative(BlockFace.UP);
		// A floating ledge or ceiling is not a step. Descents follow the surface under the rider.
		if (!GeneralMethods.isSolid(low)) return true;
		double next = GeneralMethods.collisionTop(low, ahead);
		if (!Double.isFinite(next)) return true;
		if (GeneralMethods.isSolid(high) && next >= high.getY() - .0001) {
			if (!CastChecks.permitted(this, high.getLocation())) return false;
			next = Math.max(next, GeneralMethods.collisionTop(high, ahead));
		}
		double rise = next - surfaceY;
		if (rise <= .0001 || rise > 1.0001) return true;
		if (rise <= .5001) {
			if (gap - rise < 1) velocity.setY(Math.max(velocity.getY(), Math.min(stepLift, 1 + rise - gap)));
			else if (gap - rise <= 1.75) velocity.setY(0);
		} else {
			velocity.setY(velocity.getY() + .7);
		}
		return true;
	}

	private boolean clearLift(Vector motion) {
		if (waterRide || motion.getY() <= 0) return true;
		int steps = (int) Math.ceil(motion.length() / .25);
		for (int i = 1; i <= steps; i++) {
			var box = player.getBoundingBox().shift(motion.clone().multiply(i / (double) steps)).expand(-.0001);
			if (!CastChecks.clearBody(this, player, box, null)) return false;
		}
		return true;
	}

	@Override
	public void progress() {
		if (!this.ridingWorld.equals(this.player.getWorld()) || this.player.isSneaking()
				|| !AirInput.retains(this, preparedSlots) || !this.bPlayer.canBendIgnoreBindsCooldowns(this)
				|| (this.duration > 0 && getRunningTicks() > this.duration / 50)) {
			this.remove();
			return;
		}

		this.getFloor();
		if (this.floorblock == null) {
			this.remove();
			return;
		}

		if (this.useslime && (this.slime == null || !this.slime.getPassengers().contains(this.player))) {
			this.remove();
			return;
		}

		Vector velocity = GeneralMethods.getBendingEye(this.player).getDirection().clone().normalize();
		velocity = velocity.clone().normalize().multiply(this.speed);
		/*
		 * checks the players speed and ends the move if they are going too slow
		 */
		if (getRunningTicks() * 50.0 > Math.max(0, this.interval)) {
			if (this.useslime) {
				if (this.slime.getVelocity().length() < this.speed * 0.3) {
					this.remove();
					return;
				}
			} else {
				if (this.player.getVelocity().length() < this.speed * 0.3) {
					this.remove();
					return;
				}
			}
			if (reactAt(player.getLocation())) return;
			this.spinScooter();
		}
		if (!hover(velocity)) {
			remove();
			return;
		}

		Location eye = player.getEyeLocation();
		Location next = player.getLocation().add(velocity);
		if (com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, next)
				|| !AirMovementRoute.clear(this, eye, velocity, .3)) {
			remove();
			return;
		}

		this.player.setSprinting(false);
		org.bukkit.entity.Entity vehicle = useslime ? slime : player;
		if (!GeneralMethods.tryDirectMotion(this, vehicle, velocity, (affected, actual) ->
				affected == vehicle && !closing && !isRemoved() && vehicle.isValid()
						&& player.isOnline() && player.getWorld() == ridingWorld && !player.isSneaking()
						&& AirInput.retains(this, preparedSlots) && (useslime ? player.getVehicle() == slime : !player.isInsideVehicle()) && bPlayer.canBendIgnoreBindsCooldowns(this)
						&& AirMovementRoute.permitted(this, player.getLocation(), actual)
						&& AirMovementRoute.clear(this, player.getEyeLocation(), actual, .3)
						&& clearLift(actual))) {
			remove();
			return;
		}
		player.setFallDistance(0);

		if (++rideTicks % 4 == 0 && getConfig().getBoolean("Properties.Air.PlaySound")) {
			player.getWorld().playSound(player.getLocation(), org.bukkit.Sound.ENTITY_BREEZE_IDLE_AIR, .5f, 1f);
		}
	}

	/*
	 * Updates the players flight, also adds the cooldown.
	 */
	@Override
	public void remove() {
		if (this.closing) return;
		this.closing = true;
		if (!isStarted()) { super.remove(); return; }
		super.remove();
		if (this.slime != null) {
			this.slime.remove();
		}
		this.flightHandler.removeInstance(this.player, this.getName());
		this.bPlayer.addCooldown(this);
	}

	/*
	 * The particles used for AirScooter phi = how many rings of particles the
	 * sphere has. theta = how dense the rings are. r = Radius of the sphere
	 */
	private void spinScooter() {
		final Location origin = this.player.getLocation();
		final Location origin2 = this.player.getLocation();
		this.phi += Math.PI / 10 * 4;
		for (double theta = 0; theta <= 2 * Math.PI; theta += Math.PI / 10) {
			final double r = 0.6;
			final double x = r * Math.cos(theta) * Math.sin(this.phi);
			final double y = r * Math.cos(this.phi);
			final double z = r * Math.sin(theta) * Math.sin(this.phi);
			origin.add(x, y, z);
			if (!GeneralMethods.isRegionProtectedFromBuild(this, origin)) playAirbendingParticles(origin, 1, 0F, 0F, 0F);
			origin.subtract(x, y, z);
		}
		for (double theta = 0; theta <= 2 * Math.PI; theta += Math.PI / 10) {
			final double r = 0.6;
			final double x = r * Math.cos(theta) * Math.sin(this.phi);
			final double y = r * Math.cos(this.phi);
			final double z = r * Math.sin(theta) * Math.sin(this.phi);
			origin2.subtract(x, y, z);
			if (!GeneralMethods.isRegionProtectedFromBuild(this, origin2)) playAirbendingParticles(origin2, 1, 0F, 0F, 0F);
			origin2.add(x, y, z);
		}
	}

	@Override
	public String getName() {
		return "AirScooter";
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
	public double getCollisionRadius() {
		return this.getRadius();
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getInterval() {
		return this.interval;
	}

	public void setInterval(final double interval) {
		this.interval = interval;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getMaxHeightFromGround() {
		return this.maxHeightFromGround;
	}

	public void setMaxHeightFromGround(final double maxHeightFromGround) {
		this.maxHeightFromGround = maxHeightFromGround;
	}

	public Block getFloorblock() {
		return this.floorblock;
	}

	public void setFloorblock(final Block floorblock) {
		this.floorblock = floorblock;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WIND;
    }
}
