package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.GeneralMethods;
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
	private static final int CAST_LIMIT = 192;
	private static final int GLOBAL_LIMIT = 768;
	private static int allocated;
	private final LightningAbility lightning;
	private final List<Stroke> displays = new ArrayList<>();
	private final List<DisplayMotion.Path> strokes = new ArrayList<>();
	private int used, pathIndex;
	private double rotation;
	private boolean supportsDisplays = true;
	private boolean closed;

	// Each stroke has the same geometry for several frames of a stationary bolt.
	// Reapply it after the teleport hook, but never mutate a transform already sent.
	private static final class Stroke {
		private static final Transformation HIDDEN = new Transformation(new Vector3f(), new Quaternionf(),
				new Vector3f(), new Quaternionf());
		final BlockDisplay display;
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
			if (shape == null || shape.getScale().x != width) return centered;
			float previous = shape.getTranslation().z;
			double shift = (double) centered - previous;
			if (shift == 0 || Math.abs(shift) > .125 || display.getBillboard() != Display.Billboard.FIXED
					|| (display.getTeleportDuration() != DisplayMotion.TICKS && display.getTeleportDuration() != DisplayMotion.QUIET_TICKS)
					|| display.getInterpolationDuration() != 0) return centered;
			double yaw = renderedAngle(middle.getYaw()), pitch = renderedAngle(middle.getPitch());
			double horizontal = Math.cos(pitch) * shift;
			double x = middle.getX() - Math.sin(yaw) * horizontal;
			double y = middle.getY() - Math.sin(pitch) * shift;
			double z = middle.getZ() + Math.cos(yaw) * horizontal;
			if (Location.locToBlock(x) != middle.getBlockX() || Location.locToBlock(y) != middle.getBlockY()
					|| Location.locToBlock(z) != middle.getBlockZ()) return centered;
			middle.setX(x);
			middle.setY(y);
			middle.setZ(z);
			return previous;
		}

		void show(float width, float span, float origin) {
			if (shape == null || shape.getScale().x != width || shape.getScale().z != span
					|| shape.getTranslation().z != origin) {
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
		used = pathIndex = 0;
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
		if (length < .015 || length > 16) return;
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

	private void stroke(List<Location> points, float width) {
		if (closed || used >= CAST_LIMIT) return;
		// Adjacent segments must agree at the joints. Never slow the whole bolt by its end points.
		int path = pathIndex++;
		DisplayMotion.Path branch = null;
		boolean publish = false;
		if (draw && path < CAST_LIMIT) {
			while (strokes.size() <= path) strokes.add(new DisplayMotion.Path(25));
			branch = strokes.get(path);
			for (int i = 0; i < points.size(); i++) branch.put(i, points.get(i));
			publish = branch.draw(points.size());
		}
		for (int index = 1; index < points.size(); index++)
			segment(points.get(index - 1), points.get(index), width, branch, publish);
	}

	private void segment(Location from, Location to, float width, DisplayMotion.Path branch, boolean publish) {
		if (closed || used >= CAST_LIMIT) return;
		if (!lightning.allowed(from) || !lightning.allowed(to) || closed) return;
		Vector delta = difference(from, to);
		float length = (float) delta.length();
		if (length < .015f || length > 16) return;
		Location middle = from.clone().add(delta.getX() * .5, delta.getY() * .5, delta.getZ() * .5).setDirection(delta);
		if (supportsDisplays) {
			try {
				if (used < displays.size() && !displays.get(used).display.isValid()) {
					displays.remove(used);
					allocated--;
				}
				if (used == displays.size()) {
					if (allocated >= GLOBAL_LIMIT) return;
					BlockDisplay display = DisplaySpawn.block(middle, piece -> {
						piece.setPersistent(false);
						piece.setBlock(Material.LIGHT_BLUE_CONCRETE_POWDER.createBlockData());
						piece.setBrightness(new Display.Brightness(15, 15));
						// Smooth travel. Spark lengths switch instantly, as in the original flash.
						piece.setTeleportDuration(DisplayMotion.TICKS);
					});
					// Spawn hooks can cancel this display or retire its entire owning cast.
					if (closed || allocated >= GLOBAL_LIMIT || !display.isValid()) {
						display.remove();
						return;
					}
					displays.add(new Stroke(display));
					allocated++;
				}
				Stroke stroke = displays.get(used++);
				BlockDisplay display = stroke.display;
				if (stroke.shown && (!draw || (!publish && branch != null && stroke.shape.getScale().x == width))) return;
				if (stroke.shown && branch != null) branch.interpolate(display);
				else if (display.getTeleportDuration() != DisplayMotion.TICKS) display.setTeleportDuration(DisplayMotion.TICKS);
				float span = length + width + .02f;
				float origin = stroke.anchor(middle, width, span);
				if (!display.teleport(middle) || closed || !display.isValid()) {
					if (!closed && displays.remove(stroke)) {
						allocated--;
						used--;
						display.remove();
					}
					return;
				}
				stroke.show(width, span, origin);
				return;
			} catch (LinkageError unavailable) {
				supportsDisplays = false;
				retireDisplays();
			}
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
		int count = Math.clamp((int) Math.ceil(length / .6), 2, 24);
		Random random = new Random(seed);
		List<Location> points = new ArrayList<>(count + 1);
		points.add(from);
		double x = 0;
		double y = 0;
		for (int index = 1; index < count; index++) {
			x = x * .45 + (random.nextDouble() - .5) * .4;
			y = y * .45 + (random.nextDouble() - .5) * .4;
			double fraction = (double) index / count;
			double envelope = Math.sin(Math.PI * fraction) * Math.min(1, length);
			double a = x * envelope, b = y * envelope;
			points.add(from.clone().add(delta.getX() * fraction, delta.getY() * fraction, delta.getZ() * fraction)
					.add(right.getX() * a, right.getY() * a, right.getZ() * a)
					.add(up.getX() * b, up.getY() * b, up.getZ() * b));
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
