package com.projectsevenhavens;

import com.projectsevenhavens.util.UiColors;

import com.google.common.reflect.ClassPath;
import com.projectsevenhavens.ability.Ability;
import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.CollisionInitializer;
import com.projectsevenhavens.ability.util.CollisionManager;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.airbending.AirSuction;
import com.projectsevenhavens.airbending.AirSwipe;
import com.projectsevenhavens.airbending.util.AirbendingManager;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.chiblocking.util.ChiblockingManager;
import com.projectsevenhavens.command.BendingCommand;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.earthbending.EarthTunnel;
import com.projectsevenhavens.earthbending.passive.EarthPassive;
import com.projectsevenhavens.earthbending.util.EarthbendingManager;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.event.BendingReloadEvent;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.firebending.combustion.Combustion;
import com.projectsevenhavens.firebending.util.FirebendingManager;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.storage.DBConnection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.ColoredParticle;
import com.projectsevenhavens.util.LightManager;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.RevertChecker;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempArmorStand;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.TempFallingBlock;
import com.projectsevenhavens.waterbending.WaterManipulation;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.blood.Bloodbending;
import com.projectsevenhavens.waterbending.util.WaterbendingManager;
import io.lumine.mythic.lib.UtilityMethods;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ElderGuardian;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Ravager;
import org.bukkit.entity.Sniffer;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MainHand;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

import static com.projectsevenhavens.ProjectSevenHavens.plugin;

