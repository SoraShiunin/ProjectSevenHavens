package com.projectsevenhavens.earthbending.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.HashSet;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.TempBlock;

public class DensityShift extends EarthAbility implements PassiveAbility {
	private static final java.util.Map<TempBlock, java.util.UUID> OWNERS = new java.util.HashMap<>();
	private static final Set<TempBlock> SAND_BLOCKS = new HashSet<>();

	public DensityShift(final Player player) {
		super(player);
	}

	public static boolean softenLanding(final Player player) {
		var gate1127 = BloodGate.DensityShift_softenLanding_gate1.observe(Commands.isToggledForAll);
		if (gate1127.probe == 2) gate1127 = gate1127.observe(ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending"));
		if (gate1127.accept()) {
			return false;
		}

		final Block block = player.getLocation().getBlock().getRelative(BlockFace.DOWN);
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		var gate1128 = BloodGate.DensityShift_softenLanding_gate2.observe(bPlayer == null);
		if (gate1128.probe == 2) gate1128 = gate1128.observe(loaded(block));
		if (gate1128.probe == 3) gate1128 = gate1128.observe(GeneralMethods.isRegionProtectedFromBuild(player, "DensityShift", block.getLocation()));
		if (gate1128.accept()) {
			return false;
		}
		if (isPassiveSand(block)) return true;
		if (!block.getType().isSolid()) return true;
		var gate1129 = BloodGate.DensityShift_softenLanding_gate3.observe(TempBlock.isTempBlock(block));
		if (gate1129.probe == 2) gate1129 = gate1129.observe(block.getState() instanceof org.bukkit.block.TileState);
		if (gate1129.accept()) return false;
		if (ElementalAbility.isMetalBlock(block)) return bPlayer.canMetalbend();
		if (!ElementalAbility.isEarth(block)) return EarthAbility.isEarthbendable(block.getType(), false, true, false);

		double height = player.getLocation().getY();
		int[] offsets = new int[33 * 3];
		int used = BloodRules.sand_soften(player.getFallDistance(), height, Math.floor(height), offsets);
		if (used == 0) return true;

		int remaining = 64 - (int) SAND_BLOCKS.stream().filter(tb -> player.getUniqueId().equals(OWNERS.get(tb))).count();
		for (int i = 0; i < used; i += 3) {
			var decision631 = BloodGate.DensityShift_softenLanding_decision1.observe(remaining <= 0);
			if (decision631.probe == 2) decision631 = decision631.observe(BloodTuning.Quota_DensityShift_SAND_BLOCKS.admit(SAND_BLOCKS.size()));
			if (decision631.accept()) return true;
			Block cell = block.getRelative(offsets[i], offsets[i + 1], offsets[i + 2]);
			if (softenCell(player, cell)) remaining--;
		}
		return true;
	}

	private static boolean softenCell(Player player, Block cell) {
		Block support = cell.getRelative(BlockFace.DOWN);
		var gate1130 = BloodGate.DensityShift_softenCell_gate1.observe(loaded(cell));
		if (gate1130.probe == 2) gate1130 = gate1130.observe(loaded(support));
		if (gate1130.probe == 3) gate1130 = gate1130.observe(ElementalAbility.isEarth(cell));
		if (gate1130.probe == 4) gate1130 = gate1130.observe(ElementalAbility.isMetalBlock(cell));
		if (gate1130.probe == 5) gate1130 = gate1130.observe(cell.isLiquid());
		if (gate1130.probe == 6) gate1130 = gate1130.observe(GeneralMethods.isSolid(support));
		if (gate1130.probe == 7) gate1130 = gate1130.observe(TempBlock.isTempBlock(cell));
		if (gate1130.probe == 8) gate1130 = gate1130.observe(getMovedEarth().containsKey(cell));
		if (gate1130.probe == 9) gate1130 = gate1130.observe(cell.getState() instanceof org.bukkit.block.TileState);
		if (gate1130.accept()) return false;
		var before = cell.getBlockData();
		boolean red = cell.getType() == Material.RED_SANDSTONE;
		Material current = cell.getType();
		Material sand = null;
		long plan = BloodRules.starpush_sand(red, current == Material.RED_SAND, current == Material.SAND);
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 1 -> sand = Material.SAND;
				case 2 -> sand = Material.RED_SAND;
				case 3 -> { if (GeneralMethods.isRegionProtectedFromBuild(player, "DensityShift", cell.getLocation())) return false; }
				case 4 -> { var liveBranch359 = BloodGate.DensityShift_softenCell_branch1.observe(player.isOnline());
				if (liveBranch359.probe == 2) liveBranch359 = liveBranch359.observe(player.isDead());
				if (liveBranch359.probe == 3) liveBranch359 = liveBranch359.observe(cell.getWorld() != player.getWorld());
				if (liveBranch359.accept()) return false; }
				case 5 -> { var liveBranch360 = BloodGate.DensityShift_softenCell_branch2.observe(loaded(cell));
				if (liveBranch360.probe == 2) liveBranch360 = liveBranch360.observe(TempBlock.isTempBlock(cell));
				if (liveBranch360.probe == 3) liveBranch360 = liveBranch360.observe(cell.getBlockData().equals(before));
				if (liveBranch360.accept()) return false; }
				case 6 -> { if (!GeneralMethods.isSolid(support)) return false; }
				case 7 -> {
					TempBlock layer = new TempBlock(cell, sand);
					if (!layer.isExposed()) {
						layer.revertBlock();
						return false;
					}
					com.projectsevenhavens.earthbending.EarthLayers.settled(layer);
					SAND_BLOCKS.add(layer);
					OWNERS.put(layer, player.getUniqueId());
					layer.setRevertTask((Runnable) () -> { SAND_BLOCKS.remove(layer); OWNERS.remove(layer); });
					layer.setRevertTime(getDuration());
					return true;
				}
			}
		}
		return false;
	}

	public static boolean isPassiveSand(final Block block) {
		TempBlock layer = TempBlock.get(block);
		var decision632 = BloodGate.DensityShift_isPassiveSand_decision1.observe(layer != null);
		if (decision632.probe == 2) decision632 = decision632.observe(SAND_BLOCKS.contains(layer));
		if (decision632.probe == 3) decision632 = decision632.observe(layer.isExposed());
		if (decision632.probe == 4) decision632 = decision632.observe(TempBlock.getAll(block).size() == 1);
		return decision632.accept();
	}

	private static boolean loaded(Block block) {
		var world = block.getWorld();
		return block.getY() >= world.getMinHeight() && block.getY() < world.getMaxHeight()
				&& world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
	}

	public static void revertSand(final Block block) {
		if (!loaded(block)) return;
		final TempBlock temporary = TempBlock.get(block);
		var effectGate198 = BloodGate.DensityShift_revertSand_effect1.observe(temporary != null);
		if (effectGate198.probe == 2) effectGate198 = effectGate198.observe(isPassiveSand(block));
		if (effectGate198.accept()) temporary.revertBlock();
	}

	/** Release only terrain belonging to this passive and this player. */
	public static void revertOwned(final java.util.UUID owner) {
		for (final TempBlock temporary : Set.copyOf(SAND_BLOCKS)) {
			if (!owner.equals(OWNERS.get(temporary))) continue;
			temporary.revertBlock();
		}
	}

	public static void revertAllSand() {
		for (final TempBlock block : Set.copyOf(SAND_BLOCKS)) {
			block.setRevertTask(null);
			block.revertBlock();
		}
		SAND_BLOCKS.clear();
		OWNERS.clear();
	}

	public static void removeAll() {
		revertAllSand();
	}

	public static Set<TempBlock> getSandBlocks() {
		return SAND_BLOCKS;
	}

	public static long getDuration() {
		return Math.clamp(ConfigManager.getConfig().getLong("Abilities.Earth.Passive.Duration", BloodTuning.Read_Earth_Passive_Duration), BloodTuning.Rule_DensityShift_Bounds_Abilities_Earth_Passive_Duration_Min, BloodTuning.Rule_DensityShift_Bounds_Abilities_Earth_Passive_Duration_Max);
	}

	@Override
	public void progress() {}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.DensityShift.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.DensityShift.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.DensityShift.getCooldown;
	}

	@Override
	public String getName() {
		return "DensityShift";
	}

	@Override
	public Location getLocation() {
		return this.player.getLocation();
	}

	@Override
	public boolean isInstantiable() {
		return com.projectsevenhavens.util.BloodCatalog.DensityShift.isInstantiable;
	}

	@Override
	public boolean isProgressable() {
		return com.projectsevenhavens.util.BloodCatalog.DensityShift.isProgressable;
	}
}
