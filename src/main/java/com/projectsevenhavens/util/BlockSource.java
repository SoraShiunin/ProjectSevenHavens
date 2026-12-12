package com.projectsevenhavens.util;

import java.util.HashMap;
import java.util.function.Predicate;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.entity.Player;
import org.bukkit.entity.LivingEntity;
import org.bukkit.FluidCollisionMode;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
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
		if (bound == null || bound instanceof com.projectsevenhavens.ability.AddonAbility) return false;
		double earthRange = bound instanceof EarthAbility ? groundPunchRange(bound, profile) : 0;
		boolean water = bound instanceof WaterAbility && switch (bound.getName()) {
			case "WaterManipulation" -> !profile.isOnCooldown(bound)
					&& !CoreAbility.hasAbility(player, com.projectsevenhavens.waterbending.WaterManipulation.class);
			case "WaterArms", "HealingWaters", "Surge", "Torrent", "IceSpike", "OctopusForm", "WaterSpout" -> true;
			default -> false;
		};
		if (!(earthRange > 0) && !water) return false;
		if (!profile.isElementToggled(bound.getElement()) || !profile.canCurrentlyBendWithWeapons()
				|| com.projectsevenhavens.BendingListener.spiritInputReserved(player, bound.getName())
				|| !permitted(player, block)) return false;
		if (earthRange > 0) {
			Block ground = earthGround(player, block, earthRange);
			if (ground == null || ground.equals(block) || ground.isLiquid()
					|| !EarthAbility.isEarthbendable(player, bound.getName(), ground)) return false;
		} else if (!WaterAbility.isSource(player, block)) return false;
		return profile.canBindPreview(bound) && BendingPlayer.getBendingPlayer(player) == profile
				&& profile.getBoundAbility() == bound;
	}

	// Only terrain punches reserve a fragile outline. A projectile launch or a sneak selection never owns mining.
	private static double groundPunchRange(CoreAbility bound, BendingPlayer profile) {
		if (profile.isOnCooldown(bound)) return 0;
		var config = ConfigManager.getConfig();
		return switch (bound.getName()) {
			case "RaiseEarth", "RaiseEarthWall" -> profile.isOnCooldown("RaiseEarthPillar") ? 0
					: config.getDouble("Abilities.Earth.RaiseEarth.Column.SelectRange");
			case "Collapse", "CollapseWall" -> profile.isOnCooldown("CollapsePillar") ? 0
					: config.getDouble("Abilities.Earth.Collapse.SelectRange");
			case "EarthTunnel" -> profile.isOnCooldown("EarthTunnel Burst") ? 0
					: Math.clamp(config.getDouble("Abilities.Earth.EarthTunnel.Range"), 1, 8);
			case "LavaFlow" -> config.getDouble("Abilities.Earth.LavaFlow.ClickRange");
			default -> 0;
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
		return aimed(GeneralMethods.getBendingEye(player), range);
	}

	private static Block aimed(Location eye, double range) {
		if (!Double.isFinite(range) || range <= 0 || !loaded(eye)) return null;
		Vector look = eye.getDirection();
		double reach = loadedReach(eye, look, Math.min(range, 128));
		return firstBlock(eye, look, reach, FluidCollisionMode.ALWAYS, false, null);
	}

	private static double loadedReach(Location eye, Vector direction, double range) {
		var world = eye.getWorld();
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
		return reach;
	}

	// Continue from the far face of a matching temporary cell. Use the same Bukkit ray for
	// the next hit so a slab, plant, natural fluid or another player's cast can still stop it.
	private static Block firstBlock(Location eye, Vector unit, double reach, FluidCollisionMode fluids,
			boolean passable, Predicate<TempBlock> ignored) {
		for (double start = 0; start < reach;) {
			Location origin = start == 0 ? eye : eye.clone().add(unit.clone().multiply(start));
			var hit = eye.getWorld().rayTraceBlocks(origin, unit, reach - start, fluids, passable);
			if (hit == null || hit.getHitBlock() == null) return null;
			Block cell = hit.getHitBlock();
			if (ignored == null) return cell;
			TempBlock layer = TempBlock.get(cell);
			if (layer == null || !layer.isExposed() || !ignored.test(layer)) return cell;
			double exit = Math.min(exitDistance(eye.getX(), cell.getX(), unit.getX()),
					Math.min(exitDistance(eye.getY(), cell.getY(), unit.getY()), exitDistance(eye.getZ(), cell.getZ(), unit.getZ())));
			if (!Double.isFinite(exit) || exit < start - 1e-6) return cell;
			start = Math.max(start, exit) + 1e-6;
		}
		return null;
	}

	private static double exitDistance(double eye, int block, double direction) {
		if (direction == 0) return Double.POSITIVE_INFINITY;
		return (block + (direction > 0 ? 1.0 : 0.0) - eye) / direction;
	}

	/** Block aim with a cast-specific filter. Selection rays always use the unfiltered overload. */
	public static Location projectileBlockAim(Player player, double range, Predicate<TempBlock> ignored) {
		Location eye = GeneralMethods.getBendingEye(player);
		if (!Double.isFinite(range) || range <= 0 || !loaded(eye)) return null;
		return blockAim(eye, eye.getDirection(), Math.min(128, range), ignored);
	}

	private static Location blockAim(Location eye, Vector look, double reach, Predicate<TempBlock> ignored) {
		double distance = loadedReach(eye, look, reach);
		Block block = firstBlock(eye, look, distance, FluidCollisionMode.ALWAYS, false, ignored);
		return block == null ? eye.clone().add(look.clone().multiply(distance)) : block.getLocation().add(.5, .5, .5);
	}

	/** Aim from the caster's eyes, even when the stream or shard originates off axis. */
	public static Location projectileAim(Player player, double range, double height,
			Predicate<LivingEntity> eligible) {
		return projectileAim(player, range, height, eligible, null);
	}

	public static Location projectileAim(Player player, double range, double height,
			Predicate<LivingEntity> eligible, Predicate<TempBlock> ignored) {
		final Location eye = GeneralMethods.getBendingEye(player);
		if (!Double.isFinite(range) || range <= 0 || !loaded(eye)) return null;
		final double reach = Math.min(128, range);
		final Vector look = eye.getDirection();
		final var world = eye.getWorld();
		final var hit = world.rayTraceEntities(eye, look, reach, .15,
				entity -> entity instanceof LivingEntity living && eligible.test(living));
		if (hit != null && hit.getHitEntity() instanceof LivingEntity living) {
			final double distance = hit.getHitPosition().distance(eye.toVector());
			if (clearAim(eye, look, distance, ignored)) return living.getLocation().add(0, living.getHeight() * height, 0);
		}
		return blockAim(eye, look, reach, ignored);
	}

	public static boolean clearAim(Location eye, Vector look, double distance, Predicate<TempBlock> ignored) {
		if (!Double.isFinite(distance) || distance < 0 || distance > 128 || !loaded(eye)
				|| loadedReach(eye, look, distance) < distance) return false;
		return distance < .001 || firstBlock(eye, look, distance, FluidCollisionMode.NEVER, true, ignored) == null;
	}

	public static Block earthTarget(Player player, double range) {
		return earthGround(player, aimed(player, range), range);
	}

	/** Resolve the first outline vertically. Never trace through an obstruction or turn crops into open air. */
	public static Block earthGround(Player player, Block hit, double range) {
		if (hit == null || hit.getWorld() != player.getWorld() || !loaded(hit.getLocation())
				|| !Double.isFinite(range) || range <= 0) return null;
		Material type = hit.getType();
		if (type != Material.SNOW && type != Material.SHORT_GRASS && type != Material.TALL_GRASS && type != Material.FERN
				&& type != Material.LARGE_FERN && type != Material.DEAD_BUSH && !org.bukkit.Tag.FLOWERS.isTagged(type)) {
			return snowAboveAllowed(player, hit) ? hit : null;
		}
		if (!clearCover(player, hit) || hit.getType() != type) return null;
		Block root = hit;
		if (hit.getBlockData() instanceof Bisected half) {
			boolean top = half.getHalf() == Bisected.Half.TOP;
			Block other = hit.getRelative(top ? BlockFace.DOWN : BlockFace.UP);
			if (!clearCover(player, other) || other.getType() != type
					|| !(other.getBlockData() instanceof Bisected pair) || pair.getHalf() == half.getHalf()) return null;
			if (top) root = other;
		}
		if (root.getY() <= root.getWorld().getMinHeight()) return null;
		Block ground = root.getRelative(BlockFace.DOWN);
		if (!permittedEarthPosition(player, ground, range) || ground.isLiquid() || ElementalAbility.isWater(ground.getBlockData())
				|| TempBlock.hasRecoveryRecord(ground) || TempBlock.isTempBlock(ground) || TempBlock.owns(ground)) return null;
		return ground;
	}

	/** Side hits and recalled ground must respect a protected or borrowed layer at the top as well. */
	private static boolean snowAboveAllowed(Player player, Block ground) {
		if (!loaded(ground.getLocation())) return false;
		if (ground.getY() + 1 >= ground.getWorld().getMaxHeight()) return true;
		Block cover = ground.getRelative(BlockFace.UP);
		return cover.getType() != Material.SNOW || clearCover(player, cover) && cover.getType() == Material.SNOW
				&& !TempBlock.isTempBlock(ground) && !TempBlock.hasRecoveryRecord(ground)
				&& !ground.isLiquid() && !ElementalAbility.isWater(ground.getBlockData());
	}

	private static boolean clearCover(Player player, Block block) {
		return permitted(player, block) && (block.isPassable() || block.getType() == Material.SNOW) && !block.isLiquid()
				&& !ElementalAbility.isWater(block.getBlockData()) && !TempBlock.isTempBlock(block)
				&& !TempBlock.owns(block) && !TempBlock.hasRecoveryRecord(block);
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
		if (coreAbil instanceof EarthAbility && block != null) {
			// An empty ray can recall a previous gesture. An actual barrier or refused cover cannot.
			putSource(player, null, BlockSourceType.EARTH, clickType);
			block = earthGround(player, block, MAX_RANGE);
		}
		if (!permitted(player, block)) return;
		if (coreAbil instanceof WaterAbility && WaterAbility.isSource(player, block)) {
			if (ElementalAbility.isPlantSource(block.getType())) putSource(player, block, BlockSourceType.PLANT, clickType);
			else if (snow(block)) putSource(player, block, BlockSourceType.SNOW, clickType);
			else if (ElementalAbility.isIce(block)) putSource(player, block, BlockSourceType.ICE, clickType);
			else if (ElementalAbility.isMud(block)) putSource(player, block, BlockSourceType.MUD, clickType);
			else putSource(player, block, BlockSourceType.WATER, clickType);
		} else if (coreAbil instanceof EarthAbility) {
			if (EarthAbility.isLavabendable(player, block)) {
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
		Block remembered = rememberedWater(player, range, allowWater, allowIce, allowPlant, allowSnow, clickType);
		return remembered == null ? aimed : remembered;
	}

	/** Moves with a RECENT gesture can use either hand input. Fixed-gesture moves must not mix them. */
	public static Block recentWater(Player player, double range, boolean plants) {
		if (!Double.isFinite(range) || range <= 0) return null;
		Block aimed = WaterAbility.getWaterSourceBlock(player, range, plants);
		if (aimed != null || !ConfigManager.getConfig().getBoolean("Properties.Water.DynamicSourcing")) return aimed;
		return rememberedWater(player, range, true, true, plants, true, ClickType.SHIFT_DOWN, ClickType.LEFT_CLICK);
	}

	private static Block rememberedWater(Player player, double range, boolean water, boolean ice, boolean plants,
			boolean allowSnow, ClickType... gestures) {
		BlockSourceInformation selected = null;
		var families = playerSources.get(player);
		if (families == null) return null;
		for (BlockSourceType family : new BlockSourceType[]{BlockSourceType.WATER, BlockSourceType.ICE,
				BlockSourceType.SNOW, BlockSourceType.PLANT, BlockSourceType.MUD}) {
			if (!families.containsKey(family)) continue;
			for (ClickType gesture : gestures) {
				var choice = getValidBlockSourceInformation(player, range, family, gesture);
				if (choice == null || !allowedFamily(choice.getBlock(), water, ice, plants, allowSnow)
						|| !WaterAbility.isSource(player, choice.getBlock())) continue;
				if (selected == null || choice.moreRecentThan(selected)) selected = choice;
			}
		}
		return selected == null ? null : selected.getBlock();
	}

	private static boolean allowedFamily(Block block, boolean water, boolean ice, boolean plant, boolean allowSnow) {
		if (snow(block)) return allowSnow;
		if (ElementalAbility.isIce(block)) return ice;
		if (ElementalAbility.isPlantSource(block.getType())) return plant;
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
			source = earthTarget(player, range);
		} else {
			final Block remembered = getSourceBlock(player, range, BlockSourceType.EARTH, clickType);
			if (remembered != null || !allowNearbySubstitute) return remembered;
			final BlockSourceInformation info = getBlockSourceInformation(player, BlockSourceType.EARTH, clickType);
			if (info == null || !permittedEarthPosition(player, info.getBlock(), range)) return null;
			source = EarthAbility.getNearbyEarthBlock(info.getBlock().getLocation(), 3, 1);
		}
		// Live and substitute cells must pass the same checks as a remembered EARTH source.
		if (!permittedEarthPosition(player, source, range) || !snowAboveAllowed(player, source) || EarthAbility.isLavabendable(player, source)
				|| !EarthAbility.isEarthbendable(player, source)
				|| TempBlock.isTempBlock(source) && !EarthAbility.isBendableEarthTempBlock(source)
				|| !TempBlock.isTempBlock(source) && TempBlock.hasRecoveryRecord(source)) return null;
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
				|| ElementalAbility.isPlantSource(info.getBlock().getType()) || ElementalAbility.isIce(info.getBlock()) || snow(info.getBlock()) || ElementalAbility.isMud(info.getBlock()))) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.SNOW && !snow(info.getBlock())) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.ICE && !WaterAbility.isIcebendable(info.getPlayer(), info.getBlock().getType(), false)) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.PLANT && (!ElementalAbility.isPlantSource(info.getBlock().getType()) || !WaterAbility.isSource(info.getPlayer(), info.getBlock()))) {
			return false;
		} else if (info.getSourceType() == BlockSourceType.EARTH && (!snowAboveAllowed(info.getPlayer(), info.getBlock())
				|| !EarthAbility.isEarthbendable(info.getPlayer(), info.getBlock())
				|| EarthAbility.isLavabendable(info.getPlayer(), info.getBlock())
				|| TempBlock.isTempBlock(info.getBlock()) && !EarthAbility.isBendableEarthTempBlock(info.getBlock())
				|| !TempBlock.isTempBlock(info.getBlock()) && TempBlock.hasRecoveryRecord(info.getBlock()))) {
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
