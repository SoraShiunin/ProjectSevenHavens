package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.UUID;

import org.bukkit.util.BoundingBox;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.Momentum;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.util.TempBlock;

import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;

public class Catapult extends EarthAbility {

	private double stageTimeMult;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private Location origin;
	private Location target;

	private int stage;
	private long stageStart;
	private boolean charging;
	private double speed;
	private Vector up;
	private double angle;
	private boolean cancelWithAngle;
	private BlockData bentBlockData;
	final int castSlot;
	private final org.bukkit.World castWorld;
	private long fired = -1;
	private Vector launchDirection;
	private final double[] launch = new double[6];
	private Location takeoff;
	private UUID takeoffPartner;
	private TempBlock originalLayer;
	private EarthLayers.Source launchSurface;
	private boolean airborne;
	private LinkedHashMap<Block, ShiftCell> shiftPlan;

	static Catapult pending(Player player) {
		for (Catapult cast : getAbilities(player, Catapult.class))
			{
				var liveBranch274 = BloodGate.Catapult_pending_branch1.observe(cast.isRemoved());
				if (liveBranch274.probe == 2) liveBranch274 = liveBranch274.observe(cast.fired < 0);
				if (liveBranch274.accept()) return cast;
			}
		return null;
	}

	void releaseInput() { charging = false; }

	@Override
	public boolean consumesSustainedStamina() { return BloodGate.Catapult_consumesSustainedStamina.observe(fired < 0).accept(); }

	@Override
	public boolean isCollidable() { return launchSurface == null; }

	public Catapult(final Player player, final boolean sneak) {
		super(player);
		castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
		castWorld = player.getWorld();
		var decision352 = BloodGate.Catapult_Catapult_decision1.observe(bPlayer == null);
		if (decision352.probe == 2) decision352 = decision352.observe(pending(player) != null);
		if (decision352.probe == 3) decision352 = decision352.observe(BloodTuning.Quota_CatapultCasts.admit(getAbilities(Catapult.class).size()));
		if (decision352.accept()) return;
		this.setFields();
		final Block b = loadedBlock(player.getLocation().subtract(0, 1, 0));
		if (!usableGround(b)) {
			return;
		}

		this.bentBlockData = b.getBlockData();

		if (!this.bPlayer.canBend(this)) {
			return;
		}

		this.charging = sneak;
		this.start(false);
	}

	private void setFields() {
		this.stageTimeMult = getConfig().getDouble("Abilities.Earth.Catapult.StageTimeMult");
		this.cooldown = getConfig().getLong("Abilities.Earth.Catapult.Cooldown");
		this.angle = Math.toRadians(getConfig().getDouble("Abilities.Earth.Catapult.Angle"));
		this.cancelWithAngle = getConfig().getBoolean("Abilities.Earth.Catapult.CancelWithAngle");
		this.speed = getConfig().getDouble("Abilities.Earth.Catapult.Speed", BloodTuning.Read_Earth_Catapult_Speed);
		this.stage = 1;
		this.stageStart = 0;
		this.up = new Vector(0, 1, 0);
	}

	private void moveEarth(final Vector apply) {
		final BoundingBox reach = BoundingBox.of(this.origin, 2, 2, 2);
		for (final Entity entity : this.origin.getWorld().getNearbyEntities(this.origin, 2, 2, 2)) {
			var gate541 = BloodGate.Catapult_moveEarth_gate1.observe(isRemoved());
			if (gate541.probe == 2) gate541 = gate541.observe(player.getWorld() != castWorld);
			if (gate541.accept()) return;
			if (!eligibleImpulse(entity, apply, reach)) continue;
			GeneralMethods.trySetVelocity(this, entity, apply.clone(),
					(affected, velocity) -> affected == entity && eligibleImpulse(affected, velocity, reach));
		}
	}

