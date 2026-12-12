package com.projectsevenhavens.ability;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import com.projectsevenhavens.earthbending.metal.Extraction;
import com.projectsevenhavens.earthbending.passive.DensityShift;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.Information;
import com.projectsevenhavens.util.TempBlock;

public abstract class EarthAbility extends ElementalAbility {

	private static final HashSet<Block> PREVENT_EARTHBENDING = new HashSet<Block>();
	private static final Map<Block, Information> MOVED_EARTH = new ConcurrentHashMap<Block, Information>();
	private static final Map<Integer, Information> TEMP_AIR_LOCATIONS = new ConcurrentHashMap<Integer, Information>();
	private static final ArrayList<Block> PREVENT_PHYSICS = new ArrayList<Block>();

	/** The installed material can differ from both the captured source and its eventual rollback state. */
	private static final class Shift extends Information {
		private BlockData installed;
		private boolean sourceClaimed;
		private long shiftedAt;

		@Override
		public void setTime(long time) {
			super.setTime(time);
			shiftedAt = CoreAbility.getCurrentTick();
		}

		boolean stillPresent(Block block) {
			return installed != null && block.getBlockData().equals(installed);
		}
	}

	public static boolean readyToRestore(Information info, long delayMillis) {
		if (info instanceof Shift shift)
			return CoreAbility.getCurrentTick() - shift.shiftedAt >= Math.ceilDiv(delayMillis, 50L);
		return System.currentTimeMillis() - info.getTime() >= delayMillis;
	}

	protected int noiseReduction = 0;

	public EarthAbility(final Player player) {
		super(player);
	}

	public int getEarthbendableBlocksLength(final Block block, Vector direction, final int maxlength) {
		final Location location = block.getLocation();
		direction = direction.normalize();
		for (int i = 0; i <= maxlength; i++) {
			final double j = i;
			if (!this.isEarthbendable(location.clone().add(direction.clone().multiply(j)).getBlock())) {
				return i;
			}
		}
		return maxlength;
	}

	public Block getEarthSourceBlock(final double range) {
		return getEarthSourceBlock(this.player, this.getName(), range);
	}

	@Override
	public Element getElement() {
		return Element.EARTH;
	}

	public Block getLavaSourceBlock(final double range) {
		return getLavaSourceBlock(this.player, this.getName(), range);
	}

