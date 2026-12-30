package com.projectsevenhavens.ability;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
		var gate74 = BloodGate.WaterAbility_contactWater_gate1.observe(isRemoved());
		if (gate74.probe == 2) gate74 = gate74.observe(BlockSource.loaded(cell.getLocation()));
		if (gate74.accept()) return false;
		var at = cell.getLocation().add(.5, .5, .5);
		var gate75 = BloodGate.WaterAbility_contactWater_gate2.observe(reactAt(at, ElementalPart.WATER));
		if (gate75.probe == 2) gate75 = gate75.observe(BlockSource.loaded(at));
		if (gate75.accept()) return false;
		return BloodRules.elementals_contact(materialKind(cell.getType()), true, false, false, false);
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
		if (player == null) return BloodRules.elementals_factor(value, 1, true, 0, false, false);
		return getNightFactor(value, player.getWorld());
	}

	public static boolean isBendableWaterTempBlock(final Block block) { // TODO: Will need to be done for earth as well.
		return isBendableWaterTempBlock(TempBlock.get(block));
	}

	public static boolean isBendableWaterTempBlock(final TempBlock tempBlock) {
		var gate76 = BloodGate.WaterAbility_isBendableWaterTempBlock_gate1.observe(tempBlock == null);
		if (gate76.probe == 2) gate76 = gate76.observe(tempBlock.isExposed());
		if (gate76.accept()) return false;
		var decision52 = BloodGate.WaterAbility_isBendableWaterTempBlock_decision1.observe(PhaseChange.getFrozenBlocksMap().containsKey(tempBlock));
		if (decision52.probe == 2) decision52 = decision52.observe(HeatControl.getMeltedBlocks().contains(tempBlock));
		if (decision52.probe == 3) decision52 = decision52.observe(SurgeWall.SOURCE_BLOCKS.contains(tempBlock));
		if (decision52.probe == 4) decision52 = decision52.observe(Torrent.ownsFrozen(tempBlock));
		boolean legacyDetection = decision52.accept();
		boolean marked = tempBlock.isBendableSource();
		Material type = marked ? tempBlock.getBlock().getType() : null;
		var decision53 = BloodGate.WaterAbility_isBendableWaterTempBlock_decision2.observe(marked);
		if (decision53.probe == 2) decision53 = decision53.observe(isPlantSource(type));
		boolean plant = decision53.accept();
		return BloodRules.elementals_water_layer(marked, legacyDetection, materialKind(type),
				marked && isIce(type), plant, plant && Tag.LOGS.isTagged(type), isMud(type));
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
		boolean plant = isPlantSource(material);
		return BloodRules.elementals_water_material(materialKind(material), isIce(material), plant,
				plant && Tag.LOGS.isTagged(material), isMud(material));
	}

	private static final long ICE_AIM = BloodRules.soils_aim(BloodRules.SOILS_OP_ICE, false);
	private static final long PLANT_AIM = BloodRules.soils_aim(BloodRules.SOILS_OP_PLANT, true);
	private static final long WATER_AIM = BloodRules.soils_aim(BloodRules.SOILS_OP_WATER, false);
	private static final long MIXED_AIM = BloodRules.soils_aim(BloodRules.SOILS_OP_WATER, true);

	private static Block aimedDraw(Player player, double range, long checks, boolean ice, boolean onlyLeaves) {
		Block block = BlockSource.aimed(player, range);
		for (long probe = checks; probe != 0; probe >>>= 4) {
			boolean ok = switch ((int) (probe & 15)) {
				case BloodRules.SOILS_OP_PERMISSION -> BlockSource.permitted(player, block);
				case BloodRules.SOILS_OP_LICENSE -> ice
						? isIcebendable(player, block.getType(), false)
						: isPlantbendable(player, block.getType(), onlyLeaves);
				case BloodRules.SOILS_OP_SOURCE -> isSource(player, block);
				case BloodRules.SOILS_OP_EXCLUDE_PLANTS -> !isPlantSource(block.getType());
				default -> throw new IllegalStateException("Unknown source rule");
			};
			if (!ok) return null;
		}
		return block;
	}

	public static Block getIceSourceBlock(final Player player, final double range) {
		return aimedDraw(player, range, ICE_AIM, true, false);
	}

	public static double getNightFactor() {
		return getConfig().getDouble("Properties.Water.NightFactor");
	}

	public static double getNightFactor(final double value, final World world) {
		long time = world.getTime();
		var decision54 = BloodGate.WaterAbility_getNightFactor_decision1.observe(world.getEnvironment() == World.Environment.NETHER);
		if (decision54.probe == 2) decision54 = decision54.observe(world.getEnvironment() == World.Environment.THE_END);
		boolean fixed = decision54.accept();
		return BloodRules.elementals_factor(value, getNightFactor(), true, time, fixed, true);
	}

	public static double getNightFactor(final World world) {
		return getNightFactor(1, world);
	}

	public static Block getPlantSourceBlock(final Player player, final double range, final boolean onlyLeaves) {
		return aimedDraw(player, range, PLANT_AIM, false, onlyLeaves);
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
		return aimedDraw(player, range, plantbending ? MIXED_AIM : WATER_AIM, false, false);
	}

	/** Eligibility for a source is separate from permission to replace a cell during a cast. */
	public static boolean isSource(Player player, Block block) {
		if (block == null || block.getWorld() != player.getWorld() || !BlockSource.loaded(block.getLocation())) return false;
		Material material = block.getType();
		boolean wet = block.getBlockData() instanceof org.bukkit.block.data.Waterlogged data && data.isWaterlogged();
		int route = BloodRules.matter_draw(materialKind(material), wet, isPlantSource(material), isIce(material),
				material == Material.POWDER_SNOW_CAULDRON, isMud(material));
		if (route == 0) return false;
		var profile = BendingPlayer.getBendingPlayer(player);
		var gate77 = BloodGate.WaterAbility_isSource_gate1.observe(profile == null);
		if (gate77.probe == 2) gate77 = gate77.observe(block.getState() instanceof org.bukkit.block.TileState);
		if (gate77.accept()) return false;
		return switch (route) {
			case 1 -> availableLayer(block);
			case 2 -> isWaterbendable(player, null, block);
			case 3 -> profile.canPlantbend() && availableLayer(block);
			case 4 -> profile.canIcebend() && availableLayer(block);
			default -> false;
		};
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
		if (bPlayer == null) return false;
		int tags = materialTraits(material);
		return BloodRules.soils_skilled(tags, BloodRules.SOILS_OP_ICE, isIce(material) && bPlayer.canIcebend(), onlyIce, material == Material.ICE);
	}

	public static boolean isPlantbendable(final Player player, final Material material, final boolean onlyLeaves) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		var gate78 = BloodGate.WaterAbility_isPlantbendable_gate1.observe(bPlayer == null);
		if (gate78.probe == 2) gate78 = gate78.observe(isPlantSource(material));
		if (gate78.accept()) return false;
		return BloodRules.element_water_plant(onlyLeaves, material == Material.GRASS_BLOCK,
				onlyLeaves && Tag.LOGS.isTagged(material), onlyLeaves && isLeaves(material), bPlayer.canPlantbend());
	}

	public static boolean isLeaves(final Block block) {
		var decision55 = BloodGate.WaterAbility_isLeaves_decision1.observe(block != null);
		if (decision55.probe == 2) decision55 = decision55.observe(isLeaves(block.getType()));
		return decision55.accept();
	}

	public static boolean isLeaves(final Material material) {
		return Tag.LEAVES.isTagged(material);
	}

	public static boolean isSnow(final Block block) {
		var decision56 = BloodGate.WaterAbility_isSnow_decision1.observe(block != null);
		if (decision56.probe == 2) decision56 = decision56.observe(isSnow(block.getType()));
		return decision56.accept();
	}

	public static boolean isSnow(final Material material) {
		return (materialKind(material) & 8) != 0;
	}
	
	public static boolean isCauldron(final Block block) {
		return isCauldron(block.getType());
	}
	
	public static boolean isCauldron(final Material material) {
		return (materialKind(material) & 16) != 0;
	}

	public static boolean isSponge(final Block block) {
		var decision57 = BloodGate.WaterAbility_isSponge_decision1.observe(block != null);
		if (decision57.probe == 2) decision57 = decision57.observe(isSponge(block.getType()));
		return decision57.accept();
	}

	public static boolean isSponge(final Material material) {
		return (materialKind(material) & 32) != 0;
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
		final BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null) return false;
		Material material = block.getType();
		boolean plant = isPlantSource(material);
		int route = BloodRules.matter_passage(materialKind(material), isIce(material), plant,
				plant && Tag.LOGS.isTagged(material), isMud(material));
		var gate79 = BloodGate.WaterAbility_isWaterbendable_gate1.observe(route == 0);
		if (gate79.probe == 2) gate79 = gate79.observe(availableLayer(block));
		if (gate79.accept()) return false;
		boolean full = isWater(block) && block.getBlockData() instanceof Levelled level && level.getLevel() == 0;
		boolean ice = route == 2 || route == 4, foliage = route == 3 || route == 4;
		return BloodRules.element_water_passage(full, ice, foliage,
				!full && ice && profile.canIcebend(), !full && foliage && profile.canPlantbend());
	}

	public static Map<Material, Material> getWaterTransformableBlocks() {
		Map<Material, Material> transformables = new HashMap<>();
		for (Material type : Material.values()) {
			switch ((materialKind(type) >>> 9) & 3) {
				case 1 -> transformables.put(type, Material.DIRT);
				case 2 -> transformables.put(type, Material.MANGROVE_ROOTS);
				case 3 -> transformables.put(type, Material.SPONGE);
			}
		}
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
		Material material = sourceBlock.getType();
		int kind = materialKind(material);
		int[] remaining = new int[1];
		int action = BloodRules.matter_drain(kind, isTransformableBlock(material), isMud(material),
				(kind & 16) != 0 ? ((Levelled) sourceBlock.getBlockData()).getLevel() : 0, remaining);
		if (action == 0) return false;
		if (action == 1) {
			GeneralMethods.setCauldronData(sourceBlock, remaining[0]);
			return true;
		}
		if (action == 2) playMudbendingSound(sourceBlock.getLocation());
		else if (action == 3) sourceBlock.getWorld().playSound(sourceBlock.getLocation(), Sound.BLOCK_SLIME_BLOCK_BREAK, 1, 1);
		sourceBlock.setType(WATER_TRANSFORMABLE_BLOCKS.get(sourceBlock.getType()));
		return true;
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