	private boolean eligibleImpulse(Entity entity, Vector velocity, BoundingBox reach) {
		var gate542 = BloodGate.Catapult_eligibleImpulse_gate1.observe(entity == player);
		if (gate542.probe == 2) gate542 = gate542.observe(isRemoved());
		if (gate542.probe == 3) gate542 = gate542.observe(entity.isValid());
		if (gate542.probe == 4) gate542 = gate542.observe(entity.isDead());
		if (gate542.probe == 5) gate542 = gate542.observe(entity.getWorld() != castWorld);
		if (gate542.probe == 6) gate542 = gate542.observe(player.getWorld() != castWorld);
		if (gate542.probe == 7) gate542 = gate542.observe(reach.overlaps(entity.getBoundingBox()));
		if (gate542.accept()) return false;
		int policy = BloodRules.arcpressure_scatter(velocity.getX(), velocity.getY(), velocity.getZ(),
				entity instanceof Player || entity instanceof org.bukkit.entity.Projectile);
		if (policy == 0) return false;
		Entity subject = entity instanceof org.bukkit.entity.Projectile projectile
				&& projectile.getShooter() instanceof org.bukkit.entity.LivingEntity shooter ? shooter : entity;
		var gate543 = BloodGate.Catapult_eligibleImpulse_gate2.observe(subject == player);
		if (gate543.probe == 2) gate543 = gate543.observe(subject.isInvulnerable());
		if (gate543.accept()) return false;
		for (; policy != 0; policy >>>= 4) {
			switch (policy & 15) {
				case BloodRules.ARCPRESSURE_OP_PVP -> {
					if (subject instanceof Player target) {
						var liveBranch275 = BloodGate.Catapult_eligibleImpulse_branch1.observe(castWorld.getPVP());
						if (liveBranch275.probe == 2) liveBranch275 = liveBranch275.observe(player.canSee(target));
						if (liveBranch275.probe == 3) liveBranch275 = liveBranch275.observe(target.getGameMode() == org.bukkit.GameMode.CREATIVE);
						if (liveBranch275.probe == 4) liveBranch275 = liveBranch275.observe(target.getGameMode() == org.bukkit.GameMode.SPECTATOR);
						if (liveBranch275.probe == 5) liveBranch275 = liveBranch275.observe(Commands.invincible.contains(target.getName()));
						if (liveBranch275.accept()) return false;
					}
				}
				case BloodRules.ARCPRESSURE_OP_TEAM -> { if (BendingBoardManager.isTeammate(player, subject)) return false; }
				case BloodRules.ARCPRESSURE_OP_ROUTE -> { return allowedMotion(entity, velocity); }
				default -> throw new IllegalStateException("Unknown Catapult target check");
			}
		}
		return false;
	}

	private boolean allowedMotion(Entity entity, Vector velocity) {
		Location from = entity.getLocation();
		double[] path = new double[32 * 3];
		for (long step = 0;;) {
			int end = com.projectsevenhavens.util.BloodRules.lands_sweep(0, from.getX(), from.getY(), from.getZ(),
					velocity.getX(), velocity.getY(), velocity.getZ(), step, path);
			if (end < 0) return false;
			for (int p = 0; p < end; p += 3) {
				Location sample = from.clone();
				sample.setX(path[p]);
				sample.setY(path[p+1]);
				sample.setZ(path[p+2]);
				var gate544 = BloodGate.Catapult_allowedMotion_gate1.observe(loadedBlock(sample) == null);
				if (gate544.probe == 2) gate544 = gate544.observe(GeneralMethods.isRegionProtectedFromBuild(this, sample));
				if (gate544.accept()) return false;
			}
			if (end < path.length) break;
			step += end / 3;
		}
		var decision353 = BloodGate.Catapult_allowedMotion_decision1.observe(isRemoved());
		if (decision353.probe == 2) decision353 = decision353.observe(player.getWorld() == castWorld);
		if (decision353.probe == 3) decision353 = decision353.observe(entity.getWorld() == castWorld);
		return decision353.accept();
	}

	private record ShiftCell(BlockData before, BlockData after) {}

