package com.projectsevenhavens.earthbending.passive;

import com.projectsevenhavens.util.TempBlock;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.MetalAbility;
import com.projectsevenhavens.ability.PassiveAbility;

public class FerroControl extends MetalAbility implements PassiveAbility {

	private Block block;

	public FerroControl(final Player player) {
		super(player);

		this.start();
	}

	@Override
	public void progress() {
		try {
			if (this.bPlayer.isOnCooldown(this) || !this.player.isSneaking()
					|| !this.bPlayer.canUsePassive(this) || !this.bPlayer.canBendPassive(this)) return;

			this.block = this.aimedLoadedBlock();
			if (!this.editable(this.block)) return;

			final BlockData before = this.block.getBlockData();
			final Sound sound;
			if (before instanceof Door door && before.getMaterial() == Material.IRON_DOOR) {
				final Block other = this.block.getRelative(0, door.getHalf() == org.bukkit.block.data.Bisected.Half.BOTTOM ? 1 : -1, 0);
				if (!this.editable(other) || !(other.getBlockData() instanceof Door pair)
						|| pair.getMaterial() != Material.IRON_DOOR || pair.getHalf() == door.getHalf()
						|| pair.getFacing() != door.getFacing() || pair.getHinge() != door.getHinge()) return;

				final Door after = (Door) door.clone();
				final Door pairAfter = (Door) pair.clone();
				after.setOpen(!door.isOpen());
				pairAfter.setOpen(after.isOpen());
				if (!this.writePair(this.block, door, after, other, pair, pairAfter)) return;
				sound = after.isOpen() ? Sound.BLOCK_IRON_DOOR_OPEN : Sound.BLOCK_IRON_DOOR_CLOSE;
			} else if (before instanceof TrapDoor trap && before.getMaterial() == Material.IRON_TRAPDOOR) {
				final TrapDoor after = (TrapDoor) trap.clone();
				after.setOpen(!trap.isOpen());
				if (!this.writeExact(this.block, trap, after)) return;
				sound = after.isOpen() ? Sound.BLOCK_IRON_TRAPDOOR_OPEN : Sound.BLOCK_IRON_TRAPDOOR_CLOSE;
			} else return;

			this.block.getWorld().playSound(this.block.getLocation(), sound, .5f, 0);
			this.bPlayer.addCooldown(this, getConfig().getLong("Abilities.Earth.Metal.Passive.FerroControl.Cooldown", 200));
		} finally {
			this.remove();
		}
	}

	private Block aimedLoadedBlock() {
		final Location eye = this.player.getEyeLocation();
		if (!loaded(eye.getBlock())) return null;
		final var direction = eye.getDirection();
		final double range = Math.clamp(getConfig().getInt("Abilities.Earth.Metal.Passive.FerroControl.Range", 5), 1, 6);
		double reach = 0;
		for (double distance = .25; distance <= range; distance += .25) {
			if (!loaded(eye.clone().add(direction.clone().multiply(distance)).getBlock())) break;
			reach = distance;
		}
		if (reach == 0) return null;
		final var hit = eye.getWorld().rayTraceBlocks(eye, direction, reach, FluidCollisionMode.NEVER, false);
		return hit == null ? null : hit.getHitBlock();
	}

	private static boolean loaded(final Block at) {
		return at != null && at.getY() >= at.getWorld().getMinHeight() && at.getY() < at.getWorld().getMaxHeight()
				&& at.getWorld().isChunkLoaded(at.getX() >> 4, at.getZ() >> 4);
	}

	private boolean editable(final Block at) {
		return loaded(at) && at.getWorld() == this.player.getWorld() && !TempBlock.isTempBlock(at)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, at.getLocation());
	}

	private boolean writeExact(final Block at, final BlockData before, final BlockData after) {
		if (!this.editable(at) || !at.getBlockData().equals(before)) return false;
		if (!before.equals(after)) at.setBlockData(after, false);
		return loaded(at) && !TempBlock.isTempBlock(at) && at.getBlockData().equals(after);
	}

	private boolean writePair(final Block first, final BlockData before, final BlockData after,
			final Block second, final BlockData secondBefore, final BlockData secondAfter) {
		if (!this.editable(first) || !this.editable(second) || !first.getBlockData().equals(before)
				|| !second.getBlockData().equals(secondBefore)) return false;
		boolean changed = false;
		boolean secondAttempted = false;
		try {
			first.setBlockData(after, false);
			if (!loaded(first) || TempBlock.isTempBlock(first) || !first.getBlockData().equals(after)
					|| !this.editable(second) || !second.getBlockData().equals(secondBefore)) return false;
			if (!secondBefore.equals(secondAfter)) {
				secondAttempted = true;
				second.setBlockData(secondAfter, false);
			}
			changed = loaded(first) && loaded(second) && !TempBlock.isTempBlock(first) && !TempBlock.isTempBlock(second)
					&& first.getBlockData().equals(after) && second.getBlockData().equals(secondAfter);
			return changed;
		} finally {
			if (!changed) {
				try { if (secondAttempted) restoreIfExposed(second, secondBefore, secondAfter); }
				finally { restoreIfExposed(first, before, after); }
			}
		}
	}

	private static void restoreIfExposed(final Block at, final BlockData before, final BlockData written) {
		if (!before.equals(written) && loaded(at) && !TempBlock.isTempBlock(at) && at.getBlockData().equals(written)) {
			at.setBlockData(before, false);
		}
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
	}

	@Override
	public long getCooldown() {
		return 0;
	}

	@Override
	public String getName() {
		return "FerroControl";
	}

	@Override
	public Location getLocation() {
		return this.block != null ? this.block.getLocation() : null;
	}

	@Override
	public boolean isInstantiable() {
		return false;
	}

	@Override
	public boolean isProgressable() {
		return true;
	}
}
