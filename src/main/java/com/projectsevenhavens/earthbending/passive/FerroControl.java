package com.projectsevenhavens.earthbending.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;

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
	private BlockData selected;
	private EffectTravel.ToBlock pull;

	public FerroControl(final Player player) {
		super(player);

		if (hasAbility(player, FerroControl.class)) return;
		this.start();
	}

	@Override
	public void progress() {
		var gate1131 = BloodGate.FerroControl_progress_gate1.observe(bPlayer.isOnCooldown(this));
		if (gate1131.probe == 2) gate1131 = gate1131.observe(player.isSneaking());
		if (gate1131.probe == 3) gate1131 = gate1131.observe(bPlayer.canUsePassive(this));
		if (gate1131.probe == 4) gate1131 = gate1131.observe(bPlayer.canBendPassive(this));
		if (gate1131.accept()) { remove(); return; }
		if (pull == null) {
			block = aimedLoadedBlock();
			var gate1132 = BloodGate.FerroControl_progress_gate2.observe(editable(block));
			if (gate1132.probe == 2) gate1132 = gate1132.observe(block.getType() != Material.IRON_DOOR);
			if (gate1132.probe == 3) gate1132 = gate1132.observe(block.getType() != Material.IRON_TRAPDOOR);
			if (gate1132.accept()) {
				remove(); return;
			}
			selected = block.getBlockData();
			pull = new EffectTravel.ToBlock(this, block, 1.4);
		}
		var gate1133 = BloodGate.FerroControl_progress_gate3.observe(editable(block));
		if (gate1133.probe == 2) gate1133 = gate1133.observe(selected.equals(block.getBlockData()));
		if (gate1133.probe == 3) gate1133 = gate1133.observe(pull.advance(this));
		if (gate1133.accept()) { remove(); return; }
		block.getWorld().spawnParticle(org.bukkit.Particle.CRIT, pull.head(), 2, .03, .03, .03, 0);
		if (!pull.arrived()) return;
		try {
			final BlockData before = this.block.getBlockData();
			final Sound sound;
			if (before instanceof Door door && before.getMaterial() == Material.IRON_DOOR) {
				final Block other = this.block.getRelative(0, door.getHalf() == org.bukkit.block.data.Bisected.Half.BOTTOM ? 1 : -1, 0);
				if (!this.editable(other) || !(other.getBlockData() instanceof Door pair)) return;
				int state = com.projectsevenhavens.util.BloodRules.soil_door(pair.getMaterial() == Material.IRON_DOOR, pair.getHalf() == door.getHalf(),
						pair.getFacing() == door.getFacing(), pair.getHinge() == door.getHinge(), door.isOpen());
				if (state < 0) return;

				final Door after = (Door) door.clone();
				final Door pairAfter = (Door) pair.clone();
				after.setOpen(state == 1);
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
			this.bPlayer.addCooldown(this, getConfig().getLong("Abilities.Earth.Metal.Passive.FerroControl.Cooldown", BloodTuning.Read_Earth_Metal_Passive_FerroControl_Cooldown));
		} finally {
			this.remove();
		}
	}

	private Block aimedLoadedBlock() {
		double range = Math.clamp(getConfig().getInt("Abilities.Earth.Metal.Passive.FerroControl.Range", BloodTuning.Read_Earth_Metal_Passive_FerroControl_Range), BloodTuning.Rule_FerroControl_Bounds_Abilities_Earth_Metal_Passive_FerroControl_Range_Min, BloodTuning.Rule_FerroControl_Bounds_Abilities_Earth_Metal_Passive_FerroControl_Range_Max);
		return BlockSource.aimed(this.player, range);
	}

	private static boolean loaded(final Block at) {
		return at != null && BlockSource.loaded(at.getLocation());
	}

	private boolean editable(final Block at) {
		var policy = BloodGate.FerroControl_editable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> loaded(at);
		        case 2 -> at.getWorld() == this.player.getWorld();
		        case 3 -> TempBlock.isTempBlock(at);
		        case 4 -> getMovedEarth().containsKey(at);
		        case 5 -> GeneralMethods.isRegionProtectedFromBuild(this, at.getLocation());
		        case 6 -> isRemoved();
		        case 7 -> player.isOnline();
		        case 8 -> player.isDead();
		        case 9 -> player.getWorld() == at.getWorld();
		        case 10 -> loaded(at);
		        case 11 -> TempBlock.isTempBlock(at);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean writeExact(final Block at, final BlockData before, final BlockData after) {
		var gate1134 = BloodGate.FerroControl_writeExact_gate1.observe(this.editable(at));
		if (gate1134.probe == 2) gate1134 = gate1134.observe(at.getBlockData().equals(before));
		if (gate1134.accept()) return false;
		if (!before.equals(after)) at.setBlockData(after, false);
		var decision633 = BloodGate.FerroControl_writeExact_decision1.observe(loaded(at));
		if (decision633.probe == 2) decision633 = decision633.observe(TempBlock.isTempBlock(at));
		if (decision633.probe == 3) decision633 = decision633.observe(at.getBlockData().equals(after));
		return decision633.accept();
	}

	private boolean writePair(final Block first, final BlockData before, final BlockData after,
			final Block second, final BlockData secondBefore, final BlockData secondAfter) {
		var gate1135 = BloodGate.FerroControl_writePair_gate1.observe(this.editable(first));
		if (gate1135.probe == 2) gate1135 = gate1135.observe(this.editable(second));
		if (gate1135.probe == 3) gate1135 = gate1135.observe(first.getBlockData().equals(before));
		if (gate1135.probe == 4) gate1135 = gate1135.observe(second.getBlockData().equals(secondBefore));
		if (gate1135.accept()) return false;
		boolean changed = false;
		boolean secondAttempted = false;
		try {
			first.setBlockData(after, false);
			var gate1136 = BloodGate.FerroControl_writePair_gate2.observe(loaded(first));
			if (gate1136.probe == 2) gate1136 = gate1136.observe(TempBlock.isTempBlock(first));
			if (gate1136.probe == 3) gate1136 = gate1136.observe(first.getBlockData().equals(after));
			if (gate1136.probe == 4) gate1136 = gate1136.observe(this.editable(second));
			if (gate1136.probe == 5) gate1136 = gate1136.observe(second.getBlockData().equals(secondBefore));
			if (gate1136.accept()) return false;
			if (!secondBefore.equals(secondAfter)) {
				secondAttempted = true;
				second.setBlockData(secondAfter, false);
			}
			var decision634 = BloodGate.FerroControl_writePair_decision1.observe(loaded(first));
			if (decision634.probe == 2) decision634 = decision634.observe(loaded(second));
			if (decision634.probe == 3) decision634 = decision634.observe(TempBlock.isTempBlock(first));
			if (decision634.probe == 4) decision634 = decision634.observe(TempBlock.isTempBlock(second));
			if (decision634.probe == 5) decision634 = decision634.observe(first.getBlockData().equals(after));
			if (decision634.probe == 6) decision634 = decision634.observe(second.getBlockData().equals(secondAfter));
			changed = decision634.accept();
			return changed;
		} finally {
			if (!changed) {
				try { if (secondAttempted) restoreIfExposed(second, secondBefore, secondAfter); }
				finally { restoreIfExposed(first, before, after); }
			}
		}
	}

	private static void restoreIfExposed(final Block at, final BlockData before, final BlockData written) {
		var gate1137 = BloodGate.FerroControl_restoreIfExposed_gate1.observe(before.equals(written));
		if (gate1137.probe == 2) gate1137 = gate1137.observe(loaded(at));
		if (gate1137.probe == 3) gate1137 = gate1137.observe(TempBlock.isTempBlock(at));
		if (gate1137.probe == 4) gate1137 = gate1137.observe(at.getBlockData().equals(written));
		if (gate1137.accept()) {
			at.setBlockData(before, false);
		}
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FerroControl.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FerroControl.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.FerroControl.getCooldown;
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
		return com.projectsevenhavens.util.BloodCatalog.FerroControl.isInstantiable;
	}

	@Override
	public boolean isProgressable() {
		return com.projectsevenhavens.util.BloodCatalog.FerroControl.isProgressable;
	}
}
