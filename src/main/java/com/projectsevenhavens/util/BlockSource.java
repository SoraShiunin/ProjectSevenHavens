package com.projectsevenhavens.util;

import com.projectsevenhavens.util.BloodTuning;

import java.util.HashMap;
import java.util.function.Predicate;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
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
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.earthbending.Pull;
import com.projectsevenhavens.earthbending.Push;
import com.projectsevenhavens.interaction.ElementalPart;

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
	private static final double MAX_RANGE = BloodTuning.Constant_BlockSource_MAX_RANGE;
	private record Selection(Block block, long tick) {}
	private static final HashMap<java.util.UUID, Selection> MINING = new HashMap<>();

	/** Reserve a mining click only for a valid selection or the caster steering a moving block. */
	public static boolean selectsOnPunch(Player player, Block block) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        long access = BloodRules.found_punch_access(profile != null, block != null);
        if (access == 0) return false;
        CoreAbility bound = null;
        for (; access != 0; access >>>= 4) {
            switch ((int) (access & 15)) {
                case BloodRules.FOUND_OP_WORLD -> { if (!profile.canBendInWorld()) return false; }
                case BloodRules.FOUND_OP_TOGGLED -> { if (!profile.isToggled()) return false; }
                case BloodRules.FOUND_OP_GLOBAL_GATE -> { if (com.projectsevenhavens.command.Commands.isToggledForAll) return false; }
                case BloodRules.FOUND_OP_LIVING_CASTER -> { if (player.isDead()) return false; }
                case BloodRules.FOUND_OP_MODE -> { if (player.getGameMode() == org.bukkit.GameMode.SPECTATOR) return false; }
                case BloodRules.FOUND_OP_BOUND -> {
                    bound = profile.getBoundAbility();
                    if (bound == null) return false;
                }
                case BloodRules.FOUND_OP_BUILT_IN -> { if (bound instanceof com.projectsevenhavens.ability.AddonAbility) return false; }
                case BloodRules.FOUND_OP_SINGLE -> { if (MultiAbilityManager.hasMultiAbilityBound(player)) return false; }
                default -> throw new IllegalStateException("Unknown Blood punch gate");
            }
        }
		double earthRange = bound instanceof EarthAbility ? groundPunchRange(bound, profile) : 0;
		var decision1081 = BloodGate.BlockSource_selectsOnPunch_decision1.observe(bound instanceof WaterAbility);
		if (decision1081.probe == 2) decision1081 = decision1081.observe(waterPunch(player, block, bound, profile));
		boolean water = decision1081.accept();
		var layer = !(earthRange > 0) && !water && bound instanceof EarthBlast ? TempBlock.get(block) : null;
		var shot = layer != null && layer.getAbility().orElse(null) instanceof EarthBlast active ? active : null;
		long plan = BloodRules.found_punch(earthRange, water, shot != null,
				shot != null && shot.getPlayer() == player, shot != null && shot.isProgressing(),
				shot != null && shot.isRemoved(), shot != null && layer.surface().state() == ElementalPart.State.LAUNCHED);
        if (plan == 0) return false;
        for (; plan != 0; plan >>>= 4) {
            boolean allowed = switch ((int) (plan & 15)) {
                case BloodRules.FOUND_OP_ENABLED -> profile.isElementToggled(bound.getElement());
                case BloodRules.FOUND_OP_WEAPON -> profile.canCurrentlyBendWithWeapons();
                case BloodRules.FOUND_OP_SPIRIT -> !com.projectsevenhavens.BendingListener.spiritInputReserved(player, bound.getName());
                case BloodRules.FOUND_OP_PERMITTED -> permitted(player, block);
                case BloodRules.FOUND_OP_SOIL_TARGET -> groundPunch(player, block, bound, earthRange);
                case BloodRules.FOUND_OP_WATER_TARGET -> WaterAbility.isSource(player, block);
                case BloodRules.FOUND_OP_PREVIEW -> profile.canBindPreview(bound);
                case BloodRules.FOUND_OP_IDENTITY -> BendingPlayer.getBendingPlayer(player) == profile;
                case BloodRules.FOUND_OP_UNCHANGED -> profile.getBoundAbility() == bound;
                default -> throw new IllegalStateException("Unknown Blood punch operation");
            };
            if (!allowed) return false;
        }
        return true;
    }

    private static boolean groundPunch(Player player, Block block, CoreAbility bound, double earthRange) {
			Block ground = earthGround(player, block, earthRange);
			boolean push = bound instanceof Push, pull = bound instanceof Pull;
			var decision1082 = BloodGate.BlockSource_groundPunch_decision1.observe(push);
			if (decision1082.probe == 2) decision1082 = decision1082.observe(pull);
			if (decision1082.probe == 3) decision1082 = decision1082.observe("EarthFold".equals(bound.getName()));
			boolean fold = decision1082.accept();
			var decision1083 = BloodGate.BlockSource_groundPunch_decision2.observe(push);
			if (decision1083.probe == 2) decision1083 = decision1083.observe(pull);
			if (decision1083.probe == 3) decision1083 = decision1083.observe(fold);
			if (decision1083.probe == 4) decision1083 = decision1083.observe("Shatter".equals(bound.getName()));
			boolean shatter = decision1083.accept();
			var target = shatter ? TempBlock.get(block) : null;
			int action = BloodRules.select_ground(push, pull, fold, shatter,
					push && CoreAbility.hasAbility(player, Push.class), ground != null,
					fold && ground != null ? ground.getY() : 0, fold && ground != null ? player.getLocation().getBlockY() : 0,
					!push && !pull && !shatter && ground != null && ground.isLiquid(),
					ground != null && ground.equals(block), target != null && target.surface().solidEarth());
			var gate2300 = BloodGate.BlockSource_groundPunch_gate1.observe(action == 0);
			if (gate2300.probe == 2) gate2300 = gate2300.observe(action != 5);
			if (gate2300.probe == 3) gate2300 = gate2300.observe(block.equals(aimed(player, earthRange)));
			if (gate2300.accept()) return false;
			return switch (action) {
				case 1 -> Push.canSelect(player, ground);
				case 2 -> Pull.canSelect(player, ground);
				case 3, 5 -> EarthAbility.isEarthbendable(player, bound.getName(), ground);
				case 4 -> true;
				default -> false;
			};
    }

	private static boolean waterPunch(Player player, Block block, CoreAbility bound, BendingPlayer profile) {
		int mode = switch (bound.getName()) {
			case "PlantControl" -> 1;
			case "IceBridge" -> 2;
			case "Stream", "Whip" -> 3;
			case "WaterManipulation" -> 4;
			case "WaterArms", "HealingWaters", "Surge", "Torrent", "IceSpike", "OctopusForm", "WaterSpout" -> 5;
			default -> 0;
		};
		if (mode == 0) return false;
		var decision1084 = BloodGate.BlockSource_waterPunch_decision1.observe(mode == 3);
		if (decision1084.probe == 2) decision1084 = decision1084.observe(player.isSneaking());
		boolean sneaking = decision1084.accept();
		var decision1085 = BloodGate.BlockSource_waterPunch_decision2.observe(mode != 5);
		if (decision1085.probe == 2) decision1085 = decision1085.observe(mode != 3);
		if (decision1085.probe == 3) decision1085 = decision1085.observe(sneaking);
		if (decision1085.probe == 4) decision1085 = decision1085.observe(profile.isOnCooldown(bound));
		boolean cooling = decision1085.accept();
		var decision1086 = BloodGate.BlockSource_waterPunch_decision3.observe(mode == 1);
		if (decision1086.probe == 2) decision1086 = decision1086.observe(cooling);
		if (decision1086.probe == 3) decision1086 = decision1086.observe(profile.canPlantbend());
		boolean canPlant = decision1086.accept();
		var decision1087 = BloodGate.BlockSource_waterPunch_decision4.observe(canPlant);
		if (decision1087.probe == 2) decision1087 = decision1087.observe(ElementalAbility.isPlantSource(block.getType()));
		boolean plant = decision1087.accept();
		var decision1088 = BloodGate.BlockSource_waterPunch_decision5.observe(mode == 2);
		if (decision1088.probe == 2) decision1088 = decision1088.observe(cooling);
		if (decision1088.probe == 3) decision1088 = decision1088.observe(profile.canIcebend());
		boolean canIce = decision1088.accept();
		var decision1089 = BloodGate.BlockSource_waterPunch_decision6.observe(canIce);
		if (decision1089.probe == 2) decision1089 = decision1089.observe(com.projectsevenhavens.waterbending.util.WaterSourceVolume.reusableIce(block));
		boolean reusable = decision1089.accept();
		boolean active = !cooling && (mode == 4
				? CoreAbility.hasAbility(player, com.projectsevenhavens.waterbending.WaterManipulation.class)
				: (plant || sneaking) && CoreAbility.hasAbility(player, bound.getClass()));
		return BloodRules.source_water(mode, cooling, active, sneaking, canPlant, plant, canIce, reusable);
	}

	private static double groundPunchRange(CoreAbility bound, BendingPlayer profile) {
		if (profile.isOnCooldown(bound)) return 0;
		var config = ConfigManager.getConfig();
		return switch (bound.getName()) {
			case "RaiseEarth", "RaiseEarthWall" -> BloodRules.source_ground(1,
					config.getDouble("Abilities.Earth.RaiseEarth.Column.SelectRange"), profile.isOnCooldown("RaiseEarthPillar"), false);
			case "Collapse", "CollapseWall" -> BloodRules.source_ground(2,
					config.getDouble("Abilities.Earth.Collapse.SelectRange"), profile.isOnCooldown("CollapsePillar"), false);
			case "EarthTunnel" -> BloodRules.source_ground(3, config.getDouble("Abilities.Earth.EarthTunnel.Range"),
					profile.isOnCooldown("EarthTunnel Burst"), false);
			case "LavaFlow" -> BloodRules.source_ground(4, config.getDouble("Abilities.Earth.LavaFlow.ClickRange"), false, false);
			case "Push" -> BloodRules.source_ground(5, config.getDouble("Abilities.Earth.Push.SelectRange", BloodTuning.Read_Earth_Push_SelectRange), false, false);
			case "Pull" -> BloodRules.source_ground(6, config.getDouble("Abilities.Earth.Pull.SelectRange", BloodTuning.Read_Earth_Pull_SelectRange), false, false);
			case "EarthFold" -> BloodRules.source_ground(7, config.getDouble("Abilities.Earth.EarthFold.SelectRange", BloodTuning.Read_Earth_EarthFold_SelectRange),
					false, profile.getPlayer().isSneaking());
			case "Shatter" -> BloodRules.source_ground(8, config.getDouble("Abilities.Earth.Shatter.Range", BloodTuning.Read_Earth_Shatter_Range), false, false);
			default -> 0;
		};
	}

	public static void reserveMiningClick(Player player, Block block) {
		MINING.put(player.getUniqueId(), new Selection(block, CoreAbility.getCurrentTick()));
	}

	public static boolean reservedMiningClick(Player player, Block block) {
		var choice = MINING.get(player.getUniqueId());
		var decision1090 = BloodGate.BlockSource_reservedMiningClick_decision1.observe(choice != null);
		if (decision1090.probe == 2) decision1090 = decision1090.observe(choice.tick() == CoreAbility.getCurrentTick());
		if (decision1090.probe == 3) decision1090 = decision1090.observe(choice.block().equals(block));
		return decision1090.accept();
	}

	public static void slotChanged(Player player, int newSlot) {
		SourceFocus.forget(player);
		playerSources.remove(player);
		MINING.remove(player.getUniqueId());
		DynamicSources.slotChanged(player, newSlot);
	}

	public static void forget(Player player) {
		SourceFocus.forget(player);
		playerSources.remove(player);
		DynamicSources.forget(player);
		MINING.remove(player.getUniqueId());
	}

	public static void clear() {
		SourceFocus.clear();
		playerSources.clear();
		DynamicSources.clear();
		MINING.clear();
	}

	public static boolean loaded(Location at) {
		if (at == null || !at.isWorldLoaded()) return false;
		return loadedInWorld(at, at.getWorld());
	}

	private static boolean loadedInWorld(Location at, World world) {
		return at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.getWorldBorder().isInside(at) && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	/** Stop at the first outline or fluid. A ray never enters a missing chunk, even at a diagonal corner. */
	public static Block aimed(Player player, double range) {
		Location eye = GeneralMethods.getBendingEye(player);
		double limit = BloodRules.select_ray(range, false, 1);
		var gate2301 = BloodGate.BlockSource_aimed_gate1.observe(limit < 0);
		if (gate2301.probe == 2) gate2301 = gate2301.observe(loaded(eye));
		if (gate2301.accept()) return null;
		Vector look = eye.getDirection();
		double reach = loadedReach(eye, look, limit);
		return firstBlock(eye, look, reach, Ray.SELECTION, layer -> movingWater(player, layer));
	}

	// Ignore only the caster's own moving water. Other bends, ordinary rivers and walls still stop aim.
	private static boolean movingWater(Player player, TempBlock layer) {
		var part = layer.surface();
		return BloodRules.found_liquid(part == ElementalPart.LIQUID_GUARD, part == ElementalPart.WATER_SCREEN,
                part == ElementalPart.WATER_SHOT, false)
				&& layer.getAbility().map(cast -> cast.getPlayer() == player).orElse(false);
	}

	// Orbiting guards and pickup streams resolve their own fire contacts. Let their
	// event, permissions and interaction settings decide what happens to the shot.
	private static boolean liquidGuard(TempBlock layer) {
		if (layer == null) return false;
		var surface = layer.surface();
		return BloodRules.found_liquid(surface == ElementalPart.LIQUID_GUARD, surface == ElementalPart.WATER_SCREEN, false, true);
	}

	public static boolean liquidStopsFire(Block cell) {
		var policy = BloodGate.BlockSource_liquidStopsFire;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> cell.isLiquid();
		        case 2 -> liquidGuard(TempBlock.get(cell));
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** Sweep a previously load-checked projectile step, preserving obstacles behind a guard. */
	public static Block fireObstacle(Location origin, Vector unit, double distance) {
		if (origin == null || !origin.isWorldLoaded()) return null;
		return firstBlock(origin, unit, distance, Ray.FIRE, BlockSource::liquidGuard);
	}

	private static Predicate<TempBlock> throughOwnedWater(Player player, Predicate<TempBlock> ignored) {
		return layer -> movingWater(player, layer) || ignored != null && ignored.test(layer);
	}

	/** Clear distance for an aimed, non-physical effect. The ray only visits already loaded chunks. */
	public static double openReach(Location eye, Vector direction, double range) {
		var gate2302 = BloodGate.BlockSource_openReach_gate1.observe(Double.isFinite(range));
		if (gate2302.probe == 2) gate2302 = gate2302.observe(range <= 0);
		if (gate2302.probe == 3) gate2302 = gate2302.observe(loaded(eye));
		if (gate2302.accept()) return 0;
		double limit = BloodRules.select_ray(range, false, direction.lengthSquared());
		if (limit < 0) return 0;
		Vector unit = direction.clone().normalize();
		double reach = loadedReach(eye, unit, limit);
		if (reach == 0) return 0;
		var hit = eye.getWorld().rayTraceBlocks(eye, unit, reach, FluidCollisionMode.NEVER, true);
		return hit == null ? reach : BloodRules.found_clearance(eye.toVector().distance(hit.getHitPosition()));
	}

	private static double loadedReach(Location eye, Vector direction, double range) {
		var world = eye.getWorld();
		double reach = 0;
		Location next = eye.clone();
		int priorX = eye.getBlockX() >> 4, priorZ = eye.getBlockZ() >> 4;
		double[] points = new double[4 * (int) Math.ceil(range * 4)];
		int end = BloodRules.source_ray(eye.getX(), eye.getY(), eye.getZ(),
				direction.getX(), direction.getY(), direction.getZ(), range, points);
		for (int i = 0; i < end; i += 4) {
			next.setX(points[i]);
			next.setY(points[i+1]);
			next.setZ(points[i+2]);
			// Only coordinates change here. Reuse the eye's verified world for every sample.
			if (!loadedInWorld(next, world)) break;
			int x = next.getBlockX() >> 4, z = next.getBlockZ() >> 4;
			if (!world.isChunkLoaded(x, priorZ) || !world.isChunkLoaded(priorX, z)) break;
			reach = points[i+3];
			priorX = x;
			priorZ = z;
		}
		return reach;
	}

	private enum Ray {
		SELECTION(FluidCollisionMode.ALWAYS, false), PROJECTILE(FluidCollisionMode.ALWAYS, false),
		FIRE(FluidCollisionMode.ALWAYS, true), SIGHT(FluidCollisionMode.NEVER, true);

		final FluidCollisionMode fluids;
		final boolean ignorePassable;

		Ray(FluidCollisionMode fluids, boolean ignorePassable) {
			this.fluids = fluids;
			this.ignorePassable = ignorePassable;
		}
	}

	// Continue from the far face of a skipped cell, preserving the next solid shape or fluid.
	private static Block firstBlock(Location eye, Vector unit, double reach, Ray ray, Predicate<TempBlock> ignored) {
        double[] rayData = null;
        Location origin = eye;
        for (double start = 0; start < reach;) {
            double remaining = start == 0 ? reach : rayData[3];
            var hit = eye.getWorld().rayTraceBlocks(origin, unit, remaining, ray.fluids, ray.ignorePassable);
            var gate2303 = BloodGate.BlockSource_firstBlock_gate1.observe(hit == null);
            if (gate2303.probe == 2) gate2303 = gate2303.observe(hit.getHitBlock() == null);
            if (gate2303.accept()) return null;
            Block cell = hit.getHitBlock();
            var decision1091 = BloodGate.BlockSource_firstBlock_decision1.observe(ray == Ray.PROJECTILE);
            if (decision1091.probe == 2) decision1091 = decision1091.observe(groundCover(cell.getType()));
            boolean cover = decision1091.accept();
            var decision1092 = BloodGate.BlockSource_firstBlock_decision2.observe(cover);
            if (decision1092.probe == 2) decision1092 = decision1092.observe(cell.isPassable());
            boolean passable = decision1092.accept();
            int action = BloodRules.found_ray_cell(ray == Ray.PROJECTILE, cover, passable,
                    passable && ElementalAbility.isWater(cell.getBlockData()), ignored != null);
            if (action == 0) return cell;
            if (action == 1) {
                TempBlock layer = TempBlock.get(cell);
                var gate2304 = BloodGate.BlockSource_firstBlock_gate2.observe(layer == null);
                if (gate2304.probe == 2) gate2304 = gate2304.observe(layer.isExposed());
                if (gate2304.probe == 3) gate2304 = gate2304.observe(ignored.test(layer));
                if (gate2304.accept()) return cell;
            }
            if (rayData == null) rayData = new double[4];
            start = BloodRules.found_advance(start, reach, eye.getX(), eye.getY(), eye.getZ(),
                    cell.getX(), cell.getY(), cell.getZ(), unit.getX(), unit.getY(), unit.getZ(), Double.POSITIVE_INFINITY, rayData);
            if (start < 0) return cell;
            if (start < reach) {
                origin = eye.clone();
                origin.setX(rayData[0]);
                origin.setY(rayData[1]);
                origin.setZ(rayData[2]);
            }
        }
        return null;
    }

	/** Block aim with a cast-specific filter. Selection rays always use the unfiltered overload. */
	public static Location projectileBlockAim(Player player, double range, Predicate<TempBlock> ignored) {
		Location eye = GeneralMethods.getBendingEye(player);
		double limit = BloodRules.select_ray(range, false, 1);
		var gate2305 = BloodGate.BlockSource_projectileBlockAim_gate1.observe(limit < 0);
		if (gate2305.probe == 2) gate2305 = gate2305.observe(loaded(eye));
		if (gate2305.accept()) return null;
		return blockAim(eye, eye.getDirection(), limit, throughOwnedWater(player, ignored));
	}

	private static Location blockAim(Location eye, Vector look, double reach, Predicate<TempBlock> ignored) {
		double distance = loadedReach(eye, look, reach);
		Block block = firstBlock(eye, look, distance, Ray.PROJECTILE, ignored);
		return aimPoint(block == null ? eye.clone() : block.getLocation(), block != null, look, distance, 0);
    }

    private static Location aimPoint(Location base, boolean hit, Vector look, double reach, double height) {
        double[] delta = new double[3];
        if (!BloodRules.found_aim(hit, look == null, look == null ? 0 : look.getX(),
                look == null ? height : look.getY(), look == null ? 0 : look.getZ(), reach, delta)) {
            throw new IllegalStateException("Invalid Blood aim buffer");
        }
        return base.add(delta[0], delta[1], delta[2]);
	}

	/** WaterManipulation and direct EarthBlast advance by at most one block per frame. */
	public static boolean projectileFrame(long tick, long previous, long intervalMillis) {
		return BloodRules.select_frame(tick, previous, intervalMillis);
	}

	/** Aim from the caster's eyes, even when the stream or shard originates off axis. */
	public static Location projectileAim(Player player, double range, double height,
			Predicate<LivingEntity> eligible) {
		return projectileAim(player, range, height, eligible, null);
	}

	public static Location projectileAim(Player player, double range, double height,
			Predicate<LivingEntity> eligible, Predicate<TempBlock> ignored) {
		final Location eye = GeneralMethods.getBendingEye(player);
		final double reach = BloodRules.select_ray(range, false, 1);
		var gate2306 = BloodGate.BlockSource_projectileAim_gate1.observe(reach < 0);
		if (gate2306.probe == 2) gate2306 = gate2306.observe(loaded(eye));
		if (gate2306.accept()) return null;
		final Vector look = eye.getDirection();
		final var world = eye.getWorld();
		final var hit = world.rayTraceEntities(eye, look, reach, .15,
				entity -> entity instanceof LivingEntity living && eligible.test(living));
		if (!eye.isWorldLoaded() || player.getWorld() != world) return null;
		if (hit != null && hit.getHitEntity() instanceof LivingEntity living) {
			final double distance = hit.getHitPosition().distance(eye.toVector());
			if (clearAim(eye, look, distance, ignored)) return aimPoint(living.getLocation(), false, null, height, living.getHeight());
		}
		return blockAim(eye, look, reach, throughOwnedWater(player, ignored));
	}

	public static boolean clearAim(Location eye, Vector look, double distance, Predicate<TempBlock> ignored) {
        double squared = distance == 0 ? 1 : look.lengthSquared();
        var decision1093 = BloodGate.BlockSource_clearAim_decision1.observe(BloodRules.select_ray(distance, true, squared) < 0);
        if (decision1093.probe == 2) decision1093 = decision1093.observe(loaded(eye));
        if (decision1093.accept()) return false;
        // Bukkit normalizes its ray. Sweep the same segment through the loaded chunks.
        Vector unit = Math.abs(squared - 1) <= 1e-12 ? look : look.clone().normalize();
        return switch (BloodRules.found_sight(distance, loadedReach(eye, unit, distance))) {
            case 1 -> true;
            case 2 -> firstBlock(eye, unit, distance, Ray.SIGHT, ignored) == null;
            default -> false;
        };
	}

	public static Block earthTarget(Player player, double range) {
		return earthGround(player, aimed(player, range), range);
	}

	/** Soft, non-crop ground cover shared by earth targeting and temporary walkways. */
	public static boolean groundCover(Material type) {
		var policy = BloodGate.BlockSource_groundCover;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> type == Material.SHORT_GRASS;
		        case 2 -> type == Material.TALL_GRASS;
		        case 3 -> type == Material.FERN;
		        case 4 -> type == Material.LARGE_FERN;
		        case 5 -> type == Material.DEAD_BUSH;
		        case 6 -> org.bukkit.Tag.FLOWERS.isTagged(type);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** Resolve the first outline vertically. Never trace through an obstruction or turn crops into open air. */
	public static Block earthGround(Player player, Block hit, double range) {
		if (hit == null || hit.getWorld() != player.getWorld() || !loaded(hit.getLocation())) return null;
		Material type = hit.getType();
        long plan = BloodRules.found_ground(range, type == Material.SNOW, type != Material.SNOW && groundCover(type));
        Block root = hit;
        Block ground = null;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.FOUND_OP_SIDE -> { return snowAboveAllowed(player, hit) ? hit : null; }
                case BloodRules.FOUND_OP_COVER -> { if (!clearCover(player, hit)) return null; }
                case BloodRules.FOUND_OP_SAME_TYPE -> { if (hit.getType() != type) return null; }
                case BloodRules.FOUND_OP_PAIR -> {
                    if (hit.getBlockData() instanceof Bisected half) {
                        boolean top = half.getHalf() == Bisected.Half.TOP;
                        Block other = hit.getRelative(top ? BlockFace.DOWN : BlockFace.UP);
                        if (!clearCover(player, other) || other.getType() != type
                                || !(other.getBlockData() instanceof Bisected pair) || pair.getHalf() == half.getHalf()) return null;
                        if (top) root = other;
                    }
                }
                case BloodRules.FOUND_OP_DOWN -> {
                    if (root.getY() <= root.getWorld().getMinHeight()) return null;
                    ground = root.getRelative(BlockFace.DOWN);
                }
                case BloodRules.FOUND_OP_POSITION -> { if (!permittedEarthPosition(player, ground, range)) return null; }
                case BloodRules.FOUND_OP_SOIL_CHECK -> { if (!usableSoil(ground, true)) return null; }
                default -> throw new IllegalStateException("Unknown Blood ground probe");
            }
        }
        return ground;
    }

	/** Side hits and recalled ground must respect a protected or borrowed layer at the top as well. */
	private static boolean snowAboveAllowed(Player player, Block ground) {
		if (!loaded(ground.getLocation())) return false;
		if (ground.getY() + 1 >= ground.getWorld().getMaxHeight()) return true;
		Block cover = ground.getRelative(BlockFace.UP);
		var decision1094 = BloodGate.BlockSource_snowAboveAllowed_decision1.observe(cover.getType() != Material.SNOW);
		if (decision1094.probe == 2) decision1094 = decision1094.observe(clearCover(player, cover));
		if (decision1094.probe == 3) decision1094 = decision1094.observe(cover.getType() == Material.SNOW);
		if (decision1094.probe == 4) decision1094 = decision1094.observe(usableSoil(ground, false));
		return decision1094.accept();
	}

	private static boolean usableSoil(Block ground, boolean direct) {
		boolean settled = com.projectsevenhavens.earthbending.EarthLayers.settledSource(ground);
		return BloodRules.select_soil(direct, ground.isLiquid(), ElementalAbility.isWater(ground.getBlockData()),
				settled, !settled && TempBlock.hasRecoveryRecord(ground), !settled && TempBlock.isTempBlock(ground),
				direct && !settled && TempBlock.owns(ground));
	}

	private static boolean clearCover(Player player, Block block) {
		if (!permitted(player, block)) return false;
		return BloodRules.moving_cover(block.isPassable(), block.getType() == Material.SNOW, block.isLiquid(),
				ElementalAbility.isWater(block.getBlockData()), TempBlock.isTempBlock(block),
				TempBlock.owns(block), TempBlock.hasRecoveryRecord(block));
	}

	public static boolean permitted(Player player, Block block) {
		var profile = BendingPlayer.getBendingPlayer(player);
		var decision1095 = BloodGate.BlockSource_permitted_decision1.observe(profile != null);
		if (decision1095.probe == 2) decision1095 = decision1095.observe(profile.getPlayer() == player);
		if (decision1095.probe == 3) decision1095 = decision1095.observe(block != null);
		if (decision1095.probe == 4) decision1095 = decision1095.observe(block.getWorld() == player.getWorld());
		if (decision1095.probe == 5) decision1095 = decision1095.observe(loaded(block.getLocation()));
		if (decision1095.probe != 6) return decision1095.accept();
		// Protection hooks run synchronously and may move the caster or change the bind.
		CoreAbility bound = profile.getBoundAbility();
		decision1095 = decision1095.observe(RegionProtection.isRegionProtected(player, block.getLocation(), bound));
		return decision1095.accept() && block.getWorld() == player.getWorld()
				&& profile == BendingPlayer.getBendingPlayer(player) && profile.getBoundAbility() == bound
				&& loaded(block.getLocation());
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

		var gate2307 = BloodGate.BlockSource_update_gate1.observe(coreAbil instanceof WaterAbility);
		if (gate2307.probe == 2) gate2307 = gate2307.observe(coreAbil instanceof EarthAbility);
		if (gate2307.accept()) return;
		// A new gesture replaces only that gesture. A punch can still use a deliberate
		// sneak mark on this bind, but a missed first mark cannot revive an earlier one.
		var marks = playerSources.get(player);
		if (marks != null) for (var gestures : marks.values()) gestures.remove(clickType);
		Block block = aimed(player, MAX_RANGE);
		var effectGate438 = BloodGate.BlockSource_update_effect1.observe(coreAbil instanceof EarthAbility);
		if (effectGate438.probe == 2) effectGate438 = effectGate438.observe(block != null);
		if (effectGate438.accept()) block = earthGround(player, block, MAX_RANGE);
		if (!permitted(player, block)) return;
		var gate2308 = BloodGate.BlockSource_update_gate2.observe(coreAbil instanceof WaterAbility);
		if (gate2308.probe == 2) gate2308 = gate2308.observe(WaterAbility.isSource(player, block));
		if (gate2308.accept()) {
			int family = BloodRules.moving_mark(ElementalAbility.isPlantSource(block.getType()), snow(block),
					ElementalAbility.isIce(block), ElementalAbility.isMud(block));
			putSource(player, block, BlockSourceType.values()[family], clickType);
		} else if (coreAbil instanceof EarthAbility) {
			boolean lava = EarthAbility.isLavabendable(player, block);
			var decision1096 = BloodGate.BlockSource_update_decision1.observe(lava);
			if (decision1096.probe == 2) decision1096 = decision1096.observe(EarthAbility.isEarthbendable(player, coreAbil.getName(), block));
			boolean earth = decision1096.accept();
            long plan = BloodRules.found_mark(lava, earth, earth && ElementalAbility.isMetal(block));
            for (; plan != 0; plan >>>= 4) {
                putSource(player, block, BlockSourceType.values()[(int) (plan & 15) - 1], clickType);
            }
		}
	}

	private static boolean snow(Block block) {
		var policy = BloodGate.BlockSource_snow;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> WaterAbility.isSnow(block);
		        case 2 -> block.getType() == Material.POWDER_SNOW_CAULDRON;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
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
		var selection = playerSources.get(player).get(sourceType).get(clickType);
		return selection != null && selection.current(player) ? selection : null;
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
		if (!isStillAValidSource(blockInfo, range, clickType)) return null;
		// A hook may have cleared or replaced this gesture during validation.
		return blockInfo.getSourceType() == sourceType && blockInfo.getClickType() == clickType
				&& getBlockSourceInformation(player, sourceType, clickType) == blockInfo ? blockInfo : null;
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
        if (info == null) return null;
        long plan = BloodRules.found_layers(sourceType == BlockSourceType.EARTH, false, TempBlock.isTempBlock(info.getBlock()));
        return plan == 0 || permittedLayer(plan, info::getBlock) ? info.getBlock() : null;
    }

    private static boolean permittedLayer(long plan, java.util.function.Supplier<Block> cell) {
        for (; plan != 0; plan >>>= 4) {
            boolean accepted = switch ((int) (plan & 15)) {
                case BloodRules.FOUND_OP_WATER_LAYER -> WaterAbility.isBendableWaterTempBlock(cell.get());
                case BloodRules.FOUND_OP_EARTH_LAYER -> EarthAbility.isBendableEarthTempBlock(cell.get());
                case BloodRules.FOUND_OP_SETTLED -> com.projectsevenhavens.earthbending.EarthLayers.settledSource(cell.get());
                case BloodRules.FOUND_OP_UNRECOVERED -> !TempBlock.hasRecoveryRecord(cell.get());
                default -> throw new IllegalStateException("Unknown Blood temporary layer rule");
            };
            if (accepted) return true;
        }
        return false;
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
		var gate2309 = BloodGate.BlockSource_getWaterSourceBlock_gate1.observe(Double.isFinite(range));
		if (gate2309.probe == 2) gate2309 = gate2309.observe(range <= 0);
		if (gate2309.accept()) return null;
		Block aimed = WaterAbility.getWaterSourceBlock(player, range, allowPlant);
		var effectGate439 = BloodGate.BlockSource_getWaterSourceBlock_effect1.observe(aimed != null);
		if (effectGate439.probe == 2) effectGate439 = effectGate439.observe(allowedFamily(aimed, allowWater, allowIce, allowPlant, allowSnow));
		if (effectGate439.accept()) aimed = null;
		boolean dynamic = ConfigManager.getConfig().getBoolean("Properties.Water.DynamicSourcing");
		double squared = dynamic && allowWaterBottles && aimed != null
				? aimed.getLocation().add(.5, .5, .5).distanceSquared(player.getEyeLocation()) : 0;
		int selection = BloodRules.select_recall(dynamic, false, aimed != null, allowWaterBottles, squared);
		if (selection == 0) return aimed;
		Block remembered = rememberedWater(player, range, allowWater, allowIce, allowPlant, allowSnow, clickType, selection);
		return remembered == null ? aimed : remembered;
	}

	/** Moves with a RECENT gesture can use either hand input. Fixed-gesture moves must not mix them. */
	public static Block recentWater(Player player, double range, boolean plants) {
		var gate2310 = BloodGate.BlockSource_recentWater_gate1.observe(Double.isFinite(range));
		if (gate2310.probe == 2) gate2310 = gate2310.observe(range <= 0);
		if (gate2310.accept()) return null;
		Block aimed = WaterAbility.getWaterSourceBlock(player, range, plants);
		var decision1097 = BloodGate.BlockSource_recentWater_decision1.observe(aimed == null);
		if (decision1097.probe == 2) decision1097 = decision1097.observe(ConfigManager.getConfig().getBoolean("Properties.Water.DynamicSourcing"));
		boolean dynamic = decision1097.accept();
		int selection = BloodRules.select_recall(dynamic, true, aimed != null, false, 0);
		if (selection == 0) return aimed;
		return rememberedWater(player, range, true, true, plants, true, null, selection);
	}

	private static Block rememberedWater(Player player, double range, boolean water, boolean ice, boolean plants,
			boolean allowSnow, ClickType bound, int selection) {
		BlockSourceInformation selected = null;
		var families = playerSources.get(player);
		if (families == null) return null;
        BlockSourceType[] types = BlockSourceType.values();
        for (long order = BloodRules.found_water_order(); order != 0; order >>>= 4) {
            BlockSourceType family = types[(int) (order & 15) - 1];
			if (!families.containsKey(family)) continue;
			for (int plan = selection; plan != 0; plan >>>= 2) {
				ClickType gesture = switch (plan & 3) {
					case BloodRules.SELECT_OP_BOUND_GESTURE -> bound;
					case BloodRules.SELECT_OP_SNEAK_GESTURE -> ClickType.SHIFT_DOWN;
					case BloodRules.SELECT_OP_PUNCH_GESTURE -> ClickType.LEFT_CLICK;
					default -> throw new IllegalStateException("Unknown source input");
				};
				var choice = getValidBlockSourceInformation(player, range, family, gesture);
				var gate2311 = BloodGate.BlockSource_rememberedWater_gate1.observe(choice == null);
				if (gate2311.probe == 2) gate2311 = gate2311.observe(allowedFamily(choice.getBlock(), water, ice, plants, allowSnow));
				if (gate2311.probe == 3) gate2311 = gate2311.observe(WaterAbility.isSource(player, choice.getBlock()));
				if (gate2311.accept()) continue;
				var effectGate440 = BloodGate.BlockSource_rememberedWater_effect1.observe(selected == null);
				if (effectGate440.probe == 2) effectGate440 = effectGate440.observe(choice.moreRecentThan(selected));
				if (effectGate440.accept()) selected = choice;
			}
		}
		if (selected == null || getBlockSourceInformation(player, selected.getSourceType(), selected.getClickType()) != selected) return null;
		return selected.getBlock();
	}

	private static boolean allowedFamily(Block block, boolean water, boolean ice, boolean plant, boolean allowSnow) {
		return BloodRules.moving_allowed(snow(block), ElementalAbility.isIce(block),
				ElementalAbility.isPlantSource(block.getType()), water, ice, plant, allowSnow);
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
        long plan = BloodRules.found_earth(range, ConfigManager.getConfig().getBoolean("Properties.Earth.DynamicSourcing"), allowNearbySubstitute);
        Block source = null;
        BlockSourceInformation info = null;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.FOUND_OP_EARTH_BINDING -> {
                    BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
                    var gate2312 = BloodGate.BlockSource_getEarthSourceBlock_gate1.observe(profile == null);
                    if (gate2312.probe == 2) gate2312 = gate2312.observe(profile.getBoundAbility() instanceof EarthAbility);
                    if (gate2312.accept()) return null;
                }
                case BloodRules.FOUND_OP_AIM -> source = earthTarget(player, range);
                case BloodRules.FOUND_OP_VALIDATE -> { if (!validEarthSource(player, source, range)) return null; }
                case BloodRules.FOUND_OP_RECALL -> {
                    source = getSourceBlock(player, range, BlockSourceType.EARTH, clickType);
                    if (source != null) return source;
                }
                case BloodRules.FOUND_OP_PRIOR -> {
                    info = getBlockSourceInformation(player, BlockSourceType.EARTH, clickType);
                    if (info == null) return null;
                }
                case BloodRules.FOUND_OP_REVERT -> { if (!EarthAbility.isEarthRevertOn()) return null; }
                case BloodRules.FOUND_OP_POSITION -> { if (!permittedEarthPosition(player, info.getBlock(), range)) return null; }
                case BloodRules.FOUND_OP_SNOW_CAP -> { if (!snowAboveAllowed(player, info.getBlock())) return null; }
                case BloodRules.FOUND_OP_NEARBY -> {
                    return DynamicSources.nearEarth(player, info.getBlock(), range, cell -> validEarthSource(player, cell, range));
                }
                default -> throw new IllegalStateException("Unknown Blood earth source request");
            }
        }
        return source;
    }

    private static boolean validEarthSource(Player player, Block cell, double range) {
        for (long plan = BloodRules.found_earth_checks(); plan != 0; plan >>>= 4) {
            boolean accepted = switch ((int) (plan & 15)) {
                case BloodRules.FOUND_OP_POSITION -> permittedEarthPosition(player, cell, range);
                case BloodRules.FOUND_OP_SNOW_CAP -> snowAboveAllowed(player, cell);
                case BloodRules.FOUND_OP_NOT_LAVA -> !EarthAbility.isLavabendable(player, cell);
                case BloodRules.FOUND_OP_BENDABLE -> EarthAbility.isEarthbendable(player, cell);
                case BloodRules.FOUND_OP_LAYER ->
                        permittedLayer(BloodRules.found_layers(true, true, TempBlock.isTempBlock(cell)), () -> cell);
                default -> throw new IllegalStateException("Unknown Blood earth validity rule");
            };
            if (!accepted) return false;
        }
        return true;
    }

	private static boolean permittedEarthPosition(Player player, Block block, double range) {
		var decision1098 = BloodGate.BlockSource_permittedEarthPosition_decision1.observe(permitted(player, block));
		if (decision1098.probe == 2) decision1098 = decision1098.observe(block.getWorld() == player.getWorld());
		if (decision1098.probe == 3) decision1098 = decision1098.observe(loaded(block.getLocation()));
		if (decision1098.probe == 4) decision1098 = decision1098.observe(BloodRules.found_within(player.getEyeLocation().distanceSquared(block.getLocation().add(.5, .5, .5)), range, true));
		return decision1098.accept();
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
		var gate2313 = BloodGate.BlockSource_isStillAValidSource_gate1.observe(info == null);
		if (gate2313.probe == 2) gate2313 = gate2313.observe(info.getBlock() == null);
		if (gate2313.accept()) {
			return false;
		} else if (info.getClickType() != clickType) {
			return false;
		} else if (!info.getPlayer().getWorld().equals(info.getBlock().getWorld())) {
			return false;
		}
		Block block = info.getBlock();
		Player player = info.getPlayer();
		var liveBranch659 = BloodGate.BlockSource_isStillAValidSource_branch1.observe(Double.isFinite(range));
		if (liveBranch659.probe == 2) liveBranch659 = liveBranch659.observe(range < 0);
		if (liveBranch659.probe == 3) liveBranch659 = liveBranch659.observe(permitted(player, block));
		if (liveBranch659.probe == 4) liveBranch659 = liveBranch659.observe(BloodRules.found_within(player.getEyeLocation().distanceSquared(block.getLocation().add(.5, .5, .5)), range, false));
		if (liveBranch659.accept() || info.getBlock() != block || info.getPlayer() != player) return false;
		BlockSourceType kind = info.getSourceType();
		if (kind == null) return true;
        for (long plan = BloodRules.found_family(kind.ordinal()); plan != 0; plan >>>= 4) {
            boolean accepted = switch ((int) (plan & 15)) {
                case BloodRules.FOUND_OP_WATER -> WaterAbility.isSource(player, block);
                case BloodRules.FOUND_OP_PLANT -> ElementalAbility.isPlantSource(block.getType());
                case BloodRules.FOUND_OP_NO_PLANT -> !ElementalAbility.isPlantSource(block.getType());
                case BloodRules.FOUND_OP_UNFROZEN -> !ElementalAbility.isIce(block);
                case BloodRules.FOUND_OP_UNCOVERED -> !snow(block);
                case BloodRules.FOUND_OP_UNMIXED -> !ElementalAbility.isMud(block);
                case BloodRules.FOUND_OP_SNOW -> snow(block);
                case BloodRules.FOUND_OP_MUD -> ElementalAbility.isMud(block);
                case BloodRules.FOUND_OP_ICE_ACCESS -> WaterAbility.isIcebendable(player, block.getType(), false);
                case BloodRules.FOUND_OP_EARTH -> validEarthSource(player, block, range);
                case BloodRules.FOUND_OP_METAL -> ElementalAbility.isMetal(block);
                case BloodRules.FOUND_OP_EARTH_ACCESS -> EarthAbility.isEarthbendable(player, block);
                case BloodRules.FOUND_OP_LAVA -> ElementalAbility.isLava(block);
                case BloodRules.FOUND_OP_LAVA_ACCESS -> EarthAbility.isLavabendable(player, block);
                default -> throw new IllegalStateException("Unknown Blood source family check");
            };
            if (!accepted) return false;
        }
        return info.getBlock() == block && block.getWorld() == player.getWorld() && loaded(block.getLocation());
	}
}