	public Block getTargetEarthBlock(final int range) {
		return getTargetEarthBlock(this.player, range);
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

	@Override
	public void handleCollision(final Collision collision) {
		super.handleCollision(collision);
		if (collision.isRemovingFirst()) {
			collision.getLocationFirst().getWorld().spawnParticle(Particle.BLOCK, collision.getLocationFirst(), 10, 1, 1, 1, 0.1, Material.DIRT.createBlockData(), true);
		}
	}
	public static boolean isBendableEarthTempBlock(final Block block) {
		return isBendableEarthTempBlock(TempBlock.get(block));
	}

	public static boolean isBendableEarthTempBlock(final TempBlock tempBlock) {
		return isBendableEarthTempBlock(tempBlock, false, true, false, true);
	}

	public static boolean isBendableEarthTempBlock(final TempBlock tempBlock, final boolean metal, final boolean sand, final boolean lava, final boolean mud) {
		if (tempBlock == null || !tempBlock.isExposed() || TempBlock.getAll(tempBlock.getBlock()).size() != 1) return false;
		boolean legacyDetection = DensityShift.getSandBlocks().contains(tempBlock);
		boolean detection = (tempBlock.isBendableSource() && isEarthbendable(tempBlock.getBlock().getType(), metal, sand, lava, mud));
		return detection || legacyDetection;
	}

	public static boolean isEarthbendable(final Material material, final boolean metal, final boolean sand, final boolean lava, final boolean mud) {
		return isEarth(material) || (metal && isMetal(material)) || (sand && isSand(material)) || (lava && isLava(material)) || (mud && isMud(material));
	}

	public static boolean isEarthbendable(final Material material, final boolean metal, final boolean sand, final boolean lava) {
		return isEarthbendable(material, metal, sand, lava, true);
	}

	public boolean isEarthbendable(final Block block) {
		return isEarthbendable(this.player, this.getName(), block);
	}

	public static boolean isEarthbendable(final Player player, final Block block) {
		return isEarthbendable(player, null, block);
	}

	public boolean isLavabendable(final Block block) {
		return isLavabendable(this.player, block);
	}

	public boolean isMetalbendable(final Block block) {
		return this.isMetalbendable(block.getType());
	}

	public boolean isMetalbendable(final Material material) {
		return isMetalbendable(this.player, material);
	}

	public boolean isSandbendable(final Block block) {
		return this.isSandbendable(block.getType());
	}

	public boolean isSandbendable(final Material material) {
		return isSandbendable(this.player, material);
	}

	public boolean moveEarth(final Block block, final Vector direction, final int chainlength) {
		return this.moveEarth(block, direction, chainlength, true);
	}

	public boolean moveEarth(Block block, final Vector direction, final int chainlength, final boolean throwplayer) {
		if ((!TempBlock.isTempBlock(block) || isBendableEarthTempBlock(block)) && this.isEarthbendable(block) && !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
			// If the source block is a bendable TempBlock remove it before moving.
			BlockState tempBlockOriginalState = null;
			if (TempBlock.isTempBlock(block) && isBendableEarthTempBlock(block)
					&& !DensityShift.isPassiveSand(block)) {
				tempBlockOriginalState = TempBlock.get(block).getState();
				TempBlock.removeBlock(block);
			}

			boolean up = false;
			boolean down = false;
			final Vector norm = direction.clone().normalize();
			if (norm.dot(new Vector(0, 1, 0)) == 1) {
				up = true;
			} else if (norm.dot(new Vector(0, -1, 0)) == 1) {
				down = true;
			}

			final Vector negnorm = norm.clone().multiply(-1);
			final Location location = block.getLocation();
			final ArrayList<Block> blocks = new ArrayList<Block>();

			for (double j = -2; j <= chainlength; j++) {
				final Block checkblock = location.clone().add(negnorm.clone().multiply(j)).getBlock();
				if (!PREVENT_PHYSICS.contains(checkblock)) {
					blocks.add(checkblock);
					PREVENT_PHYSICS.add(checkblock);
				}
			}

			Block affectedblock = location.clone().add(norm).getBlock();
			if (DensityShift.isPassiveSand(block)) {
				DensityShift.revertSand(block);
			}
			if (TempBlock.isTempBlock(affectedblock)) {
				TempBlock.get(affectedblock).revertBlock();
			}
			if (LavaFlow.isLavaFlowBlock(block)) {
				LavaFlow.removeBlock(block);
			}

			if (affectedblock == null) {
				return false;
			} else if (this.isTransparent(affectedblock)) {
				if (throwplayer) {
					for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(affectedblock.getLocation(), 1.75)) {
						if (entity instanceof LivingEntity) {
							final LivingEntity lentity = (LivingEntity) entity;
							if (lentity.getEyeLocation().getBlockX() == affectedblock.getX() && lentity.getEyeLocation().getBlockZ() == affectedblock.getZ()) {
								if (!(entity instanceof FallingBlock)) {
									GeneralMethods.setVelocity(this, entity, norm.clone().multiply(.75));

								}
							}
						} else {
							if (entity.getLocation().getBlockX() == affectedblock.getX() && entity.getLocation().getBlockZ() == affectedblock.getZ()) {
								if (!(entity instanceof FallingBlock)) {
									GeneralMethods.setVelocity(this, entity, norm.clone().multiply(.75));
								}
							}
						}
					}
				}
				if (up) {
					final Block topblock = affectedblock.getRelative(BlockFace.UP);
					if (!isAir(topblock.getType())) {
						GeneralMethods.breakBlock(affectedblock);
					} else if (!affectedblock.isLiquid() && !isAir(affectedblock.getType())) {
						moveEarthBlock(affectedblock, topblock);
					}
				} else {
					GeneralMethods.breakBlock(affectedblock);
				}

				moveEarthBlock(block, affectedblock);
				// If source was a bendable TempBlock, override the stored state in MOVED_EARTH
				// with the TempBlock's original state so revert restores the correct block
				if (tempBlockOriginalState != null && MOVED_EARTH.containsKey(affectedblock)) {
					MOVED_EARTH.get(affectedblock).setState(tempBlockOriginalState);
				}

				// Play sound every other tick, but also alternate on the tick that it should occur on for each different ability
				if ((CoreAbility.getCurrentTick() + this.getId()) % (2 + this.noiseReduction) == 0)
					playEarthbendingSound(block.getLocation());

				for (double i = 1; i < chainlength; i++) {
					affectedblock = location.clone().add(negnorm.getX() * i, negnorm.getY() * i, negnorm.getZ() * i).getBlock();
					BlockState chainTempBlockState = null;
					if (TempBlock.isTempBlock(affectedblock) && isBendableEarthTempBlock(affectedblock) && !DensityShift.isPassiveSand(affectedblock)) {
						chainTempBlockState = TempBlock.get(affectedblock).getState();
						TempBlock.removeBlock(affectedblock);
					}
					if (!this.isEarthbendable(affectedblock)) {
						if (down) {
							if (this.isTransparent(affectedblock) && !affectedblock.isLiquid() && !isAir(affectedblock.getType())) {
								moveEarthBlock(affectedblock, block);
							}
						}
						break;
					}
					if (DensityShift.isPassiveSand(affectedblock)) {
						DensityShift.revertSand(affectedblock);
					}
					if (block == null) {
						for (final Block checkblock : blocks) {
							PREVENT_PHYSICS.remove(checkblock);
						}
						return false;
					}
					moveEarthBlock(affectedblock, block);
					if (chainTempBlockState != null && MOVED_EARTH.containsKey(block)) {
						MOVED_EARTH.get(block).setState(chainTempBlockState);
					}
					block = affectedblock;
				}

				final int i = chainlength;
				affectedblock = location.clone().add(negnorm.getX() * i, negnorm.getY() * i, negnorm.getZ() * i).getBlock();
				if (!this.isEarthbendable(affectedblock)) {
					if (down) {
						if (this.isTransparent(affectedblock) && !affectedblock.isLiquid() && !isAir(affectedblock.getType())) {
							moveEarthBlock(affectedblock, block);
						}
					}
				}
			} else {
				for (final Block checkblock : blocks) {
					PREVENT_PHYSICS.remove(checkblock);
				}
				return false;
			}
			for (final Block checkblock : blocks) {
				PREVENT_PHYSICS.remove(checkblock);
			}
			return true;
		}
		return false;
	}