public class GeneralMethods {
	public static final List<BlockFace> CARDINAL_FACES = List.of(BlockFace.NORTH, BlockFace.NORTH_EAST, BlockFace.EAST, BlockFace.SOUTH_EAST, BlockFace.SOUTH, BlockFace.SOUTH_WEST, BlockFace.WEST, BlockFace.NORTH_WEST);
	public static final List<BlockFace> ADJACENT_FACES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN);
	public static final List<BlockFace> ADJACENT_SIDES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);

	/**
	 * Checks to see if an AbilityExists. Uses method
	 * {@link CoreAbility#getAbility(String)} to check if it exists.
	 *
	 * @param string Ability Name
	 * @return true if ability exists
	 */
	public static boolean abilityExists(final String string) {
		return CoreAbility.getAbility(string) != null;
	}

	/**
	 * Deprecated. Use {@link BendingPlayer#bindAbility(String)} instead
	 * @param sender The player
	 * @param name The ability name
	 */
	@Deprecated
	public static void bindAbility(Player sender, String name) {
		BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(sender);
		if (bPlayer != null) bPlayer.bindAbility(name);
	}

	/**
	 * Deprecated. Use {@link BendingPlayer#bindAbility(String, int)} instead
	 * @param sender The player
	 * @param name The ability name
	 * @param slot The slot
	 */
	@Deprecated
	public static void bindAbility(Player sender, String name, int slot) {
		BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(sender);
		if (bPlayer != null) bPlayer.bindAbility(name, slot);
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 * <p>
	 * Cycles through a list of ability names to check if any instances of the
	 * abilities exist at a specific location. If an instance of the ability is
	 * found then it will be removed, with the exception FireShield, and
	 * AirShield.
	 */
	@Deprecated
	public static boolean blockAbilities(final Player player, final List<String> abilitiesToBlock, final Location loc, final double radius) {
		boolean hasBlocked = false;
		for (final String ability : abilitiesToBlock) {
			if (ability.equalsIgnoreCase("FireBlast")) {
				hasBlocked = FireBlast.annihilateBlasts(loc, radius, player) || hasBlocked;
			} else if (ability.equalsIgnoreCase("EarthBlast")) {
				hasBlocked = EarthBlast.annihilateBlasts(loc, radius, player) || hasBlocked;
			} else if (ability.equalsIgnoreCase("WaterManipulation")) {
				hasBlocked = WaterManipulation.annihilateBlasts(loc, radius, player) || hasBlocked;
			} else if (ability.equalsIgnoreCase("AirSwipe")) {
				hasBlocked = AirSwipe.removeSwipesAroundPoint(loc, radius) || hasBlocked;
			} else if (ability.equalsIgnoreCase("AirBlast")) {
				hasBlocked = AirBlast.removeAirBlastsAroundPoint(loc, radius) || hasBlocked;
			} else if (ability.equalsIgnoreCase("AirSuction")) {
				hasBlocked = AirSuction.removeAirSuctionsAroundPoint(loc, radius) || hasBlocked;
			} else if (ability.equalsIgnoreCase("Combustion")) {
				hasBlocked = Combustion.removeAroundPoint(loc, radius) || hasBlocked;
			} else if (ability.equalsIgnoreCase("FireShield")) {
				hasBlocked = FireShield.isWithinShield(loc) || hasBlocked;
			} else if (ability.equalsIgnoreCase("AirShield")) {
				hasBlocked = AirShield.isWithinShield(loc) || hasBlocked;
			} else if (ability.equalsIgnoreCase("WaterSpout")) {
				hasBlocked = WaterSpout.removeSpouts(loc, radius, player) || hasBlocked;
			} else if (ability.equalsIgnoreCase("AirSpout")) {
				hasBlocked = AirSpout.removeSpouts(loc, radius, player) || hasBlocked;
			}
		}
		return hasBlocked;
	}

	/**
	 * Breaks a block and sets it to {@link Material#AIR AIR}.
	 *
	 * @param block The block to break
	 */
	public static void breakBlock(final Block block) {
		if (!ElementalAbility.isAir(block)) {
			block.breakNaturally(new ItemStack(Material.AIR));
		}
	}

	public static boolean canView(final Player player, final String ability) {
		return player.hasPermission("bending.ability." + ability);
	}

	/** Check a short step between loaded samples. Ignore walls on axes the step never crosses. */
	public static boolean crossesClosedCorner(Location from, Location to) {
		int x = from.getBlockX(), y = from.getBlockY(), z = from.getBlockZ();
		int nx = to.getBlockX(), ny = to.getBlockY(), nz = to.getBlockZ();
		if ((x != nx ? 1 : 0) + (y != ny ? 1 : 0) + (z != nz ? 1 : 0) < 2) return false;
		var world = from.getWorld();
		if (world == null || to.getWorld() != world || !world.isChunkLoaded(nx >> 4, z >> 4)
				|| !world.isChunkLoaded(x >> 4, nz >> 4)) return true;
		int closed = 0;
		if (x != nx && world.getBlockAt(nx, y, z).getType().isSolid()) closed++;
		if (y != ny && world.getBlockAt(x, ny, z).getType().isSolid()) closed++;
		if (z != nz && world.getBlockAt(x, y, nz).getType().isSolid()) closed++;
		return closed >= 2;
	}

	/** The direction is the intended displacement, including fractional and multi-block steps. */
	public static boolean checkDiagonalWall(final Location location, final Vector direction) {
		double length = direction.length();
		if (!Double.isFinite(length) || length > 128 || !BlockSource.loaded(location)) return true;
		int steps = (int) Math.ceil(length / .2);
		Location previous = location;
		for (int i = 1; i <= steps; i++) {
			Location next = location.clone().add(direction.clone().multiply(i / (double) steps));
			if (!BlockSource.loaded(next) || crossesClosedCorner(previous, next)) return true;
			previous = next;
		}
		return false;
	}

	public static int compareArmor(Material first, Material second) {
		return getArmorTier(first) - getArmorTier(second);
	}

	public static void displayColoredParticle(String hexVal, final Location loc, final int amount, final double offsetX, final double offsetY, final double offsetZ) {
		int r = 0;
		int g = 0;
		int b = 0;

		if (hexVal.startsWith("#")) {
			hexVal = hexVal.substring(1);
		}

		if (hexVal.length() <= 6) {
			r = Integer.valueOf(hexVal.substring(0, 2), 16);
			g = Integer.valueOf(hexVal.substring(2, 4), 16);
			b = Integer.valueOf(hexVal.substring(4, 6), 16);
		}

		new ColoredParticle(Color.fromRGB(r, g, b), 1F).display(loc, amount, offsetX, offsetY, offsetZ);
	}

	public static void displayColoredParticle(final String hexVal, final Location loc) {
		displayColoredParticle(hexVal, loc, 1, 0, 0, 0);
	}

	/**
	 * Drops a {@link Collection} of {@link ItemStack ItemStacks} on a specified block.
	 *
	 * @param block The block to drop items on.
	 * @param items The items to drop.
	 */
	public static void dropItems(final Block block, final Collection<ItemStack> items) {
		for (final ItemStack item : items) {
			if(item.getType() != Material.AIR) {
				block.getWorld().dropItem(block.getLocation(), item);
			}
		}
	}


	@Deprecated
	public static void displayMovePreview(final Player player) {
		ChatUtil.displayMovePreview(player);
	}

	/**
	 * Deprecated. Use {@link ChatUtil#displayMovePreview(Player, int)} instead
	 * @param player The player
	 * @param slot The slot
	 */
	@Deprecated
	public static void displayMovePreview(final Player player, final int slot) {
		ChatUtil.displayMovePreview(player, slot);
	}

	/**
	 * Gets the number of absorption hearts of a specified {@link Player}.
	 * @param player the {@link Player} to get the absorption hearts of.
	 * @deprecated Use {@link Player#getAbsorptionAmount} instead.
	 */
	@Deprecated
	public static float getAbsorbationHealth(final Player player) {
		return (float) player.getAbsorptionAmount();
	}

	/**
	 * Sets the number of absorption hearts of a specified {@link Player}.
	 * @param player the {@link Player} to set the absorption hearts of.
	 * @param hearts a float representing the number of hearts to set.
	 * @deprecated Use {@link Player#setAbsorptionAmount} instead.
	 */
	@Deprecated
	public static void setAbsorbationHealth(final Player player, final float hearts) {
		player.setAbsorptionAmount(hearts);
	}

	public static int getArmorTier(Material mat) {
        return switch (mat) {
            case NETHERITE_HELMET, NETHERITE_CHESTPLATE, NETHERITE_LEGGINGS, NETHERITE_BOOTS -> 7;
            case DIAMOND_HELMET, DIAMOND_CHESTPLATE, DIAMOND_LEGGINGS, DIAMOND_BOOTS -> 6;
            case TURTLE_HELMET -> 5;
            case IRON_HELMET, IRON_CHESTPLATE, IRON_LEGGINGS, IRON_BOOTS -> 4;
            case CHAINMAIL_HELMET, CHAINMAIL_CHESTPLATE, CHAINMAIL_LEGGINGS, CHAINMAIL_BOOTS -> 3;
            case GOLDEN_HELMET, GOLDEN_CHESTPLATE, GOLDEN_LEGGINGS, GOLDEN_BOOTS -> 2;
            case LEATHER_HELMET, LEATHER_CHESTPLATE, LEATHER_LEGGINGS, LEATHER_BOOTS -> 1;
            default -> 0;
        };
	}

	public static int getArmorIndex(Material mat) {
        return switch (mat) {
            case NETHERITE_HELMET, DIAMOND_HELMET, TURTLE_HELMET, IRON_HELMET, CHAINMAIL_HELMET, GOLDEN_HELMET,
                 LEATHER_HELMET -> 3;
            case NETHERITE_CHESTPLATE, DIAMOND_CHESTPLATE, IRON_CHESTPLATE, CHAINMAIL_CHESTPLATE, GOLDEN_CHESTPLATE,
                 LEATHER_CHESTPLATE -> 2;
            case NETHERITE_LEGGINGS, DIAMOND_LEGGINGS, IRON_LEGGINGS, CHAINMAIL_LEGGINGS, GOLDEN_LEGGINGS,
                 LEATHER_LEGGINGS -> 1;
            case NETHERITE_BOOTS, DIAMOND_BOOTS, IRON_BOOTS, CHAINMAIL_BOOTS, GOLDEN_BOOTS, LEATHER_BOOTS -> 0;
            default -> -1;
        };
	}

	/**
	 * This gets the BlockFace for the specified axis of a certain value
	 *
	 * @param axis 0 for x, 1 for y, 2 for z
	 * @param direction the direction on the axis, positive, negative, or none (0)
	 * @return {@link BlockFace} for block in specified dimension and value
	 */
	public static BlockFace getBlockFaceFromValue(final int axis, final double direction) {
		if (axis < 0 || axis > 2) {
			return null;
		} else if (direction == 0) {
			return BlockFace.SELF;
		}

		BlockFace face = switch(axis) {
			case 0 -> BlockFace.EAST;
			case 1 -> BlockFace.UP;
			default -> BlockFace.SOUTH;
		};
		return direction > 0 ? face : face.getOppositeFace();
	}

	/**
	 * @deprecated Use {@link GeneralMethods#getBlocksWithinRegion(Location, Location, World)} instead
	 */
	@Deprecated
	public static List<Block> getBlocksAlongLine(final Location ploc, final Location tloc, final World w) {
		return getBlocksWithinRegion(ploc, tloc, w);
	}

	public static List<Block> getBlocksWithinRegion(final Location loc1, final Location loc2, final World world) {
		return getBlocksWithinRegion(loc1, loc2, world, null);
	}

	/**
	 * Gets a {@link List} of {@link Block blocks} within the specified points.
	 * @param loc1 the first location
	 * @param loc2 the second location
	 * @param world the world in which to get the blocks
	 * @param filter a {@link Predicate} to filter the blocks or null for no filter
	 * @return The {@link List} of {@link Block blocks} within the specified points.
	 */
	public static List<Block> getBlocksWithinRegion(final Location loc1, final Location loc2, final World world, Predicate<Block> filter) {
		final int x1 = loc1.getBlockX();
		final int y1 = loc1.getBlockY();
		final int z1 = loc1.getBlockZ();
		final int x2 = loc2.getBlockX();
		final int y2 = loc2.getBlockY();
		final int z2 = loc2.getBlockZ();

		int xMin = Math.min(x1, x2);
		int xMax = Math.max(x1, x2);
		int yMin = Math.min(y1, y2);
		int yMax = Math.max(y1, y2);
		int zMin = Math.min(z1, z2);
		int zMax = Math.max(z1, z2);

		final List<Block> blocks = new ArrayList<>();
		for (int x = xMin; x <= xMax; x++) {
			for (int y = yMin; y <= yMax; y++) {
				for (int z = zMin; z <= zMax; z++) {
					Block block = world.getBlockAt(x, y, z);
					if (filter == null || filter.test(block)) {
						blocks.add(block);
					}
				}
			}
		}
		return blocks;
	}

	/**
	 * Gets a {@link List} of {@link Block blocks} within the specified radius around the
	 * specified location.
	 *
	 * @param location The base location
	 * @param radius The radius around location to get blocks within
	 * @return The {@link List} of {@link Block blocks}
	 */
	public static List<Block> getBlocksAroundPoint(final Location location, final double radius) {
		final Location min = location.clone().subtract(radius, radius, radius);
		final Location max = location.clone().add(radius, radius, radius);
		final double radiusSquared = radius * radius;
		return getBlocksWithinRegion(min, max, location.getWorld(), block -> block.getLocation().distanceSquared(location) <= radiusSquared);
	}

	public static BlockFace getCardinalDirection(final Vector vector) {
		double comp = 0;
		BlockFace bestFace = BlockFace.NORTH;
		for (BlockFace face : CARDINAL_FACES) {
			final double dot = vector.dot(face.getDirection());
			if (dot > comp) {
				comp = dot;
				bestFace = face;
			}
		}
		return bestFace;
	}

	public static List<Location> getCircle(final Location loc, final int radius, final int height, final boolean hollow, final boolean sphere, final int plusY) {
		final List<Location> circleblocks = new ArrayList<>();
		final int cx = loc.getBlockX();
		final int cy = loc.getBlockY();
		final int cz = loc.getBlockZ();

		for (int x = cx - radius; x <= cx + radius; x++) {
			for (int z = cz - radius; z <= cz + radius; z++) {
				for (int y = (sphere ? cy - radius : cy); y < (sphere ? cy + radius : cy + height); y++) {
					final double dist = (cx - x) * (cx - x) + (cz - z) * (cz - z) + (sphere ? (cy - y) * (cy - y) : 0);

					if (dist < radius * radius && !(hollow && dist < (radius - 1) * (radius - 1))) {
						final Location l = new Location(loc.getWorld(), x, y + plusY, z);
						circleblocks.add(l);
					}
				}
			}
		}
		return circleblocks;
	}

	/**
	 * Gets the closest entity within the specified radius around a point
	 * @param center point to check around
	 * @param radius distance from center to check within
	 * @return null if not found
	 */
	public static Entity getClosestEntity(Location center, double radius) {
		Entity found = null;
		Double distance = null;

		for (Entity entity : getEntitiesAroundPoint(center, radius)) {
			double check = center.distanceSquared(entity.getLocation());

			if (distance == null || check < distance) {
				found = entity;
				distance = check;
			}
		}

		return found;
	}

	/**
	 * Gets the closest LivingEntity within the specified radius around a point
	 * @param center point to check around
	 * @param radius distance from center to check within
	 * @return null if not found
	 */
	public static LivingEntity getClosestLivingEntity(Location center, double radius) {
		LivingEntity le = null;
		Double distance = null;

		for (Entity entity : getEntitiesAroundPoint(center, radius)) {
			double check = center.distanceSquared(entity.getLocation());

			if (entity instanceof LivingEntity living && (distance == null || check < distance)) {
				le = living;
				distance = check;
			}
		}

		return le;
	}

	public static String getCurrentDate() {
		final DateFormat dateFormat = new SimpleDateFormat("yyyy/MM/dd HH:mm:ss");
		final Date date = new Date();
		return dateFormat.format(date);
	}

	public static Vector getDirection(final Location location, final Location destination) {
		return destination.toVector().subtract(location.toVector());
	}

	public static boolean isFinite(Location location) {
		return Double.isFinite(location.getX()) && Double.isFinite(location.getY()) && Double.isFinite(location.getZ()) && Float.isFinite(location.getPitch()) && Float.isFinite(location.getYaw());
	}

	public static boolean isFinite(Vector vector) {
		return Double.isFinite(vector.getX()) && Double.isFinite(vector.getY()) && Double.isFinite(vector.getZ());
	}

	public static double getDistanceFromLine(final Vector line, final Location pointonline, final Location point) {
		final Vector AP = new Vector();
		double Ax, Ay, Az;
		Ax = pointonline.getX();
		Ay = pointonline.getY();
		Az = pointonline.getZ();

		double Px, Py, Pz;
		Px = point.getX();
		Py = point.getY();
		Pz = point.getZ();

		AP.setX(Px - Ax);
		AP.setY(Py - Ay);
		AP.setZ(Pz - Az);

		return (AP.crossProduct(line).length()) / (line.length());
	}

	/**
	 * Gets a {@code Collection<ItemStack>} of item drops from a single block.
	 *
	 * @param block The single block
	 * @param type The Material type to change the block into
	 * @param data The block data to change the block into
	 * @return The item drops from the specified block
	 */
	public static Collection<ItemStack> getDrops(final Block block, final Material type, final BlockData data) {
		final BlockState original = block.getState();
		block.setType(type);
		block.setBlockData(data);
		final Collection<ItemStack> item = block.getDrops();
		original.update(true);
		return item;
	}

	/**
	 * Gets a {@link List} of {@link Entity entities} around a specified radius from
	 * the specified area
	 *
	 * @param location The base location
	 * @param radius The radius of blocks to look for entities from the location
	 * @param acceptable A function that determines if an entity is acceptable or not to be a part of this list
	 * @return A list of entities around a point
	 */
	public static List<Entity> getEntitiesAroundPoint(final Location location, final double radius, Predicate<Entity> acceptable) {
		return new ArrayList<>(location.getWorld().getNearbyEntities(location, radius, radius, radius, acceptable));
	}

	/**
	 * Gets a {@code List<Entity>} of entities around a specified radius from
	 * the specified area. Excludes dead entities, marker armorstands and spectators
	 *
	 * @param location The base location
	 * @param radius The radius of blocks to look for entities from the location
	 * @return A list of entities around a point
	 */
	public static List<Entity> getEntitiesAroundPoint(final Location location, final double radius) {
		return getEntitiesAroundPoint(location, radius, getEntityFilter());
	}

	/** Exclude the current caster before ordering hits or consuming any part of a cast. */
	public static boolean canContact(final Ability cast, final Entity target) {
		if (target == null || target instanceof org.bukkit.entity.Display) return false;
		if (cast == null || !(target instanceof Player)) return true;
		Player caster = cast.getPlayer();
		return caster == null || !caster.getUniqueId().equals(target.getUniqueId()) || cast.allowsSelfContact();
	}

	public static Predicate<Entity> getContactFilter(final Ability cast) {
		return entity -> canContact(cast, entity) && eligibleEntity(entity);
	}

	/** Use this overload for outward effects, including bursts centered on the caster. */
	public static List<Entity> getEntitiesAroundPoint(final Ability cast, final Location location, final double radius) {
		return getEntitiesAroundPoint(location, radius, getContactFilter(cast));
	}

	/**
	 * Get the filter used to filter out dead entities, immune entities, marker armorstands and spectators
	 * @return The filter
	 */
	public static Predicate<Entity> getEntityFilter() {
		return GeneralMethods::eligibleEntity;
	}

	/** Body-only queries can skip all render entities before inspecting tags or metadata. */
	public static Predicate<Entity> getLivingEntityFilter() {
		return entity -> entity instanceof LivingEntity && eligibleEntity(entity);
	}

	private static boolean eligibleEntity(Entity entity) {
		if (entity instanceof org.bukkit.entity.Display || !entity.isValid()) return false;
		return !(entity instanceof Player player && player.getGameMode() == GameMode.SPECTATOR)
				&& !(entity instanceof ArmorStand stand && stand.isMarker())
				&& !entity.hasMetadata("BendingImmunity");
	}

	public static long getGlobalCooldown() {
		return ConfigManager.ownerSettings().getLong("Properties.GlobalCooldown");
	}

	/**
	 *
	 * @param one One location being tested
	 * @param two Another location being tested
	 * @return The horizontal distance between two locations
	 */
	public static double getHorizontalDistance(final Location one, final Location two) {
		final double x = one.getX() - two.getX();
		final double z = one.getZ() - two.getZ();
		return Math.sqrt((x * x) + (z * z));
	}

	public static int getIntCardinalDirection(final Vector vector) {
		final BlockFace face = getCardinalDirection(vector);
        return switch (face) {
            case SOUTH -> 7;
            case SOUTH_WEST -> 6;
            case WEST -> 3;
            case NORTH_WEST -> 0;
            case NORTH -> 1;
            case NORTH_EAST -> 2;
            case EAST -> 5;
            case SOUTH_EAST -> 8;
            default -> 4;
        };
	}

	/**
	 * Returns the last ability used by a player. Also checks if a combo was
	 * used.
	 *
	 * @param player The player to check
	 * @return name of last ability used
	 */
	public static String getLastUsedAbility(final Player player, final boolean checkCombos) {
		final List<AbilityInformation> lastUsedAbility = ComboManager.getRecentlyUsedAbilities(player, 1);
		if (!lastUsedAbility.isEmpty()) {
			if (ComboManager.checkForValidCombo(player) != null && checkCombos) {
				return ComboManager.checkForValidCombo(player).getName();
			} else {
				return lastUsedAbility.getFirst().getAbilityName();
			}
		}
		return null;
	}

	/**
	 * Gets a location with a specified distance away from the left side of a
	 * location.
	 *
	 * @param location The origin location
	 * @param distance The distance to the left
	 * @return the location of the distance to the left
	 */
	public static Location getLeftSide(final Location location, final double distance) {
		final float angle = (float) Math.toRadians(location.getYaw());
		return location.clone().add(new Vector(Math.cos(angle), 0, Math.sin(angle)).normalize().multiply(distance));
	}

	public static int getMaxPresets(final Player player) {
		final int max = ConfigManager.ownerSettings().getInt("Properties.MaxPresets");
		if (player.isOp()) {
			return max;
		}
		for (int i = max; i > 0; i--) {
			if (player.hasPermission("bending.command.preset.create." + i)) {
				return i;
			}
		}
		return 0;
	}

	public static Vector getOrthogonalVector(final Vector axis, final double degrees, final double length) {
		if (length == 0 || !Double.isFinite(length) || !Double.isFinite(degrees)) return new Vector();
		double axisLength = axis.lengthSquared();
		if (!(axisLength > 0) || !Double.isFinite(axisLength)) return new Vector();
		Vector ortho = new Vector(axis.getY(), -axis.getX(), 0);
		// Looking exactly along Z makes the usual XY perpendicular zero.
		if (ortho.lengthSquared() < axisLength * 1.0e-12)
			ortho = new Vector(axis.getZ(), 0, -axis.getX());
		ortho.normalize().multiply(length);
		return rotateVectorAroundVector(axis, ortho, degrees);
	}

	public static Collection<Player> getPlayersAroundPoint(final Location location, final double distance) {
		final Collection<Player> players = new HashSet<>();
		for (final Player player : Bukkit.getOnlinePlayers()) {
			if (Objects.equals(player.getWorld(), location.getWorld()) && player.getLocation().distanceSquared(location) <= distance * distance) {
				players.add(player);
			}
		}
		return players;
	}

	public static Location getPointOnLine(final Location origin, final Location target, final double distance) {
		return origin.clone().add(getDirection(origin, target).normalize().multiply(distance));
	}

	/**
	 * Returns a location with a specified distance away from the right side of
	 * a location.
	 *
	 * @param location The origin location
	 * @param distance The distance to the right
	 * @return the location of the distance to the right
	 */
	public static Location getRightSide(final Location location, final double distance) {
		final float angle = (float) Math.toRadians(location.getYaw());
		return location.clone().subtract(new Vector(Math.cos(angle), 0, Math.sin(angle)).normalize().multiply(distance));
	}

	public static Location getMainHandLocation(final Player player) {
		return getHandLocation(player, true);
	}

	public static Location getOffHandLocation(final Player player) {
		return getHandLocation(player, false);
	}

	public static Location getHandLocation(Player player, boolean mainHand) {
		double y = 1.2 - (player.isSneaking() ? 0.4 : 0);
		boolean rightHanded = player.getMainHand() == MainHand.RIGHT;
		final Location feet = getBendingPosition(player);
		final Location hand = rightHanded == mainHand ? getRightSide(feet, .55) : getLeftSide(feet, .55);
		return hand.add(0, y, 0).add(feet.getDirection().multiply(.8));
	}

	public static BlockData getLavaData(final int level) {
		return Material.LAVA.createBlockData(data -> {
			Levelled levelled = (Levelled) data;
			levelled.setLevel((level < 0 || level > levelled.getMaximumLevel()) ? 0 : level);
		});
	}

	public static BlockData getWaterData(final int level) {
		return Material.WATER.createBlockData(data -> {
			Levelled levelled = (Levelled) data;
			levelled.setLevel((level < 0 || level > levelled.getMaximumLevel()) ? 0 : level);
		});
	}
	
	public static BlockData getCauldronData(final Material material, final int level) {
		if (!material.name().contains("CAULDRON")) {
			return null;
		}
		return material.createBlockData(data -> {
			Levelled levelled = (Levelled) data;
			levelled.setLevel(Math.clamp(level, 1, Math.min(levelled.getMaximumLevel(), 3)));
		});
	}
	
	public static void setCauldronData(final Block block, final int level) {
        if (!(block.getBlockData() instanceof Levelled levelled)) {
            return;
        }

        if (level >= 1 && level < 3) {
            levelled.setLevel(level);
            block.setBlockData(levelled);
        } else if (level < 1) {
            block.setType(Material.CAULDRON);
        }
    }

	/** Aim with this frame's accepted horizontal turn, preserving the live eye position and pitch. */
	public static Location getBendingEye(final Player player) {
		final Location eye = player.getEyeLocation();
		BendingListener.applyCastTurn(player, eye);
		return eye;
	}

	/** A point along the cast ray. Use one eye sample for both the origin and direction. */
	public static Location pointAhead(final Player player, final double distance) {
		final Location eye = getBendingEye(player);
		return eye.add(eye.getDirection().multiply(distance));
	}

	/** Use the same turn for casts whose anchors are relative to the caster's feet. */
	public static Location getBendingPosition(final Player player) {
		final Location feet = player.getLocation();
		BendingListener.applyCastTurn(player, feet);
		return feet;
	}

	public static Entity getTargetedEntity(final Player player, final double range, final List<Entity> avoid) {
		Entity target = null;
		double targetDistanceSquared = Math.pow(range + 1, 2);
		final Location origin = getBendingEye(player);
		final Vector direction = origin.getDirection();
		final Location forward = origin.clone().add(direction);
		final Location backwards = origin.clone().add(direction.clone().multiply(-1));
		final Predicate<Entity> filter = getLivingEntityFilter().and(entity -> !entity.equals(player) && !avoid.contains(entity)
				&& entity.getWorld().equals(origin.getWorld()));

		for (Entity entity : getEntitiesAroundPoint(origin, range, filter)) {
			Location location = entity.getLocation();
			double distanceSquared = location.distanceSquared(origin);
			if (distanceSquared < targetDistanceSquared && getDistanceFromLine(direction, origin, location) < 2 && location.distanceSquared(forward) < location.distanceSquared(backwards)) {
				target = entity;
				targetDistanceSquared = distanceSquared;
			}
		}

		return target != null && isObstructed(origin, target.getLocation()) ? null : target;
	}

	public static Entity getTargetedEntity(final Player player, final double range) {
		return getTargetedEntity(player, range, new ArrayList<>());
	}

	public static Location getTargetedLocation(final Player player, final double range, final boolean ignoreTempBlocks, final boolean checkDiagonals, final Material... toIgnore) {
		final Location origin = getBendingEye(player);
		final Vector direction = origin.getDirection();
		Location location = origin;
		if (!Double.isFinite(range) || !BlockSource.loaded(origin)) return origin;
		final Set<Material> ignore = toIgnore == null ? Set.of() : new HashSet<>(Arrays.asList(toIgnore));
		for (double distance = 0; distance < range;) {
			distance = Math.min(range, distance + .2);
			Location next = origin.clone().add(direction.clone().multiply(distance));
			if (!BlockSource.loaded(next) || checkDiagonals && crossesClosedCorner(location, next)) break;
			Block block = next.getBlock();
			Material type = block.getType();
			if (!type.isAir() && !ignore.contains(type)) {
				TempBlock temp = ignoreTempBlocks ? TempBlock.get(block) : null;
				if (temp == null || WaterAbility.isBendableWaterTempBlock(temp) || EarthAbility.isBendableEarthTempBlock(temp)) break;
			}
			location = next;
		}

		return location;
	}

	public static Location getTargetedLocation(final Player player, final double range, final boolean ignoreTempBlocks, final Material... toIgnore) {
		return getTargetedLocation(player, range, ignoreTempBlocks, true, toIgnore);
	}

	public static Location getTargetedLocation(final Player player, final double range, final Material... toIgnore) {
		return getTargetedLocation(player, range, false, toIgnore);
	}

	public static Location getTargetedLocation(final Player player, final int range) {
		return getTargetedLocation(player, range, false);
	}

	public static Block getTopBlock(final Location loc, final int range) {
		return getTopBlock(loc, range, range);
	}

	/**
	 * Returns the top block based around loc. PositiveY is the maximum amount
	 * of distance it will check upward. Similarly, negativeY is for downward.
	 */
	public static Block getTopBlock(final Location loc, final int positiveY, final int negativeY) {
		Block blockHolder = loc.getBlock();
		int y = 0;
		// Only one of these while statements will go
		while (!ElementalAbility.isAir(blockHolder) && Math.abs(y) < Math.abs(positiveY)) {
			y++;
			final Block tempBlock = loc.clone().add(0, y, 0).getBlock();
			if (ElementalAbility.isAir(tempBlock.getType())) {
				return blockHolder;
			}
			blockHolder = tempBlock;
		}

		while (ElementalAbility.isAir(blockHolder) && Math.abs(y) < Math.abs(negativeY)) {
			y--;
			blockHolder = loc.clone().add(0, y, 0).getBlock();
			if (!ElementalAbility.isAir(blockHolder)) {
				return blockHolder;
			}
		}
		return blockHolder;
	}

	public static Block getBottomBlock(final Location loc, final int positiveY, final int negativeY) {
		Block blockHolder = loc.getBlock();
		int y = 0;
		// Only one of these while statements will go
		while (!ElementalAbility.isAir(blockHolder) && Math.abs(y) < Math.abs(negativeY)) {
			y--;
			final Block tempblock = loc.clone().add(0, y, 0).getBlock();
			if (ElementalAbility.isAir(tempblock)) {
				return blockHolder;
			}

			blockHolder = tempblock;
		}

		while (!ElementalAbility.isAir(blockHolder) && Math.abs(y) < Math.abs(positiveY)) {
			y++;
			blockHolder = loc.clone().add(0, y, 0).getBlock();
			if (ElementalAbility.isAir(blockHolder)) {
				return blockHolder;
			}
		}

		return blockHolder;
	}

	public static List<Element> getElementsWithNoWeaponBending() {
		final List<Element> elements = new ArrayList<>();

		if (!plugin.getConfig().getBoolean("Properties.Air.CanBendWithWeapons")) {
			elements.add(Element.AIR);
		}
		if (!plugin.getConfig().getBoolean("Properties.Water.CanBendWithWeapons")) {
			elements.add(Element.WATER);
		}
		if (!plugin.getConfig().getBoolean("Properties.Earth.CanBendWithWeapons")) {
			elements.add(Element.EARTH);
		}
		if (!plugin.getConfig().getBoolean("Properties.Fire.CanBendWithWeapons")) {
			elements.add(Element.FIRE);
		}
		if (!plugin.getConfig().getBoolean("Properties.Chi.CanBendWithWeapons")) {
			elements.add(Element.CHI);
		}

		return elements;
	}

	public static boolean isArmor(Material mat) {
		return getArmorIndex(mat) != -1;
	}

	public static boolean isAdjacentToThreeOrMoreSources(final Block block) {
		return isAdjacentToThreeOrMoreSources(block, false);
	}

	public static boolean isAdjacentToThreeOrMoreSources(final Block block, final boolean lava) {
		TempBlock tempBlock = TempBlock.get(block);
		if (block == null || (tempBlock != null && (!lava && !WaterAbility.isBendableWaterTempBlock(tempBlock)))) {
			return false;
		}

		int sources = 0;
		for (final BlockFace face : GeneralMethods.ADJACENT_SIDES) {
			final Block relative = block.getRelative(face);
			if (lava && (relative.getType() != Material.LAVA || !EarthPassive.canPhysicsChange(relative))) {
				continue;
			} else if (!(ElementalAbility.isWater(relative) || ElementalAbility.isIce(relative)) || !WaterManipulation.canPhysicsChange(relative)) {
				continue;
			}

			//At this point it should either be water or lava
			if (relative.getBlockData() instanceof Levelled level) {
                if (level.getLevel() == 0) {
					sources++;
				}
			} else { //ice
				sources++;
			}
		}
		return sources >= 2;
	}

	public static boolean isInteractable(final Block block) {
		return isInteractable(block.getType());
	}

	public static boolean isInteractable(final Material material) {
		return material != Material.LIGHT && material.isInteractable();
	}

	/** Test one sample along a swept projectile path without loading neighboring chunks. */
	public static boolean projectileClear(org.bukkit.World world, Vector point, double radius) {
		return projectileClear(world, point, radius, null);
	}

	public static boolean projectileClear(org.bukkit.World world, Vector point, double radius,
			java.util.function.Predicate<Block> ignored) {
		return world != null && point != null && projectileClear(world, point.getX(), point.getY(), point.getZ(), radius, ignored);
	}

	public static boolean projectileClear(Location at, double radius) {
		return at != null && projectileClear(at.getWorld(), at.getX(), at.getY(), at.getZ(), radius, null);
	}

	private static boolean projectileClear(org.bukkit.World world, double px, double py, double pz, double radius,
			java.util.function.Predicate<Block> ignored) {
		if (world == null || !Double.isFinite(radius) || radius < 0 || radius > 8
				|| !Double.isFinite(px) || !Double.isFinite(py) || !Double.isFinite(pz)
				|| Math.abs(px) > 30_000_000 || Math.abs(pz) > 30_000_000) return false;
		int low = Location.locToBlock(py - radius), high = Location.locToBlock(py + radius);
		if (low < world.getMinHeight() || high >= world.getMaxHeight()) return false;
		// In open air there is no shape to intersect. Preserve the exact same cell
		// bounds and only materialize the box on a potentially obstructed sample.
		org.bukkit.util.BoundingBox box = null;
		int maxX = Location.locToBlock(px + radius), maxZ = Location.locToBlock(pz + radius);
		for (int x = Location.locToBlock(px - radius); x <= maxX; x++) {
			for (int z = Location.locToBlock(pz - radius); z <= maxZ; z++) {
				if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
				for (int y = low; y <= high; y++) {
					Block block = world.getBlockAt(x, y, z);
					if (block.isPassable()) continue;
					if (box == null) box = new org.bukkit.util.BoundingBox(px - radius, py - radius, pz - radius,
							px + radius, py + radius, pz + radius);
					if (block.getBoundingBox().overlaps(box) && (ignored == null || !ignored.test(block))) return false;
				}
			}
		}
		return true;
	}

	public static boolean isObstructed(final Location location1, final Location location2) {
		final Vector loc1 = location1.toVector();
		final Vector loc2 = location2.toVector();

		final Vector direction = loc2.subtract(loc1);
		direction.normalize();


		double max = 0;
		final World world = location1.getWorld();
		if (world != null && world.equals(location2.getWorld())) {
			max = location1.distance(location2);
		}

		for (double i = 0; i <= max; i++) {
			Location step = location1.clone().add(direction.clone().multiply(i));
			final Block block = step.getBlock();
			final Material type = block.getType();
			if (!type.isAir() && !(ElementalAbility.getTransparentMaterialSet().contains(type) || ElementalAbility.isWater(block))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Deprecated. Use {@link RegionProtection#isRegionProtected(Player, Location, CoreAbility)} instead
	 */
	@Deprecated
	public static boolean isRegionProtectedFromBuild(final Player player, final String ability, final Location loc) {
		return RegionProtection.isRegionProtected(player, loc, CoreAbility.getAbility(ability));
	}

	/**
	 * Deprecated. Use {@link RegionProtection#isRegionProtected(Player, Location, CoreAbility)} instead
	 */
	@Deprecated
	public static boolean isRegionProtectedFromBuild(final Ability ability, final Location loc) {
		return RegionProtection.isRegionProtected(ability.getPlayer(), loc, (CoreAbility) ability);
	}

	/**
	 * Deprecated. Use {@link RegionProtection#isRegionProtected(Player, Location, CoreAbility)} instead
	 */
	@Deprecated
	public static boolean isRegionProtectedFromBuild(final Player player, final Location loc) {
		return RegionProtection.isRegionProtected(player, loc);
	}

	public static boolean isSameArmor(Material a, Material b) {
		int ai = getArmorIndex(a);
		int bi = getArmorIndex(b);
		return ai == bi && ai != -1;
	}

	/** Highest colliding surface directly under this X/Z, including individual stair treads. */
	public static double collisionTop(Block block, Location at) {
		double x = at.getX() - block.getX(), z = at.getZ() - block.getZ();
		double top = Double.NEGATIVE_INFINITY;
		for (var piece : block.getCollisionShape().getBoundingBoxes()) {
			if (x + .0001 >= piece.getMinX() && x - .0001 <= piece.getMaxX()
					&& z + .0001 >= piece.getMinZ() && z - .0001 <= piece.getMaxZ())
				top = Math.max(top, block.getY() + piece.getMaxY());
		}
		return top;
	}

	public static boolean isSolid(final Block block) {
		return isSolid(block.getType());
	}

	public static boolean isSolid(final Material material) {
		return material.isSolid();
	}

	public static boolean isTransparent(final Block block) {
		return isTransparent(block.getType());
	}

	public static boolean isTransparent(final Material material) {
		return !material.isOccluding() && !material.isSolid();
	}

	public static boolean isFakeEvent(final EntityDamageEvent event) {
		if (Bukkit.getPluginManager().isPluginEnabled("MythicLib")) {
			return UtilityMethods.isFakeEvent(event);
		}
		return false;
	}

	public static boolean isUndead(final Entity entity) {
		return Tag.ENTITY_TYPES_UNDEAD.isTagged(entity.getType());
	}

	public static boolean isWeapon(final Material mat) {
        return switch (mat) {
            case BOW, CROSSBOW, DIAMOND_AXE, DIAMOND_HOE, DIAMOND_PICKAXE, DIAMOND_SHOVEL, DIAMOND_SWORD, GOLDEN_AXE,
                 GOLDEN_HOE, GOLDEN_PICKAXE, GOLDEN_SHOVEL, GOLDEN_SWORD, IRON_AXE, IRON_HOE, IRON_PICKAXE, IRON_SHOVEL,
                 IRON_SWORD, NETHERITE_AXE, NETHERITE_HOE, NETHERITE_PICKAXE, NETHERITE_SHOVEL, NETHERITE_SWORD,
                 STONE_AXE, STONE_HOE, STONE_PICKAXE, STONE_SHOVEL, STONE_SWORD, TRIDENT, WOODEN_AXE, WOODEN_HOE,
                 WOODEN_PICKAXE, WOODEN_SHOVEL, WOODEN_SWORD -> true;
            default -> false;
        };
	}

	private static boolean reloading;

	public static void reloadPlugin(final CommandSender sender) {
		if (reloading) return;
		reloading = true;
		try {
			reloadState(sender);
		} finally {
			reloading = false;
		}
	}

	private static void reloadState(CommandSender sender) {
		ProjectSevenHavens.log.info("Reloading Project Seven Havens and configuration");
		final BendingReloadEvent event = new BendingReloadEvent(sender);
		Bukkit.getServer().getPluginManager().callEvent(event);
		if (event.isCancelled()) {
			sender.sendMessage(UiColors.NEGATIVE + "Reload event cancelled");
			return;
		}
		if (!ConfigManager.preflight()) {
			sender.sendMessage(UiColors.NEGATIVE + "Reload stopped. Correct the configuration errors listed in the console.");
			return;
		}
		var switches = new java.util.IdentityHashMap<Player, SpiritSwitch.Resume>();
		for (Player player : Bukkit.getOnlinePlayers()) {
			BendingPlayer current = BendingPlayer.getBendingPlayer(player);
			var snapshot = current == null ? null : current.spiritSwitch().snapshot();
			if (snapshot != null) switches.put(player, snapshot);
		}
		stopBending();
		LightManager.get().restart();
		OfflineBendingPlayer.prepareForShutdown();
		Manager.suspend();
		DBConnection.close();

		ConfigManager.defaultConfig.reload();
		ConfigManager.reloadOwnerSettings();
		ConfigManager.languageConfig.reload();
		ConfigManager.presetConfig.reload();
		ConfigManager.avatarStateConfig.reload();
		ConfigManager.staminaConfig.reload();
        com.projectsevenhavens.spirit.SpiritModule.reloadConfig();
		Arrays.stream(Element.getElements()).forEach(Element::resetColors); //Load colors from config again
		Element.AVATAR.resetColors();
		Element.GLOBAL.resetColors();
		ElementalAbility.clearBendableMaterials(); // Clear and re-cache the material lists on reload.
		ElementalAbility.setupBendableMaterials();
		// WaterAbility.setupWaterTransformableBlocks();
		EarthTunnel.clearBendableMaterials();

		Bukkit.getScheduler().cancelTasks(plugin);
		plugin.scheduleManagers();

		EarthTunnel.setupBendableMaterials();
		Bloodbending.loadBloodlessFromConfig();
		Preset.loadExternalPresets();
		new MultiAbilityManager();
		new ComboManager();
		BendingCommand.reloadCommands();
		// Stop the previous collision detection task before creating new manager.
		ProjectSevenHavens.collisionManager.stopCollisionDetection();
		ProjectSevenHavens.collisionManager = new CollisionManager();
		ProjectSevenHavens.collisionInitializer = new CollisionInitializer(ProjectSevenHavens.collisionManager);
		HandlerList.unregisterAll(plugin); //Unregister all listeners registered by addons and ProjectSevenHavens
		Bukkit.getPluginManager().registerEvents(new com.projectsevenhavens.util.TempEquipmentListener(), plugin);
		BendingListener.register(plugin);
		com.projectsevenhavens.wilds.WildsControls.register(plugin);
		Bukkit.getPluginManager().registerEvents(new com.projectsevenhavens.chiblocking.RopeArrow.Hits(), plugin);
		Bukkit.getPluginManager().registerEvents(new com.projectsevenhavens.earthbending.TremorEvents(), plugin);
		com.projectsevenhavens.command.ElementMenu.start(plugin);
		CoreAbility.registerAbilities(); //Register all abilities again
		reloadAddonPlugins();  //Register all addons and addon listeners again
        com.projectsevenhavens.spirit.SpiritModule.registerListeners();
		com.projectsevenhavens.earthbending.metal.Extraction.restartRecovery();
        com.projectsevenhavens.spirit.SpiritModule.configureCollisionGroups();
		ProjectSevenHavens.collisionInitializer.initializeDefaultCollisions(); // must be called after abilities have been registered.
        com.projectsevenhavens.spirit.ability.dark.Shadow.registerCollisions();
		ProjectSevenHavens.collisionManager.startCollisionDetection();

		DBConnection.init();

		if (!DBConnection.isOpen()) {
			ProjectSevenHavens.log.severe("Unable to enable Project Seven Havens because the database is closed");
			sender.sendMessage(UiColors.NEGATIVE + "Reload failed. Check the database connection in the console.");
			return;
		}
		OfflineBendingPlayer.resumeLoads();
		Manager.resume();
		TempBlock.recoverLoadedChunks();

		BendingPlayer.getOfflinePlayers().clear();
		BendingPlayer.getPlayers().clear();
		OfflineBendingPlayer.TEMP_ELEMENTS.clear();
		BendingPlayer.DISABLED_WORLDS = new HashSet<>(ConfigManager.ownerSettings().getStringList("Properties.DisabledWorlds"));
		BendingBoardManager.reload();
		for (final Player player : Bukkit.getOnlinePlayers()) {
			Preset.unloadPreset(player);
			TempArmor.recover(player);
			var pending = switches.get(player);
			var load = OfflineBendingPlayer.loadAsync(player.getUniqueId(), false);
			if (pending != null) load.thenAccept(profile -> {
				if (profile instanceof BendingPlayer online && online.getPlayer() == player) {
					online.spiritSwitch().resume(pending);
				}
			});
			if (ProjectSevenHavens.isStatisticsEnabled()) Manager.getManager(com.projectsevenhavens.util.StatisticsManager.class).load(player.getUniqueId());
		}

		ProjectSevenHavens.log.info("Reload complete");
		sender.sendMessage(UiColors.POSITIVE + ConfigManager.languageConfig.get().getString("Commands.Reload.SuccessfullyReloaded"));
	}

	public static void reloadAddonPlugins() {
		for (int i = CoreAbility.getAddonPlugins().size() - 1; i > -1; i--) {
			final String entry = CoreAbility.getAddonPlugins().get(i);
			final String[] split = entry.split("::");
            if (ProjectSevenHavens.plugin.getName().equals(split[0])) continue;
			if (Bukkit.getServer().getPluginManager().isPluginEnabled(split[0])) {
				CoreAbility.registerPluginAbilities((JavaPlugin) Bukkit.getServer().getPluginManager().getPlugin(split[0]), split[1]);
			} else {
				CoreAbility.getAddonPlugins().remove(i);
			}
		}
	}

	public static void removeBlock(final Block block) {
		if (isAdjacentToThreeOrMoreSources(block, false)) {
			block.setType(Material.WATER);
			if (block.getBlockData() instanceof Levelled) {
				((Levelled) block.getBlockData()).setLevel(1);
			}
		} else {
			block.setType(Material.AIR);
		}
	}

	/**
	 * Deprecated. Use {@link BendingPlayer#removeUnusableAbilities()} instead.
	 * @param player The name of the player
	 */
	@Deprecated
	public static void removeUnusableAbilities(final String player) {
		BendingPlayer bendingPlayer = BendingPlayer.getBendingPlayer(player);
		bendingPlayer.removeUnusableAbilities();
	}

	/**
	 * Deprecated. Use {@link BendingPlayer#removeUnusableAbilities()} instead.
	 * @param player The player
	 */
	@Deprecated
	public static void removeUnusableAbilities(final Player player) {
		BendingPlayer bendingPlayer = BendingPlayer.getBendingPlayer(player);
		bendingPlayer.removeUnusableAbilities();
	}

	public static Vector rotateVectorAroundVector(final Vector axis, final Vector rotator, final double degrees) {
		final double angle = Math.toRadians(degrees);
		Vector rotation = axis.clone();
		final Vector rotate = rotator.clone();
		if (rotate.lengthSquared() == 0) return new Vector();
		if (!(rotation.lengthSquared() > 0) || !Double.isFinite(rotation.lengthSquared()) || !Double.isFinite(degrees)) return rotate;
		rotation.normalize();
		final Vector thirdaxis = rotation.crossProduct(rotate);
		if (!(thirdaxis.lengthSquared() > 0) || !Double.isFinite(thirdaxis.lengthSquared())) return rotate;
		thirdaxis.normalize().multiply(rotate.length());

		return rotate.multiply(Math.cos(angle)).add(thirdaxis.multiply(Math.sin(angle)));
	}

	/**
	 * Rotates a vector around the Y plane.
	 */
	public static Vector rotateXZ(final Vector vec, final double theta) {
		final Vector vec2 = vec.clone();
		final double x = vec2.getX();
		final double z = vec2.getZ();
		vec2.setX(x * Math.cos(Math.toRadians(theta)) - z * Math.sin(Math.toRadians(theta)));
		vec2.setZ(x * Math.sin(Math.toRadians(theta)) + z * Math.cos(Math.toRadians(theta)));
		return vec2;
	}

	public static boolean runDebug() {
		List<String> f = new ArrayList<>();

		f.add("Project Seven Havens Debug");
		f.add("====================");
		f.add("");
		f.add("Date Created: " + getCurrentDate());
		f.add("Java Version: " + System.getProperty("java.version"));
		f.add("Bukkit Version: " + Bukkit.getServer().getVersion());
		f.add("");
		f.add("Project Seven Havens Information");
		f.add("====================");
		f.add("Version: " + plugin.getDescription().getVersion());
		f.add("Author: " + plugin.getDescription().getAuthors());

		f.add("");
		f.add("Supported Plugins");
		f.add("====================");

		for (JavaPlugin plugin : RegionProtection.getActiveProtections().keySet()) {
			if (plugin.isEnabled()) {
				f.add("- " + plugin.getName() + " v" + plugin.getDescription().getVersion());
			}
		}

		Plugin papi = Bukkit.getPluginManager().getPlugin("PlaceholderAPI");
		if (papi != null && papi.isEnabled()) {
			f.add("- " + papi.getName() + " v" + papi.getDescription().getVersion());
		}

		f.add("");
		f.add("Plugins Hooking Into Project Seven Havens");
		f.add("====================");

		for (final Plugin plugin : Bukkit.getPluginManager().getPlugins()) {
			if (plugin.getDescription().getDepend().contains("ProjectSevenHavens")) {
				f.add("- " + plugin.getDescription().getName() + " v" + plugin.getDescription().getVersion());
			}
		}

		f.add("");
		f.add("Ability Information");
		f.add("====================");
		final ArrayList<String> stockAbils = new ArrayList<String>();
		final ArrayList<String> unofficialAbils = new ArrayList<String>();
		for (final CoreAbility ability : CoreAbility.getAbilities()) {
			if (ability.getClass().getPackage().getName().startsWith("com.projectsevenhavens")) {
				stockAbils.add(ability.getName());
			} else {
				if (ability instanceof AddonAbility) {
					unofficialAbils.add(ChatColor.stripColor(ability.getName() + " v" + ((AddonAbility) ability).getVersion() + " (" + ((AddonAbility) ability).getAuthor() + ")"));
				} else {
					unofficialAbils.add(ChatColor.stripColor(ability.getName() + " (" + ability.getClass().getName() + ")"));
				}
			}
		}
		if (!stockAbils.isEmpty()) {
			Collections.sort(stockAbils);
			for (final String ability : stockAbils) {
				f.add("- " + ability + " (STOCK)");
			}
		}
		if (!unofficialAbils.isEmpty()) {
			Collections.sort(unofficialAbils);
			for (final String ability : unofficialAbils) {
				f.add("- " + ability);
			}
		}

		f.add("");
		f.add("Collection Sizes");
		f.add("====================");
		final ClassLoader loader = ProjectSevenHavens.class.getClassLoader();
		try {
			for (final ClassPath.ClassInfo info : ClassPath.from(loader).getTopLevelClasses()) {
				if (info.getName().startsWith("com.projectsevenhavens.") && !info.getName().contains("hooks")
						&& !info.getName().startsWith("com.projectsevenhavens.region")
						&& !info.getName().equals("com.projectsevenhavens.spirit.utilities.SpiritPlaceholder")
						&& !info.getName().startsWith("com.projectsevenhavens.ProjectSevenHavens")) {
					try {
						final Class<?> clazz = info.load();
						for (final Field field : clazz.getDeclaredFields()) {
							if (!Modifier.isStatic(field.getModifiers()) || !(Collection.class.isAssignableFrom(field.getType())
									|| Map.class.isAssignableFrom(field.getType())) || !field.trySetAccessible()) continue;
							Object value = field.get(null);
							int size = value instanceof Collection<?> items ? items.size()
									: value instanceof Map<?, ?> map ? map.size() : 0;
							if (size > 0) f.add(clazz.getSimpleName() + ": " + field.getName() + " size=" + size);
						}
					} catch (LinkageError | ReflectiveOperationException | RuntimeException unavailable) {
						// An optional integration may have a superclass or field type that is not installed.
						f.add("Skipped " + info.getSimpleName() + " (" + unavailable.getClass().getSimpleName() + ")");
					}
				}
			}
		} catch (final IOException e) {
			e.printStackTrace();
		}

		f.add("");
		f.add("CoreAbility Debugger");
		f.add("====================");
		f.addAll(Arrays.asList(CoreAbility.getDebugString().split("\\n")));

		try {
			var directory = Files.createDirectories(plugin.getDataFolder().toPath());
			var report = Files.createTempFile(directory, "debug-", ".tmp");
			try {
				Files.write(report, f);
				Files.move(report, directory.resolve("debug.txt"), StandardCopyOption.REPLACE_EXISTING);
			} finally {
				Files.deleteIfExists(report);
			}
			return true;
		} catch (IOException | SecurityException error) {
			plugin.getLogger().warning("Could not save debug.txt (" + error.getClass().getSimpleName() + ").");
			return false;
		}
	}

	/**
	 * Deprecated. Use {@link OfflineBendingPlayer#saveAbility(String, int)} instead.
	 * @param bPlayer The bending player
	 * @param slot The slot to save the ability to
	 * @param ability The ability to save
	 */
	@Deprecated
	public static void saveAbility(final BendingPlayer bPlayer, final int slot, final String ability) {
		bPlayer.saveAbility(ability, slot);
	}

	/**
	 * Deprecated. Please use {@link BendingPlayer#saveElements()} instead
	 * @param bPlayer The bending player
	 */
	@Deprecated
	public static void saveElements(final BendingPlayer bPlayer) {
		bPlayer.saveElements();
	}

	/**
	 * Deprecated. Please use {@link BendingPlayer#saveSubElements()} instead
	 * @param bPlayer The bending player
	 */
	@Deprecated
	public static void saveSubElements(final BendingPlayer bPlayer) {
		bPlayer.saveSubElements();
	}

	/**
	 * <strong>Literally</strong> does nothing anymore. Instead, just set the permaremove state
	 * inside the bPlayer and it will update
	 * @param bPlayer Stop, this is useless
	 */
	@Deprecated
	public static void savePermaRemoved(final BendingPlayer bPlayer) {}

	public static FallingBlock spawnFallingBlock(final Location loc, final Material type) {
		return spawnFallingBlock(loc, type, type.createBlockData());
	}

	public static FallingBlock spawnFallingBlock(final Location loc, final Material type, final BlockData data) {
		return loc.getWorld().spawnFallingBlock(loc, data);
	}

	public static boolean playerHeadIsInBlock(final Player player, final Block block) {
		return playerHeadIsInBlock(player, block, false);
	}

	public static boolean playerHeadIsInBlock(final Player player, final Block block, final boolean exact) {
		double checkDistance = exact ? 0.5 : 0.75;
		Location eyeLocation = player.getEyeLocation();
		Location adjusted = block.getLocation().add(0.5, 0.0, 0.5);
		return eyeLocation.getBlockY() == block.getY()
				&& (Math.abs(eyeLocation.getX() - adjusted.getX()) < checkDistance)
				&& (Math.abs(eyeLocation.getZ() - adjusted.getZ()) < checkDistance);
	}

	public static boolean playerFeetIsInBlock(final Player player, final Block block) {
		return playerFeetIsInBlock(player, block, false);
	}

	public static boolean playerFeetIsInBlock(final Player player, final Block block, final boolean exact) {
		double checkDistance = exact ? 0.5 : 0.75;
		Location location = player.getLocation();
		Location adjusted = block.getLocation().add(0.5, 0.0, 0.5);
		return location.getBlockY() == block.getY()
				&& (Math.abs(location.getX() - adjusted.getX()) < checkDistance)
				&& (Math.abs(location.getZ() - adjusted.getZ()) < checkDistance);
	}

	/**
	 * @deprecated Use {@link ChatUtil#sendBrandingMessage(CommandSender, String)}
	 */
	@Deprecated
	public static void sendBrandingMessage(final CommandSender sender, final String message) {
		ChatUtil.sendBrandingMessage(sender, message);
	}

	/**
	 * Apply multiple modifiers to a value, using mod multipliers.
	 * E.g. applyModifiers(10, 1.5, 1.5) = 20 and not 10 * 1.5 * 1.5 (22.5)
	 * @param value The value to modify
	 * @param modifiers The modifiers to apply
	 */
	public static double applyModifiers(double value, double... modifiers) {
		double totalModifier = 0;

		for (double mod : modifiers) {
			totalModifier += mod - 1;
		}
		return value * (1 + totalModifier);
	}

	/**
	 * Apply multiple modifiers to a value, using negative mod multipliers.
	 * This should be used instead for values that are better the smaller they are
	 * E.g. applyModifiers(10, 1.5) = 0.667
	 * @param value The value to modify
	 * @param modifiers The modifiers to apply
	 */
	public static double applyInverseModifiers(double value, double... modifiers) {
		double totalMod = 1;
		for (double mod : modifiers) {
			totalMod *= mod;
		}
		return (value / (totalMod == 0 ? 0.0001 : totalMod));
	}

	/**
	 * Apply multiple modifiers to a value, using mod multipliers.
	 * E.g. applyModifiers(10, 1.5, 1.5) = 20 and not 10 * 1.5 * 1.5 (22.5)
	 * @param value The value to modify
	 * @param modifiers The modifiers to apply
	 */
	public static long applyModifiers(long value, double... modifiers) {
		return (long) applyModifiers((double)value, modifiers);
	}

	/**
	 * Apply multiple modifiers to a value, using negative mod multipliers.
	 * This should be used instead for values that are better the smaller they are
	 * E.g. applyModifiers(10, 1.5) = 0.667
	 * @param value The value to modify
	 * @param modifiers The modifiers to apply
	 */
	public static long applyInverseModifiers(long value, double... modifiers) {
		return (long) applyInverseModifiers((double)value, modifiers);
	}

	public static void stopBending() {
		com.projectsevenhavens.command.TeamComboCommand.clearInvites();
		CoreAbility.removeAll();
		com.projectsevenhavens.waterbending.util.WaterIntake.clear();
		com.projectsevenhavens.interaction.ExplosionDebris.clear();
		com.projectsevenhavens.wilds.WildsControls.clear();
		com.projectsevenhavens.chiblocking.Smokescreen.clearAll();
		com.projectsevenhavens.airbending.AirWallImpact.clear();
		com.projectsevenhavens.firebending.FireBlastCharged.clearExplosions();
		com.projectsevenhavens.spirit.listeners.SpiritBendingListener.clear();
		com.projectsevenhavens.chiblocking.passive.ChiPassive.clearAll();
		com.projectsevenhavens.util.BlockSource.clear();
		RevertChecker.clear();
		EarthAbility.stopBending();
		WaterAbility.stopBending();
		FireAbility.stopBending();

		TempBlock.removeAll();
		EarthAbility.stopBending(); // Retry restores that were covered by temporary layers.
		TempArmor.revertAll();
		TempArmorStand.removeAll();
		MovementHandler.resetAll();
		com.projectsevenhavens.util.FootRestraint.resetAll();
		MultiAbilityManager.removeAll();
		TempFallingBlock.removeAllFallingBlocks();
	}

	public static void stopPlugin() {
		plugin.getServer().getPluginManager().disablePlugin(plugin);
	}

	public static boolean locationEqualsIgnoreDirection(final Location loc1, final Location loc2) {
		return Objects.equals(loc1.getWorld(), loc2.getWorld()) && loc1.getX() == loc2.getX() && loc1.getY() == loc2.getY() && loc1.getZ() == loc2.getZ();
	}

	public static boolean isLightEmitting(Material material) {
        return switch (material.name()) {
            case "GLOWSTONE", "TORCH", "SEA_LANTERN", "BEACON", "REDSTONE_LAMP", "REDSTONE_TORCH", "MAGMA_BLOCK",
                 "LAVA", "JACK_O_LANTERN", "CRYING_OBSIDIAN", "SHROOMLIGHT", "CAMPFIRE", "SOUL_CAMPFIRE", "SOUL_TORCH",
                 "LANTERN", "SOUL_LANTERN", "CONDUIT", "RESPAWN_ANCHOR", "BROWN_MUSHROOM", "BREWING_STAND",
                 "ENDER_CHEST", "END_PORTAL_FRAME", "END_ROD", "LIGHT", "AMETHYST_CLUSTER", "CAVE_VINES", "GLOW_LICHEN",
                 "OCHRE_FROGLIGHT", "PEARLESCENT_FROGLIGHT", "VERDANT_FROGLIGHT", "SCULK_CATALYST" -> true;
            default -> false;
        };
	}

	public static boolean isHeavyEntity(Entity entity) {
        return entity instanceof IronGolem
                || entity instanceof Sniffer
                || entity instanceof Ravager
                || entity instanceof Warden
                || entity instanceof EnderDragon
                || entity instanceof Wither
                || entity instanceof ElderGuardian;
	}

	@Deprecated
	public static void setVelocity(Entity entity, Vector vector) {
		setVelocity(null,entity,vector);
	}
	
	public static void setVelocity(Ability ability, Entity entity, Vector vector) {
		trySetVelocity(ability, entity, vector, null);
	}

	private record Impulse(Entity affected, Vector velocity) {
		void apply() {
			affected.setVelocity(velocity);
			com.projectsevenhavens.airbending.AirWallImpact.overwritten(affected);
		}
	}

	/** A contact cannot become a hit on its caster, even through a velocity listener. */
	public static boolean trySetVelocity(Ability ability, Entity entity, Vector vector,
			java.util.function.BiPredicate<Entity, Vector> allowed) {
		if (!canContact(ability, entity)) return false;
		Impulse next = proposeVelocity(ability, entity, vector);
		if (next == null || !canContact(ability, next.affected())
				|| allowed != null && !allowed.test(next.affected(), next.velocity())) return false;
		next.apply();
		return true;
	}

	/** Explicit locomotion, ride or recoil. The caller chooses the actor, never a collision query. */
	public static boolean tryDirectMotion(Ability ability, Entity actor, Vector vector,
			java.util.function.BiPredicate<Entity, Vector> allowed) {
		if (actor == null || actor instanceof org.bukkit.entity.Display) return false;
		Impulse next = proposeVelocity(ability, actor, vector);
		if (next == null || next.affected() != actor || !allowed.test(actor, next.velocity())) return false;
		next.apply();
		return true;
	}

	/** Resolve all lift events before charging for the cast or moving any occupant. */
	public static boolean tryLiftGroup(Ability ability, Set<Entity> occupants, Vector impulse,
			java.util.function.BiPredicate<Entity, Vector> allowed, java.util.function.BooleanSupplier commit) {
		for (Entity occupant : occupants) if (!canContact(ability, occupant)) return false;
		var lifts = new ArrayList<Impulse>(occupants.size());
		for (Entity occupant : occupants) {
			Impulse next = proposeVelocity(ability, occupant, impulse.clone());
			if (next == null || next.affected() != occupant || next.velocity().getY() <= 0) return false;
			// A later event may mutate a vector retained by a listener.
			lifts.add(new Impulse(occupant, next.velocity().clone()));
		}
		for (Impulse lift : lifts) {
			if (!canContact(ability, lift.affected()) || !allowed.test(lift.affected(), lift.velocity())) return false;
		}
		if (!commit.getAsBoolean()) return false;
		lifts.forEach(Impulse::apply);
		return true;
	}

	private static Impulse proposeVelocity(Ability ability, Entity entity, Vector vector) {
		final AbilityVelocityAffectEntityEvent event = new AbilityVelocityAffectEntityEvent(ability, entity, vector);
		Bukkit.getServer().getPluginManager().callEvent(event);
		if (event.isCancelled()) {
			return null;
		}

		Vector velocity = event.getVelocity();
		if (velocity == null || !Double.isFinite(velocity.lengthSquared())) {
			return null;
		}

		if (entity instanceof TNTPrimed) {
			if (ConfigManager.defaultConfig.get().getBoolean("Properties.BendingAffectFallingSand.TNT")) {
				velocity.multiply(ConfigManager.defaultConfig.get().getDouble("Properties.BendingAffectFallingSand.TNTStrengthMultiplier"));
			}
		} else if (entity instanceof FallingBlock) {
			if (ConfigManager.defaultConfig.get().getBoolean("Properties.BendingAffectFallingSand.Normal")) {
				velocity.multiply(ConfigManager.defaultConfig.get().getDouble("Properties.BendingAffectFallingSand.NormalStrengthMultiplier"));
			}
		}

		// Attempt to stop velocity from going over the packet cap.
		velocity.setX(Math.clamp(velocity.getX(), -4, 4));
		velocity.setY(Math.clamp(velocity.getY(), -4, 4));
		velocity.setZ(Math.clamp(velocity.getZ(), -4, 4));
		final Entity affected = event.getAffected();
		return affected == null || !Double.isFinite(velocity.lengthSquared()) ? null : new Impulse(affected, velocity);
	}

	// no longer used, but updated to match the 26.x pattern anyways
	public static int getMCVersion() {
		String version = Bukkit.getBukkitVersion().split("-", 2)[0];

		if (!version.matches("\\d+\\.\\d+(\\.\\d+)?")) {
			ProjectSevenHavens.log.warning("Version not valid! Cannot parse version \"" + version + "\"");
			return 1164;
		}

		String[] split = version.split("\\.");
		int major = Integer.parseInt(split[0]);
		int minor = Integer.parseInt(split[1]);
		int fix = (split.length == 3) ? Integer.parseInt(split[2]) : 0;

		return major * 1000 + minor * 10 + fix;
	}
}