	private LinkedHashMap<Block, ShiftCell> planShift(final Vector direction) {
		var gate545 = BloodGate.Catapult_ShiftCell_gate1.observe(isRemoved());
		if (gate545.probe == 2) gate545 = gate545.observe(origin.getWorld() != player.getWorld());
		if (gate545.accept()) return null;
		final Block first = loadedBlock(origin.clone().subtract(direction));
		if (!usableGround(first)) return null;
		final Location base = first.getLocation();
		double[] cells = new double[9];
		int count = BloodRules.grip_shift(base.getX(), base.getY(), base.getZ(),
				direction.getX(), direction.getY(), direction.getZ(), cells);
		final Block front = loadedBlock(new Location(base.getWorld(), cells[0], cells[1], cells[2]));
		var gate546 = BloodGate.Catapult_ShiftCell_gate2.observe(front == null);
		if (gate546.probe == 2) gate546 = gate546.observe(front.equals(first));
		if (gate546.probe == 3) gate546 = gate546.observe(wet(front));
		if (gate546.accept()) return null;
		if (front.equals(first.getRelative(org.bukkit.block.BlockFace.UP))
				? !EarthLayers.openSurface(this, front) : !front.isPassable()) return null;

		final var changes = new LinkedHashMap<Block, ShiftCell>();
		Block prior = first;
		BlockData priorState = first.getBlockData();
		changes.put(front, new ShiftCell(front.getBlockData(), priorState));
		for (int i = 1; i < count; i++) {
			int p = i * 3;
			final Block behind = loadedBlock(new Location(base.getWorld(), cells[p], cells[p + 1], cells[p + 2]));
			var gate547 = BloodGate.Catapult_ShiftCell_gate3.observe(behind == null);
			if (gate547.probe == 2) gate547 = gate547.observe(behind.equals(prior));
			if (gate547.probe == 3) gate547 = gate547.observe(usableGround(behind));
			if (gate547.accept()) break;
			final BlockData behindState = behind.getBlockData();
			changes.put(prior, new ShiftCell(priorState, behindState));
			prior = behind;
			priorState = behindState;
		}
		changes.put(prior, new ShiftCell(priorState, org.bukkit.Material.AIR.createBlockData()));
		return changes;
	}

	// Retry only a failed placement. Never substitute newly placed terrain on a later tick.
	private boolean shiftEarth() {
		if (shiftPlan == null) shiftPlan = planShift(launchDirection);
		if (shiftPlan == null) return true;
		for (var change : shiftPlan.entrySet())
			if (!matchesShiftSource(change.getKey(), change.getValue().before())) return true;

		final long duration = BloodRules.grip_lease(getConfig().getLong("Abilities.Earth.Catapult.TerrainRevert", BloodTuning.Read_Earth_Catapult_TerrainRevert));
		final var shifted = new ArrayList<TempBlock>();
		boolean complete = false;
		try {
			for (var change : shiftPlan.entrySet()) {
				final Block block = change.getKey();
				final ShiftCell move = change.getValue();
				if (!matchesShiftSource(block, move.before())) return true;
				if (move.before().equals(move.after())) continue;
				final TempBlock lease = new TempBlock(block, move.after(), duration, this);
				final var stack = TempBlock.getAll(block);
				var liveBranch276 = BloodGate.Catapult_shiftEarth_branch1.observe(stack != null);
				if (liveBranch276.probe == 2) liveBranch276 = liveBranch276.observe(stack.contains(lease));
				if (liveBranch276.accept()) shifted.add(lease);
				var gate548 = BloodGate.Catapult_shiftEarth_gate1.observe(isRemoved());
				if (gate548.probe == 2) gate548 = gate548.observe(TempBlock.get(block) != lease);
				if (gate548.probe == 3) gate548 = gate548.observe(block.getBlockData().equals(move.after()));
				if (gate548.accept()) return false;
			}
			for (TempBlock lease : shifted) {
				final Block block = lease.getBlock();
				var gate549 = BloodGate.Catapult_shiftEarth_gate2.observe(loadedBlock(block.getLocation()) == null);
				if (gate549.probe == 2) gate549 = gate549.observe(TempBlock.get(block) != lease);
				if (gate549.probe == 3) gate549 = gate549.observe(block.getBlockData().equals(lease.getBlockData()));
				if (gate549.accept()) return false;
			}
			var effectGate86 = BloodGate.Catapult_shiftEarth_effect1.observe(shifted.isEmpty());
			if (effectGate86.probe == 2) effectGate86 = effectGate86.observe(shifted.getFirst().getBlock().equals(shiftPlan.firstEntry().getKey()));
			if (effectGate86.accept())
				EarthLayers.settled(shifted.getFirst());
			complete = true;
			return true;
		} finally {
			if (!complete) for (TempBlock lease : shifted.reversed()) lease.revertBlock();
		}
	}

