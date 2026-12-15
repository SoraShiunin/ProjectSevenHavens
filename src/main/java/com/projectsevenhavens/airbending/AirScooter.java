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
			if (supportsScooter(block)) {
				this.floorblock = block;
				return;
			}
		}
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
		/*
		 * Checks for how far the ground is away from the player it elevates or
		 * lowers the player based on their distance from the ground.
		 */
		final double distance = this.player.getLocation().getY() - this.floorblock.getY();
		
		if (distance > 2.75) {
			velocity.setY(-.25);
		} else if (distance < 2) {
			velocity.setY(.25);
		} else {
			velocity.setY(0);
		}

		final Vector v = velocity.clone().setY(0);
		Location ahead = this.floorblock.getLocation().add(.5, 0, .5).add(v.multiply(1.2));
		if (!ahead.getWorld().isChunkLoaded(ahead.getBlockX() >> 4, ahead.getBlockZ() >> 4)
				|| ahead.getBlockY() + 1 >= ahead.getWorld().getMaxHeight()) {
			remove();
			return;
		}
		final Block b = ahead.getBlock();
		if (!supportsScooter(b)) {
			velocity.add(new Vector(0, -0.1, 0));
		} else if (supportsScooter(b.getRelative(BlockFace.UP))) {
			velocity.add(new Vector(0, 0.7, 0));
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
						&& AirMovementRoute.clear(this, player.getEyeLocation(), actual, .3))) {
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
