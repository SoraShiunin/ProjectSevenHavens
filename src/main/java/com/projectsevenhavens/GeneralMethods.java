package com.projectsevenhavens;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
			int[] folded = ability.chars().map(c -> Character.toLowerCase(Character.toUpperCase((char)c))).toArray();
			hasBlocked |= switch (BloodRules.hostile_block(folded)) {
				case 1 -> FireBlast.annihilateBlasts(loc, radius, player);
				case 2 -> EarthBlast.annihilateBlasts(loc, radius, player);
				case 3 -> WaterManipulation.annihilateBlasts(loc, radius, player);
				case 4 -> AirSwipe.removeSwipesAroundPoint(loc, radius);
				case 5 -> AirBlast.removeAirBlastsAroundPoint(loc, radius);
				case 6 -> AirSuction.removeAirSuctionsAroundPoint(loc, radius);
				case 7 -> Combustion.removeAroundPoint(loc, radius);
				case 8 -> FireShield.isWithinShield(loc);
				case 9 -> AirShield.isWithinShield(loc);
				case 10 -> WaterSpout.removeSpouts(loc, radius, player);
				case 11 -> AirSpout.removeSpouts(loc, radius, player);
				default -> false;
			};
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
		boolean dx = x != nx, dy = y != ny, dz = z != nz;
		// Avoid world reads and a downcall for axis-aligned steps.
		if (!(dx && dy || dz && (dx || dy))) return false;
		var world = from.getWorld();
		boolean loaded = world != null && to.getWorld() == world && world.isChunkLoaded(nx >> 4, z >> 4)
				&& world.isChunkLoaded(x >> 4, nz >> 4);
		return BloodRules.shared_corner(dx, dy, dz, loaded,
				loaded && dx && world.getBlockAt(nx, y, z).getType().isSolid(),
				loaded && dy && world.getBlockAt(x, ny, z).getType().isSolid(),
				loaded && dz && world.getBlockAt(x, y, nz).getType().isSolid());
	}

	/** The direction is the intended displacement, including fractional and multi-block steps. */
	public static boolean checkDiagonalWall(final Location location, final Vector direction) {
		double[] page = new double[97];
		int n = nextRay(0, location, direction, 0, page);
		var liveBranch500 = BloodGate.GeneralMethods_checkDiagonalWall_branch1.observe(n < 0);
		if (liveBranch500.probe == 2) liveBranch500 = liveBranch500.observe(BlockSource.loaded(location));
		if (liveBranch500.accept()) return true;
		Location previous = location;
		while (n > 0) {
			for (int i = 1; i <= n; i += 3) {
				Location next = sampleRay(location, page, i);
				var liveBranch501 = BloodGate.GeneralMethods_checkDiagonalWall_branch2.observe(BlockSource.loaded(next));
				if (liveBranch501.probe == 2) liveBranch501 = liveBranch501.observe(crossesClosedCorner(previous, next));
				if (liveBranch501.accept()) return true;
				previous = next;
			}
			if (n < page.length - 1) break;
			n = nextRay(0, location, direction, 0, page);
		}
		return false;
	}

	private static int nextRay(int mode, Location o, Vector v, double extent, double[] page) {
		return BloodRules.shared_ray(mode, o.getX(), o.getY(), o.getZ(), v.getX(), v.getY(), v.getZ(), extent, page);
	}

	private static Location sampleRay(Location origin, double[] page, int i) {
		Location at = origin.clone();
		at.setX(page[i]);
		at.setY(page[i + 1]);
		at.setZ(page[i + 2]);
		return at;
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
		return (equipmentTag(mat) >> 4) & 15;
	}

	private static final java.util.concurrent.ConcurrentMap<Material, Integer> EQUIPMENT_TAGS =
			new java.util.concurrent.ConcurrentHashMap<>();

	private static int equipmentTag(Material material) {
		return EQUIPMENT_TAGS.computeIfAbsent(material,
				key -> BloodRules.shared_material(key.name().chars().toArray()));
	}

	public static int getArmorIndex(Material mat) {
		return (equipmentTag(mat) & 15) - 1;
	}

	/**
	 * This gets the BlockFace for the specified axis of a certain value
	 *
	 * @param axis 0 for x, 1 for y, 2 for z
	 * @param direction the direction on the axis, positive, negative, or none (0)
	 * @return {@link BlockFace} for block in specified dimension and value
	 */
	public static BlockFace getBlockFaceFromValue(final int axis, final double direction) {
		return switch (BloodRules.hostile_face(axis, direction)) {
			case 0 -> BlockFace.SELF;
			case 1 -> BlockFace.EAST;
			case 2 -> BlockFace.UP;
			case 3 -> BlockFace.SOUTH;
			case 4 -> BlockFace.WEST;
			case 5 -> BlockFace.DOWN;
			case 6 -> BlockFace.NORTH;
			default -> null;
		};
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

		final int[] page = new int[4 + 3 * 128];
		final List<Block> blocks = new ArrayList<>();
		do {
			int end = BloodRules.hostile_region(x1, y1, z1, x2, y2, z2, page);
			for (int pos = 4; pos < end; pos += 3) {
				Block block = world.getBlockAt(page[pos], page[pos+1], page[pos+2]);
				var liveBranch502 = BloodGate.GeneralMethods_getBlocksWithinRegion_branch1.observe(filter == null);
				if (liveBranch502.probe == 2) liveBranch502 = liveBranch502.observe(filter.test(block));
				if (liveBranch502.accept()) blocks.add(block);
			}
		} while (page[3] == 1);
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
		final World world = location.getWorld();
		final double r = Math.abs(radius);
		final int[] cells = com.projectsevenhavens.util.BloodGeometry.sphere(location, r, false);
		final List<Block> blocks = new ArrayList<>(cells.length / 3);
		for (int i = 0; i < cells.length; i += 3) {
			blocks.add(world.getBlockAt(cells[i], cells[i+1], cells[i+2]));
		}
		return blocks;
	}

	public static BlockFace getCardinalDirection(final Vector vector) {
		return CARDINAL_FACES.get(cardinal(vector, false));
	}

	private static int cardinal(Vector vector, boolean grid) {
		double[] axes = new double[CARDINAL_FACES.size() * 3];
		int pos = 0;
		for (BlockFace face : CARDINAL_FACES) {
			Vector direction = face.getDirection();
			axes[pos++] = direction.getX();
			axes[pos++] = direction.getY();
			axes[pos++] = direction.getZ();
		}
		return BloodRules.shared_cardinal(vector.getX(), vector.getY(), vector.getZ(), axes, grid);
	}

	public static List<Location> getCircle(final Location loc, final int radius, final int height, final boolean hollow, final boolean sphere, final int plusY) {
		final List<Location> circleblocks = new ArrayList<>();
		final int cx = loc.getBlockX(), cy = loc.getBlockY(), cz = loc.getBlockZ();
		final int[] page = new int[4 + 3 * 256];
		do {
			int end = BloodRules.shared_circle(cx, cy, cz, radius, height, hollow, sphere, plusY, page);
			for (int p = 4; p < end; p += 3) {
				circleblocks.add(new Location(loc.getWorld(), page[p], page[p + 1], page[p + 2]));
			}
		} while (page[3] == 1);
		return circleblocks;
	}

	/**
	 * Gets the closest entity within the specified radius around a point
	 * @param center point to check around
	 * @param radius distance from center to check within
	 * @return null if not found
	 */
	public static Entity getClosestEntity(Location center, double radius) {
		return nearestBody(center, radius, false);
	}

	private static Entity nearestBody(Location center, double radius, boolean living) {
		List<Entity> candidates = getEntitiesAroundPoint(center, radius);
		if (candidates.isEmpty()) return null;
		double[] samples = new double[candidates.size() * 4];
		int pos = 0;
		for (Entity entity : candidates) {
			Location at = entity.getLocation();
			if (center.getWorld() == null || center.getWorld() != at.getWorld())
				throw new IllegalArgumentException("Cannot measure distance between worlds");
			samples[pos++] = at.getX();
			samples[pos++] = at.getY();
			samples[pos++] = at.getZ();
			samples[pos++] = entity instanceof LivingEntity ? 1 : 0;
		}
		int index = BloodRules.hostile_nearest(center.getX(), center.getY(), center.getZ(), living, samples);
		return index < 0 ? null : candidates.get(index);
	}

	/**
	 * Gets the closest LivingEntity within the specified radius around a point
	 * @param center point to check around
	 * @param radius distance from center to check within
	 * @return null if not found
	 */
	public static LivingEntity getClosestLivingEntity(Location center, double radius) {
		return (LivingEntity) nearestBody(center, radius, true);
	}

	public static String getCurrentDate() {
		final DateFormat dateFormat = new SimpleDateFormat("yyyy/MM/dd HH:mm:ss");
		final Date date = new Date();
		return dateFormat.format(date);
	}

	public static Vector getDirection(final Location location, final Location destination) {
		double[] p = {location.getX(), location.getY(), location.getZ()};
		BloodRules.hostile_vector(0, destination.getX(), destination.getY(), destination.getZ(), 0, p);
		return new Vector(p[0], p[1], p[2]);
	}

	public static boolean isFinite(Location location) {
		var policy = BloodGate.GeneralMethods_isFinite;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> Double.isFinite(location.getX());
		        case 2 -> Double.isFinite(location.getY());
		        case 3 -> Double.isFinite(location.getZ());
		        case 4 -> Float.isFinite(location.getPitch());
		        case 5 -> Float.isFinite(location.getYaw());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static boolean isFinite(Vector vector) {
		var policy = BloodGate.GeneralMethods_isFinite_2;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> Double.isFinite(vector.getX());
		        case 2 -> Double.isFinite(vector.getY());
		        case 3 -> Double.isFinite(vector.getZ());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static double getDistanceFromLine(final Vector line, final Location pointonline, final Location point) {
		return BloodRules.general_line_distance(line.getX(), line.getY(), line.getZ(),
				point.getX() - pointonline.getX(), point.getY() - pointonline.getY(), point.getZ() - pointonline.getZ());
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
		return bodyChecks(cast, target, target instanceof Player ? BodyChecks.SELF : BodyChecks.CONTACT);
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
		return bodyChecks(null, entity, entity instanceof Player ? BodyChecks.PLAYER
				: entity instanceof ArmorStand ? BodyChecks.STAND : BodyChecks.ENTITY);
	}

	private static final class BodyChecks {
		static final int CONTACT = BloodRules.hostile_filter(true, false, false);
		static final int DIRECT = BloodRules.hostile_motion(true, false, true);
		static final int REDIRECT = BloodRules.hostile_motion(false, false, false);
		static final int FILTERED = BloodRules.hostile_motion(false, false, true);
		static final int GROUP = BloodRules.hostile_motion(false, true, true);
		static final int SELF = BloodRules.hostile_filter(true, true, false);
		static final int PLAYER = BloodRules.hostile_filter(false, true, false);
		static final int STAND = BloodRules.hostile_filter(false, false, true);
		static final int ENTITY = BloodRules.hostile_filter(false, false, false);
	}

	private static boolean bodyChecks(Ability cast, Entity entity, int plan) {
		for (; plan != 0; plan >>>= 4) {
			boolean valid = switch (plan & 15) {
				case BloodRules.HOSTILE_OP_REAL -> entity != null && !(entity instanceof org.bukkit.entity.Display);
				case BloodRules.HOSTILE_OP_VISIBLE -> entity.isValid();
				case BloodRules.HOSTILE_OP_PHYSICAL -> !(entity instanceof Player player && player.getGameMode() == GameMode.SPECTATOR)
						&& !(entity instanceof ArmorStand stand && stand.isMarker());
				case BloodRules.HOSTILE_OP_IMMUNE -> !entity.hasMetadata("BendingImmunity");
				case BloodRules.HOSTILE_OP_SELF -> {
					Player caster = cast == null ? null : cast.getPlayer();
					yield caster == null || !caster.getUniqueId().equals(entity.getUniqueId()) || cast.allowsSelfContact();
				}
				default -> throw new IllegalStateException("Unknown body check");
			};
			if (!valid) return false;
		}
		return true;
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
		return BloodRules.hostile_plane(one.getX(), one.getZ(), two.getX(), two.getZ());
	}

	public static int getIntCardinalDirection(final Vector vector) {
		return cardinal(vector, true);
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
			var liveBranch503 = BloodGate.GeneralMethods_getLastUsedAbility_branch1.observe(ComboManager.checkForValidCombo(player) != null);
			if (liveBranch503.probe == 2) liveBranch503 = liveBranch503.observe(checkCombos);
			if (liveBranch503.accept()) {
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
		return offsetPoint(location, new Vector(Math.cos(angle), 0, Math.sin(angle)), distance, false);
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
		var liveBranch504 = BloodGate.GeneralMethods_getOrthogonalVector_branch1.observe(length == 0);
		if (liveBranch504.probe == 2) liveBranch504 = liveBranch504.observe(Double.isFinite(length));
		if (liveBranch504.probe == 3) liveBranch504 = liveBranch504.observe(Double.isFinite(degrees));
		if (liveBranch504.accept()) return new Vector();
		final double radians = Math.toRadians(degrees);
		final double[] v = new double[3];
		BloodRules.general_ortho(axis.getX(), axis.getY(), axis.getZ(), Math.cos(radians), Math.sin(radians), length, v);
		return new Vector(v[0], v[1], v[2]);
	}

	public static Collection<Player> getPlayersAroundPoint(final Location location, final double distance) {
		final Collection<Player> players = new HashSet<>();
		final List<Player> candidates = new ArrayList<>();
		var online = Bukkit.getOnlinePlayers();
		double[] points = new double[3 * online.size()];
		int pos = 0;
		for (Player player : online) {
			if (!Objects.equals(player.getWorld(), location.getWorld())) continue;
			candidates.add(player);
			Location at = player.getLocation();
			if (at.getWorld() == null || at.getWorld() != location.getWorld())
				throw new IllegalArgumentException("Cannot measure distance between worlds");
			points[pos++] = at.getX();
			points[pos++] = at.getY();
			points[pos++] = at.getZ();
		}
		if (candidates.isEmpty()) return players;
		int count = BloodRules.hostile_players(location.getX(), location.getY(), location.getZ(), distance, candidates.size(), points);
		for (int i = 0; i < count; i++) players.add(candidates.get((int) points[i]));
		return players;
	}

	public static Location getPointOnLine(final Location origin, final Location target, final double distance) {
		double[] p = {origin.getX(), origin.getY(), origin.getZ()};
		BloodRules.hostile_vector(1, target.getX(), target.getY(), target.getZ(), distance, p);
		Location at = origin.clone();
		at.setX(p[0]);
		at.setY(p[1]);
		at.setZ(p[2]);
		return at;
	}

	private static Location offsetPoint(Location origin, Vector direction, double distance, boolean subtract) {
		Location result = origin.clone();
		double[] position = {origin.getX(), origin.getY(), origin.getZ()};
		BloodRules.shared_offset(direction.getX(), direction.getY(), direction.getZ(), distance, subtract, position);
		result.setX(position[0]);
		result.setY(position[1]);
		result.setZ(position[2]);
		return result;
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
		return offsetPoint(location, new Vector(Math.cos(angle), 0, Math.sin(angle)), distance, true);
	}

	public static Location getMainHandLocation(final Player player) {
		return getHandLocation(player, true);
	}

	public static Location getOffHandLocation(final Player player) {
		return getHandLocation(player, false);
	}

	public static Location getHandLocation(Player player, boolean mainHand) {
		final boolean sneak = player.isSneaking();
		final boolean rightHanded = player.getMainHand() == MainHand.RIGHT;
		final Location feet = getBendingPosition(player);
		final float angle = (float) Math.toRadians(feet.getYaw());
		final Vector forward = feet.getDirection();
		final double[] position = {feet.getX(), feet.getY(), feet.getZ()};
		BloodRules.general_hand(Math.cos(angle), Math.sin(angle), rightHanded, mainHand, sneak,
				forward.getX(), forward.getY(), forward.getZ(), position);
		final Location hand = feet.clone();
		hand.setX(position[0]);
		hand.setY(position[1]);
		hand.setZ(position[2]);
		return hand;
	}

	public static BlockData getLavaData(final int level) {
		return Material.LAVA.createBlockData(data -> {
			Levelled levelled = (Levelled) data;
			levelled.setLevel(BloodRules.shared_fluid(0, level, levelled.getMaximumLevel()));
		});
	}

	public static BlockData getWaterData(final int level) {
		return Material.WATER.createBlockData(data -> {
			Levelled levelled = (Levelled) data;
			levelled.setLevel(BloodRules.shared_fluid(0, level, levelled.getMaximumLevel()));
		});
	}
	
	public static BlockData getCauldronData(final Material material, final int level) {
		if (!material.name().contains("CAULDRON")) {
			return null;
		}
		return material.createBlockData(data -> {
			// Empty and lava cauldrons have no adjustable fill level.
			if (!(data instanceof Levelled levelled)) return;
			int adjusted = BloodRules.shared_fluid(1, level, levelled.getMaximumLevel());
			if (adjusted < 0) throw new IllegalArgumentException("Invalid maximum cauldron level");
			levelled.setLevel(adjusted);
		});
	}
	
	public static void setCauldronData(final Block block, final int level) {
        if (!(block.getBlockData() instanceof Levelled levelled)) {
            return;
        }

        int adjusted = BloodRules.shared_fluid(2, level, 0);
        if (adjusted > 0) {
            levelled.setLevel(adjusted);
            block.setBlockData(levelled);
        } else if (adjusted == 0) {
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
		Vector forward = eye.getDirection();
		double[] p = {eye.getX(), eye.getY(), eye.getZ()};
		BloodRules.hostile_vector(2, forward.getX(), forward.getY(), forward.getZ(), distance, p);
		eye.setX(p[0]);
		eye.setY(p[1]);
		eye.setZ(p[2]);
		return eye;
	}

	/** Use the same turn for casts whose anchors are relative to the caster's feet. */
	public static Location getBendingPosition(final Player player) {
		final Location feet = player.getLocation();
		BendingListener.applyCastTurn(player, feet);
		return feet;
	}

	public static Entity getTargetedEntity(final Player player, final double range, final List<Entity> avoid) {
		final Location origin = getBendingEye(player);
		final Vector direction = origin.getDirection();
		final Predicate<Entity> filter = getLivingEntityFilter().and(entity -> !entity.equals(player) && !avoid.contains(entity)
				&& entity.getWorld().equals(origin.getWorld()));

		final List<Entity> candidates = getEntitiesAroundPoint(origin, range, filter);
		if (candidates.isEmpty()) return null;
		final double[] points = new double[candidates.size() * 3];
		int offset = 0;
		for (Entity entity : candidates) {
			Location location = entity.getLocation();
			points[offset++] = location.getX();
			points[offset++] = location.getY();
			points[offset++] = location.getZ();
		}
		final int best = BloodRules.hostile_target(origin.getX(), origin.getY(), origin.getZ(), direction.getX(),
				direction.getY(), direction.getZ(), range, points);
		final Entity target = best < 0 ? null : candidates.get(best);
		return target != null && isObstructed(origin, target.getLocation()) ? null : target;
	}

	public static Entity getTargetedEntity(final Player player, final double range) {
		return getTargetedEntity(player, range, new ArrayList<>());
	}

	public static Location getTargetedLocation(final Player player, final double range, final boolean ignoreTempBlocks, final boolean checkDiagonals, final Material... toIgnore) {
		final Location origin = getBendingEye(player);
		final Vector direction = origin.getDirection();
		Location location = origin;
		if (!BlockSource.loaded(origin)) return origin;
        final Set<Material> ignore = toIgnore == null ? Set.of() : new HashSet<>(Arrays.asList(toIgnore));
        final double[] page = new double[97];
        int n;
        do {
            long batch = BloodRules.shared_targeted(origin.getX(), origin.getY(), origin.getZ(), direction.getX(),
                    direction.getY(), direction.getZ(), range, checkDiagonals, ignoreTempBlocks, page);
            n = (int) batch & 255;
            for (int i = 1; i <= n; i += 3) {
                Location next = sampleRay(origin, page, i);
                if (!BlockSource.loaded(next)) return location;
                Block block = null;
                Material type = null;
                TempBlock temp = null;
                probe: for (long policy = batch >>> 8; policy != 0; policy >>>= 4) {
                    switch ((int) policy & 15) {
                        case BloodRules.SHARED_OP_DIAGONAL -> { if (crossesClosedCorner(location, next)) return location; }
                        case BloodRules.SHARED_OP_AIR -> {
                            block = next.getBlock();
                            type = block.getType();
                            if (type.isAir()) break probe;
                        }
                        case BloodRules.SHARED_OP_IGNORE -> { if (ignore.contains(type)) break probe; }
                        case BloodRules.SHARED_OP_LAYER -> { temp = TempBlock.get(block); if (temp == null) return location; }
                        case BloodRules.SHARED_OP_WATER -> { if (WaterAbility.isBendableWaterTempBlock(temp)) return location; }
                        case BloodRules.SHARED_OP_STONE -> { if (EarthAbility.isBendableEarthTempBlock(temp)) return location; }
                        case BloodRules.SHARED_OP_STOP -> { return location; }
                        default -> throw new IllegalStateException("Unknown aim probe");
                    }
                }
                location = next;
            }
        } while (n == page.length - 1);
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
		return columnBoundary(loc, positiveY, negativeY, true);
	}

	public static Block getBottomBlock(final Location loc, final int positiveY, final int negativeY) {
		return columnBoundary(loc, positiveY, negativeY, false);
	}

	private static Block columnBoundary(Location loc, int positiveY, int negativeY, boolean top) {
		Block current = loc.getBlock();
		boolean air = ElementalAbility.isAir(current);
		int[] page = new int[4 + 2 * 32];
		do {
			int end = BloodRules.hostile_column(top, air, positiveY, negativeY, page);
			if (end == 0) break;
			for (int pos = 4; pos < end; pos += 2) {
				Block next = loc.clone().add(0, page[pos], 0).getBlock();
				switch (page[pos+1]) {
					case 1 -> { if (ElementalAbility.isAir(next.getType())) return current; }
					case 2 -> { if (ElementalAbility.isAir(next)) return current; }
					case 3 -> { if (!ElementalAbility.isAir(next)) return next; }
					case 4 -> { if (ElementalAbility.isAir(next)) return next; }
					default -> throw new IllegalStateException("Unknown column step");
				}
				current = next;
			}
		} while (page[3] > 0);
		return current;
	}

	public static List<Element> getElementsWithNoWeaponBending() {
		final List<Element> elements = new ArrayList<>();

		int disabled = BloodRules.hostile_weapons(
				plugin.getConfig().getBoolean("Properties.Air.CanBendWithWeapons"),
				plugin.getConfig().getBoolean("Properties.Water.CanBendWithWeapons"),
				plugin.getConfig().getBoolean("Properties.Earth.CanBendWithWeapons"),
				plugin.getConfig().getBoolean("Properties.Fire.CanBendWithWeapons"),
				plugin.getConfig().getBoolean("Properties.Chi.CanBendWithWeapons"));
		if ((disabled & 1) != 0) elements.add(Element.AIR);
		if ((disabled & 2) != 0) elements.add(Element.WATER);
		if ((disabled & 4) != 0) elements.add(Element.EARTH);
		if ((disabled & 8) != 0) elements.add(Element.FIRE);
		if ((disabled & 16) != 0) elements.add(Element.CHI);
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
		var liveBranch505 = BloodGate.GeneralMethods_isAdjacentToThreeOrMoreSources_branch1.observe(block == null);
		if (liveBranch505.probe == 2) liveBranch505 = liveBranch505.observe(tempBlock != null);
		if (liveBranch505.probe == 3) liveBranch505 = liveBranch505.observe(lava);
		if (liveBranch505.probe == 4) liveBranch505 = liveBranch505.observe(WaterAbility.isBendableWaterTempBlock(tempBlock));
		if (liveBranch505.accept()) {
			return false;
		}

		int[] levels = new int[ADJACENT_SIDES.size()];
		Arrays.fill(levels, -2);
		int pos = -1;
		for (final BlockFace face : GeneralMethods.ADJACENT_SIDES) {
			pos++;
			final Block relative = block.getRelative(face);
			var liveBranch506 = BloodGate.GeneralMethods_isAdjacentToThreeOrMoreSources_branch2.observe(lava);
			if (liveBranch506.probe == 2) liveBranch506 = liveBranch506.observe(relative.getType() != Material.LAVA);
			if (liveBranch506.probe == 3) liveBranch506 = liveBranch506.observe(EarthPassive.canPhysicsChange(relative));
			if (liveBranch506.accept()) continue;
			// An eligible lava source cannot also satisfy the water/ice predicate.
			if (!lava) {
				var liveBranch507 = BloodGate.GeneralMethods_isAdjacentToThreeOrMoreSources_branch3.observe(ElementalAbility.isWater(relative));
				if (liveBranch507.probe == 2) liveBranch507 = liveBranch507.observe(ElementalAbility.isIce(relative));
				if (liveBranch507.probe == 3) liveBranch507 = liveBranch507.observe(WaterManipulation.canPhysicsChange(relative));
				if (liveBranch507.accept()) continue;
			}

			levels[pos] = relative.getBlockData() instanceof Levelled level ? level.getLevel() : -1;
		}
		return BloodRules.shared_adjacent(levels);
	}

	public static boolean isInteractable(final Block block) {
		return isInteractable(block.getType());
	}

	public static boolean isInteractable(final Material material) {
		var policy = BloodGate.GeneralMethods_isInteractable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> material != Material.LIGHT;
		        case 2 -> material.isInteractable();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** Test one sample along a swept projectile path without loading neighboring chunks. */
	public static boolean projectileClear(org.bukkit.World world, Vector point, double radius) {
		return projectileClear(world, point, radius, null);
	}

	public static boolean projectileClear(org.bukkit.World world, Vector point, double radius,
			java.util.function.Predicate<Block> ignored) {
		var policy = BloodGate.GeneralMethods_projectileClear;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> world != null;
		        case 2 -> point != null;
		        case 3 -> projectileClear(world, point.getX(), point.getY(), point.getZ(), radius, ignored);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static boolean projectileClear(Location at, double radius) {
		var policy = BloodGate.GeneralMethods_projectileClear_2;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> at != null;
		        case 2 -> projectileClear(at.getWorld(), at.getX(), at.getY(), at.getZ(), radius, null);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean projectileClear(org.bukkit.World world, double px, double py, double pz, double radius,
			java.util.function.Predicate<Block> ignored) {
		if (world == null) return false;
		int low = Location.locToBlock(py - radius), high = Location.locToBlock(py + radius);
		int[] bounds = new int[4];
		if (!BloodRules.hostile_volume(px, py, pz, radius, low, high, world.getMinHeight(), world.getMaxHeight(), bounds))
			return false;
		// In open air there is no shape to intersect. Preserve the exact same cell
		// bounds and only materialize the box on a potentially obstructed sample.
		org.bukkit.util.BoundingBox box = null;
		for (int x = bounds[0]; x <= bounds[1]; x++) {
			for (int z = bounds[2]; z <= bounds[3]; z++) {
				if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
				for (int y = low; y <= high; y++) {
					Block block = world.getBlockAt(x, y, z);
					if (block.isPassable()) continue;
					if (box == null) box = new org.bukkit.util.BoundingBox(px - radius, py - radius, pz - radius,
							px + radius, py + radius, pz + radius);
					var liveBranch508 = BloodGate.GeneralMethods_projectileClear_branch1.observe(block.getBoundingBox().overlaps(box));
					if (liveBranch508.probe == 2) liveBranch508 = liveBranch508.observe(ignored == null);
					if (liveBranch508.probe == 3) liveBranch508 = liveBranch508.observe(ignored.test(block));
					if (liveBranch508.accept()) return false;
				}
			}
		}
		return true;
	}

	public static boolean isObstructed(final Location location1, final Location location2) {
		if (!location1.isWorldLoaded() || !location2.isWorldLoaded()) return true;
		final World world = location1.getWorld();
		final boolean sameWorld = world != null && world.equals(location2.getWorld());
		final double tx = location2.getX(), ty = location2.getY(), tz = location2.getZ();
		double[] page = new double[97];
		int n;
		do {
			n = BloodRules.hostile_line(location1.getX(), location1.getY(), location1.getZ(),
					tx, ty, tz, sameWorld, page);
			if (n < 0) return true;
			for (int i = 1; i <= n; i += 3) {
				Location sample = sampleRay(location1, page, i);
				if (!BlockSource.loaded(sample)) return true;
				final Block block = sample.getBlock();
				final Material type = block.getType();
				var liveBranch509 = BloodGate.GeneralMethods_isObstructed_branch1.observe(type.isAir());
				if (liveBranch509.probe == 2) liveBranch509 = liveBranch509.observe(ElementalAbility.getTransparentMaterialSet().contains(type));
				if (liveBranch509.probe == 3) liveBranch509 = liveBranch509.observe(ElementalAbility.isWater(block));
				if (liveBranch509.accept()) return true;
			}
		} while (n == page.length - 1);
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
		var pieces = block.getCollisionShape().getBoundingBoxes();
		if (pieces.isEmpty()) return Double.NEGATIVE_INFINITY;
		double[] bounds = new double[pieces.size() * 5];
		int offset = 0;
		for (var piece : pieces) {
			bounds[offset++] = piece.getMinX();
			bounds[offset++] = piece.getMaxX();
			bounds[offset++] = piece.getMinZ();
			bounds[offset++] = piece.getMaxZ();
			bounds[offset++] = piece.getMaxY();
		}
		return BloodRules.general_surface(x, z, block.getY(), Double.NEGATIVE_INFINITY, bounds);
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
		var policy = BloodGate.GeneralMethods_isTransparent;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> material.isOccluding();
		        case 2 -> material.isSolid();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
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
		return (equipmentTag(mat) & 256) != 0;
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
		final double[] v = {rotator.getX(), rotator.getY(), rotator.getZ()};
		BloodRules.general_rotate(axis.getX(), axis.getY(), axis.getZ(), Math.cos(angle), Math.sin(angle), v);
		return rotator.clone().setX(v[0]).setY(v[1]).setZ(v[2]);
	}

	/**
	 * Rotates a vector around the Y plane.
	 */
	public static Vector rotateXZ(final Vector vec, final double theta) {
		final double angle = Math.toRadians(theta);
		final double[] v = {vec.getX(), vec.getZ()};
		BloodRules.general_rotate_xz(Math.cos(angle), Math.sin(angle), v);
		return vec.clone().setX(v[0]).setZ(v[1]);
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
		var liveBranch510 = BloodGate.GeneralMethods_runDebug_branch1.observe(papi != null);
		if (liveBranch510.probe == 2) liveBranch510 = liveBranch510.observe(papi.isEnabled());
		if (liveBranch510.accept()) {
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
				var liveBranch511 = BloodGate.GeneralMethods_runDebug_branch2.observe(info.getName().startsWith("com.projectsevenhavens."));
				if (liveBranch511.probe == 2) liveBranch511 = liveBranch511.observe(info.getName().contains("hooks"));
				if (liveBranch511.probe == 3) liveBranch511 = liveBranch511.observe(info.getName().startsWith("com.projectsevenhavens.region"));
				if (liveBranch511.probe == 4) liveBranch511 = liveBranch511.observe(info.getName().equals("com.projectsevenhavens.spirit.utilities.SpiritPlaceholder"));
				if (liveBranch511.probe == 5) liveBranch511 = liveBranch511.observe(info.getName().startsWith("com.projectsevenhavens.ProjectSevenHavens"));
				if (liveBranch511.accept()) {
					try {
						final Class<?> clazz = info.load();
						for (final Field field : clazz.getDeclaredFields()) {
							var liveBranch512 = BloodGate.GeneralMethods_runDebug_branch3.observe(Modifier.isStatic(field.getModifiers()));
							if (liveBranch512.probe == 2) liveBranch512 = liveBranch512.observe(Collection.class.isAssignableFrom(field.getType()));
							if (liveBranch512.probe == 3) liveBranch512 = liveBranch512.observe(Map.class.isAssignableFrom(field.getType()));
							if (liveBranch512.probe == 4) liveBranch512 = liveBranch512.observe(field.trySetAccessible());
							if (liveBranch512.accept()) continue;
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
		final Location at = player.getEyeLocation();
		return BloodRules.general_in_block(at.getX(), at.getBlockY(), at.getZ(),
				block.getX(), block.getY(), block.getZ(), exact);
	}

	public static boolean playerFeetIsInBlock(final Player player, final Block block) {
		return playerFeetIsInBlock(player, block, false);
	}

	public static boolean playerFeetIsInBlock(final Player player, final Block block, final boolean exact) {
		final Location at = player.getLocation();
		return BloodRules.general_in_block(at.getX(), at.getBlockY(), at.getZ(),
				block.getX(), block.getY(), block.getZ(), exact);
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
		return BloodRules.general_modifiers(value, modifiers, false);
	}

	/**
	 * Apply multiple modifiers to a value, using negative mod multipliers.
	 * This should be used instead for values that are better the smaller they are
	 * E.g. applyModifiers(10, 1.5) = 0.667
	 * @param value The value to modify
	 * @param modifiers The modifiers to apply
	 */
	public static double applyInverseModifiers(double value, double... modifiers) {
		return BloodRules.general_modifiers(value, modifiers, true);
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
		ProjectSevenHavens.cleanup("team invitations", com.projectsevenhavens.command.TeamComboCommand::clearInvites);
		ProjectSevenHavens.cleanup("ability instances", CoreAbility::removeAll);
		ProjectSevenHavens.cleanup("water intake", com.projectsevenhavens.waterbending.util.WaterIntake::clear);
		ProjectSevenHavens.cleanup("explosion debris", com.projectsevenhavens.interaction.ExplosionDebris::clear);
		ProjectSevenHavens.cleanup("Wilds controls", com.projectsevenhavens.wilds.WildsControls::clear);
		ProjectSevenHavens.cleanup("smokescreens", com.projectsevenhavens.chiblocking.Smokescreen::clearAll);
		ProjectSevenHavens.cleanup("air impacts", com.projectsevenhavens.airbending.AirWallImpact::clear);
		ProjectSevenHavens.cleanup("charged fire explosions", com.projectsevenhavens.firebending.FireBlastCharged::clearExplosions);
		ProjectSevenHavens.cleanup("spirit inputs", com.projectsevenhavens.spirit.listeners.SpiritBendingListener::clear);
		ProjectSevenHavens.cleanup("Chi passives", com.projectsevenhavens.chiblocking.passive.ChiPassive::clearAll);
		ProjectSevenHavens.cleanup("block sources", com.projectsevenhavens.util.BlockSource::clear);
		ProjectSevenHavens.cleanup("reversion checks", RevertChecker::clear);
		ProjectSevenHavens.cleanup("earth terrain", EarthAbility::stopBending);
		ProjectSevenHavens.cleanup("water terrain", WaterAbility::stopBending);
		ProjectSevenHavens.cleanup("fire terrain", FireAbility::stopBending);

		ProjectSevenHavens.cleanup("temporary blocks", TempBlock::removeAll);
		ProjectSevenHavens.cleanup("covered earth terrain", EarthAbility::stopBending); // Retry restores that were covered by temporary layers.
		ProjectSevenHavens.cleanup("temporary armor", TempArmor::revertAll);
		ProjectSevenHavens.cleanup("temporary armor stands", TempArmorStand::removeAll);
		ProjectSevenHavens.cleanup("movement restrictions", MovementHandler::resetAll);
		ProjectSevenHavens.cleanup("foot restraints", com.projectsevenhavens.util.FootRestraint::resetAll);
		ProjectSevenHavens.cleanup("multi-ability bindings", MultiAbilityManager::removeAll);
		ProjectSevenHavens.cleanup("falling blocks", TempFallingBlock::removeAllFallingBlocks);
	}

	public static void stopPlugin() {
		plugin.getServer().getPluginManager().disablePlugin(plugin);
	}

	public static boolean locationEqualsIgnoreDirection(final Location loc1, final Location loc2) {
		var policy = BloodGate.GeneralMethods_locationEqualsIgnoreDirection;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> Objects.equals(loc1.getWorld(), loc2.getWorld());
		        case 2 -> loc1.getX() == loc2.getX();
		        case 3 -> loc1.getY() == loc2.getY();
		        case 4 -> loc1.getZ() == loc2.getZ();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static boolean isLightEmitting(Material material) {
		return (equipmentTag(material) & 512) != 0;
	}

	public static boolean isHeavyEntity(Entity entity) {
		var policy = BloodGate.GeneralMethods_isHeavyEntity;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> entity instanceof IronGolem;
		        case 2 -> entity instanceof Sniffer;
		        case 3 -> entity instanceof Ravager;
		        case 4 -> entity instanceof Warden;
		        case 5 -> entity instanceof EnderDragon;
		        case 6 -> entity instanceof Wither;
		        case 7 -> entity instanceof ElderGuardian;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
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
		return deliverMotion(ability, entity, vector, allowed, allowed != null ? BodyChecks.FILTERED : BodyChecks.REDIRECT);
	}

	/** Explicit locomotion, ride or recoil. The caller chooses the actor, never a collision query. */
	public static boolean tryDirectMotion(Ability ability, Entity actor, Vector vector,
			java.util.function.BiPredicate<Entity, Vector> allowed) {
		return deliverMotion(ability, actor, vector, allowed, BodyChecks.DIRECT);
	}

	private static boolean deliverMotion(Ability ability, Entity actor, Vector vector,
			java.util.function.BiPredicate<Entity, Vector> allowed, int plan) {
		Impulse next = null;
		for (; plan != 0; plan >>>= 4) {
			boolean valid = switch (plan & 15) {
				case BloodRules.HOSTILE_OP_CONTACT -> canContact(ability, actor);
				case BloodRules.HOSTILE_OP_ACTOR -> actor != null && !(actor instanceof org.bukkit.entity.Display);
				case BloodRules.HOSTILE_OP_PROPOSE -> {
					next = proposeVelocity(ability, actor, vector);
					yield next != null;
				}
				case BloodRules.HOSTILE_OP_REDIRECT -> canContact(ability, next.affected());
				case BloodRules.HOSTILE_OP_IDENTITY -> next.affected() == actor;
				case BloodRules.HOSTILE_OP_FILTER -> allowed.test(next.affected(), next.velocity());
				case BloodRules.HOSTILE_OP_APPLY -> { next.apply(); yield true; }
				default -> throw new IllegalStateException("Unknown velocity operation");
			};
			if (!valid) return false;
		}
		return true;
	}

	/** Resolve all lift events before charging for the cast or moving any occupant. */
	public static boolean tryLiftGroup(Ability ability, Set<Entity> occupants, Vector impulse,
			java.util.function.BiPredicate<Entity, Vector> allowed, java.util.function.BooleanSupplier commit) {
		ArrayList<Impulse> lifts = null;
		for (int plan = BodyChecks.GROUP; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.HOSTILE_OP_OCCUPANTS -> {
					for (Entity occupant : occupants) if (!canContact(ability, occupant)) return false;
				}
				case BloodRules.HOSTILE_OP_SNAPSHOT -> {
					lifts = new ArrayList<>(occupants.size());
					for (Entity occupant : occupants) {
						Impulse next = proposeVelocity(ability, occupant, impulse.clone());
						var liveBranch513 = BloodGate.GeneralMethods_tryLiftGroup_branch1.observe(next == null);
						if (liveBranch513.probe == 2) liveBranch513 = liveBranch513.observe(next.affected() != occupant);
						if (liveBranch513.probe == 3) liveBranch513 = liveBranch513.observe(next.velocity().getY() <= 0);
						if (liveBranch513.accept()) return false;
						// A later event may mutate a vector retained by a listener.
						lifts.add(new Impulse(occupant, next.velocity().clone()));
					}
				}
				case BloodRules.HOSTILE_OP_VALIDATE -> {
					for (Impulse lift : lifts) {
						var liveBranch514 = BloodGate.GeneralMethods_tryLiftGroup_branch2.observe(canContact(ability, lift.affected()));
						if (liveBranch514.probe == 2) liveBranch514 = liveBranch514.observe(allowed.test(lift.affected(), lift.velocity()));
						if (liveBranch514.accept()) return false;
					}
				}
				case BloodRules.HOSTILE_OP_CHARGE -> { if (!commit.getAsBoolean()) return false; }
				case BloodRules.HOSTILE_OP_COMMIT -> lifts.forEach(Impulse::apply);
				default -> throw new IllegalStateException("Unknown lift operation");
			}
		}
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

		double scale = 1;
		var liveBranch515 = BloodGate.GeneralMethods_proposeVelocity_branch1.observe(entity instanceof TNTPrimed);
		if (liveBranch515.probe == 2) liveBranch515 = liveBranch515.observe(entity instanceof FallingBlock);
		if (liveBranch515.accept()) {
			String key = "Properties.BendingAffectFallingSand." + (entity instanceof TNTPrimed ? "TNT" : "Normal");
			if (ConfigManager.defaultConfig.get().getBoolean(key)) {
				scale = ConfigManager.defaultConfig.get().getDouble(key + "StrengthMultiplier");
			}
		}
		final double[] v = {velocity.getX(), velocity.getY(), velocity.getZ()};
		final boolean valid = BloodRules.general_velocity(scale, v);
		velocity.setX(v[0]).setY(v[1]).setZ(v[2]);
		final Entity affected = event.getAffected();
		return affected == null || !valid ? null : new Impulse(affected, velocity);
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
