package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.LightningAbility;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Reuses short luminous strokes while the bolt's contact samples advance. */
final class LightningVisual implements AutoCloseable {
	private final DisplayMotion chargeMotion = new DisplayMotion(), boltMotion = new DisplayMotion();
	private boolean draw;
	private long pattern;
	private static final int CAST_LIMIT = BloodTuning.Constant_LightningVisual_CAST_LIMIT;
	private static final int GLOBAL_LIMIT = BloodTuning.Constant_LightningVisual_GLOBAL_LIMIT;
	private static int allocated;
	private final LightningAbility lightning;
	private final List<Stroke> displays = new ArrayList<>();
	private final List<DisplayMotion.Path> strokes = new ArrayList<>();
	private int used, pathIndex;
	private double rotation;
	private boolean supportsDisplays = true;
	private boolean closed;
	private LightningVisual catchFlash;
	private long flashUntil;

	// Each stroke has the same geometry for several frames of a stationary bolt.
	// Reapply it after the teleport hook, but never mutate a transform already sent.
	private static final class Stroke {
		private static final Transformation HIDDEN = new Transformation(new Vector3f(), new Quaternionf(),
				new Vector3f(), new Quaternionf());
		final BlockDisplay display;
		private final double[] anchorPoint = new double[3];
		private Transformation shape;
		private boolean shown;

		Stroke(BlockDisplay display) { this.display = display; }

		// Lightning already sends position and facing. When just the length changes,
		// move the anchor along the rendered axis and keep the previous translation.
		// The client gets yaw and pitch in 1/256 turns, not the original aim angles.
		private static double renderedAngle(float degrees) {
			return Math.floor(degrees * 256f / 360f) * (Math.TAU / 256);
		}

		float anchor(Location middle, float width, float span) {
			float centered = -span / 2;
			var liveBranch486 = BloodGate.LightningVisual_anchor_branch1.observe(shape == null);
			if (liveBranch486.probe == 2) liveBranch486 = liveBranch486.observe(shape.getScale().x != width);
			if (liveBranch486.accept()) return centered;
			float previous = shape.getTranslation().z;
			double shift = (double) centered - previous;
			var gate1523 = BloodGate.LightningVisual_anchor_gate1.observe(shift == 0);
			if (gate1523.probe == 2) gate1523 = gate1523.observe(Math.abs(shift) > .125);
			if (gate1523.probe == 3) gate1523 = gate1523.observe(display.getBillboard() != Display.Billboard.FIXED);
			if (gate1523.probe == 4) gate1523 = gate1523.observe(display.getTeleportDuration() != DisplayMotion.TICKS);
			if (gate1523.probe == 5) gate1523 = gate1523.observe(display.getTeleportDuration() != DisplayMotion.QUIET_TICKS);
			if (gate1523.probe == 6) gate1523 = gate1523.observe(display.getInterpolationDuration() != 0);
			if (gate1523.accept()) return centered;
			double yaw = renderedAngle(middle.getYaw()), pitch = renderedAngle(middle.getPitch());
			if (!BloodRules.heat_anchor(middle.getX(), middle.getY(), middle.getZ(),
					Math.sin(yaw), Math.sin(pitch), Math.cos(yaw), Math.cos(pitch), shift,
					middle.getBlockX(), middle.getBlockY(), middle.getBlockZ(), anchorPoint)) return centered;
			middle.setX(anchorPoint[0]);
			middle.setY(anchorPoint[1]);
			middle.setZ(anchorPoint[2]);
			return previous;
		}

		void show(float width, float span, float origin) {
			var gate1524 = BloodGate.LightningVisual_show_gate1.observe(shape == null);
			if (gate1524.probe == 2) gate1524 = gate1524.observe(shape.getScale().x != width);
			if (gate1524.probe == 3) gate1524 = gate1524.observe(shape.getScale().z != span);
			if (gate1524.probe == 4) gate1524 = gate1524.observe(shape.getTranslation().z != origin);
			if (gate1524.accept()) {
				shape = new Transformation(new Vector3f(-width / 2, -width / 2, origin),
						new Quaternionf(), new Vector3f(width, width, span), new Quaternionf());
			}
			display.setTransformation(shape);
			shown = true;
		}

