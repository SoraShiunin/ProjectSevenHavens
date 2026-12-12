package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms.Arm;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.Vector;

/** A surface and its exact block state belong to the hand that made contact. */
final class ArmAnchor {
	private final Block surface;
	private final BlockData state;
	private final Location point;
	private final Vector normal;
	private final double range;
	private Location hold;

	private ArmAnchor(Block surface, Location point, Vector normal, double range, Location hold) {
		this.surface = surface;
		this.state = surface.getBlockData();
		this.point = point;
		this.normal = normal;
		this.range = range;
		this.hold = hold;
	}

	static ArmAnchor aim(WaterArms arms, boolean cling, double range) {
		if (!Double.isFinite(range) || range <= 0) return null;
		range = Math.min(128, range);
		Location eye = arms.getPlayer().getEyeLocation();
		Vector look = eye.getDirection();
		if (!loaded(arms, eye, eye.clone().add(look.clone().multiply(range)))) return null;
		var hit = eye.getWorld().rayTraceBlocks(eye, look, range, FluidCollisionMode.NEVER, true);
		if (hit != null && hit.getHitBlock() != null && hit.getHitBlockFace() != null) {
			Block block = hit.getHitBlock();
			if (!suitable(arms, block, cling)) return null;
			Vector normal = hit.getHitBlockFace().getDirection();
			Location point = hit.getHitPosition().add(normal.clone().multiply(.08)).toLocation(eye.getWorld());
			return new ArmAnchor(block, point, normal, range, cling ? arms.getPlayer().getLocation() : null);
		}
		if (cling) return null;
		// With empty space in the crosshair, try a visible foothold ahead of the caster.
		Location feet = arms.getPlayer().getLocation();
		feet.setPitch(0);
		for (int distance = 5; distance >= 2; --distance) {
			Location start = feet.clone().add(feet.getDirection().multiply(distance));
			for (int depth = 0; depth <= 3; ++depth) {
				Location cell = start.clone().subtract(0, depth, 0);
				if (!arms.loaded(cell) || !suitable(arms, cell.getBlock(), false)) continue;
				Location point = cell.getBlock().getLocation().add(.5, 1.08, .5);
				if (eye.distanceSquared(point) <= range * range && clear(arms, eye, point)) {
					return new ArmAnchor(cell.getBlock(), point, new Vector(0, 1, 0), range, null);
				}
			}
		}
		return null;
	}

	private static boolean suitable(WaterArms arms, Block block, boolean cling) {
		return arms.loaded(block.getLocation()) && block.getType() != Material.BARRIER
				&& block.getType().isSolid() && !block.getCollisionShape().getBoundingBoxes().isEmpty()
				&& !TempBlock.isTempBlock(block) && (cling || !(block.getState() instanceof TileState))
				&& !GeneralMethods.isRegionProtectedFromBuild(arms, block.getLocation());
	}

	private static boolean loaded(WaterArms arms, Location from, Location to) {
		if (!arms.loaded(from) || from.getWorld() != to.getWorld()) return false;
		for (int x = Math.min(from.getBlockX(), to.getBlockX()) >> 4; x <= Math.max(from.getBlockX(), to.getBlockX()) >> 4; ++x) {
			for (int z = Math.min(from.getBlockZ(), to.getBlockZ()) >> 4; z <= Math.max(from.getBlockZ(), to.getBlockZ()) >> 4; ++z) {
				if (!from.getWorld().isChunkLoaded(x, z)) return false;
			}
		}
		return true;
	}

	private static boolean clear(WaterArms arms, Location from, Location to) {
		if (!arms.loaded(to) || !loaded(arms, from, to)) return false;
		Vector delta = to.toVector().subtract(from.toVector());
		double distance = delta.length();
		if (distance > .001 && from.getWorld().rayTraceBlocks(from, delta.clone().normalize(), distance,
				FluidCollisionMode.NEVER, true) != null) return false;
		int samples = Math.max(1, (int) Math.ceil(distance * 5));
		for (int i = 0; i <= samples; i++) {
			Location cell = from.clone().add(delta.clone().multiply(i / (double) samples));
			if (GeneralMethods.isRegionProtectedFromBuild(arms, cell)) return false;
		}
		return !AirShield.blocksAttack(arms, from, to);
	}

	boolean valid(WaterArms arms, Arm hand) {
		if (!arms.hasFormedFreezeArms() || arms.getPlayer().isSneaking()
				|| !arms.getPlayer().hasPermission("bending.ability.WaterArms." + (hold == null ? "Grapple" : "Cling"))
				|| !suitable(arms, surface, hold != null) || !state.equals(surface.getBlockData())) return false;
		Location shoulder = arms.shoulder(hand);
		return shoulder.distanceSquared(point) <= range * range && clear(arms, shoulder, point);
	}

	boolean render(WaterArms arms, Arm hand, double extension) {
		Location root = arms.shoulder(hand);
		Vector delta = point.toVector().subtract(root.toVector());
		double length = delta.length();
		int links = Math.max(1, (int) Math.ceil(length * 2));
		Block previous = null;
		for (int i = 1; i < links && i * length <= extension * links; i++) {
			Block cell = root.clone().add(delta.clone().multiply(i / (double) links)).getBlock();
			if (!cell.equals(previous) && cell.isEmpty()) {
				arms.addBlock(cell, Material.WATER.createBlockData(), 100);
				arms.addToArm(cell, hand);
			}
			previous = cell;
		}
		return extension >= length;
	}

	boolean tick(WaterArms arms, Arm hand) {
		if (!valid(arms, hand)) return false;
		var player = arms.getPlayer();
		Vector velocity;
		if (hold == null) {
			if (arms.shoulder(hand).distanceSquared(point) < 1.8 * 1.8) return false;
			velocity = point.toVector().subtract(player.getLocation().toVector());
			if (velocity.lengthSquared() > .75 * .75) velocity.normalize().multiply(.75);
		} else {
			var movement = new Vector();
			try {
				var input = player.getCurrentInput();
				var look = player.getEyeLocation();
				look.setPitch(0);
				Vector facing = look.getDirection();
				Vector right = new Vector(-facing.getZ(), 0, facing.getX());
				movement.add(facing.multiply((input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0)));
				movement.add(right.multiply((input.isRight() ? 1 : 0) - (input.isLeft() ? 1 : 0)));
				if (input.isJump()) movement.setY(1);
			} catch (LinkageError unavailable) {
				// Servers without directional input still allow holding and detaching.
			}
			if (movement.lengthSquared() > 1) movement.normalize();
			movement.subtract(normal.clone().multiply(movement.dot(normal)));
			double speed = WaterArms.getConfig().getDouble("Abilities.Water.WaterArms.Whip.Cling.Speed", .2);
			Location next = hold.clone().add(movement.multiply(Double.isFinite(speed) ? Math.clamp(speed, 0, .5) : .2));
			if (next.clone().add(0, 1.2, 0).distanceSquared(point) <= range * range
					&& arms.allowedMovement(player, next.toVector().subtract(player.getLocation().toVector()))) hold = next;
			velocity = hold.toVector().subtract(player.getLocation().toVector());
			if (velocity.lengthSquared() > .16) velocity.normalize().multiply(.4);
		}
		if (!GeneralMethods.trySetVelocity(arms, player, velocity, (target, actual) ->
				target == player && valid(arms, hand) && arms.allowedMovement(player, actual))) return false;
		player.setFallDistance(0);
		render(arms, hand, range);
		return true;
	}
}
