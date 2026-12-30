package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
	private Slime slime;
	private Boolean useslime;

	private double phi = 0;

	public AirScooter(final Player player) {
		super(player);

		var decision117 = BloodGate.AirScooter_AirScooter_decision1.observe(bPlayer == null);
		if (decision117.probe == 2) decision117 = decision117.observe(check(player));
		if (decision117.probe == 3) decision117 = decision117.observe(BloodRules.glide_scooter_open(player.isInsideVehicle(), player.isOnGround(), player.isSprinting()));
		if (decision117.accept()) {
			return;
		}
		final Block eye = loadedBlock(player.getEyeLocation());
		final Block below = loadedBlock(player.getLocation().add(0, -.5, 0));
		var gate170 = BloodGate.AirScooter_AirScooter_gate1.observe(eye == null);
		if (gate170.probe == 2) gate170 = gate170.observe(below == null);
		if (gate170.probe == 3) gate170 = gate170.observe(supportsScooter(eye));
		if (gate170.probe == 4) gate170 = gate170.observe(GeneralMethods.isSolid(below));
		if (gate170.probe == 5) gate170 = gate170.observe(this.bPlayer.isOnCooldown(this));
		if (gate170.accept()) {
			return;
		}

		this.speed = BloodRules.glide_scooter_speed(getConfig().getDouble("Abilities.Air.AirScooter.Speed"));
		this.stepLift = CastChecks.number("Abilities.Air.AirScooter.StepLift", BloodTuning.Limit_Air_AirScooter_StepLift_Initial, BloodTuning.Limit_Air_AirScooter_StepLift_Min, BloodTuning.Limit_Air_AirScooter_StepLift_Max);
		this.interval = getConfig().getDouble("Abilities.Air.AirScooter.Interval");
		this.radius = getConfig().getDouble("Abilities.Air.AirScooter.Radius");
		this.cooldown = getConfig().getLong("Abilities.Air.AirScooter.Cooldown");
		this.duration = getConfig().getLong("Abilities.Air.AirScooter.Duration");
		this.maxHeightFromGround = getConfig().getDouble("Abilities.Air.AirScooter.MaxHeightFromGround");
		this.useslime = getConfig().getBoolean("Abilities.Air.AirScooter.ShowSitting");
		this.preparedSlots = AirInput.slots(this);
		this.getFloor();
		var gate171 = BloodGate.AirScooter_AirScooter_gate2.observe(this.floorblock == null);
		if (gate171.probe == 2) gate171 = gate171.observe(this.bPlayer.canBend(this));
		if (gate171.accept()) return;
		this.ridingWorld = player.getWorld();

		this.start();
		var gate172 = BloodGate.AirScooter_AirScooter_gate3.observe(isStarted());
		if (gate172.probe == 2) gate172 = gate172.observe(isRemoved());
		if (gate172.accept()) return;
		boolean world = ridingWorld.equals(player.getWorld());
		var decision118 = BloodGate.AirScooter_AirScooter_decision2.observe(world);
		if (decision118.probe == 2) decision118 = decision118.observe(player.isInsideVehicle());
		boolean riding = decision118.accept();
		int[] flags = new int[5];
		if (!BloodRules.glide_scooter_start(world, riding, world && !riding && AirInput.retains(this, preparedSlots), flags)) {
			remove();
			return;
		}
		flightHandler.createInstance(player, getName());
		player.setAllowFlight(flags[0] != 0);
		player.setFlying(flags[0] != 0);
		player.setSprinting(flags[1] != 0);
		player.setSneaking(flags[1] != 0);

		useslime = BloodRules.glide_scooter_seat(useslime, player.getWorld().getDifficulty() == Difficulty.PEACEFUL, flags);
		if (useslime) {
			var seat = player.getWorld().spawnEntity(player.getLocation(), EntityType.SLIME);
			if (!(seat instanceof Slime spawned) || !spawned.isValid() || isRemoved()
					|| player.getWorld() != ridingWorld || player.isInsideVehicle()) {
				seat.remove();
				remove();
				return;
			}
			this.slime = spawned;
			spawned.setPersistent(false);
			spawned.setSize(flags[0]);
			spawned.setSilent(flags[1] != 0);
			spawned.setInvulnerable(flags[2] != 0);
			spawned.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, flags[3], flags[4], true, false));
			var gate173 = BloodGate.AirScooter_AirScooter_gate4.observe(isRemoved());
			if (gate173.probe == 2) gate173 = gate173.observe(spawned.addPassenger(player));
			if (gate173.probe == 3) gate173 = gate173.observe(isRemoved());
			if (gate173.probe == 4) gate173 = gate173.observe(player.getVehicle() != spawned);
			if (gate173.accept()) {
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
		var gate174 = BloodGate.AirScooter_loadedBlock_gate1.observe(y < world.getMinHeight());
		if (gate174.probe == 2) gate174 = gate174.observe(y >= world.getMaxHeight());
		if (gate174.probe == 3) gate174 = gate174.observe(!world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4));
		if (gate174.accept()) return null;
		return location.getBlock();
	}

	private static boolean supportsScooter(final Block block) {
		var policy = BloodGate.AirScooter_supportsScooter;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> GeneralMethods.isSolid(block);
		        case 2 -> AirSpout.waterLike(block);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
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
		int[] levels = new int[33];
		int count = BloodRules.glide_floor(y, world.getMinHeight(), world.getMaxHeight(), maxHeightFromGround, levels);
		for (int i = 0; i < count; i++) {
			final Block block = world.getBlockAt(x, levels[i], z);
			this.waterRide = AirSpout.waterLike(block);
			var gate175 = BloodGate.AirScooter_getFloor_gate1.observe(this.waterRide);
			if (gate175.probe == 2) gate175 = gate175.observe(GeneralMethods.isSolid(block));
			if (gate175.accept()) continue;
			this.surfaceY = this.waterRide ? block.getY() + 1 : GeneralMethods.collisionTop(block, eye);
			if (!Double.isFinite(this.surfaceY)) continue;
			this.floorblock = block;
			return;
		}
	}

	private boolean hover(Vector velocity) {
		Location feet = player.getLocation();
		Location ahead = waterRide ? floorblock.getLocation() : feet.clone();
		double[] probe = {ahead.getX(), floorblock.getY(), ahead.getZ()};
		double gap = BloodRules.glide_probe(waterRide, feet.getY(), surfaceY, velocity.getX(), velocity.getZ(), probe);
		ahead.setX(probe[0]);
		ahead.setY(probe[1]);
		ahead.setZ(probe[2]);
		if (waterRide) {
			Block next = loadedBlock(ahead);
			var liveBranch32 = BloodGate.AirScooter_hover_branch1.observe(next == null);
			if (liveBranch32.probe == 2) liveBranch32 = liveBranch32.observe(next.getY() + 1 >= ridingWorld.getMaxHeight());
			if (liveBranch32.accept()) return false;
			boolean lower = supportsScooter(next);
			var decision119 = BloodGate.AirScooter_hover_decision1.observe(lower);
			if (decision119.probe == 2) decision119 = decision119.observe(supportsScooter(next.getRelative(BlockFace.UP)));
			boolean upper = decision119.accept();
			velocity.setY(BloodRules.glide_lift(gap, stepLift, surfaceY, true, lower, upper, 0, 0));
			return true;
		}
		var gate176 = BloodGate.AirScooter_hover_gate1.observe(CastChecks.permitted(this, ahead));
		if (gate176.probe == 2) gate176 = gate176.observe(ahead.getBlockY() + 1 >= ridingWorld.getMaxHeight());
		if (gate176.accept()) return false;
		Block low = ahead.getBlock(), high = low.getRelative(BlockFace.UP);
		boolean lower = GeneralMethods.isSolid(low);
		double top = lower ? GeneralMethods.collisionTop(low, ahead) : Double.NaN;
		var decision120 = BloodGate.AirScooter_hover_decision2.observe(Double.isFinite(top));
		if (decision120.probe == 2) decision120 = decision120.observe(BloodRules.glide_ledge(top, high.getY(), GeneralMethods.isSolid(high)));
		boolean upper = decision120.accept();
		var gate177 = BloodGate.AirScooter_hover_gate2.observe(upper);
		if (gate177.probe == 2) gate177 = gate177.observe(CastChecks.permitted(this, high.getLocation()));
		if (gate177.accept()) return false;
		double ledge = upper ? GeneralMethods.collisionTop(high, ahead) : 0;
		velocity.setY(BloodRules.glide_lift(gap, stepLift, surfaceY, false, lower, upper, top, ledge));
		return true;
	}

	private boolean clearLift(Vector motion) {
		double[] path = new double[28 * 3];
		double x = motion.getX(), y = motion.getY(), z = motion.getZ();
		int steps = BloodRules.finalfunnel_lift(waterRide, x, y, z, 0, 0, path);
		if (steps < 0) return false;
		for (int i = 0; i < steps; i++) {
			var box = player.getBoundingBox();
			var gate178 = BloodGate.AirScooter_clearLift_gate1.observe(i > 0);
			if (gate178.probe == 2) gate178 = gate178.observe(x != motion.getX());
			if (gate178.probe == 3) gate178 = gate178.observe(y != motion.getY());
			if (gate178.probe == 4) gate178 = gate178.observe(z != motion.getZ());
			if (gate178.accept()) {
				x = motion.getX();
				y = motion.getY();
				z = motion.getZ();
				BloodRules.finalfunnel_lift(waterRide, x, y, z, i, steps, path);
			}
			box.shift(path[3*i], path[3*i+1], path[3*i+2]).expand(-.0001);
			if (!CastChecks.clearBody(this, player, box, null)) return false;
		}
		return true;
	}

	@Override
	public void progress() {
		boolean world = ridingWorld.equals(player.getWorld());
		var decision121 = BloodGate.AirScooter_progress_decision1.observe(world);
		if (decision121.probe == 2) decision121 = decision121.observe(player.isSneaking());
		boolean sneaking = decision121.accept();
		var decision122 = BloodGate.AirScooter_progress_decision2.observe(world);
		if (decision122.probe == 2) decision122 = decision122.observe(sneaking);
		if (decision122.probe == 3) decision122 = decision122.observe(AirInput.retains(this, preparedSlots));
		boolean retained = decision122.accept();
		var decision123 = BloodGate.AirScooter_progress_decision3.observe(retained);
		if (decision123.probe == 2) decision123 = decision123.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		boolean allowed = decision123.accept();
		if (!BloodRules.glide_scooter_live(world, sneaking, retained, allowed, duration,
				allowed && duration > 0 ? getRunningTicks() : 0)) {
			this.remove();
			return;
		}

		this.getFloor();
		if (this.floorblock == null) {
			this.remove();
			return;
		}

		var gate179 = BloodGate.AirScooter_progress_gate1.observe(this.useslime);
		if (gate179.probe == 2) gate179 = gate179.observe(this.slime == null);
		if (gate179.probe == 3) gate179 = gate179.observe(this.slime.getPassengers().contains(this.player));
		if (gate179.accept()) {
			this.remove();
			return;
		}

        Vector eyeDirection = GeneralMethods.getBendingEye(player).getDirection();
        double[] ride = {eyeDirection.getX(), eyeDirection.getY(), eyeDirection.getZ()};
        Vector measured = useslime ? slime.getVelocity() : player.getVelocity();
        long plan = BloodRules.finalfunnel_ride(getRunningTicks(), interval, speed,
                measured.getX(), measured.getY(), measured.getZ(), ride);
		if (plan == 0) { remove(); return; }
		Vector velocity = new Vector(ride[0], ride[1], ride[2]);
		for (; plan != 0; plan >>>= 5) {
			boolean pass = true;
			switch ((int) (plan & 15)) {
				case BloodRules.ARCBREEZE_OP_REACT -> pass = !reactAt(player.getLocation());
				case BloodRules.ARCBREEZE_OP_SPIN -> spinScooter();
				case BloodRules.ARCBREEZE_OP_HOVER -> pass = hover(velocity);
				case BloodRules.ARCBREEZE_OP_ROUTE -> {
					Location eye = player.getEyeLocation();
					Location next = player.getLocation().add(velocity);
					var decision124 = BloodGate.AirScooter_progress_decision4.observe(com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, next));
					if (decision124.probe == 2) decision124 = decision124.observe(AirMovementRoute.clear(this, eye, velocity, .3));
					pass = decision124.accept();
				}
				case BloodRules.ARCBREEZE_OP_SPRINT -> player.setSprinting(false);
				case BloodRules.ARCBREEZE_OP_MOVE -> {
					org.bukkit.entity.Entity vehicle = useslime ? slime : player;
					pass = GeneralMethods.tryDirectMotion(this, vehicle, velocity, (affected, actual) ->
							BloodRules.glide_scooter_commit(affected == vehicle, closing, isRemoved(), vehicle.isValid(),
									player.isOnline(), player.getWorld() == ridingWorld, player.isSneaking())
									&& permitsRide(actual));
				}
				case BloodRules.ARCBREEZE_OP_LAND -> player.setFallDistance(0);
				case BloodRules.ARCBREEZE_OP_SOUND -> {
					var liveBranch33 = BloodGate.AirScooter_progress_branch1.observe(BloodRules.glide_scooter_sound(++rideTicks));
					if (liveBranch33.probe == 2) liveBranch33 = liveBranch33.observe(getConfig().getBoolean("Properties.Air.PlaySound"));
					if (liveBranch33.accept()) {
						player.getWorld().playSound(player.getLocation(), org.bukkit.Sound.ENTITY_BREEZE_IDLE_AIR, .5f, 1f);
					}
				}
				default -> throw new IllegalStateException("Unknown ride operation");
			}
			if (!pass) {
				if ((plan & 16) != 0) remove();
				return;
			}
		}
	}

	private static final class Ride {
		static final int GUARD = BloodRules.arcbreeze_guard();
	}

	private boolean permitsRide(Vector actual) {
		for (int plan = Ride.GUARD; plan != 0; plan >>>= 4) {
			boolean pass = switch (plan & 15) {
				case BloodRules.ARCBREEZE_OP_SLOTS -> AirInput.retains(this, preparedSlots);
				case BloodRules.ARCBREEZE_OP_MOUNT -> useslime ? player.getVehicle() == slime : !player.isInsideVehicle();
				case BloodRules.ARCBREEZE_OP_ALLOWED -> bPlayer.canBendIgnoreBindsCooldowns(this);
				case BloodRules.ARCBREEZE_OP_FEET -> AirMovementRoute.permitted(this, player.getLocation(), actual);
				case BloodRules.ARCBREEZE_OP_HEAD -> AirMovementRoute.clear(this, player.getEyeLocation(), actual, .3);
				case BloodRules.ARCBREEZE_OP_LIFT -> clearLift(actual);
				default -> throw new IllegalStateException("Unknown motion check");
			};
			if (!pass) return false;
		}
		return true;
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

	private static final double[] ANGLES = new double[42];
	static {
		double theta = 0;
		for (int i = 0; i < ANGLES.length; i += 2, theta += Math.PI / 10) {
			ANGLES[i] = Math.cos(theta);
			ANGLES[i+1] = Math.sin(theta);
		}
	}

	private void spinScooter() {
		final Location origin = this.player.getLocation();
		final Location origin2 = this.player.getLocation();
		this.phi += Math.PI / 10 * 4;
		double[] points = new double[63];
		double angle = phi;
		int count = BloodRules.glide_scooter_ring(Math.sin(angle), Math.cos(angle), ANGLES, points);
		for (int i = 0; i < count * 3; i += 3) {
			if (angle != phi) {
				// A protection listener may have run a nested tick.
				angle = phi;
				BloodRules.glide_scooter_ring(Math.sin(angle), Math.cos(angle), ANGLES, points);
			}
			origin.add(points[i], points[i+1], points[i+2]);
			if (!GeneralMethods.isRegionProtectedFromBuild(this, origin)) playAirbendingParticles(origin, 1, 0F, 0F, 0F);
			origin.subtract(points[i], points[i+1], points[i+2]);
		}
		for (int i = 0; i < count * 3; i += 3) {
			if (angle != phi) {
				// A protection listener may have run a nested tick.
				angle = phi;
				BloodRules.glide_scooter_ring(Math.sin(angle), Math.cos(angle), ANGLES, points);
			}
			origin2.subtract(points[i], points[i+1], points[i+2]);
			if (!GeneralMethods.isRegionProtectedFromBuild(this, origin2)) playAirbendingParticles(origin2, 1, 0F, 0F, 0F);
			origin2.add(points[i], points[i+1], points[i+2]);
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
		return com.projectsevenhavens.util.BloodCatalog.AirScooter.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirScooter.isHarmlessAbility;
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