		void hide() {
			if (!shown) return;
			shown = false;
			display.setTransformation(HIDDEN);
		}
	}

	LightningVisual(LightningAbility lightning) {
		this.lightning = lightning;
	}

	double rotation() { return rotation; }
	void rotation(double value) { rotation = value; }

	/** Both lightning casts orbit the caster, then gather in front of the aiming eye. */
	Location charge(boolean ready, long frame) {
		var player = lightning.getPlayer();
		Location at;
		if (ready) {
			at = GeneralMethods.pointAhead(player, 1.2).add(0, .3, 0);
		} else {
			double horizontal = rotation * Math.PI / 20;
			double vertical = rotation * Math.PI / 50;
			at = player.getLocation().add(Math.cos(horizontal), 1 + Math.cos(vertical), Math.sin(horizontal));
			rotation++;
		}
		if (lightning.allowed(at)) {
			spark(at, frame);
			lightning.emitFirebendingLight(at);
			if (ThreadLocalRandom.current().nextDouble() < .2) LightningAbility.playLightningbendingChargingSound(at);
		}
		return at;
	}

	void begin() {
		if (catchFlash != null && CoreAbility.getCurrentTick() >= flashUntil) clearFlash();
		used = pathIndex = 0;
	}

	// A catch arrives during the other cast's tick. Its strokes must survive our
	// next charge frame, even when both casts progress in the same server tick.
	void flash(Location at, long frame) {
		if (closed) return;
		if (catchFlash == null) catchFlash = new LightningVisual(lightning);
		LightningVisual flash = catchFlash;
		flashUntil = frame + DisplayMotion.TICKS;
		flash.begin();
		try { flash.spark(at, frame); }
		finally { flash.end(); }
	}

	private void clearFlash() {
		LightningVisual expired = catchFlash;
		catchFlash = null;
		if (expired != null) expired.close();
	}

	void end() {
		if (closed) return;
		for (int index = used; index < displays.size(); index++) displays.get(index).hide();
	}

	// Sample the jagged pattern and its branches together. Releasing a charge
	// starts a new frame immediately, even between two samples of the orbit.
	private long pattern(DisplayMotion motion, long frame) {
		draw = motion.due();
		if (draw) pattern = Math.floorDiv(frame, DisplayMotion.TICKS);
		return pattern;
	}

	void line(Location from, Location to, long frame) {
        line(from, to, frame, null);
    }

    /** Replace only the base of each main strand. Keep the traced bolt, forks and water arcs in place. */
    void line(Location from, Location to, long frame, Location root) {
		double length = from.distance(to);
		var gate1525 = BloodGate.LightningVisual_line_gate1.observe(length < .015);
		if (gate1525.probe == 2) gate1525 = gate1525.observe(length > 16);
		if (gate1525.accept()) return;
		long seed = Double.doubleToLongBits(from.getX() + from.getY() * 31 + from.getZ() * 997)
				^ pattern(boltMotion, frame);
		List<Location> points = path(from, to, seed);
        if (root != null) points.set(0, root);
        stroke(points, .05f);
        if (length >= 2) {
            List<Location> second = path(from, to, seed + 719);
            if (root != null) second.set(0, root);
            stroke(second, .04f);
        }
		Vector direction = difference(from, to).normalize();
		Vector right = right(direction);
		Vector up = right.clone().crossProduct(direction).normalize();
		Random random = new Random(seed + 313);
		for (int index = 3; index < points.size() - 1; index += 4) {
			if (random.nextDouble() >= .6) continue;
			Location origin = points.get(index);
			Location tip = origin.clone().add(direction.clone().multiply(Math.min(2, length * .3)))
					.add(right.clone().multiply(random.nextBoolean() ? .65 : -.65))
					.add(up.clone().multiply((random.nextDouble() - .5) * .8));
			stroke(path(origin, tip, seed + index), .031f);
		}
	}

	void spark(Location at, long frame) {
		Vector direction = lightning.getPlayer().getEyeLocation().getDirection();
		Vector right = right(direction);
		Vector up = right.clone().crossProduct(direction).normalize();
		long seed = pattern(chargeMotion, frame);
		Random random = new Random(seed);
		for (int index = 0; index < 3; index++) {
			double angle = random.nextDouble() * 2 * Math.PI;
			Vector offset = right.clone().multiply(Math.cos(angle) * .5)
					.add(up.clone().multiply(Math.sin(angle) * .5));
			stroke(path(at.clone().subtract(offset.clone().multiply(.5)), at.clone().add(offset), seed + index * 71),
					.035f);
		}
	}

