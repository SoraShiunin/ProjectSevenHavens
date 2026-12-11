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
		} else if (bPlayer.canMetalbend() && ElementalAbility.isMetalBlock(block)) {
			return true;
		}

		if (ElementalAbility.isEarth(block)) {
			if (player.getFallDistance() <= 3 || player.getLocation().getY() != Math.floor(player.getLocation().getY())) {
				return true;
			}

			int remaining = 64 - (int) SAND_BLOCKS.stream().filter(tb -> player.getUniqueId().equals(OWNERS.get(tb))).count();
			for (final Block affectedBlock : GeneralMethods.getBlocksAroundPoint(block.getLocation().add(.5, .5, .5), 2)) {
				if (remaining <= 0) break;
				if (!loaded(affectedBlock) || !loaded(affectedBlock.getRelative(BlockFace.DOWN))
						|| TempBlock.isTempBlock(affectedBlock) || affectedBlock.getState() instanceof org.bukkit.block.TileState
						|| ElementalAbility.isMetalBlock(affectedBlock) || affectedBlock.isLiquid()
						|| GeneralMethods.isRegionProtectedFromBuild(player, "DensityShift", affectedBlock.getLocation())) continue;
				if (ElementalAbility.isEarth(affectedBlock)) {
					if (GeneralMethods.isSolid(affectedBlock.getRelative(BlockFace.DOWN))) {
						Material sand = Material.SAND;
						if (affectedBlock.getType() == Material.RED_SANDSTONE) {
							sand = Material.RED_SAND;
						}

						if (affectedBlock.getType() == sand) continue;
						final TempBlock tb = new TempBlock(affectedBlock, sand);

						if (!SAND_BLOCKS.contains(tb)) {
							SAND_BLOCKS.add(tb);
							OWNERS.put(tb, player.getUniqueId());
							remaining--;
							tb.setRevertTime(getDuration());
							tb.setRevertTask(() -> { SAND_BLOCKS.remove(tb); OWNERS.remove(tb); });
						}
					}
				}
			}

			return true;
		}

		return (TempBlock.isTempBlock(block) && EarthAbility.isEarthbendable(TempBlock.get(block).getBlock().getType(), true, true, false)) || EarthAbility.isEarthbendable(block.getType(), true, true, false) || ElementalAbility.isTransparent(player, block);
	}

	public static boolean isPassiveSand(final Block block) {
		if (TempBlock.isTempBlock(block)) {
			return SAND_BLOCKS.contains(TempBlock.get(block));
		} else {
			return false;
		}
	}

	private static boolean loaded(Block block) {
		var world = block.getWorld();
		return block.getY() >= world.getMinHeight() && block.getY() < world.getMaxHeight()
				&& world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
	}

	public static void revertSand(final Block block) {
		if (!loaded(block)) return;
		final TempBlock temporary = TempBlock.get(block);
		if (temporary != null && SAND_BLOCKS.contains(temporary)) temporary.revertBlock();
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
		return Math.clamp(ConfigManager.getConfig().getLong("Abilities.Earth.Passive.Duration"), 50, 60000);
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
