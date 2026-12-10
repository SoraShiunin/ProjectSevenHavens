package com.projectsevenhavens.earthbending.passive;

import com.projectsevenhavens.util.TempBlock;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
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
		if (this.bPlayer.isOnCooldown(this) || !this.player.isSneaking() || !this.bPlayer.canUsePassive(this) || !this.bPlayer.canBendPassive(this)) {
			this.remove();
			return;
		}

		boolean used = false, tDoor = false, open = false;
		this.block = this.player.getTargetBlockExact(Math.max(1, Math.min(6, getConfig().getInt("Abilities.Earth.Metal.Passive.FerroControl.Range", 5))));

		if (this.block != null && !TempBlock.isTempBlock(this.block)) {
			if (this.block.getType() == Material.IRON_DOOR && !GeneralMethods.isRegionProtectedFromBuild(this, this.block.getLocation())) {
				final Door door = (Door) this.block.getBlockData();

				Block other = block.getRelative(0, door.getHalf() == org.bukkit.block.data.Bisected.Half.BOTTOM ? 1 : -1, 0);
				if (other.getType() != Material.IRON_DOOR || TempBlock.isTempBlock(other)
						|| GeneralMethods.isRegionProtectedFromBuild(this, other.getLocation())
						|| !(other.getBlockData() instanceof Door counterpart) || counterpart.getHalf() == door.getHalf()
						|| counterpart.getFacing() != door.getFacing() || counterpart.getHinge() != door.getHinge()) {
					remove();
					return;
				}
				door.setOpen(!door.isOpen());
				counterpart.setOpen(door.isOpen());
				other.setBlockData(counterpart, false);
				this.block.setBlockData(door, false);

				open = door.isOpen();
				used = true;
			} else if (this.block.getType() == Material.IRON_TRAPDOOR && !GeneralMethods.isRegionProtectedFromBuild(this, this.block.getLocation())) {
				final TrapDoor trap = (TrapDoor) this.block.getBlockData();

				trap.setOpen(!trap.isOpen());
				this.block.setBlockData(trap, false);

				open = trap.isOpen();
				used = true;
				tDoor = true;
			}

		}

		if (used) {
			final String sound = "BLOCK_IRON_" + (tDoor ? "TRAP" : "") + "DOOR_" + (open ? "OPEN" : "CLOSE");
			this.block.getWorld().playSound(this.block.getLocation(), Sound.valueOf(sound), 0.5f, 0);
			this.bPlayer.addCooldown(this, getConfig().getLong("Abilities.Earth.Metal.Passive.FerroControl.Cooldown", 200));
		}
		this.remove();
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