	private boolean matchesShiftSource(final Block block, final BlockData expected) {
		var policy = BloodGate.Catapult_matchesShiftSource;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> block.getWorld() == player.getWorld();
		        case 2 -> loadedBlock(block.getLocation()) != null;
		        case 3 -> GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation());
		        case 4 -> isRemoved();
		        case 5 -> block.getWorld() == player.getWorld();
		        case 6 -> loadedBlock(block.getLocation()) != null;
		        case 7 -> TempBlock.isTempBlock(block);
		        case 8 -> block.getState() instanceof org.bukkit.block.TileState;
		        case 9 -> block.getBlockData().equals(expected);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	// A vertical launch can raise the takeoff cell by one block. Mark its exposed face
	// only after the shift has finished, while this paid cast still owns the contact.
	private boolean markTakeoff() {
		var gate550 = BloodGate.Catapult_markTakeoff_gate1.observe(takeoff == null);
		if (gate550.probe == 2) gate550 = gate550.observe(isRemoved());
		if (gate550.probe == 3) gate550 = gate550.observe(takeoffPartner.equals(TeamLinks.partner(player.getUniqueId())));
		if (gate550.accept()) return false;
		Block floor = loadedBlock(takeoff);
		var liveBranch277 = BloodGate.Catapult_markTakeoff_branch1.observe(floor != null);
		if (liveBranch277.probe == 2) liveBranch277 = liveBranch277.observe(floor.getType().isSolid());
		if (liveBranch277.accept()) floor = loadedBlock(takeoff.clone().subtract(0, 1, 0));
		var gate551 = BloodGate.Catapult_markTakeoff_gate2.observe(usableGround(floor));
		if (gate551.probe == 2) gate551 = gate551.observe(isRemoved());
		if (gate551.probe == 3) gate551 = gate551.observe(loadedBlock(floor.getLocation()) == null);
		if (gate551.accept()) return false;
		TempBlock layer = TempBlock.get(floor);
		var decision354 = BloodGate.Catapult_markTakeoff_decision1.observe(layer != null);
		if (decision354.probe == 2) decision354 = decision354.observe(layer.getAbility().orElse(null) == this);
		boolean owned = decision354.accept();
		long plan = BloodRules.starpush_mark(owned, owned ? 0 : floor.getY(), owned ? 0 : takeoff.getBlockY(), layer == originalLayer);
		double top = Double.NaN;
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 1 -> { if (!bentBlockData.equals(floor.getBlockData())) return false; }
				case 2 -> {
					top = GeneralMethods.collisionTop(floor, takeoff);
					if (!Double.isFinite(top)) return false;
				}
				case 3 -> {
					takeoff.setY(top);
					launchSurface = new EarthLayers.Source(floor);
					TeamContact.sample(this, takeoff);
					return holdsTakeoff();
				}
			}
		}
		return false;
	}

	// No second terrain shift or impulse. Only the unchanged face of this paid launch
	// can be struck, and a delayed movement packet must not count as leaving the ground.
	private boolean holdsTakeoff() {
		var gate552 = BloodGate.Catapult_holdsTakeoff_gate1.observe(isRemoved());
		if (gate552.probe == 2) gate552 = gate552.observe(launchSurface == null);
		if (gate552.probe == 3) gate552 = gate552.observe(player.getWorld() != castWorld);
		if (gate552.accept()) return false;
		int state = com.projectsevenhavens.util.BloodRules.arcpressure_takeoff(getRunningTicks(), fired, airborne, player.isOnGround(),
				player.isFlying(), player.isGliding(), player.isInsideVehicle(), player.isInWater(),
				player.isSwimming(), player.isClimbing());
		// The team window is checked before updating the airborne latch, even on a landing tick.
		var liveBranch278 = BloodGate.Catapult_holdsTakeoff_branch1.observe(state < 0);
		if (liveBranch278.probe == 2) liveBranch278 = liveBranch278.observe(TeamContact.awaitingStrike(this));
		if (liveBranch278.probe == 3) liveBranch278 = liveBranch278.observe(state == 0);
		if (liveBranch278.accept()) return false;
		airborne = state == 2;
		Block floor = loadedBlock(takeoff.clone().subtract(0, .05, 0));
		var decision355 = BloodGate.Catapult_holdsTakeoff_decision1.observe(usableGround(floor));
		if (decision355.probe == 2) decision355 = decision355.observe(isRemoved());
		if (decision355.probe == 3) decision355 = decision355.observe(loadedBlock(takeoff) != null);
		if (decision355.probe == 4) decision355 = decision355.observe(launchSurface.matches(floor));
		if (decision355.probe == 5) decision355 = decision355.observe(GeneralMethods.collisionTop(floor, takeoff) == takeoff.getY());
		if (decision355.probe == 6) decision355 = decision355.observe(floor.equals(takeoff.getBlock()));
		if (decision355.probe == 7) decision355 = decision355.observe(takeoff.getBlock().isPassable());
		if (decision355.probe == 8) decision355 = decision355.observe(wet(takeoff.getBlock()));
		return decision355.accept();
	}

	public boolean liveTakeoff(Location hit) {
		var decision356 = BloodGate.Catapult_liveTakeoff_decision1.observe(holdsTakeoff());
		if (decision356.probe == 2) decision356 = decision356.observe(airborne);
		if (decision356.probe == 3) decision356 = decision356.observe(hit.getWorld() == castWorld);
		if (decision356.probe == 4) decision356 = decision356.observe(BloodRules.grip_face(hit.getBlockX(), hit.getY(), hit.getBlockZ(), takeoff.getBlockX(), takeoff.getY(), takeoff.getBlockZ()));
		return decision356.accept();
	}

	@Override
	public void progress() {
		var decision357 = BloodGate.Catapult_progress_decision1.observe(player.getWorld() == castWorld);
		if (decision357.probe == 2) decision357 = decision357.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		boolean valid = decision357.accept();
		Block b = null;
		int plan = BloodRules.arcpressure_cast(valid, getRunningTicks(), fired, launchSurface != null);
		while (plan != 0) {
			int action = plan & 15;
			plan >>>= 4;
			switch (action) {
				case BloodRules.ARCPRESSURE_OP_CANCEL -> remove();
				case BloodRules.ARCPRESSURE_OP_HOLD -> { if (!holdsTakeoff()) remove(); }
				case BloodRules.ARCPRESSURE_OP_SHIFT -> { if (!shiftEarth()) return; }
				case BloodRules.ARCPRESSURE_OP_MARK -> { if (!markTakeoff()) remove(); }
				case BloodRules.ARCPRESSURE_OP_BOUND -> {
					if (!EarthInput.bound(player, castSlot, getName())) { remove(); return; }
				}
				case BloodRules.ARCPRESSURE_OP_GROUND -> {
					b = loadedBlock(player.getLocation().subtract(0, 1, 0));
					if (!usableGround(b)) { remove(); return; }
					bentBlockData = b.getBlockData();
				}
				case BloodRules.ARCPRESSURE_OP_CHARGE -> plan = BloodRules.arcpressure_charge(charging,
						!charging || stage == 4 || player.isSneaking(), getRunningTicks(), stageStart, stage, stageTimeMult, launch);
				case BloodRules.ARCPRESSURE_OP_RELEASE -> charging = false;
				case BloodRules.ARCPRESSURE_OP_STAGE -> {
					stage = (int) launch[4];
					stageStart = getRunningTicks();
					player.getWorld().spawnParticle(Particle.BLOCK, player.getLocation().add(0, launch[0], 0),
							(int) launch[2], launch[0], launch[1], launch[0], 0, bentBlockData, true);
				}
				case BloodRules.ARCPRESSURE_OP_BURST -> player.getWorld().spawnParticle(Particle.BLOCK,
						player.getLocation().add(0, .8, 0), (int) launch[3], .22, .1, .22, 0, bentBlockData, true);
				case BloodRules.ARCPRESSURE_OP_SOUND -> player.getWorld().playEffect(player.getLocation(), Effect.GHAST_SHOOT, 0, 10);
				case BloodRules.ARCPRESSURE_OP_LAUNCH -> launchFrom(b);
				default -> throw new IllegalStateException("Unknown Catapult phase");
			}
		}
	}

	private void launchFrom(Block b) {
		this.origin = player.getLocation();
		Vector look = GeneralMethods.getBendingEye(player).getDirection();
		var decision358 = BloodGate.Catapult_launchFrom_decision1.observe(bPlayer.canBendIgnoreBinds(this));
		if (decision358.probe == 2) decision358 = decision358.observe(BloodRules.grip_launch(up.angle(GeneralMethods.getBendingEye(player).getDirection()), angle, cancelWithAngle, stage, speed, look.getX(), look.getY(), look.getZ(), origin.getX(), origin.getY(), origin.getZ(), launch));
		if (decision358.accept()) { remove(); return; }
		Vector direction = new Vector(launch[0], launch[1], launch[2]);
		final Vector apply = Momentum.launch(player, new Vector(launch[3], launch[4], launch[5]));
		this.target = this.origin.clone().add(apply);
		if (!Double.isFinite(apply.lengthSquared()) || !allowedMotion(player, apply) || !clearLaunch(apply)
				|| !GeneralMethods.tryDirectMotion(this, player, apply.clone(), (affected, velocity) ->
					affected == player && Double.isFinite(velocity.lengthSquared()) && allowedMotion(player, velocity)
					&& clearLaunch(velocity) && EarthInput.bound(player, castSlot, getName())
					&& usableGround(loadedBlock(origin.clone().subtract(0, 1, 0)))
					&& !isRemoved() && Stamina.spend(this, false))) {
			remove();
			return;
		}
		fired = getRunningTicks();
		launchDirection = direction;
		takeoffPartner = TeamLinks.partner(player.getUniqueId());
		Vector actual = takeoffPartner == null ? null : player.getVelocity();
		int plan = BloodRules.arcpressure_commit(takeoffPartner != null,
				actual == null ? 0 : actual.getX(), actual == null ? 0 : actual.getY(), actual == null ? 0 : actual.getZ());
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.ARCPRESSURE_OP_CAPTURE -> {
					takeoff = origin.clone();
					originalLayer = TempBlock.get(b);
				}
				case BloodRules.ARCPRESSURE_OP_COOLDOWN -> bPlayer.addCooldown(this);
				case BloodRules.ARCPRESSURE_OP_SCATTER -> moveEarth(apply);
				default -> throw new IllegalStateException("Unknown Catapult commitment");
			}
		}
	}

	private static Block loadedBlock(final Location location) {
		final var world = location.getWorld();
		final int y = location.getBlockY();
		var gate553 = BloodGate.Catapult_loadedBlock_gate1.observe(world == null);
		if (gate553.probe == 2) gate553 = gate553.observe(y < world.getMinHeight());
		if (gate553.probe == 3) gate553 = gate553.observe(y >= world.getMaxHeight());
		if (gate553.probe == 4) gate553 = gate553.observe(world.getWorldBorder().isInside(location));
		if (gate553.probe == 5) gate553 = gate553.observe(!world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4));
		if (gate553.accept()) return null;
		return location.getBlock();
	}

	private boolean usableGround(final Block block) {
		var policy = BloodGate.Catapult_usableGround;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> block != null;
		        case 2 -> isEarthbendable(block);
		        case 3 -> wet(block);
		        case 4 -> TempBlock.isTempBlock(block);
		        case 5 -> EarthLayers.settledSource(block);
		        case 6 -> block.getState() instanceof org.bukkit.block.TileState;
		        case 7 -> GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean wet(Block block) {
		return block.isLiquid() || block.getBlockData() instanceof org.bukkit.block.data.Waterlogged data && data.isWaterlogged();
	}

	private boolean clearLaunch(final Vector velocity) {
		final Location eye = player.getEyeLocation();
		double[] path = new double[32 * 3];
		int[] bounds = new int[2 * path.length];
		for (long step = 1;;) {
			int end = BloodRules.grip_clearance(eye.getX(), eye.getY(), eye.getZ(),
					velocity.getX(), velocity.getY(), velocity.getZ(), step, path, bounds);
			if (end < 0) return false;
			for (int p = 0; p < end; p += 3) {
				Location sample = eye.clone();
				sample.setX(path[p]);
				sample.setY(path[p+1]);
				sample.setZ(path[p+2]);
				final BoundingBox box = BoundingBox.of(sample, .25, .25, .25);
				for (int x = bounds[2*p + 0]; x <= bounds[2*p + 1]; x++) {
					for (int z = bounds[2*p + 4]; z <= bounds[2*p + 5]; z++) {
						if (!eye.getWorld().isChunkLoaded(x >> 4, z >> 4)) return false;
						for (int y = bounds[2*p + 2]; y <= bounds[2*p + 3]; y++) {
							if (y < eye.getWorld().getMinHeight() || y >= eye.getWorld().getMaxHeight()) return false;
							final Block block = eye.getWorld().getBlockAt(x, y, z);
							var gate554 = BloodGate.Catapult_clearLaunch_gate1.observe(block.isPassable());
							if (gate554.probe == 2) gate554 = gate554.observe(block.getBoundingBox().overlaps(box));
							if (gate554.accept()) return false;
						}
					}
				}
			}
			if (end < path.length) break;
			step += end / 3;
		}
		return true;
	}

	@Override
	public String getName() {
		return "Catapult";
	}

	@Override
	public Location getLocation() {
		if (this.player != null) {
			return this.player.getLocation();
		}
		return null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Catapult.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Catapult.isHarmlessAbility;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Location getTarget() {
		return this.target;
	}

	public void setTarget(final Location target) {
		this.target = target;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}
}