	public void moveEarth(final Location location, final Vector direction, final int chainlength) {
		this.moveEarth(location, direction, chainlength, true);
	}

	public void moveEarth(final Location location, final Vector direction, final int chainlength, final boolean throwplayer) {
		this.moveEarth(location.getBlock(), direction, chainlength, throwplayer);
	}

	/**
	 * Creates a temporary air block.
	 *
	 * @param block The block to use as a base
	 */
	public static void addTempAirBlock(final Block block) {
		if (!TempBlock.loaded(block) || TempBlock.isTempBlock(block) || TempBlock.owns(block)
				|| block.getState() instanceof TileState) return;
		Information info = MOVED_EARTH.remove(block);
		if (info instanceof Shift shift && !shift.stillPresent(block)) {
			if (!block.equals(shift.getState().getBlock())) deferOriginal(shift);
			return;
		}
		if (info == null) {
			info = new Shift();
			info.setBlock(block);
			info.setState(block.getState());
		}
		block.setType(Material.AIR, false);
		deferOriginal(info);
	}

	public static void displaySandParticle(final Location loc, final int amount, final double xOffset, final double yOffset, final double zOffset, final double speed, final boolean red) {
		if (amount <= 0) {
			return;
		}

		final Material sand = red ? Material.RED_SAND : Material.SAND;
		final Material stone = red ? Material.RED_SANDSTONE : Material.SANDSTONE;

		loc.getWorld().spawnParticle(Particle.BLOCK, loc, amount, xOffset, yOffset, zOffset, speed, sand.createBlockData());
		loc.getWorld().spawnParticle(Particle.BLOCK, loc, amount, xOffset, yOffset, zOffset, speed, stone.createBlockData());
	}

