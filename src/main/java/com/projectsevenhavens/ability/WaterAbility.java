package com.projectsevenhavens.ability;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.firebending.HeatControl;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.SurgeWall;
import com.projectsevenhavens.waterbending.SurgeWave;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.ice.PhaseChange;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

public abstract class WaterAbility extends ElementalAbility {
	public static final Map<Material, Material> WATER_TRANSFORMABLE_BLOCKS = getWaterTransformableBlocks();

	public WaterAbility(final Player player) {
		super(player);
	}

	/** Validate a forming water cell before taking out a temporary terrain lease.
	 * A blocked extinguish must never be bypassed by covering the flame with water. */
	protected final boolean contactWater(Block cell) {
		if (isRemoved() || !BlockSource.loaded(cell.getLocation())) return false;
		var at = cell.getLocation().add(.5, .5, .5);
		if (reactAt(at, ElementalPart.WATER)
				|| !BlockSource.loaded(at)) return false;
		return !isFire(cell) && cell.getType() != Material.LAVA;
	}

	public boolean canAutoSource() {
		return getConfig().getBoolean("Abilities." + this.getElement() + "." + this.getName() + ".CanAutoSource");
	}

	public boolean canDynamicSource() {
		return getConfig().getBoolean("Abilities." + this.getElement() + "." + this.getName() + ".CanDynamicSource");
	}

	@Override
	public Element getElement() {
		return Element.WATER;
	}

	public Block getIceSourceBlock(final double range) {
		return getIceSourceBlock(this.player, range);
	}

	public Block getPlantSourceBlock(final double range) {
		return this.getPlantSourceBlock(range, false);
	}

	public Block getPlantSourceBlock(final double range, final boolean onlyLeaves) {
		return getPlantSourceBlock(this.player, range, onlyLeaves);
	}

	@Override
	public boolean isExplosiveAbility() {
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		return false;
	}

	public Block getSourceBlock() {
		return null;
	}

	public double getNightFactor(final double value) {
		return this.player != null ? value * getNightFactor(player.getWorld()) : 1;
	}

	public static boolean isBendableWaterTempBlock(final Block block) { // TODO: Will need to be done for earth as well.
		return isBendableWaterTempBlock(TempBlock.get(block));
	}

	public static boolean isBendableWaterTempBlock(final TempBlock tempBlock) {
		if (tempBlock == null || !tempBlock.isExposed()) return false;
		boolean legacyDetection = PhaseChange.getFrozenBlocksMap().containsKey(tempBlock) || HeatControl.getMeltedBlocks().contains(tempBlock)
				|| SurgeWall.SOURCE_BLOCKS.contains(tempBlock) || Torrent.getFrozenBlocks().containsKey(tempBlock);
		return (tempBlock.isBendableSource() && isWaterbendable(tempBlock.getBlock().getType())) || legacyDetection;
	}

	public boolean isIcebendable(final Block block) {
		return this.isIcebendable(block.getType());
	}

	public boolean isIcebendable(final Material material) {
		return this.isIcebendable(this.player, material);
	}

	public boolean isIcebendable(final Player player, final Material material) {
		return isIcebendable(player, material, false);
	}

	public boolean isPlantbendable(final Block block) {
		return this.isPlantbendable(block.getType());
	}

	public boolean isPlantbendable(final Material material) {
		return this.isPlantbendable(this.player, material);
	}

	public boolean isPlantbendable(final Player player, final Material material) {
		return isPlantbendable(player, material, false);
	}

	public boolean isWaterbendable(final Block block) {
		return this.isWaterbendable(this.player, block);
	}

	public boolean isWaterbendable(final Player player, final Block block) {
		return isWaterbendable(player, null, block);
	}

	public boolean allowBreakPlants() {
		return true;
	}

	public static boolean isWaterbendable(final Material material) {
		return isWater(material) || isIce(material) || isPlant(material) || isSnow(material) || isCauldron(material) || isMud(material) || isSponge(material);
	}

	public static Block getIceSourceBlock(final Player player, final double range) {
		Block block = BlockSource.aimed(player, range);
		return BlockSource.permitted(player, block) && isIcebendable(player, block.getType(), false)
				&& isSource(player, block) ? block : null;
	}

	public static double getNightFactor() {
		return getConfig().getDouble("Properties.Water.NightFactor");
	}

	public static double getNightFactor(final double value, final World world) {
		if (isNight(world)) {
			return value * getNightFactor();
		}

		return value;
	}

	public static double getNightFactor(final World world) {
		return getNightFactor(1, world);
	}

	public static Block getPlantSourceBlock(final Player player, final double range, final boolean onlyLeaves) {
		Block block = BlockSource.aimed(player, range);
		return BlockSource.permitted(player, block) && isPlantbendable(player, block.getType(), onlyLeaves)
				&& isSource(player, block) ? block : null;
	}

