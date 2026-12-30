package com.projectsevenhavens.waterbending.multiabilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
	private double rangeSquared;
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

	private static ArmAnchor bind(Block block, Location point, Vector normal, double range, double squared, Location hold) {
		ArmAnchor anchor = new ArmAnchor(block, point, normal, range, hold);
		anchor.rangeSquared = squared;
		return anchor;
	}

	static ArmAnchor aim(WaterArms arms, boolean cling, double range) {
		double[] limits = new double[5];
		range = BloodRules.finalafloat_anchor(range, cling, limits);
		if (range == 0) return null;
		Location eye = GeneralMethods.getBendingEye(arms.getPlayer());
		Vector look = eye.getDirection();
		if (!loaded(arms, eye, eye.clone().add(look.clone().multiply(range)))) return null;
		var hit = eye.getWorld().rayTraceBlocks(eye, look, range, FluidCollisionMode.NEVER, true);
		var gate2914 = BloodGate.ArmAnchor_aim_gate1.observe(hit != null);
		if (gate2914.probe == 2) gate2914 = gate2914.observe(hit.getHitBlock() != null);
		if (gate2914.probe == 3) gate2914 = gate2914.observe(hit.getHitBlockFace() != null);
		if (gate2914.accept()) {
			Block block = hit.getHitBlock();
			if (!suitable(arms, block, cling)) return null;
			Vector normal = hit.getHitBlockFace().getDirection();
			Location point = hit.getHitPosition().add(normal.clone().multiply(limits[1])).toLocation(eye.getWorld());
			return bind(block, point, normal, range, limits[0], cling ? arms.getPlayer().getLocation() : null);
		}
		if (limits[4] == 0) return null;
		// With empty space in the crosshair, try a visible foothold ahead of the caster.
		Location feet = GeneralMethods.getBendingPosition(arms.getPlayer());
		feet.setPitch(0);
		Vector forward = feet.getDirection();
		double[] cells = new double[16 * 3];
		int count = BloodRules.limbs_footholds(feet.getX(), feet.getY(), feet.getZ(),
				forward.getX(), forward.getY(), forward.getZ(), cells);
		for (int i = 0; i < count; ++i) {
			Location cell = feet.clone();
			cell.setX(cells[3*i]);
			cell.setY(cells[3*i + 1]);
			cell.setZ(cells[3*i + 2]);
			var gate2915 = BloodGate.ArmAnchor_aim_gate2.observe(arms.loaded(cell));
			if (gate2915.probe == 2) gate2915 = gate2915.observe(suitable(arms, cell.getBlock(), false));
			if (gate2915.accept()) continue;
			Location point = cell.getBlock().getLocation().add(limits[2], limits[3], limits[2]);
			var gate2916 = BloodGate.ArmAnchor_aim_gate3.observe(eye.distanceSquared(point) <= limits[0]);
			if (gate2916.probe == 2) gate2916 = gate2916.observe(clear(arms, eye, point));
			if (gate2916.accept()) {
				return bind(cell.getBlock(), point, new Vector(0, 1, 0), range, limits[0], null);
			}
		}
		return null;
	}

	static ArmAnchor contact(WaterArms arms, Location previous, Location next, double range) {
		if (!loaded(arms, previous, next)) return null;
		double[] ray = new double[8];
		double distance = BloodRules.finalafloat_contact(previous.getX(), previous.getY(), previous.getZ(),
				next.getX(), next.getY(), next.getZ(), range, ray);
		if (distance == 0) return null;
		var hit = previous.getWorld().rayTraceBlocks(previous, new Vector(ray[3], ray[4], ray[5]), distance, FluidCollisionMode.NEVER, true);
		var effectGate545 = BloodGate.ArmAnchor_contact_effect1.observe(hit == null);
		if (effectGate545.probe == 2) effectGate545 = effectGate545.observe(hit.getHitBlock() == null);
		if (effectGate545.probe == 3) effectGate545 = effectGate545.observe(hit.getHitBlockFace() == null);
		if (effectGate545.probe == 4) effectGate545 = effectGate545.observe(suitable(arms, hit.getHitBlock(), false));
		if (effectGate545.accept())
			return null;
		Vector normal = hit.getHitBlockFace().getDirection();
		Location point = hit.getHitPosition().add(normal.clone().multiply(ray[7])).toLocation(previous.getWorld());
		return bind(hit.getHitBlock(), point, normal, range, ray[6], null);
	}

	private static boolean suitable(WaterArms arms, Block block, boolean cling) {
		var policy = BloodGate.ArmAnchor_suitable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> arms.loaded(block.getLocation());
		        case 2 -> block.getType() != Material.BARRIER;
		        case 3 -> block.getType().isSolid();
		        case 4 -> block.getCollisionShape().getBoundingBoxes().isEmpty();
		        case 5 -> TempBlock.isTempBlock(block);
		        case 6 -> cling;
		        case 7 -> block.getState() instanceof TileState;
		        case 8 -> GeneralMethods.isRegionProtectedFromBuild(arms, block.getLocation());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean loaded(WaterArms arms, Location from, Location to) {
		if (!arms.loaded(from) || from.getWorld() != to.getWorld()) return false;
		int[] bounds = new int[4];
		if (!BloodRules.combustionflight_chunks(from.getBlockX(), from.getBlockZ(), to.getBlockX(), to.getBlockZ(), bounds)) return false;
		for (int x = bounds[0]; x <= bounds[1]; ++x) {
			for (int z = bounds[2]; z <= bounds[3]; ++z) {
				if (!from.getWorld().isChunkLoaded(x, z)) return false;
			}
		}
		return true;
	}

	static boolean clear(WaterArms arms, Location from, Location to) {
		if (!arms.loaded(to) || !loaded(arms, from, to)) return false;
		double[] ray = new double[6];
		double distance = BloodRules.armswing_ray(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), false, ray);
		if (distance > 0) {
			var hit = from.getWorld().rayTraceBlocks(from, new Vector(ray[3], ray[4], ray[5]), distance, FluidCollisionMode.NEVER, true);
			var gate2917 = BloodGate.ArmAnchor_clear_gate1.observe(hit != null);
			if (gate2917.probe == 2) gate2917 = gate2917.observe(to.getBlock().equals(hit.getHitBlock()));
			if (gate2917.probe == 3) gate2917 = gate2917.observe(arms.ownsIceTip(to.getBlock()));
			if (gate2917.accept()) return false;
		}
		final int batch = 32;
		double[] path = new double[batch * 3];
		int samples = BloodRules.limbs_track(ray[0], ray[1], ray[2], false, 0, path);
		for (int i = 0; i <= samples; i++) {
			int at = i % batch * 3;
			var effectGate546 = BloodGate.ArmAnchor_clear_effect1.observe(at == 0);
			if (effectGate546.probe == 2) effectGate546 = effectGate546.observe(i > 0);
			if (effectGate546.accept()) BloodRules.limbs_track(ray[0], ray[1], ray[2], false, i, path);
			Location cell = from.clone().add(path[at], path[at + 1], path[at + 2]);
			if (GeneralMethods.isRegionProtectedFromBuild(arms, cell)) return false;
		}
		return !AirShield.blocksAttack(arms, from, to);
	}

	boolean valid(WaterArms arms, Arm hand) {
		var liveBranch752 = BloodGate.ArmAnchor_valid_branch1.observe(arms.hasFormedFreezeArms());
		if (liveBranch752.probe == 2) liveBranch752 = liveBranch752.observe(arms.getPlayer().isSneaking());
		if (liveBranch752.probe == 3) liveBranch752 = liveBranch752.observe(arms.getPlayer().hasPermission("bending.ability.WaterArms." + (hold == null ? "Grapple" : "Cling")));
		if (liveBranch752.probe == 4) liveBranch752 = liveBranch752.observe(suitable(arms, surface, hold != null));
		if (liveBranch752.probe == 5) liveBranch752 = liveBranch752.observe(state.equals(surface.getBlockData()));
		if (liveBranch752.accept()) return false;
		Location shoulder = arms.shoulder(hand);
		var decision1376 = BloodGate.ArmAnchor_valid_decision1.observe(shoulder.distanceSquared(point) <= rangeSquared);
		if (decision1376.probe == 2) decision1376 = decision1376.observe(clear(arms, shoulder, point));
		return decision1376.accept();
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
			double[] motion = new double[5];
			int stage = BloodRules.armswing_pull(feet.getX(), feet.getY(), feet.getZ(), player.getHeight(),
					point.getX(), point.getY(), point.getZ(), bestDistance, stalledTicks, motion);
			bestDistance = motion[3];
			stalledTicks = (int) motion[4];
			if (stage < 0) return false;
			reached = stage == 1;
			velocity = new Vector(motion[0], motion[1], motion[2]);
		} else {
			if (arms.moving) return true;
			var facing = new Vector();
			boolean forward = false, backward = false, right = false, left = false;
			boolean jump = false;
			try {
				var input = player.getCurrentInput();
				var look = GeneralMethods.getBendingEye(player);
				look.setPitch(0);
				facing = look.getDirection();
				boolean ahead = input.isForward();
				backward = input.isBackward();
				forward = ahead;
				boolean sideways = input.isRight();
				left = input.isLeft();
				right = sideways;
				jump = input.isJump();
			} catch (LinkageError unavailable) {
				// Servers without directional input still allow holding and detaching.
			}
			double speed = WaterArms.getConfig().getDouble("Abilities.Water.WaterArms.Whip.Cling.Speed", BloodTuning.Read_Water_WaterArms_Whip_Cling_Speed);
			Location feet = player.getLocation();
			double[] slide = {hold.getX(), hold.getY(), hold.getZ(), facing.getX(), facing.getY(), facing.getZ()};
			if (BloodRules.aqua_cling(forward, backward, right, left, jump, normal.getX(), normal.getY(), normal.getZ(),
					speed, new double[]{point.getX(), point.getY(), point.getZ(), range,
							feet.getX(), feet.getY(), feet.getZ()}, slide)) {
				hold.setX(slide[0]);
				hold.setY(slide[1]);
				hold.setZ(slide[2]);
			}
			velocity = new Vector(slide[3], slide[4], slide[5]);
		}
		if (!GeneralMethods.tryDirectMotion(arms, player, velocity, (target, actual) ->
				target == player && valid(arms, hand) && arms.allowedMovement(player, actual))) return false;
		arms.moving = true;
		player.setFallDistance(0);
		// Even a close anchor gives one last pull before detaching.
		return !reached;
	}
}
