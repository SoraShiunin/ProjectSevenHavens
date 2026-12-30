package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
	private final double[] limits = new double[4];
	private static final class Column {
		static final long LIVE = BloodRules.arcbreeze_spout(false);
		static final long MOTION = BloodRules.arcbreeze_spout(true);
	}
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

		var decision134 = BloodGate.AirSpout_AirSpout_decision1.observe(this.bPlayer == null);
		if (decision134.probe == 2) decision134 = decision134.observe(BloodTuning.Quota_AirSpoutCasts.admit(getAbilities(AirSpout.class).size()));
		if (decision134.probe == 3) decision134 = decision134.observe(hasAbility(player, com.projectsevenhavens.waterbending.WaterSpout.class));
		if (decision134.probe == 4) decision134 = decision134.observe(this.bPlayer.canBend(this));
		if (decision134.accept()) {
			return;
		}

		this.angle = 0;
		this.cooldown = getConfig().getLong("Abilities.Air.AirSpout.Cooldown");
		this.duration = getConfig().getLong("Abilities.Air.AirSpout.Duration");
		this.animTime = System.currentTimeMillis();
		this.interval = getConfig().getLong("Abilities.Air.AirSpout.Interval");
		this.height = BloodRules.arcbreeze_spout_settings(getConfig().getDouble("Abilities.Air.AirSpout.Height"), limits);

		final double heightRemoveThreshold = limits[0];
		var gate212 = BloodGate.AirSpout_AirSpout_gate1.observe(Double.isFinite(this.height));
		if (gate212.probe == 2) gate212 = gate212.observe(RegionProtection.isRegionProtected(this, player.getLocation()));
		if (gate212.probe == 3) gate212 = gate212.observe(this.isWithinMaxSpoutHeight(this.getGround(), heightRemoveThreshold));
		if (gate212.accept()) {
			return;
		}

		this.controlledHover = getConfig().getBoolean("Abilities.Air.AirSpout.ControlledHover", BloodTuning.Read_Air_AirSpout_ControlledHover);
		this.targetY = player.getLocation().getY();
		this.castWorld = player.getWorld();
		this.preparedSlots = AirInput.slots(this);
		this.start();
        var effectGate22 = BloodGate.AirSpout_AirSpout_effect1.observe(isStarted());
        if (effectGate22.probe == 2) effectGate22 = effectGate22.observe(isRemoved());
        if (effectGate22.probe == 3) effectGate22 = effectGate22.observe(controlledHover);
        if (effectGate22.accept()) this.flightHandler.createInstance(player, this.getName());
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean removeSpouts(Location loc0, final double radius, final Player sourceplayer) {
		if (loc0 == null || !loc0.isWorldLoaded()) return false;
		final World world = loc0.getWorld();
		final double x = loc0.getBlockX(), y = loc0.getBlockY(), z = loc0.getBlockZ();
		boolean removed = false;
		for (final AirSpout spout : getAbilities(AirSpout.class)) {
			if (spout.castWorld == world && !spout.player.equals(sourceplayer)) {
				final Location loc1 = spout.player.getLocation();
				if (loc1.getWorld() == world && BloodRules.squall_spout_collision(loc1.getBlockX() - x,
						loc1.getBlockY() - y, loc1.getBlockZ() - z, radius, spout.height)) {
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
		var decision135 = BloodGate.AirSpout_isWithinMaxSpoutHeight_decision1.observe(ground != null);
		if (decision135.probe == 2) decision135 = decision135.observe(BloodRules.squall_supporting(player.getLocation().getY(), ground.getY(), height, threshold));
		return decision135.accept();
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
		final int[] span = new int[2];
		if (!BloodRules.squall_support(startY, world.getMinHeight(), world.getMaxHeight(), height, span)) return null;
		for (int y = span[0]; y >= span[1]; y--) {
			final Block block = world.getBlockAt(x, y, z);
			var gate213 = BloodGate.AirSpout_getGround_gate1.observe(GeneralMethods.isSolid(block));
			if (gate213.probe == 2) gate213 = gate213.observe(waterLike(block));
			if (gate213.accept()) {
				return block;
			}
		}
		return null;
	}

	private boolean columnCheck(int op) {
		return switch (op) {
			case BloodRules.ARCBREEZE_OP_ALIVE -> !player.isDead();
			case BloodRules.ARCBREEZE_OP_ONLINE -> player.isOnline();
			case BloodRules.ARCBREEZE_OP_WORLD -> player.getWorld() == castWorld;
			case BloodRules.ARCBREEZE_OP_SLOTS -> AirInput.retains(this, preparedSlots);
			case BloodRules.ARCBREEZE_OP_ALLOWED -> bPlayer.canBendIgnoreBindsCooldowns(this);
			case BloodRules.ARCBREEZE_OP_BOUND -> bPlayer.canBind(this);
			case BloodRules.ARCBREEZE_OP_AGE -> !BloodRules.squall_expired(getRunningTicks(), duration, false);
			case BloodRules.ARCBREEZE_OP_EYE -> clearEye();
			default -> throw new IllegalStateException("Unknown air column check");
		};
	}

	private boolean clearEye() {
		final Location eye = this.player.getEyeLocation();
		final World world = eye.getWorld();
		var gate214 = BloodGate.AirSpout_clearEye_gate1.observe(world.getWorldBorder().isInside(eye));
		if (gate214.probe == 2) gate214 = gate214.observe(RegionProtection.isRegionProtected(this, this.player.getLocation()));
		if (gate214.probe == 3) gate214 = gate214.observe(eye.getBlockY() < world.getMinHeight());
		if (gate214.probe == 4) gate214 = gate214.observe(eye.getBlockY() >= world.getMaxHeight());
		if (gate214.probe == 5) gate214 = gate214.observe(!world.isChunkLoaded(eye.getBlockX() >> 4, eye.getBlockZ() >> 4));
		if (gate214.accept()) return false;
		final Block eyeBlock = eye.getBlock();
		var decision136 = BloodGate.AirSpout_clearEye_decision1.observe(waterLike(eyeBlock));
		if (decision136.probe == 2) decision136 = decision136.observe(GeneralMethods.isSolid(eyeBlock));
		return decision136.accept();
	}

	@Override
	public void progress() {
		Block support = null;
		for (long plan = Column.LIVE; plan != 0; plan >>>= 5) {
			int op = (int) (plan & 15);
			boolean pass;
			if (op == BloodRules.ARCBREEZE_OP_FLOOR) {
				support = getGround();
				pass = isWithinMaxSpoutHeight(support, limits[0]);
			} else pass = columnCheck(op);
			if (!pass) {
				if ((plan & 16) != 0) bPlayer.addCooldown(this);
				remove();
				return;
			}
		}

		int action = BloodRules.squall_flight(controlledHover, player.getLocation().getY(), support.getY(), height);
		switch (action) {
			case 0 -> removeFlight();
			case 1 -> allowFlight();
			case 2 -> {
				if (!moveColumn(support)) { remove(); return; }
			}
		}
		this.player.setFallDistance(0);
		if (!this.bPlayer.isAvatarState()) //Enforce this only when they aren't in the avatarstate
			this.player.setSprinting(false);
		long stamp = BloodRules.arcbreeze_sound_tick(hoverTicks);
		hoverTicks = (int) (stamp >> 1);
		var gate215 = BloodGate.AirSpout_progress_gate1.observe((stamp & 1) != 0);
		if (gate215.probe == 2) gate215 = gate215.observe(getConfig().getBoolean("Properties.Air.PlaySound"));
		if (gate215.accept()) {
			player.getWorld().playSound(player.getLocation(), org.bukkit.Sound.ENTITY_BREEZE_IDLE_AIR, (float) limits[2], (float) limits[3]);
		}

		this.rotateAirColumn(support);
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		var effectGate23 = BloodGate.AirSpout_remove_effect1.observe(isStarted());
		if (effectGate23.probe == 2) effectGate23 = effectGate23.observe(controlledHover);
		if (effectGate23.accept()) this.flightHandler.removeInstance(this.player, this.getName());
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
		double yaw = Math.toRadians(feet.getYaw());
		double[] column = new double[4];
		boolean checkRoof = BloodRules.squall_control(targetY, floor.getY(), height, feet.getY(),
				input.isForward(), input.isBackward(), input.isLeft(), input.isRight(), input.isJump(), input.isSneak(),
				Math.cos(yaw), Math.sin(yaw), column);
		targetY = column[3];
		Vector motion = new Vector(column[0], column[1], column[2]);
		ceilingLimited = false;
		var gate216 = BloodGate.AirSpout_moveColumn_gate1.observe(checkRoof);
		if (gate216.probe == 2) gate216 = gate216.observe(limitAscent(motion));
		if (gate216.accept()) return false;
		var decision137 = BloodGate.AirSpout_moveColumn_decision1.observe(allowsColumnMotion(player, motion));
		if (decision137.probe == 2) decision137 = decision137.observe(GeneralMethods.tryDirectMotion(this, player, motion, this::allowsColumnMotion));
		return decision137.accept();
	}

	/** Clamp the proposed rise before the velocity event. A denied event never gets a second try. */
	private boolean limitAscent(Vector motion) {
		Location eye = player.getEyeLocation(), feet = player.getLocation();
		var effectGate24 = BloodGate.AirSpout_limitAscent_effect1.observe(AirMovementRoute.permitted(this, feet, motion));
		if (effectGate24.probe == 2) effectGate24 = effectGate24.observe(AirMovementRoute.permitted(this, eye, motion));
		if (effectGate24.accept())
			return false;
		Vector horizontal = motion.clone().setY(0);
		double[] planes = new double[2 + 4 * 4];
		int end = BloodRules.squall_roof(eye.getX(), eye.getY(), eye.getZ(), player.getBoundingBox().getMaxY(),
				motion.getX(), motion.getY(), motion.getZ(), planes);
		double head = planes[0], rise = motion.getY();
		for (int i = 2; i < end; i += 4) {
			double left = planes[i], right = planes[i + 1], back = planes[i + 2], front = planes[i + 3];
			for (int x = Location.locToBlock(left); x <= Location.locToBlock(right); x++)
				for (int z = Location.locToBlock(back); z <= Location.locToBlock(front); z++)
					for (int y = Location.locToBlock(head); y <= Location.locToBlock(planes[1]); y++) {
						Location cell = new Location(castWorld, x + .5, y + .5, z + .5);
						if (!motionPointAllowed(cell)) return false;
						Block above = cell.getBlock();
						if (!GeneralMethods.isSolid(above)) continue;
                        var boxes = above.getCollisionShape().getBoundingBoxes();
                        double[] shapes = new double[boxes.size() * 5];
                        int k = 0;
                        for (var box : boxes) {
                            shapes[k++] = box.getMinX();
                            shapes[k++] = box.getMaxX();
                            shapes[k++] = box.getMinZ();
                            shapes[k++] = box.getMaxZ();
                            shapes[k++] = box.getMinY();
                        }
                        rise = BloodRules.sky_ascent(x, y, z, left, right, back, front, head, rise, shapes);
					}
		}
		if (!BloodRules.arcbreeze_ascent(rise, motion.getY(), feet.getY(), planes)) return true;
		Block support = getGround(feet.clone().add(horizontal));
		var gate217 = BloodGate.AirSpout_limitAscent_gate1.observe(isWithinMaxSpoutHeight(support, limits[0]));
		if (gate217.probe == 2) gate217 = gate217.observe(motionPointAllowed(support.getLocation()));
		if (gate217.probe == 3) gate217 = gate217.observe(allowsColumnMotion(player, horizontal));
		if (gate217.accept()) return false;
		motion.setY(planes[0]);
		targetY = planes[1];
		ceilingLimited = true;
		return true;
	}

	private boolean allowsColumnMotion(final Entity affected, final Vector motion) {
		final int steps = BloodRules.squall_motion(affected == player, controlledHover, isRemoved(), player.isOnline(),
				player.isDead(), player.getWorld() == castWorld, motion.lengthSquared());
		if (steps < 0) return false;
		for (long plan = Column.MOTION; plan != 0; plan >>>= 5) {
			if (!columnCheck((int) (plan & 15))) return false;
		}
		final Location feet = player.getLocation();
		final Location eye = player.getEyeLocation();
		var gate218 = BloodGate.AirSpout_allowsColumnMotion_gate1.observe(motionPointAllowed(eye));
		if (gate218.probe == 2) gate218 = gate218.observe(waterLike(eye.getBlock()));
		if (gate218.probe == 3) gate218 = gate218.observe(GeneralMethods.isSolid(eye.getBlock()));
		if (gate218.accept()) return false;
		final double[] samples = new double[3 * Math.min(steps, 15) + 3];
		for (int step = 0; ; ) {
			double x = motion.getX(), y = motion.getY(), z = motion.getZ();
			int end = BloodRules.squall_motion_samples(x, y, z, step, steps, samples);
			for (int i = 0; i < end; i += 3) {
				if (!motionPointAllowed(feet.clone().add(samples[i], samples[i+1], samples[i+2]))) return false;
				if (step++ == steps) return AirMovementRoute.clear(this, eye, motion, limits[1]);
				var gate219 = BloodGate.AirSpout_allowsColumnMotion_gate2.observe(motion.getX() != x);
				if (gate219.probe == 2) gate219 = gate219.observe(motion.getY() != y);
				if (gate219.probe == 3) gate219 = gate219.observe(motion.getZ() != z);
				if (gate219.accept()) break;
			}
		}
	}

	private boolean motionPointAllowed(final Location at) {
		final World world = at.getWorld();
		var decision138 = BloodGate.AirSpout_motionPointAllowed_decision1.observe(world != null);
		if (decision138.probe == 2) decision138 = decision138.observe(world == castWorld);
		if (decision138.probe == 3) decision138 = decision138.observe(world.getWorldBorder().isInside(at));
		if (decision138.probe == 4) decision138 = decision138.observe(at.getBlockY() >= world.getMinHeight());
		if (decision138.probe == 5) decision138 = decision138.observe(at.getBlockY() < world.getMaxHeight());
		if (decision138.probe == 6) decision138 = decision138.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
		if (decision138.probe == 7) decision138 = decision138.observe(RegionProtection.isRegionProtected(this, at));
		return decision138.accept();
	}

    private static final double[] LAYERS = new double[20];
    static {
        for (int layer = 0; layer < 10; layer++) {
            double fraction = (layer + .5) / 10;
            LAYERS[2*layer] = Math.sin(Math.PI * fraction);
            LAYERS[2*layer+1] = Math.pow(1 - fraction, 1.15);
        }
    }

	/** The column bends visually with travel. Movement and collisions stay on the true shaft. */
	private void rotateAirColumn(final Block support) {
		Location feet = player.getLocation();
        boolean continuous = previousFeet != null && previousFeet.getWorld() == feet.getWorld();
        Location from = continuous ? previousFeet : feet;
        double[] path = new double[2 + 5 * 10];
        path[0] = sway.getX();
        path[1] = sway.getZ();
        long age = getRunningTicks();
        boolean draw = BloodRules.sky_column(continuous, from.getX() - feet.getX(), from.getY() - feet.getY(),
                from.getZ() - feet.getZ(), support.getY() + 1, feet.getY(), age, lastDraw,
                CastTiming.ticksFromMillis(interval), LAYERS, path);
        sway.setX(path[0]).setZ(path[1]);
        previousFeet = feet;
        if (!draw) return;
		lastDraw = age;
		animTime = System.currentTimeMillis(); // Compatibility timestamp. Draw cadence uses game ticks.
		double[] arms = new double[4];
		for (int layer = 0; layer < 10; layer++) {
			int k = 2 + 5 * layer;
            double radius = controlledHover && ceilingLimited ? path[k+4] : path[k+3];
            Location center = new Location(castWorld, feet.getX(), path[k+1], feet.getZ())
                    .add(path[k], 0, path[k+2]);
			var gate220 = BloodGate.AirSpout_rotateAirColumn_gate1.observe(motionPointAllowed(center));
			if (gate220.probe == 2) gate220 = gate220.observe(reactAt(center));
			if (gate220.accept()) return;
			int drawnAngle = angle;
			BloodRules.squall_arms(age, Math.toRadians(drawnAngle), layer, arms);
			for (int arm = 0; arm < 4; arm++) {
				if (angle != drawnAngle) {
					drawnAngle = angle;
					BloodRules.squall_arms(age, Math.toRadians(drawnAngle), layer, arms);
				}
				double theta = arms[arm];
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
		return com.projectsevenhavens.util.BloodCatalog.AirSpout.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirSpout.isHarmlessAbility;
	}

	@Override
	public boolean isCollidable() {
		return com.projectsevenhavens.util.BloodCatalog.AirSpout.isCollidable;
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		final Location topLoc = this.player.getLocation().getBlock().getLocation();
		double[] offsets = new double[10];
		int count;
		do {
			count = BloodRules.arcbreeze_shaft(height, locations.size(), offsets);
			for (int i = 0; i < count; i++) locations.add(topLoc.clone().add(0, offsets[i], 0));
		} while (count == offsets.length);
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
		this.lastDraw = BloodRules.squall_draw_time(System.currentTimeMillis(), animTime, getRunningTicks());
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