	/**
	 * Finds a valid Water source for a Player. To use dynamic source selection,
	 * use BlockSource.getWaterSourceBlock() instead of this method. Dynamic
	 * source selection saves the user's previous source for future use.
	 * {@link BlockSource#getWaterSourceBlock(Player, double)}
	 *
	 * @param player the player that is attempting to Waterbend.
	 * @param range the maximum block selection range.
	 * @param plantbending true if the player can bend plants.
	 * @return a valid Water source block, or null if one could not be found.
	 */
	public static Block getWaterSourceBlock(final Player player, final double range, final boolean plantbending) {
		Block block = BlockSource.aimed(player, range);
		return BlockSource.permitted(player, block) && isSource(player, block)
				&& (plantbending || !isPlantSource(block.getType())) ? block : null;
	}

	/** Eligibility for a source is separate from permission to replace a cell during a cast. */
	public static boolean isSource(Player player, Block block) {
		if (block == null || block.getWorld() != player.getWorld() || !BlockSource.loaded(block.getLocation())) return false;
		boolean plant = isPlantSource(block.getType());
		if (!plant && !isWaterbendable(block.getType()) && !(block.getBlockData() instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged())) return false;
		var profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null || block.getState() instanceof org.bukkit.block.TileState) return false;
		if (block.getBlockData() instanceof org.bukkit.block.data.Waterlogged data && data.isWaterlogged()) return availableLayer(block);
		if (plant) return profile.canPlantbend() && availableLayer(block);
		if (isIce(block) || isSnow(block) || block.getType() == Material.POWDER_SNOW_CAULDRON)
			return profile.canIcebend() && availableLayer(block);
		return isWaterbendable(player, null, block);
	}

	/** A persistent restore record without a live, borrowable layer is not natural terrain. */
	private static boolean availableLayer(Block block) {
		TempBlock layer = TempBlock.get(block);
		return layer == null ? !TempBlock.hasRecoveryRecord(block) : isBendableWaterTempBlock(layer);
	}

	public static boolean isAdjacentToFrozenBlock(final Block block) {
		boolean adjacent = false;
		for (final BlockFace face : GeneralMethods.ADJACENT_FACES) {
			if (PhaseChange.getFrozenBlocksAsBlock().contains((block.getRelative(face)))) {
				adjacent = true;
			}
		}
		return adjacent;
	}

	public static boolean isIcebendable(final Player player, final Material material, final boolean onlyIce) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		return bPlayer != null && isIce(material) && bPlayer.canIcebend() && (!onlyIce || material == Material.ICE);
	}

	public static boolean isPlantbendable(final Player player, final Material material, final boolean onlyLeaves) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (onlyLeaves) {
			return bPlayer != null && isPlant(material) && bPlayer.canPlantbend() && isLeaves(material);
		} else {
			return bPlayer != null && isPlantSource(material) && bPlayer.canPlantbend();
		}
	}

	public static boolean isLeaves(final Block block) {
		return block != null && isLeaves(block.getType());
	}

	public static boolean isLeaves(final Material material) {
		return Tag.LEAVES.isTagged(material);
	}

	public static boolean isSnow(final Block block) {
		return block != null && isSnow(block.getType());
	}

	public static boolean isSnow(final Material material) {
		return material == Material.SNOW || material == Material.SNOW_BLOCK || material == Material.POWDER_SNOW;
	}
	
	public static boolean isCauldron(final Block block) {
		return isCauldron(block.getType());
	}
	
	public static boolean isCauldron(final Material material) {
		return material == Material.WATER_CAULDRON || material == Material.POWDER_SNOW_CAULDRON;
	}

	public static boolean isSponge(final Block block) {
		return block != null && isSponge(block.getType());
	}

	public static boolean isSponge(final Material material) {
		return material == Material.WET_SPONGE;
	}

	/**
	 * Checks if a source block is a transformable source.
	 *
	 * @param block
	 * @return True if the block is a non-transparent source, False otherwise.
	 */
	public static boolean isTransformableBlock(final Block block) {
		return isTransformableBlock(block.getType());
	}

	public static boolean isTransformableBlock(final Material material) {
		return WATER_TRANSFORMABLE_BLOCKS.containsKey(material);
	}

	public static boolean isWaterbendable(final Player player, final String abilityName, final Block block) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null || !isWaterbendable(block.getType())) {
			return false;
		}
		if (!availableLayer(block)) {
			return false;
		} else if (isWater(block) && block.getBlockData() instanceof Levelled && ((Levelled) block.getBlockData()).getLevel() == 0) {
			return true;
		} else if (isIce(block) && !bPlayer.canIcebend()) {
			return false;
		} else if (isPlant(block) && !bPlayer.canPlantbend()) {
			return false;
		}
		return true;
	}

	public static Map<Material, Material> getWaterTransformableBlocks() {
		// If we want to revisit this configurably in the future, we can reuse this code.

		/*
		List<String> transformableBlocks = getConfig().getStringList("Properties.Water.TransformableBlocks");
		Map<Material, Material> transformables = new HashMap<>();

		for (String block : transformableBlocks) {
			String[] split = block.split(">");
			if (split.length != 2) {
				ProjectSevenHavens.log.warning("Invalid TransformableBlock: " + block);
				continue;
			}
			Material from = Material.getMaterial(split[0]);
			Material to = Material.getMaterial(split[1]);
			if (from == null || to == null) {
				ProjectSevenHavens.log.warning("Invalid TransformableBlock: " + block);
				continue;
			}
			transformables.put(from, to);
		}
		 */
		Map<Material, Material> transformables = new HashMap<>();
		transformables.put(Material.MUD, Material.DIRT);
		transformables.put(Material.PACKED_MUD, Material.DIRT);
		transformables.put(Material.MUDDY_MANGROVE_ROOTS, Material.MANGROVE_ROOTS);
		transformables.put(Material.WET_SPONGE, Material.SPONGE);
		return transformables;
	}

	/*
	public static void setupWaterTransformableBlocks() {
		if (!WATER_TRANSFORMABLE_BLOCKS.isEmpty()) {
			WATER_TRANSFORMABLE_BLOCKS.clear();
		}
		WATER_TRANSFORMABLE_BLOCKS.putAll(getWaterTransformableBlocks());
	}
	 */

	/** Use the captured material even when a paid draw has already changed the source cell. */
	public static void playFocusWaterEffect(final Player viewer, final WaterSourceVolume.Selection selected) {
		if (selected != null) SourceFocus.water(viewer, selected.source(), selected.data().getMaterial());
	}

	/** @deprecated Broadcast effect for legacy callers. Pass the caster and selection for a private marker. */
	@Deprecated
	public static void playFocusWaterEffect(final Block block) {
		block.getLocation().getWorld().spawnParticle(Particle.SMOKE, block.getLocation().add(0.5, 0.5, 0.5), 4, 0, 0, 0, 0, null, true);
	}

	public static void playIcebendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Water.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Water.IceSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Water.IceSound.Pitch");

			Sound sound = Sound.ITEM_FLINTANDSTEEL_USE;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Water.IceSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Water.IceSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playMudbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Water.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Water.MudSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Water.MudSound.Pitch");

			Sound sound = Sound.BLOCK_MUD_STEP;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Water.MudSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Water.MudSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playPlantbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Water.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Water.PlantSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Water.PlantSound.Pitch");

			Sound sound = Sound.BLOCK_GRASS_STEP;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Water.PlantSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Water.PlantSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playWaterbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Water.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Water.WaterSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Water.WaterSound.Pitch");

			Sound sound = Sound.BLOCK_WATER_AMBIENT;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Water.WaterSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Water.WaterSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static boolean updateSourceBlock(final Block sourceBlock) {
		if (isCauldron(sourceBlock)) {
			GeneralMethods.setCauldronData(sourceBlock, ((Levelled) sourceBlock.getBlockData()).getLevel() - 1);
			return true;
		} else if (isTransformableBlock(sourceBlock)) {
			if (isMud(sourceBlock)) {
				playMudbendingSound(sourceBlock.getLocation());
			} else if (isSponge(sourceBlock)) {
				sourceBlock.getWorld().playSound(sourceBlock.getLocation(), Sound.BLOCK_SLIME_BLOCK_BREAK, 1, 1);
			}
			sourceBlock.setType(WATER_TRANSFORMABLE_BLOCKS.get(sourceBlock.getType()));
			return true;
		}
		return false;
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 * <p>
	 * Removes all water spouts in a location within a certain radius.
	 *
	 * @param loc The location to use
	 * @param radius The radius around the location to remove spouts in
	 * @param source The player causing the removal
	 */
	@Deprecated
	public static void removeWaterSpouts(final Location loc, final double radius, final Player source) {
		WaterSpout.removeSpouts(loc, radius, source);
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 * <p>
	 * Removes all water spouts in a location with a radius of 1.5.
	 *
	 * @param loc The location to use
	 * @param source The player causing the removal
	 */
	@Deprecated
	public static void removeWaterSpouts(final Location loc, final Player source) {
		removeWaterSpouts(loc, 1.5, source);
	}

	/**
	 * Apply modifiers to this value. Applies the night factor to it
	 * @param value The value to modify
	 * @return The modified value
	 */
	@Override
	@Deprecated
	public double applyModifiers(double value) {
		return GeneralMethods.applyModifiers(value, getNightFactor(1.0));
	}

	/**
	 * Apply modifiers to this value. Applies the night factor to it
	 * @param value The value to modify
	 * @return The modified value
	 */
	@Deprecated
	public long applyModifiers(long value) {
		return GeneralMethods.applyModifiers(value, getNightFactor(1.0));
	}

	/**
	 * Apply modifiers to this value inversely (makes it smaller). Applies the night factor to it
	 * @param value The value to modify
	 * @return The modified value
	 */
	@Deprecated
	public double applyInverseModifiers(double value) {
		return GeneralMethods.applyInverseModifiers(value, getNightFactor(1.0));
	}

	/**
	 * Apply modifiers to this value inversely (makes it smaller). Applies the night factor to it
	 * @param value The value to modify
	 * @return The modified value
	 */
	@Deprecated
	public long applyInverseModifiers(long value) {
		return GeneralMethods.applyInverseModifiers(value, getNightFactor(1.0));
	}

	public static void stopBending() {
		SurgeWall.removeAllCleanup();
		SurgeWave.removeAllCleanup();
		WaterArms.removeAllCleanup();
	}
}
