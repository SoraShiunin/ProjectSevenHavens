package com.projectsevenhavens.firebending.lightning;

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
	private static final int CAST_LIMIT = 192;
	private static final int GLOBAL_LIMIT = 768;
	private static int allocated;
	private final LightningAbility lightning;
	private final List<BlockDisplay> displays = new ArrayList<>();
	private int used;
	private double rotation;
	private boolean supportsDisplays = true;
	private boolean closed;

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
		used = 0;
	}

	void end() {
		if (closed) return;
		for (int index = used; index < displays.size(); index++) {
			displays.get(index).setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
					new Vector3f(), new Quaternionf()));
		}
	}

	void line(Location from, Location to, long frame) {
		double length = from.distance(to);
		if (length < .015 || length > 16) return;
		long seed = Double.doubleToLongBits(from.getX() + from.getY() * 31 + from.getZ() * 997)
				^ Math.floorDiv(frame, 3);
		List<Location> points = path(from, to, seed);
		stroke(points, .05f);
		if (length >= 2) stroke(path(from, to, seed + 719), .04f);
		Vector direction = to.toVector().subtract(from.toVector()).normalize();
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
		long seed = Math.floorDiv(frame, 3);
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
		for (int index = 1; index < points.size(); index++) segment(points.get(index - 1), points.get(index), width);
	}

	private void segment(Location from, Location to, float width) {
		if (closed || used >= CAST_LIMIT) return;
		if (!lightning.allowed(from) || !lightning.allowed(to) || closed) return;
		Vector delta = to.toVector().subtract(from.toVector());
		float length = (float) delta.length();
		if (length < .015f || length > 16) return;
		Location middle = from.clone().add(delta.clone().multiply(.5)).setDirection(delta);
		if (supportsDisplays) {
			try {
				if (used < displays.size() && !displays.get(used).isValid()) {
					displays.remove(used);
					allocated--;
				}
				if (used == displays.size()) {
					if (allocated >= GLOBAL_LIMIT) return;
					BlockDisplay display = from.getWorld().spawn(middle, BlockDisplay.class, piece -> {
						piece.setPersistent(false);
						piece.setBlock(Material.LIGHT_BLUE_CONCRETE_POWDER.createBlockData());
						piece.setBrightness(new Display.Brightness(15, 15));
						piece.setInterpolationDuration(0);
					});
					// Spawn hooks can cancel this display or retire its entire owning cast.
					if (closed || allocated >= GLOBAL_LIMIT || !display.isValid()) {
						display.remove();
						return;
					}
					displays.add(display);
					allocated++;
				}
				BlockDisplay display = displays.get(used++);
				if (!display.teleport(middle) || closed || !display.isValid()) {
					if (!closed && displays.remove(display)) {
						allocated--;
						used--;
						display.remove();
					}
					return;
				}
				float span = length + width + .02f;
				display.setTransformation(new Transformation(new Vector3f(-width / 2, -width / 2, -span / 2),
						new Quaternionf(), new Vector3f(width, width, span), new Quaternionf()));
				return;
			} catch (LinkageError unavailable) {
				supportsDisplays = false;
				retireDisplays();
			}
		}
		used++;
		from.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, from, 1, 0, 0, 0, 0);
	}

	private static List<Location> path(Location from, Location to, long seed) {
		double length = from.distance(to);
		Vector delta = to.toVector().subtract(from.toVector());
		Vector direction = delta.clone().normalize();
		Vector right = right(direction);
		Vector up = right.clone().crossProduct(direction).normalize();
		int count = Math.clamp((int) Math.ceil(length / .6), 2, 24);
		Random random = new Random(seed);
		List<Location> points = new ArrayList<>();
		points.add(from);
		double x = 0;
		double y = 0;
		for (int index = 1; index < count; index++) {
			x = x * .45 + (random.nextDouble() - .5) * .4;
			y = y * .45 + (random.nextDouble() - .5) * .4;
			double fraction = (double) index / count;
			double envelope = Math.sin(Math.PI * fraction) * Math.min(1, length);
			points.add(from.clone().add(delta.clone().multiply(fraction)).add(right.clone().multiply(x * envelope))
					.add(up.clone().multiply(y * envelope)));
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
		List<BlockDisplay> retired = List.copyOf(displays);
		allocated -= displays.size();
		displays.clear();
		used = 0;
		for (BlockDisplay display : retired) display.remove();
	}
}