	/**
	 * Finds a valid Earth source for a Player. To use dynamic source selection,
	 * use BlockSource.getEarthSourceBlock() instead of this method. Dynamic
	 * source selection saves the user's previous source for future use.
	 * {@link BlockSource#getEarthSourceBlock(Player, double, com.projectsevenhavens.util.ClickType)}
	 *
	 * @param range the maximum block selection range.
	 * @return a valid Earth source block, or null if one could not be found.
	 */
	public static Block getEarthSourceBlock(final Player player, final String abilityName, final double range) {
		Block block = BlockSource.earthTarget(player, range);
		return BlockSource.permitted(player, block) && isEarthbendable(player, abilityName, block) ? block : null;
	}

	public static Block getLavaSourceBlock(final Player player, final double range) {
		return getLavaSourceBlock(player, null, range);
	}

	/**
	 * Finds a valid Lava source for a Player. To use dynamic source selection,
	 * use BlockSource.getLavaSourceBlock() instead of this method. Dynamic
	 * source selection saves the user's previous source for future use.
	 * {@link BlockSource#getLavaSourceBlock(Player, double, com.projectsevenhavens.util.ClickType)}
	 *
	 * @param range the maximum block selection range.
	 * @return a valid Lava source block, or null if one could not be found.
	 */
	public static Block getLavaSourceBlock(final Player player, final String abilityName, final double range) {
		Block block = BlockSource.aimed(player, range);
		return BlockSource.permitted(player, block) && isLavabendable(player, block)
				&& !RegionProtection.isRegionProtected(player, block.getLocation(), abilityName) ? block : null;
	}

	public static double getMetalAugment(final double value) {
		return value * getConfig().getDouble("Properties.Earth.MetalPowerFactor");
	}

	public static Map<Block, Information> getMovedEarth() {
		return MOVED_EARTH;
	}

	/**
	 * Attempts to find the closest earth block near a given location.
	 *
	 * @param loc the initial location to search from.
	 * @param radius the maximum radius to search for the earth block.
	 * @param maxVertical the maximum block height difference between the
	 *            starting location and the earth bendable block.
	 * @return an earth bendable block, or null.
	 */
	public static Block getNearbyEarthBlock(final Location loc, final double radius, final int maxVertical) {
		if (loc == null) {
			return null;
		}

		final int rotation = 30;
		for (int i = 0; i < radius; i++) {
			Vector tracer = new Vector(i, 1, 0);
			for (int deg = 0; deg < 360; deg += rotation) {
				final Location searchLoc = loc.clone().add(tracer);
				if (!BlockSource.loaded(searchLoc)) {
					tracer = GeneralMethods.rotateXZ(tracer, rotation);
					continue;
				}
				final Block block = GeneralMethods.getTopBlock(searchLoc, maxVertical);

				if (block != null && isEarthbendable(block.getType(), true, true, true)) {
					return block;
				}
				tracer = GeneralMethods.rotateXZ(tracer, rotation);
			}
		}
		return null;
	}

	public static HashSet<Block> getPreventEarthbendingBlocks() {
		return PREVENT_EARTHBENDING;
	}

	public static ArrayList<Block> getPreventPhysicsBlocks() {
		return PREVENT_PHYSICS;
	}

	public static ChatColor getSubChatColor() {
		return ChatColor.valueOf(ConfigManager.getConfig().getString("Properties.Chat.Colors.EarthSub"));
	}

	public static Block getTargetEarthBlock(final Player player, final int range) {
		return player.getTargetBlock(getTransparentMaterialSet(), Math.max(range, 1));
	}

	public static Map<Integer, Information> getTempAirLocations() {
		return TEMP_AIR_LOCATIONS;
	}

