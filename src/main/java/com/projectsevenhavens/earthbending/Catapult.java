package com.projectsevenhavens.earthbending;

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

	private static final int TAKEOFF_TICKS = 16;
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
	private Location takeoff;
	private UUID takeoffPartner;
	private TempBlock originalLayer;
	private EarthLayers.Source launchSurface;
	private boolean airborne;
	private LinkedHashMap<Block, ShiftCell> shiftPlan;

	static Catapult pending(Player player) {
		for (Catapult cast : getAbilities(player, Catapult.class))
			if (!cast.isRemoved() && cast.fired < 0) return cast;
		return null;
	}

	void releaseInput() { charging = false; }

	@Override
	public boolean consumesSustainedStamina() { return fired < 0; }

	@Override
	public boolean isCollidable() { return launchSurface == null; }

	public Catapult(final Player player, final boolean sneak) {
		super(player);
		castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
		castWorld = player.getWorld();
		if (bPlayer == null || pending(player) != null || getAbilities(Catapult.class).size() >= 128) return;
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
		this.speed = Math.max(0, getConfig().getDouble("Abilities.Earth.Catapult.Speed", 1));
		this.stage = 1;
		this.stageStart = 0;
		this.up = new Vector(0, 1, 0);
	}

	private void moveEarth(final Vector apply) {
		final BoundingBox reach = BoundingBox.of(this.origin, 2, 2, 2);
		for (final Entity entity : this.origin.getWorld().getNearbyEntities(this.origin, 2, 2, 2)) {
			if (isRemoved() || player.getWorld() != castWorld) return;
			if (!eligibleImpulse(entity, apply, reach)) continue;
			GeneralMethods.trySetVelocity(this, entity, apply.clone(),
					(affected, velocity) -> affected == entity && eligibleImpulse(affected, velocity, reach));
		}
	}

	private boolean eligibleImpulse(Entity entity, Vector velocity, BoundingBox reach) {
		if (entity == player || isRemoved() || !entity.isValid() || entity.isDead()
				|| entity.getWorld() != castWorld || player.getWorld() != castWorld
				|| !reach.overlaps(entity.getBoundingBox()) || !Double.isFinite(velocity.lengthSquared())) return false;
		Entity subject = entity instanceof org.bukkit.entity.Projectile projectile
				&& projectile.getShooter() instanceof org.bukkit.entity.LivingEntity shooter ? shooter : entity;
		if (subject == player || subject.isInvulnerable()) return false;
		if (subject instanceof Player target && (!castWorld.getPVP() || !player.canSee(target)
				|| target.getGameMode() == org.bukkit.GameMode.CREATIVE || target.getGameMode() == org.bukkit.GameMode.SPECTATOR
				|| Commands.invincible.contains(target.getName()))) return false;
		if (BendingBoardManager.isTeammate(player, subject)) return false;
		return allowedMotion(entity, velocity);
	}

	private boolean allowedMotion(Entity entity, Vector velocity) {
		Location from = entity.getLocation();
		int steps = Math.max(1, (int) Math.ceil(velocity.length() / .25));
		for (int step = 0; step <= steps; step++) {
			Location at = from.clone().add(velocity.clone().multiply((double) step / steps));
			if (loadedBlock(at) == null || GeneralMethods.isRegionProtectedFromBuild(this, at)) return false;
		}
		return !isRemoved() && player.getWorld() == castWorld && entity.getWorld() == castWorld;
	}

	private record ShiftCell(BlockData before, BlockData after) {}

	private LinkedHashMap<Block, ShiftCell> planShift(final Vector direction) {
		if (isRemoved() || origin.getWorld() != player.getWorld()) return null;
		final Block first = loadedBlock(origin.clone().subtract(direction));
		if (!usableGround(first)) return null;
		final Location base = first.getLocation();
		final Block front = loadedBlock(base.clone().add(direction));
		if (front == null || front.equals(first) || wet(front)) return null;
		if (front.equals(first.getRelative(org.bukkit.block.BlockFace.UP))
				? !EarthLayers.openSurface(this, front) : !front.isPassable()) return null;

		final var changes = new LinkedHashMap<Block, ShiftCell>();
		Block prior = first;
		BlockData priorState = first.getBlockData();
		changes.put(front, new ShiftCell(front.getBlockData(), priorState));
		for (int i = 1; i < 3; i++) {
			final Block behind = loadedBlock(base.clone().subtract(direction.clone().multiply(i)));
			if (behind == null || behind.equals(prior) || !usableGround(behind)) break;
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

		final long duration = Math.max(50, getConfig().getLong("Abilities.Earth.Catapult.TerrainRevert", 120000));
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
				if (stack != null && stack.contains(lease)) shifted.add(lease);
				if (isRemoved() || TempBlock.get(block) != lease || !block.getBlockData().equals(move.after())) return false;
			}
			for (TempBlock lease : shifted) {
				final Block block = lease.getBlock();
				if (loadedBlock(block.getLocation()) == null || TempBlock.get(block) != lease
						|| !block.getBlockData().equals(lease.getBlockData())) return false;
			}
			if (!shifted.isEmpty() && shifted.getFirst().getBlock().equals(shiftPlan.firstEntry().getKey()))
				EarthLayers.settled(shifted.getFirst());
			complete = true;
			return true;
		} finally {
			if (!complete) for (TempBlock lease : shifted.reversed()) lease.revertBlock();
		}
	}

	private boolean matchesShiftSource(final Block block, final BlockData expected) {
		return block.getWorld() == player.getWorld() && loadedBlock(block.getLocation()) != null
				&& !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()) && !isRemoved()
				&& block.getWorld() == player.getWorld() && loadedBlock(block.getLocation()) != null
				&& !TempBlock.isTempBlock(block) && !(block.getState() instanceof org.bukkit.block.TileState)
				&& block.getBlockData().equals(expected);
	}

	// A vertical launch can raise the takeoff cell by one block. Mark its exposed face
	// only after the shift has finished, while this paid cast still owns the contact.
	private boolean markTakeoff() {
		if (takeoff == null || isRemoved() || !takeoffPartner.equals(TeamLinks.partner(player.getUniqueId()))) return false;
		Block floor = loadedBlock(takeoff);
		if (floor != null && !floor.getType().isSolid()) floor = loadedBlock(takeoff.clone().subtract(0, 1, 0));
		if (!usableGround(floor) || isRemoved() || loadedBlock(floor.getLocation()) == null) return false;
		// During a placement retry, unrelated terrain may have replaced the starting block.
		TempBlock layer = TempBlock.get(floor);
		if ((layer == null || layer.getAbility().orElse(null) != this)
				&& (floor.getY() != takeoff.getBlockY() - 1 || layer != originalLayer
					|| !bentBlockData.equals(floor.getBlockData()))) return false;
		final double top = GeneralMethods.collisionTop(floor, takeoff);
		if (!Double.isFinite(top)) return false;
		takeoff.setY(top);
		launchSurface = new EarthLayers.Source(floor);
		TeamContact.sample(this, takeoff);
		return holdsTakeoff();
	}

	// No second terrain shift or impulse. Only the unchanged face of this paid launch
	// can be struck, and a delayed movement packet must not count as leaving the ground.
	private boolean holdsTakeoff() {
		if (isRemoved() || launchSurface == null || player.getWorld() != castWorld || getRunningTicks() - fired > TAKEOFF_TICKS
				|| player.isFlying() || player.isGliding() || player.isInsideVehicle() || player.isInWater()
				|| player.isSwimming() || player.isClimbing() || !TeamContact.awaitingStrike(this)) return false;
		if (!player.isOnGround()) airborne = true;
		else if (airborne || getRunningTicks() - fired > 3) return false;
		Block floor = loadedBlock(takeoff.clone().subtract(0, .05, 0));
		return usableGround(floor) && !isRemoved() && loadedBlock(takeoff) != null && launchSurface.matches(floor)
				&& GeneralMethods.collisionTop(floor, takeoff) == takeoff.getY()
				&& (floor.equals(takeoff.getBlock()) || takeoff.getBlock().isPassable() && !wet(takeoff.getBlock()));
	}

	public boolean liveTakeoff(Location hit) {
		return holdsTakeoff() && airborne && hit.getWorld() == castWorld
				&& hit.getBlockX() == takeoff.getBlockX() && hit.getBlockZ() == takeoff.getBlockZ()
				&& Math.abs(hit.getY() - takeoff.getY()) < .06;
	}

	@Override
	public void progress() {
		if (player.getWorld() != castWorld || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		}

		if (fired >= 0) {
			if (launchSurface != null) {
				if (!holdsTakeoff()) remove();
			} else if (getRunningTicks() - fired > 8 || shiftEarth()) {
				if (!markTakeoff()) remove();
			}
			return;
		}
		if (!EarthInput.bound(player, castSlot, getName())) { remove(); return; }
		final Block b = loadedBlock(this.player.getLocation().subtract(0, 1, 0));
		if (!usableGround(b)) {
			this.remove();
			return;
		}

		this.bentBlockData = b.getBlockData();

		if (this.charging) {
			if (this.stage == 4 || !this.player.isSneaking()) {
				this.charging = false;
			} else {
				if (getRunningTicks() - this.stageStart >= Math.ceil(Math.max(0, this.stageTimeMult) * 20) * (this.stage - 1)) {
					this.stage++;
					this.stageStart = getRunningTicks();
					double spread = .1 * stage;
					player.getWorld().spawnParticle(Particle.BLOCK, player.getLocation().add(0, spread, 0),
							stage * 3, spread, .5 * spread, spread, 0, bentBlockData, true);
					if (stage == 4) player.getWorld().spawnParticle(Particle.BLOCK, player.getLocation().add(0, .8, 0),
							6, .22, .1, .22, 0, bentBlockData, true);
					this.player.getWorld().playEffect(this.player.getLocation(), Effect.GHAST_SHOOT, 0, 10);
				}
			}
			return;
		}

		this.origin = player.getLocation();
		Vector direction = GeneralMethods.getBendingEye(player).getDirection().normalize();
		if (!bPlayer.canBendIgnoreBinds(this)) {
			remove();
			return;
		}

		if (this.up.angle(GeneralMethods.getBendingEye(this.player).getDirection()) > this.angle) {
			if (this.cancelWithAngle) {
				this.remove();
				return;
			}
			direction = this.up;
		}

		final Location tar = this.origin.clone().add(direction.clone().normalize().multiply(Math.min(5, (this.stage + .5) * speed)));
		final Vector apply = Momentum.launch(player, tar.toVector().subtract(this.origin.toVector()));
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
		launchDirection = direction.clone();
		takeoffPartner = TeamLinks.partner(player.getUniqueId());
		if (takeoffPartner != null && player.getVelocity().lengthSquared() > .0001) {
			takeoff = origin.clone();
			originalLayer = TempBlock.get(b);
		}
		bPlayer.addCooldown(this);
		this.moveEarth(apply);
	}

	private static Block loadedBlock(final Location location) {
		final var world = location.getWorld();
		final int y = location.getBlockY();
		if (world == null || y < world.getMinHeight() || y >= world.getMaxHeight()
				|| !world.getWorldBorder().isInside(location)
				|| !world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return null;
		return location.getBlock();
	}

	private boolean usableGround(final Block block) {
		return block != null && isEarthbendable(block) && !wet(block)
				&& (!TempBlock.isTempBlock(block) || EarthLayers.settledSource(block))
				&& !(block.getState() instanceof org.bukkit.block.TileState)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation());
	}

	private static boolean wet(Block block) {
		return block.isLiquid() || block.getBlockData() instanceof org.bukkit.block.data.Waterlogged data && data.isWaterlogged();
	}

	private boolean clearLaunch(final Vector velocity) {
		final Location eye = player.getEyeLocation();
		final int steps = (int) Math.ceil(velocity.length() / .2);
		for (int step = 1; step <= steps; step++) {
			final Location at = eye.clone().add(velocity.clone().multiply((double) step / steps));
			final BoundingBox box = BoundingBox.of(at, .25, .25, .25);
			for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
				for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
					if (!eye.getWorld().isChunkLoaded(x >> 4, z >> 4)) return false;
					for (int y = (int) Math.floor(box.getMinY()); y <= Math.floor(box.getMaxY()); y++) {
						if (y < eye.getWorld().getMinHeight() || y >= eye.getWorld().getMaxHeight()) return false;
						final Block block = eye.getWorld().getBlockAt(x, y, z);
						if (!block.isPassable() && block.getBoundingBox().overlaps(box)) return false;
					}
				}
			}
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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
