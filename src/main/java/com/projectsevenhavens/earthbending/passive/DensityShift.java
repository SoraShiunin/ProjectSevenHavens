package com.projectsevenhavens.earthbending.passive;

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
		if (Commands.isToggledForAll && ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending")) {
			return false;
		}

		final Block block = player.getLocation().getBlock().getRelative(BlockFace.DOWN);
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null || !loaded(block) || GeneralMethods.isRegionProtectedFromBuild(player, "DensityShift", block.getLocation())) {
			return false;
		}
		if (isPassiveSand(block)) return true;
		if (!block.getType().isSolid()) return true;
		if (TempBlock.isTempBlock(block) || block.getState() instanceof org.bukkit.block.TileState) return false;
		if (ElementalAbility.isMetalBlock(block)) return bPlayer.canMetalbend();
		if (!ElementalAbility.isEarth(block)) return EarthAbility.isEarthbendable(block.getType(), false, true, false);

		double height = player.getLocation().getY();
		if (player.getFallDistance() <= 3 || height != Math.floor(height)) return true;

		int remaining = 64 - (int) SAND_BLOCKS.stream().filter(tb -> player.getUniqueId().equals(OWNERS.get(tb))).count();
		for (int x = -2; x <= 2; x++) {
			for (int y = -2; y <= 2; y++) {
				for (int z = -2; z <= 2; z++) {
					if (remaining <= 0 || SAND_BLOCKS.size() >= 4096) return true;
					if (x * x + y * y + z * z > 4) continue;
					Block cell = block.getRelative(x, y, z);
					if (softenCell(player, cell)) remaining--;
				}
			}
		}
		return true;
	}

	private static boolean softenCell(Player player, Block cell) {
		Block support = cell.getRelative(BlockFace.DOWN);
		if (!loaded(cell) || !loaded(support) || !ElementalAbility.isEarth(cell) || ElementalAbility.isMetalBlock(cell)
				|| cell.isLiquid() || !GeneralMethods.isSolid(support) || TempBlock.isTempBlock(cell)
				|| getMovedEarth().containsKey(cell) || cell.getState() instanceof org.bukkit.block.TileState) return false;
		var before = cell.getBlockData();
		Material sand = cell.getType() == Material.RED_SANDSTONE ? Material.RED_SAND : Material.SAND;
		if (cell.getType() == sand || GeneralMethods.isRegionProtectedFromBuild(player, "DensityShift", cell.getLocation())
				|| !player.isOnline() || player.isDead() || cell.getWorld() != player.getWorld() || !loaded(cell)
				|| TempBlock.isTempBlock(cell) || !cell.getBlockData().equals(before) || !GeneralMethods.isSolid(support)) return false;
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

	public static boolean isPassiveSand(final Block block) {
		TempBlock layer = TempBlock.get(block);
		return layer != null && SAND_BLOCKS.contains(layer) && layer.isExposed()
				&& TempBlock.getAll(block).size() == 1;
	}

	private static boolean loaded(Block block) {
		var world = block.getWorld();
		return block.getY() >= world.getMinHeight() && block.getY() < world.getMaxHeight()
				&& world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
	}

	public static void revertSand(final Block block) {
		if (!loaded(block)) return;
		final TempBlock temporary = TempBlock.get(block);
		if (temporary != null && isPassiveSand(block)) temporary.revertBlock();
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
		return Math.clamp(ConfigManager.getConfig().getLong("Abilities.Earth.Passive.Duration", 120000), 50, 600000);
	}

	@Override
	public void progress() {}

	@Override
	public boolean isSneakAbility() {
		return false;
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
		return "DensityShift";
	}

	@Override
	public Location getLocation() {
		return this.player.getLocation();
	}

	@Override
	public boolean isInstantiable() {
		return false;
	}

	@Override
	public boolean isProgressable() {
		return false;
	}
}
