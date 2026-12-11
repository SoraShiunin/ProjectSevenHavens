package com.projectsevenhavens.earthbending;

import java.util.LinkedHashMap;
import java.util.ArrayList;

import org.bukkit.util.BoundingBox;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.TempBlock;
import java.util.concurrent.ThreadLocalRandom;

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
	private int stageStart;
	private boolean charging;
	private double speed;
	private Vector up;
	private double angle;
	private boolean cancelWithAngle;
	private BlockData bentBlockData;

	public Catapult(final Player player, final boolean sneak) {
		super(player);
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
		this.stageStart = player.getTicksLived();
		this.up = new Vector(0, 1, 0);
	}

	private void moveEarth(final Vector apply, final Vector direction) {
		final BoundingBox reach = BoundingBox.of(this.origin, 2, 2, 2);
		for (final Entity entity : this.origin.getWorld().getNearbyEntities(this.origin, 2, 2, 2)) {
			if (entity != player && entity.isValid() && reach.overlaps(entity.getBoundingBox())) {
				if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) || GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation().add(apply)) || ((entity instanceof Player) && Commands.invincible.contains(((Player) entity).getName()))) {
					continue;
				}
				GeneralMethods.setVelocity(this, entity, apply);
			}
		}
		shiftEarth(direction);
	}

	private record ShiftCell(BlockData before, BlockData after) {}

	private void shiftEarth(final Vector direction) {
		if (isRemoved() || origin.getWorld() != player.getWorld()) return;
		final Block first = loadedBlock(origin.clone().subtract(direction));
		if (!usableGround(first)) return;
		final Location base = first.getLocation();
		final Block front = loadedBlock(base.clone().add(direction));
		if (front == null || front.equals(first) || !front.isPassable() || front.isLiquid()) return;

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
		for (var change : changes.entrySet()) {
			if (!matchesShiftSource(change.getKey(), change.getValue().before())) return;
		}

		final long duration = Math.max(50, getConfig().getLong("Abilities.Earth.Catapult.TerrainRevert", 300000));
		final var shifted = new ArrayList<TempBlock>();
		boolean complete = false;
		try {
			for (var change : changes.entrySet()) {
				final Block block = change.getKey();
				final ShiftCell move = change.getValue();
				if (!matchesShiftSource(block, move.before())) return;
				if (move.before().equals(move.after())) continue;
				final TempBlock lease = new TempBlock(block, move.after(), duration, this);
				final var stack = TempBlock.getAll(block);
				if (stack != null && stack.contains(lease)) shifted.add(lease);
				if (isRemoved() || TempBlock.get(block) != lease || !block.getBlockData().equals(move.after())) return;
			}
			for (TempBlock lease : shifted) {
				final Block block = lease.getBlock();
				if (loadedBlock(block.getLocation()) == null || TempBlock.get(block) != lease
						|| !block.getBlockData().equals(lease.getBlockData())) return;
			}
			complete = true;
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

	@Override
	public void progress() {
		if (!this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		}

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
				if ((long) player.getTicksLived() - this.stageStart >= Math.ceil(Math.max(0, this.stageTimeMult * (this.stage - 1)) * 20)) {
					this.stage++;
					this.stageStart = player.getTicksLived();
					this.player.getWorld().spawnParticle(Particle.BLOCK, this.player.getLocation(), 15, ThreadLocalRandom.current().nextFloat(), ThreadLocalRandom.current().nextFloat(), ThreadLocalRandom.current().nextFloat(), 0, this.bentBlockData, true);
					this.player.getWorld().spawnParticle(Particle.BLOCK, this.player.getLocation().add(0, 0.5, 0), 10, ThreadLocalRandom.current().nextFloat(), ThreadLocalRandom.current().nextFloat(), ThreadLocalRandom.current().nextFloat(), 0, this.bentBlockData, true);
					this.player.getWorld().playEffect(this.player.getLocation(), Effect.GHAST_SHOOT, 0, 10);
				}
			}
			return;
		}

		this.origin = player.getLocation();
		Vector direction = player.getEyeLocation().getDirection().normalize();
		if (!bPlayer.canBend(this)) {
			remove();
			return;
		}

		if (this.up.angle(this.player.getEyeLocation().getDirection()) > this.angle) {
			if (this.cancelWithAngle) {
				this.remove();
				return;
			}
			direction = this.up;
		}

		final Location tar = this.origin.clone().add(direction.clone().normalize().multiply(Math.min(5, (this.stage + .5) * speed)));
		this.target = tar;
		final Vector apply = this.target.clone().toVector().subtract(this.origin.clone().toVector());
		if (GeneralMethods.isRegionProtectedFromBuild(this, target)
				|| !clearLaunch(apply)
				|| !Stamina.spend(this, false)) {
			remove();
			return;
		}
		bPlayer.addCooldown(this);
		GeneralMethods.setVelocity(this, this.player, apply);
		this.moveEarth(apply, direction);
		this.remove();
	}

	private static Block loadedBlock(final Location location) {
		final var world = location.getWorld();
		final int y = location.getBlockY();
		if (world == null || y < world.getMinHeight() || y >= world.getMaxHeight()
				|| !world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return null;
		return location.getBlock();
	}

	private boolean usableGround(final Block block) {
		return block != null && isEarthbendable(block) && !block.isLiquid()
				&& !(block.getState() instanceof org.bukkit.block.TileState)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation());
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
