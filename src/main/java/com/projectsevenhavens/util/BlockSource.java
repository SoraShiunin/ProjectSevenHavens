package com.projectsevenhavens.util;

import java.util.HashMap;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.configuration.ConfigManager;

/**
 * BlockSource is a class that handles water and earth bending sources. When a
 * Player left clicks or presses shift the update method is called which
 * attempts to update the player's sources.
 *
 * In this class ClickType refers to the way in which the source was selected.
 * For example, Surge has two different ways to select a source, one involving
 * shift and another involving left clicks.
 */
public class BlockSource {
	/**
	 * An enum representation of the source types available for bending
	 * abilities.
	 *
	 * @author kingbirdy
	 */
	public static enum BlockSourceType {
		WATER, ICE, PLANT, EARTH, METAL, LAVA, SNOW, MUD
	}

	private static HashMap<Player, HashMap<BlockSourceType, HashMap<ClickType, BlockSourceInformation>>> playerSources = new HashMap<Player, HashMap<BlockSourceType, HashMap<ClickType, BlockSourceInformation>>>();
	private static final double MAX_RANGE = 32;
	private record Selection(Block block, long tick) {}
	private static final HashMap<java.util.UUID, Selection> MINING = new HashMap<>();

	/** Only gestures that can actually pick up a source own the mining click. */
	public static boolean selectsOnPunch(Player player, Block block) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null || block == null || !profile.canBendInWorld() || !profile.isToggled()
				|| com.projectsevenhavens.command.Commands.isToggledForAll || player.isDead()
				|| player.getGameMode() == org.bukkit.GameMode.SPECTATOR) return false;
		CoreAbility bound = profile.getBoundAbility();
		if (!(bound instanceof WaterAbility) || bound instanceof com.projectsevenhavens.ability.AddonAbility) return false;
		return switch (bound.getName()) {
			case "WaterArms", "HealingWaters", "Surge", "Torrent", "IceSpike", "OctopusForm", "WaterSpout" ->
					profile.isElementToggled(bound.getElement()) && profile.canCurrentlyBendWithWeapons()
					&& !com.projectsevenhavens.BendingListener.spiritInputReserved(player, bound.getName())
					&& permitted(player, block) && WaterAbility.isSource(player, block)
					&& profile.canBindPreview(bound) && BendingPlayer.getBendingPlayer(player) == profile
					&& profile.getBoundAbility() == bound;
			default -> false;
		};
	}

	public static void reserveMiningClick(Player player, Block block) {
		MINING.put(player.getUniqueId(), new Selection(block, CoreAbility.getCurrentTick()));
	}

	public static boolean reservedMiningClick(Player player, Block block) {
		var choice = MINING.get(player.getUniqueId());
		return choice != null && choice.tick() == CoreAbility.getCurrentTick() && choice.block().equals(block);
	}

	public static void forget(Player player) {
		playerSources.remove(player);
		MINING.remove(player.getUniqueId());
	}

	public static void clear() {
		playerSources.clear();
		MINING.clear();
	}

	public static boolean loaded(Location at) {
		var world = at == null ? null : at.getWorld();
		return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.getWorldBorder().isInside(at) && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	/** Stop at the first outline or fluid. A ray never enters a missing chunk, even at a diagonal corner. */
	public static Block aimed(Player player, double range) {
		Location eye = player.getEyeLocation();
		if (!Double.isFinite(range) || range <= 0 || !loaded(eye)) return null;
		var world = eye.getWorld();
		var direction = eye.getDirection();
		range = Math.min(range, 128);
		double reach = 0;
		Location prior = eye;
		while (reach < range) {
			double distance = Math.min(range, reach + .25);
			Location next = eye.clone().add(direction.clone().multiply(distance));
			if (!loaded(next) || !world.isChunkLoaded(next.getBlockX() >> 4, prior.getBlockZ() >> 4)
					|| !world.isChunkLoaded(prior.getBlockX() >> 4, next.getBlockZ() >> 4)) break;
			reach = distance;
			prior = next;
		}
		if (reach == 0) return null;
		var hit = world.rayTraceBlocks(eye, direction, reach, org.bukkit.FluidCollisionMode.ALWAYS, false);
		return hit == null ? null : hit.getHitBlock();
	}

	public static boolean permitted(Player player, Block block) {
		var profile = BendingPlayer.getBendingPlayer(player);
		return profile != null && profile.getPlayer() == player && block != null && block.getWorld() == player.getWorld()
				&& loaded(block.getLocation()) && !RegionProtection.isRegionProtected(player, block.getLocation(), profile.getBoundAbility());
	}

	/**
	 * Updates all of the player's sources.
	 *
	 * @param player the player performing the bending.
	 * @param clickType either {@link ClickType}.SHIFT_DOWN or
	 *            ClickType.LEFT_CLICK
	 */
	public static void update(final Player player, final ClickType clickType) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return;
		}

		final CoreAbility coreAbil = bPlayer.getBoundAbility();
		if (coreAbil == null) {
			return;
		}

		if (!(coreAbil instanceof WaterAbility) && !(coreAbil instanceof EarthAbility)) return;
		Block block = aimed(player, MAX_RANGE);
		if (!permitted(player, block)) return;
		if (coreAbil instanceof WaterAbility && WaterAbility.isSource(player, block)) {
			if (ElementalAbility.isPlant(block)) putSource(player, block, BlockSourceType.PLANT, clickType);
			else if (snow(block)) putSource(player, block, BlockSourceType.SNOW, clickType);
			else if (ElementalAbility.isIce(block)) putSource(player, block, BlockSourceType.ICE, clickType);
			else if (ElementalAbility.isMud(block)) putSource(player, block, BlockSourceType.MUD, clickType);
			else putSource(player, block, BlockSourceType.WATER, clickType);
		} else if (coreAbil instanceof EarthAbility) {
			if (EarthAbility.isLavabendable(player, block)) {
				putSource(player, null, BlockSourceType.EARTH, clickType);
				putSource(player, block, BlockSourceType.LAVA, clickType);
			} else if (EarthAbility.isEarthbendable(player, coreAbil.getName(), block)) {
				// Mud belongs to EARTH here. MUD remembers a water gesture only.
				putSource(player, block, BlockSourceType.EARTH, clickType);
				if (ElementalAbility.isMetal(block)) putSource(player, block, BlockSourceType.METAL, clickType);
			}
		}
	}

	private static boolean snow(Block block) {
		return WaterAbility.isSnow(block) || block.getType() == Material.POWDER_SNOW_CAULDRON;
	}

	/**
	 * Helper method to create and update a specific source.
	 *
	 * @param player a player.
	 * @param block the block that is considered a source.
	 * @param sourceType the elemental type of the block.
	 * @param clickType the type of click, either SHIFT_DOWN or LEFT_CLICK.
	 */
	private static void putSource(final Player player, final Block block, final BlockSourceType sourceType, final ClickType clickType) {
		if (!playerSources.containsKey(player)) {
			playerSources.put(player, new HashMap<BlockSourceType, HashMap<ClickType, BlockSourceInformation>>());
		}
		if (!playerSources.get(player).containsKey(sourceType)) {
			playerSources.get(player).put(sourceType, new HashMap<ClickType, BlockSourceInformation>());
		}
		final BlockSourceInformation info = new BlockSourceInformation(player, block, sourceType, clickType);
		playerSources.get(player).get(sourceType).put(clickType, info);
	}

	/**
	 * Access a block's source information, depending on a
	 * {@link BlockSourceType} and {@link ClickType}.
	 *
	 * @param player the player that is trying to bend.
	 * @param clickType the action that was performed to access the source,
	 *            either ClickType.SHIFT_DOWN or ClickType.LEFT_CLICK.
	 * @return a valid bendable block, or null if none was found.
	 */
	public static BlockSourceInformation getBlockSourceInformation(final Player player, final BlockSourceType sourceType, final ClickType clickType) {
		if (!playerSources.containsKey(player)) {
			return null;
		} else if (!playerSources.get(player).containsKey(sourceType)) {
			return null;
		} else if (!playerSources.get(player).get(sourceType).containsKey(clickType)) {
			return null;
		}
		return playerSources.get(player).get(sourceType).get(clickType);
	}

	/**
	 * Access a block source information depending on a range,
	 * {@link BlockSourceType}, and {@link ClickType}.
	 *
	 * @param player the player that is trying to bend.
	 * @param range the maximum range to access the block.
	 * @param sourceType the elemental type of block to find.
	 * @param clickType the action that was performed to access the source,
	 *            either ClickType.SHIFT_DOWN or ClickType.LEFT_CLICK.
	 * @return a valid bendable block, or null if none was found.
	 */
	public static BlockSourceInformation getValidBlockSourceInformation(final Player player, final double range, final BlockSourceType sourceType, final ClickType clickType) {
		final BlockSourceInformation blockInfo = getBlockSourceInformation(player, sourceType, clickType);
		return isStillAValidSource(blockInfo, range, clickType) ? blockInfo : null;
	}

	/**
	 * Access a specific type of source block depending on a range and
	 * {@link ClickType}.
	 *
	 * @param player the player that is trying to bend.
	 * @param range the maximum range to access the block.
	 * @param sourceType the elemental type of block to find.
	 * @param clickType the action that was performed to access the source,
	 *            either ClickType.SHIFT_DOWN or ClickType.LEFT_CLICK.
	 * @return a valid bendable block, or null if none was found.
	 */
	public static Block getSourceBlock(final Player player, final double range, final BlockSourceType sourceType, final ClickType clickType) {
		final BlockSourceInformation info = getValidBlockSourceInformation(player, range, sourceType, clickType);
		if (info != null) {
			if (TempBlock.isTempBlock(info.getBlock()) && !WaterAbility.isBendableWaterTempBlock(info.getBlock()) && !EarthAbility.isBendableEarthTempBlock(info.getBlock())) {
				return null;
			}
			return info.getBlock();
		}
		return null;
	}

	/**
	 * Attempts to access a Water bendable block that was recently shifted or
	 * clicked on by the player.
	 *
	 * @param player the player that is trying to bend.
	 * @param range the maximum range to access the block.
	 * @return a valid Water bendable block, or null if none was found.
	 */
	public static Block getWaterSourceBlock(final Player player, final double range) {
		return getWaterSourceBlock(player, range, ClickType.LEFT_CLICK);
	}

	/**
	 * Attempts to access a Water bendable block that was recently shifted or
	 * clicked on by the player.
	 *
	 * @param player the player that is trying to bend.
	 * @param range the maximum range to access the block.
	 * @param clickType the action that was performed to access the source,
	 *            either {@link ClickType}.SHIFT_DOWN or ClickType.LEFT_CLICK.
	 * @return a valid Water bendable block, or null if none was found.
	 */
	public static Block getWaterSourceBlock(final Player player, final double range, final ClickType clickType) {
		return getWaterSourceBlock(player, range, clickType, true, true, true);
	}

	/**
	 * Attempts to access a Water bendable block that was recently shifted or
	 * clicked on by the player.
	 *
	 * @param player the player that is trying to bend.
	 * @param range the maximum range to access the block.
	 * @param allowWater true if water blocks are allowed.
	 * @param allowIce true if ice blocks are allowed.
	 * @param allowPlant true if plant blocks are allowed.
	 * @return a valid Water bendable block, or null if none was found.
	 */
	public static Block getWaterSourceBlock(final Player player, final double range, final boolean allowWater, final boolean allowIce, final boolean allowPlant) {
		return getWaterSourceBlock(player, range, ClickType.LEFT_CLICK, allowWater, allowIce, allowPlant);
	}

	/**
	 * Attempts to access a Water bendable block that was recently shifted or
	 * clicked on by the player.
	 *
	 * @param player the player that is trying to bend.
	 * @param range the maximum range to access the block.
	 * @param clickType the action that was performed to access the source,
	 *            either {@link ClickType}.SHIFT_DOWN or ClickType.LEFT_CLICK.
	 * @param allowWater true if water blocks are allowed.
	 * @param allowIce true if ice blocks are allowed.
	 * @param allowPlant true if plant blocks are allowed.
	 * @return a valid Water bendable block, or null if none was found.
	 */
	public static Block getWaterSourceBlock(final Player player, final double range, final ClickType clickType, final boolean allowWater, final boolean allowIce, final boolean allowPlant) {
		return getWaterSourceBlock(player, range, clickType, allowWater, allowIce, allowPlant, true, true);
	}

	/**
	 * Attempts to access a Water bendable block that was recently shifted or
	 * clicked on by the player.
	 *
	 * @param player the player that is trying to bend.
	 * @param range the maximum range to access the block.
	 * @param clickType the action that was performed to access the source,
	 *            either {@link ClickType}.SHIFT_DOWN or ClickType.LEFT_CLICK.
	 * @param allowWater true if water blocks are allowed.
	 * @param allowIce true if ice blocks are allowed.
	 * @param allowPlant true if plant blocks are allowed.
	 * @param allowWaterBottles true if we should look for a close water block,
	 *            that may have been created by a WaterBottle.
	 * @return a valid Water bendable block, or null if none was found.
	 */
	public static Block getWaterSourceBlock(final Player player, final double range, final ClickType clickType, final boolean allowWater, final boolean allowIce, final boolean allowPlant, final boolean allowSnow, final boolean allowWaterBottles) {
		if (!Double.isFinite(range) || range <= 0) return null;
		Block aimed = WaterAbility.getWaterSourceBlock(player, range, allowPlant);
		if (aimed != null && !allowedFamily(aimed, allowWater, allowIce, allowPlant, allowSnow)) aimed = null;
		if (!ConfigManager.getConfig().getBoolean("Properties.Water.DynamicSourcing")
				|| allowWaterBottles && aimed != null && aimed.getLocation().add(.5, .5, .5).distanceSquared(player.getEyeLocation()) <= 9) return aimed;
		BlockSourceInformation recent = null;
		for (var family : new BlockSourceType[] { BlockSourceType.WATER, BlockSourceType.ICE, BlockSourceType.SNOW,
				BlockSourceType.PLANT, BlockSourceType.MUD }) {
			var choice = getValidBlockSourceInformation(player, range, family, clickType);
			if (choice == null || !allowedFamily(choice.getBlock(), allowWater, allowIce, allowPlant, allowSnow)
					|| !WaterAbility.isSource(player, choice.getBlock())) continue;
			if (recent == null || choice.moreRecentThan(recent)) recent = choice;
		}
		return recent == null ? aimed : recent.getBlock();
	}

	/** Resolve RECENT gestures across both click and sneak without mixing them into fixed-gesture moves. */
	public static Block recentWater(Player player, double range, boolean plants) {
		Block aimed = WaterAbility.getWaterSourceBlock(player, range, plants);
		if (aimed != null || !ConfigManager.getConfig().getBoolean("Properties.Water.DynamicSourcing")) return aimed;
		BlockSourceInformation selected = null;
		var families = playerSources.get(player);
		if (families == null) return null;
		for (BlockSourceType family : new BlockSourceType[]{BlockSourceType.WATER, BlockSourceType.ICE,
				BlockSourceType.SNOW, BlockSourceType.PLANT, BlockSourceType.MUD}) {
			if (!families.containsKey(family) || family == BlockSourceType.PLANT && !plants) continue;
			for (ClickType gesture : new ClickType[]{ClickType.SHIFT_DOWN, ClickType.LEFT_CLICK}) {
				var choice = getValidBlockSourceInformation(player, range, family, gesture);
				if (choice == null || !WaterAbility.isSource(player, choice.getBlock())) continue;
				if (selected == null || choice.moreRecentThan(selected)) selected = choice;
			}
		}
		return selected == null ? null : selected.getBlock();
	}

	private static boolean allowedFamily(Block block, boolean water, boolean ice, boolean plant, boolean allowSnow) {
		if (snow(block)) return allowSnow;
		if (ElementalAbility.isIce(block)) return ice;
		if (ElementalAbility.isPlant(block)) return plant;
		return water;
	}

	/**
	 * Attempts to access a Earth bendable block that was recently shifted or
	 * clicked on by the player.
	 *
	 * @param player the player that is trying to bend.
	 * @param range the maximum range to access the block.
	 * @param clickType the action that was performed to access the source,
	 *            either {@link ClickType}.SHIFT_DOWN or ClickType.LEFT_CLICK.
	 * @return a valid Earth bendable block, or null if none was found.
	 */
	public static Block getEarthSourceBlock(final Player player, final double range, final ClickType clickType) {
		return getEarthSourceBlock(player, range, clickType, true);
	}

	/**
	 * Attempts to access a Earth bendable block that was recently shifted or
	 * clicked on by the player.
	 *
	 * @param player the player that is trying to bend.
	 * @param range the maximum range to access the block.
	 * @param clickType the action that was performed to access the source,
	 *            either {@link ClickType}.SHIFT_DOWN or ClickType.LEFT_CLICK.
	 * @param allowNearbySubstitute if a valid earth source could not be found
	 *            then this method will attempt to find a nearby valid earth
	 *            block.
	 * @return a valid Earth bendable block, or null if none was found.
	 */
	public static Block getEarthSourceBlock(final Player player, final double range, final ClickType clickType, final boolean allowNearbySubstitute) {
		if (!Double.isFinite(range) || range <= 0) return null;
		final Block source;
		if (!ConfigManager.getConfig().getBoolean("Properties.Earth.DynamicSourcing")) {
			// A miss must never reuse the previous punch or sneak when sourcing is disabled.
			final BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
			if (profile == null || !(profile.getBoundAbility() instanceof EarthAbility)) return null;
			source = aimed(player, range);
		} else {
			final Block remembered = getSourceBlock(player, range, BlockSourceType.EARTH, clickType);
			if (remembered != null || !allowNearbySubstitute) return remembered;
			final BlockSourceInformation info = getBlockSourceInformation(player, BlockSourceType.EARTH, clickType);
			if (info == null || !permittedEarthPosition(player, info.getBlock(), range)) return null;
			source = EarthAbility.getNearbyEarthBlock(info.getBlock().getLocation(), 3, 1);
		}
		// Live and substitute cells must pass the same checks as a remembered EARTH source.
		if (!permittedEarthPosition(player, source, range) || EarthAbility.isLavabendable(player, source)
				|| !EarthAbility.isEarthbendable(player, source)
				|| TempBlock.isTempBlock(source) && !EarthAbility.isBendableEarthTempBlock(source)) return null;
		return source;
	}

	private static boolean permittedEarthPosition(Player player, Block block, double range) {
		return permitted(player, block) && block.getWorld() == player.getWorld() && loaded(block.getLocation())
				&& player.getEyeLocation().distanceSquared(block.getLocation().add(.5, .5, .5)) <= range * range;
	}

	/**
	 * Attempts to access a Lava bendable block that was recently shifted or
	 * clicked on by the player.
	 *
	 * @param player the player that is trying to bend.
	 * @param range the maximum range to access the block.
	 * @param clickType the action that was performed to access the source,
	 *            either {@link ClickType}.SHIFT_DOWN or ClickType.LEFT_CLICK.
	 * @return a valid Lava bendable block, or null if none was found.
	 */
	public static Block getLavaSourceBlock(final Player player, final double range, final ClickType clickType) {
		return getSourceBlock(player, range, BlockSourceType.LAVA, clickType);
	}

	/**
	 * Attempts to access a Lava bendable block or an Earth block that was
	 * recently shifted or clicked on by the player.
	 *
	 * @param player the player that is trying to bend.
	 * @param range the maximum range to access the block.
	 * @param clickType the action that was performed to access the source,
	 *            either {@link ClickType}.SHIFT_DOWN or ClickType.LEFT_CLICK.
	 * @return a valid Earth or Lava bendable block, or null if none was found.
	 */
	public static Block getEarthOrLavaSourceBlock(final Player player, final double range, final ClickType clickType) {
		/*
		 * When Lava is selected as a source it automatically overrides the
		 * previous Earth based source. Only one of these types can exist, so if
		 * Lava exists then we know Earth is null.
		 */
		final Block earthBlock = getEarthSourceBlock(player, range, clickType);
		final BlockSourceInformation lavaBlockInfo = getValidBlockSourceInformation(player, range, BlockSourceType.LAVA, clickType);
		if (earthBlock != null) {
			return earthBlock;
		} else if (lavaBlockInfo != null) {
			return lavaBlockInfo.getBlock();
		}
		return null;
	}

	/**
	 * Determines if a BlockSourceInformation is valid, depending on the players
	 * range from the source, and if the source has not been modified since the
	 * time that it was first created.
	 *
	 * @param info the source information.
	 * @param range the maximum bending range.
	 * @return true if it is valid.
	 */
	private static boolean isStillAValidSource(final BlockSourceInformation info, final double range, final ClickType clickType) {
		if (info == null || info.getBlock() == null) {
			return false;
		} else if (info.getClickType() != clickType) {
			return false;
		} else if (!info.getPlayer().getWorld().equals(info.getBlock().getWorld())) {
			return false;
		} else if (!Double.isFinite(range) || range < 0 || !permitted(info.getPlayer(), info.getBlock())
				|| info.getPlayer().getEyeLocation().distanceSquared(info.getBlock().getLocation().add(.5, .5, .5)) > range * range) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.WATER && (!WaterAbility.isSource(info.getPlayer(), info.getBlock())
				|| ElementalAbility.isPlant(info.getBlock()) || ElementalAbility.isIce(info.getBlock()) || snow(info.getBlock()) || ElementalAbility.isMud(info.getBlock()))) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.SNOW && !snow(info.getBlock())) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.ICE && !WaterAbility.isIcebendable(info.getPlayer(), info.getBlock().getType(), false)) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.PLANT && (!ElementalAbility.isPlant(info.getBlock()) || !WaterAbility.isSource(info.getPlayer(), info.getBlock()))) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.EARTH && !EarthAbility.isEarthbendable(info.getPlayer(), info.getBlock())) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.METAL && (!ElementalAbility.isMetal(info.getBlock()) || !EarthAbility.isEarthbendable(info.getPlayer(), info.getBlock()))) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.LAVA && (!ElementalAbility.isLava(info.getBlock()) || !EarthAbility.isLavabendable(info.getPlayer(), info.getBlock()))) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.MUD && (!ElementalAbility.isMud(info.getBlock())
				|| !WaterAbility.isSource(info.getPlayer(), info.getBlock()))) {
			return false;
		}
		return true;
	}
}
