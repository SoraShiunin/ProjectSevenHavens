package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.waterbending.WaterPace;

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
	private double bestDistance = Double.POSITIVE_INFINITY;
	private int stalledTicks;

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
		Location eye = GeneralMethods.getBendingEye(arms.getPlayer());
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
		Location feet = GeneralMethods.getBendingPosition(arms.getPlayer());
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

	static ArmAnchor contact(WaterArms arms, Location previous, Location next, double range) {
		if (!loaded(arms, previous, next)) return null;
		Vector delta = next.toVector().subtract(previous.toVector());
		double distance = delta.length();
		if (distance < .00001) return null;
		var hit = previous.getWorld().rayTraceBlocks(previous, delta.normalize(), distance + .00001, FluidCollisionMode.NEVER, true);
		if (hit == null || hit.getHitBlock() == null || hit.getHitBlockFace() == null || !suitable(arms, hit.getHitBlock(), false))
			return null;
		Vector normal = hit.getHitBlockFace().getDirection();
		Location point = hit.getHitPosition().add(normal.clone().multiply(.08)).toLocation(previous.getWorld());
		return new ArmAnchor(hit.getHitBlock(), point, normal, range, null);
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

	static boolean clear(WaterArms arms, Location from, Location to) {
		if (!arms.loaded(to) || !loaded(arms, from, to)) return false;
		Vector delta = to.toVector().subtract(from.toVector());
		double distance = delta.length();
		if (distance > .001) {
			var hit = from.getWorld().rayTraceBlocks(from, delta.clone().normalize(), distance, FluidCollisionMode.NEVER, true);
			if (hit != null && !(to.getBlock().equals(hit.getHitBlock()) && arms.ownsIceTip(to.getBlock()))) return false;
		}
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

	Location point() {
		return point.clone();
	}

	boolean tick(WaterArms arms, Arm hand) {
		if (!valid(arms, hand)) return false;
		var player = arms.getPlayer();
		Vector velocity;
		boolean reached = false;
		if (hold == null) {
			// The shoulder swings with yaw. Measure arrival against the player's body instead.
			Location feet = player.getLocation();
			velocity = point.toVector().subtract(feet.toVector());
			double distance = velocity.length();
			if (distance < .1) return false;
			if (distance < bestDistance - .05) {
				bestDistance = distance;
				stalledTicks = 0;
			} else if (++stalledTicks >= 8) return false; // A blocked pull must not become Cling.
			Location body = feet.add(0, Math.clamp(velocity.getY(), 0, player.getHeight()), 0);
			reached = body.distanceSquared(point) <= 1.5 * 1.5;
			double pull = WaterPace.UTILITY.scale(.75);
			if (distance > pull) velocity.multiply(pull / distance);
		} else {
			if (arms.moving) return true;
			var movement = new Vector();
			boolean jump = false;
			try {
				var input = player.getCurrentInput();
				var look = GeneralMethods.getBendingEye(player);
				look.setPitch(0);
				Vector facing = look.getDirection();
				Vector right = new Vector(-facing.getZ(), 0, facing.getX());
				movement.add(facing.multiply((input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0)));
				movement.add(right.multiply((input.isRight() ? 1 : 0) - (input.isLeft() ? 1 : 0)));
				jump = input.isJump();
			} catch (LinkageError unavailable) {
				// Servers without directional input still allow holding and detaching.
			}
			if (movement.lengthSquared() > 1) movement.normalize();
			if (jump) movement.setY(1);
			movement.subtract(normal.clone().multiply(movement.dot(normal)));
			double speed = WaterArms.getConfig().getDouble("Abilities.Water.WaterArms.Whip.Cling.Speed", .2);
			Location next = hold.clone().add(movement.multiply(WaterPace.UTILITY.scale(Double.isFinite(speed) ? Math.clamp(speed, 0, .5) : .2)));
			if (next.clone().add(0, 1.2, 0).distanceSquared(point) <= range * range) hold = next;
			velocity = hold.toVector().subtract(player.getLocation().toVector());
			double follow = WaterPace.UTILITY.scale(.4);
			if (velocity.lengthSquared() > follow * follow) velocity.normalize().multiply(follow);
		}
		if (!GeneralMethods.tryDirectMotion(arms, player, velocity, (target, actual) ->
				target == player && valid(arms, hand) && arms.allowedMovement(player, actual))) return false;
		arms.moving = true;
		player.setFallDistance(0);
		// Even a close anchor gives one last pull before detaching.
		return !reached;
	}
}