	public static boolean isEarthbendable(final Player player, final String abilityName, final Block block) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null || !isEarthbendable(block.getType(), true, true, true) || PREVENT_EARTHBENDING.contains(block)
				|| RegionProtection.isRegionProtected(player, block.getLocation(), CoreAbility.getAbility(abilityName))) {
			return false;
		} else if (isMetal(block) && !bPlayer.canMetalbend()) {
			return false;
		} else if (isSand(block) && !bPlayer.canSandbend()) {
			return false;
		} else if (isLava(block) && !bPlayer.canLavabend()) {
			return false;
		}
		return true;
	}

	public static boolean isEarthRevertOn() {
		return getConfig().getBoolean("Properties.Earth.RevertEarthbending");
	}

	public static boolean isLavabendable(final Player player, final Block block) {
		var profile = BendingPlayer.getBendingPlayer(player);
		if (profile != null && profile.canLavabend() && isLava(block) && block.getBlockData() instanceof Levelled level && level.getLevel() == 0) {
			return true;
		}
		return false;
	}

	public static boolean isMetalbendable(final Player player, final Material material) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		return bPlayer != null && isMetal(material) && bPlayer.canMetalbend();
	}

	public static boolean isSandbendable(final Player player, final Material material) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		return bPlayer != null && isSand(material) && bPlayer.canSandbend();
	}

	public static void moveEarthBlock(final Block source, final Block target) {
		if (!TempBlock.loaded(source) || !TempBlock.loaded(target) || source.getWorld() != target.getWorld()
				|| source.equals(target) || TempBlock.isTempBlock(source) || TempBlock.isTempBlock(target)
				|| TempBlock.owns(source) || TempBlock.owns(target)
				|| source.getState() instanceof TileState || target.getState() instanceof TileState) return;
		Information info = MOVED_EARTH.remove(source);
		if (info instanceof Shift shift && !shift.stillPresent(source)) {
			// A later ability is moving a replacement. It cannot inherit the old source.
			deferOriginal(info);
			info = null;
		}
		if (info == null) {
			info = new Shift();
			info.setBlock(source);
			info.setState(source.getState());
		}
		info.setTime(System.currentTimeMillis());

		if (info.getState().getType() == Material.SAND) {
			target.setType(Material.SANDSTONE, false);
		} else if (info.getState().getType() == Material.RED_SAND) {
			target.setType(Material.RED_SANDSTONE, false);
		} else if (info.getState().getType() == Material.GRAVEL) {
			target.setType(Material.STONE, false);
		} else if (info.getState().getType().name().endsWith("CONCRETE_POWDER")) {
			target.setType(Material.getMaterial(info.getState().getType().name().replace("_POWDER", "")), false);
		} else {
			target.setBlockData(info.getState().getBlockData(), false);
		}

		if (info instanceof Shift shift) shift.installed = target.getBlockData().clone();
		Information displaced = MOVED_EARTH.put(target, info);
		if (displaced != null && !target.equals(displaced.getState().getBlock())) deferOriginal(displaced);
		source.setType(Material.AIR, false);
	}

	private static void deferOriginal(Information info) {
		if (info instanceof Shift shift && shift.sourceClaimed) return;
		info.setTime(System.currentTimeMillis());
		TEMP_AIR_LOCATIONS.put(info.getID(), info);
	}

	/** A successful placement owns this cell even when the new material exactly matches the old one.
	 * Retire the vacancy too, so mining the placed block later cannot resurrect the displaced source. */
	public static void placedBlock(Block block) {
		if (MOVED_EARTH.isEmpty() && TEMP_AIR_LOCATIONS.isEmpty()) return;
		Information displaced = MOVED_EARTH.remove(block);
		if (displaced != null && !block.equals(displaced.getState().getBlock())) deferOriginal(displaced);
		for (Information info : MOVED_EARTH.values()) {
			if (info instanceof Shift shift && block.equals(info.getState().getBlock())) shift.sourceClaimed = true;
		}
		TEMP_AIR_LOCATIONS.entrySet().removeIf(entry -> block.equals(entry.getValue().getState().getBlock()));
	}

	public static void playEarthbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Earth.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Earth.EarthSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Earth.EarthSound.Pitch");

			Sound sound = Sound.ENTITY_GHAST_SHOOT;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Earth.EarthSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Earth.EarthSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playMetalbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Earth.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Earth.MetalSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Earth.MetalSound.Pitch");

			Sound sound = Sound.ENTITY_IRON_GOLEM_HURT;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Earth.MetalSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Earth.MetalSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playMudbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Earth.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Earth.MudSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Earth.MudSound.Pitch");

			Sound sound = Sound.BLOCK_MUD_PLACE;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Earth.MudSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Earth.MudSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playSandbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Earth.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Earth.SandSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Earth.SandSound.Pitch");

			Sound sound = Sound.BLOCK_SAND_BREAK;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Earth.SandSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Earth.SandSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playLavabendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Earth.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Earth.LavaSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Earth.LavaSound.Pitch");

			Sound sound = Sound.BLOCK_LAVA_AMBIENT;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Earth.LavaSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Earth.LavaSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void removeAllEarthbendedBlocks() {
		revertWhere(block -> true);
	}

	public static void revertInChunk(Chunk chunk) {
		revertWhere(block -> block.getWorld() == chunk.getWorld() && (block.getX() >> 4) == chunk.getX()
				&& (block.getZ() >> 4) == chunk.getZ());
	}

	public static void revertInWorld(World world) {
		revertWhere(block -> block.getWorld() == world);
	}

	private static void revertWhere(Predicate<Block> inside) {
		if (MOVED_EARTH.isEmpty() && TEMP_AIR_LOCATIONS.isEmpty() || !isEarthRevertOn()) return;
		MOVED_EARTH.forEach((block, info) -> {
			if ((inside.test(block) || inside.test(info.getState().getBlock())) && MOVED_EARTH.get(block) == info)
				revertBlock(block);
		});
		TEMP_AIR_LOCATIONS.forEach((id, info) -> {
			if (inside.test(info.getState().getBlock()) && TEMP_AIR_LOCATIONS.get(id) == info) revertAirBlock(id, true);
		});
	}

	public static void removeRevertIndex(final Block block) {
		if (MOVED_EARTH.containsKey(block)) {
			final Information info = MOVED_EARTH.get(block);
			if (info instanceof Shift shift && !shift.stillPresent(block)) {
				if (MOVED_EARTH.remove(block, info)) deferOriginal(info);
				return;
			}
			if (block.getType() == Material.SANDSTONE && info.getType() == Material.SAND) {
				block.setType(Material.SAND, false);
			}
			if (RaiseEarth.blockInAllAffectedBlocks(block)) {
				EarthAbility.revertBlock(block);
			}

			MOVED_EARTH.remove(block);
		}
	}

	public static void revertAirBlock(final int i) {
		revertAirBlock(i, false);
	}

	public static void revertAirBlock(final int i, final boolean force) {
		final Information info = TEMP_AIR_LOCATIONS.get(i);
		if (info == null) return;
		final Block block = info.getState().getBlock();
		if (!TempBlock.loaded(block) || TempBlock.isTempBlock(block) || TempBlock.owns(block) || MOVED_EARTH.containsKey(block)
				|| Extraction.isSourceFenced(block.getLocation())) return;

		if (!ElementalAbility.isAir(block.getType()) && !block.isLiquid()) {
			TEMP_AIR_LOCATIONS.remove(i, info);
			return;
		} else {
			if (restoreSource(info)) TEMP_AIR_LOCATIONS.remove(i, info);
		}
	}

	private static boolean restoreSource(Information info) {
		var saved = info.getState();
		Block cell = saved.getBlock();
		if (saved instanceof TileState || cell.getState() instanceof TileState) return false;
		if (cell.getBlockData().equals(saved.getBlockData())) return true;
		if (TempBlock.occupied(cell, saved.getBlockData())) {
			// Hand an occupied vacancy to the same guarded retry queue as a tunnel.
			// The new lease owns only this exact vacancy, never a later occupant's edit.
			TempBlock vacancy = new TempBlock(cell, cell.getBlockData());
			if (!vacancy.isExposed()) return false;
			vacancy.setState(saved);
			boolean captured = vacancy.getState() == saved;
			vacancy.revertBlock();
			return captured;
		}
		return saved.update(true, false) && cell.getBlockData().equals(saved.getBlockData());
	}

	public static boolean revertBlock(final Block block) {
		if (!isEarthRevertOn()) {
			MOVED_EARTH.remove(block);
			return false;
		}
		if (MOVED_EARTH.containsKey(block)) {
			final Information info = MOVED_EARTH.get(block);
			final Block sourceblock = info.getState().getBlock();
			if (!TempBlock.loaded(block) || !TempBlock.loaded(sourceblock)
					|| TempBlock.isTempBlock(block) || TempBlock.isTempBlock(sourceblock)
					|| TempBlock.owns(block) || TempBlock.owns(sourceblock)
					|| Extraction.isSourceFenced(block.getLocation()) || Extraction.isSourceFenced(sourceblock.getLocation())) return false;
			if (info instanceof Shift shift && !shift.stillPresent(block)) {
				// Leave foreign edits intact. Restore only the vacated source, when it is safe.
				if (MOVED_EARTH.remove(block, info) && !block.equals(sourceblock)) deferOriginal(info);
				return true;
			}

			if (block.equals(sourceblock)) {
				if (!(info instanceof Shift shift && shift.sourceClaimed) && !restoreSource(info)) return false;
				if (RaiseEarth.blockInAllAffectedBlocks(block)) {
					RaiseEarth.revertAffectedBlock(block);
				}
				MOVED_EARTH.remove(block, info);
				return true;
			}

			boolean claimed = info instanceof Shift shift && shift.sourceClaimed;
			if (!claimed && MOVED_EARTH.containsKey(sourceblock)) {
				addTempAirBlock(block);
				return MOVED_EARTH.get(block) != info;
			}

			if (!claimed && (ElementalAbility.isAir(sourceblock.getType()) || sourceblock.isLiquid())
					&& !restoreSource(info)) return false;
			if (MOVED_EARTH.get(block) != info || TempBlock.isTempBlock(block)) return false;
			if (info instanceof Shift shift && !shift.stillPresent(block)) {
				MOVED_EARTH.remove(block, info);
				return true;
			}

			// A restore at a chunk edge must not open neighboring chunks for a fluid probe.
			if (TempBlock.loaded(block.getRelative(BlockFace.NORTH)) && TempBlock.loaded(block.getRelative(BlockFace.SOUTH))
					&& TempBlock.loaded(block.getRelative(BlockFace.EAST)) && TempBlock.loaded(block.getRelative(BlockFace.WEST))
					&& GeneralMethods.isAdjacentToThreeOrMoreSources(block, false)) {
				final BlockData data = Material.WATER.createBlockData();
				if (data instanceof Levelled) {
					((Levelled) data).setLevel(7);
				}
				block.setBlockData(data, false);
			} else {
				block.setType(Material.AIR, false);
			}

			if (RaiseEarth.blockInAllAffectedBlocks(sourceblock)) {
				RaiseEarth.revertAffectedBlock(sourceblock);
			}
			if (RaiseEarth.blockInAllAffectedBlocks(block)) {
				RaiseEarth.revertAffectedBlock(block);
			}
			MOVED_EARTH.remove(block, info);
		}
		return true;
	}

	/**
	 * Gets the noise reduction amount for this ability. This is used to reduce the noise
	 * produced by {@link #moveEarth}. Higher values mean less noise
	 * @return the amount of noise reduction
	 */
	public int getNoiseReduction() {
		return noiseReduction;
	}

	/**
	 * Sets the noise reduction amount for this ability. This is used to reduce the noise
	 * produced by {@link #moveEarth}. Higher values mean less noise
	 * @param reduceEarthNoise the amount of noise reduction
	 */
	public void setNoiseReduction(int reduceEarthNoise) {
		this.noiseReduction = Math.max(0, reduceEarthNoise); //Don't let it be less than 0
	}

	public double applyMetalPowerFactor(double value, Block source) {
		if (isMetalbendable(source)) return value * getConfig().getDouble("Properties.Earth.MetalPowerFactor", 1.5D);
		return value;
	}

	public static void stopBending() {
		DensityShift.removeAll();

		if (isEarthRevertOn()) {
			removeAllEarthbendedBlocks();
		} else {
			// A future reload that enables restoration must not undo permanent edits.
			MOVED_EARTH.clear();
			TEMP_AIR_LOCATIONS.clear();
		}
		PREVENT_PHYSICS.clear();
	}
}