	private int[] strokePolicy;
	private final double[] strokeGeometry = new double[4];

	private void stroke(List<Location> points, float width) {
		if (strokePolicy == null) {
			int[] policy = new int[56];
			if (!BloodRules.electrocast_display(policy, strokeGeometry)) throw new IllegalStateException("Lightning display policy");
			strokePolicy = policy;
		}
		int frame = (closed ? 1 : 0) | (used >= CAST_LIMIT ? 2 : 0) | (draw ? 4 : 0) | (pathIndex < CAST_LIMIT ? 8 : 0);
		int capacity = strokePolicy[40 + frame];
		if (capacity < 0) return;
		// Adjacent segments must agree at the joints. Never slow the whole bolt by its end points.
		int path = pathIndex++;
		DisplayMotion.Path branch = null;
		boolean publish = false;
		if (capacity != 0) {
			while (strokes.size() <= path) strokes.add(new DisplayMotion.Path(capacity));
			branch = strokes.get(path);
			for (int i = 0; i < points.size(); i++) branch.put(i, points.get(i));
			publish = branch.draw(points.size());
		}
		for (int index = 1; index < points.size(); index++)
			segment(points.get(index - 1), points.get(index), width, branch, publish);
	}

	private void segment(Location from, Location to, float width, DisplayMotion.Path branch, boolean publish) {
		var gate1526 = BloodGate.LightningVisual_segment_gate1.observe(closed);
		if (gate1526.probe == 2) gate1526 = gate1526.observe(used >= CAST_LIMIT - (catchFlash == null ? 0 : catchFlash.displays.size()));
		if (gate1526.accept()) return;
		var gate1527 = BloodGate.LightningVisual_segment_gate2.observe(lightning.allowed(from));
		if (gate1527.probe == 2) gate1527 = gate1527.observe(lightning.allowed(to));
		if (gate1527.probe == 3) gate1527 = gate1527.observe(closed);
		if (gate1527.accept()) return;
		Vector delta = difference(from, to);
		float length = (float) delta.length();
		var gate1528 = BloodGate.LightningVisual_segment_gate3.observe(length < (float) strokeGeometry[0]);
		if (gate1528.probe == 2) gate1528 = gate1528.observe(length > (float) strokeGeometry[1]);
		if (gate1528.accept()) return;
		double along = strokeGeometry[2];
		Location middle = from.clone().add(delta.getX() * along, delta.getY() * along, delta.getZ() * along).setDirection(delta);
		try {
			boolean supported = supportsDisplays;
			var gate1529 = BloodGate.LightningVisual_segment_gate4.observe(supported);
			if (gate1529.probe == 2) gate1529 = gate1529.observe(used < displays.size());
			if (gate1529.probe == 3) gate1529 = gate1529.observe(displays.get(used).display.isValid());
			if (gate1529.accept()) {
				displays.remove(used);
				allocated--;
			}
			int slot = (supported ? 1 : 0) | (used == displays.size() ? 2 : 0) | (allocated >= GLOBAL_LIMIT ? 4 : 0);
			int action = strokePolicy[32 + slot];
			if (action == BloodRules.ELECTROCAST_OP_KEEP) return;
			if (action != BloodRules.ELECTROCAST_OP_PARTICLE) {
				if (action == BloodRules.ELECTROCAST_OP_SPAWN) {
					BlockDisplay display = DisplaySpawn.block(middle, piece -> {
						piece.setPersistent(false);
						piece.setBlock(Material.LIGHT_BLUE_CONCRETE_POWDER.createBlockData());
						piece.setBrightness(new Display.Brightness(15, 15));
						// Smooth travel. Spark lengths switch instantly, as in the original flash.
						piece.setTeleportDuration(DisplayMotion.TICKS);
					});
					// Spawn hooks can cancel this display or retire its entire owning cast.
					var liveBranch487 = BloodGate.LightningVisual_segment_branch1.observe(closed);
					if (liveBranch487.probe == 2) liveBranch487 = liveBranch487.observe(allocated >= GLOBAL_LIMIT);
					if (liveBranch487.probe == 3) liveBranch487 = liveBranch487.observe(display.isValid());
					if (liveBranch487.accept()) {
						display.remove();
						return;
					}
					displays.add(new Stroke(display));
					allocated++;
				}
				Stroke stroke = displays.get(used++);
				BlockDisplay display = stroke.display;
				int flags = (stroke.shown ? 1 : 0) | (draw ? 2 : 0) | (publish ? 4 : 0) | (branch != null ? 8 : 0);
				var liveBranch488 = BloodGate.LightningVisual_segment_branch2.observe(stroke.shape != null);
				if (liveBranch488.probe == 2) liveBranch488 = liveBranch488.observe(stroke.shape.getScale().x == width);
				if (liveBranch488.accept()) flags |= 16;
				int pose = strokePolicy[flags];
				if (pose == BloodRules.ELECTROCAST_OP_KEEP) return;
				if (pose == BloodRules.ELECTROCAST_OP_INTERPOLATE) branch.interpolate(display);
				else if (display.getTeleportDuration() != DisplayMotion.TICKS) display.setTeleportDuration(DisplayMotion.TICKS);
				float span = length + width + (float) strokeGeometry[3];
				float origin = stroke.anchor(middle, width, span);
				var gate1530 = BloodGate.LightningVisual_segment_gate5.observe(display.teleport(middle));
				if (gate1530.probe == 2) gate1530 = gate1530.observe(closed);
				if (gate1530.probe == 3) gate1530 = gate1530.observe(display.isValid());
				if (gate1530.accept()) {
					var gate1531 = BloodGate.LightningVisual_segment_gate6.observe(closed);
					if (gate1531.probe == 2) gate1531 = gate1531.observe(displays.remove(stroke));
					if (gate1531.accept()) {
						allocated--;
						used--;
						display.remove();
					}
					return;
				}
				stroke.show(width, span, origin);
				return;
			}
		} catch (LinkageError unavailable) {
			supportsDisplays = false;
			retireDisplays();
		}
		used++;
		from.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, from, 1, 0, 0, 0, 0);
	}

	private static Vector difference(Location from, Location to) {
		return new Vector(to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ());
	}

	private static List<Location> path(Location from, Location to, long seed) {
		double length = from.distance(to);
		Vector delta = difference(from, to);
		Vector direction = delta.clone().normalize();
		Vector right = right(direction);
		Vector up = right.clone().crossProduct(direction).normalize();
		int count = Math.clamp((int) Math.ceil(length / .6), BloodTuning.Rule_LightningVisual_Bounds_Samples_Min, BloodTuning.Rule_LightningVisual_Bounds_Samples_Max);
		Random random = new Random(seed);
		List<Location> points = new ArrayList<>(count + 1);
		points.add(from);
		double[] basis = {from.getX(), from.getY(), from.getZ(), delta.getX(), delta.getY(), delta.getZ(),
				right.getX(), right.getY(), right.getZ(), up.getX(), up.getY(), up.getZ()};
		double[] knots = new double[(count - 1) * 3];
		for (int index = 1; index < count; index++) {
			int i = (index - 1) * 3;
			knots[i] = random.nextDouble();
			knots[i + 1] = random.nextDouble();
			knots[i + 2] = Math.sin(Math.PI * ((double) index / count));
		}
		BloodRules.heat_lightning_path(length, count, basis, knots);
		for (int i = 0; i < knots.length; i += 3) {
			Location point = from.clone();
			point.setX(knots[i]);
			point.setY(knots[i+1]);
			point.setZ(knots[i+2]);
			points.add(point);
		}
		points.add(to);
		return points;
	}

	static Vector right(Vector direction) {
		return direction.clone().crossProduct(Math.abs(direction.getY()) > .9 ? new Vector(1, 0, 0) : new Vector(0, 1, 0))
				.normalize();
	}

	@Override
	public void close() {
		closed = true;
		clearFlash();
		retireDisplays();
	}

	private void retireDisplays() {
		List<Stroke> retired = List.copyOf(displays);
		allocated -= displays.size();
		displays.clear();
		used = 0;
		for (Stroke stroke : retired) stroke.display.remove();
	}
}
