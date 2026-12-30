package com.projectsevenhavens.util;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.configuration.ConfigManager;

/**
 * An actual draw, not a punch ray aimed at an opponent, authorizes a follow-up.
 * Keep just the last successful source for this ability and slot. The next cast
 * must still select, validate, pay for and restore its own piece of terrain.
 */
public final class DynamicSources {
    private DynamicSources() {}

    private record Draw(UUID world, int slot, String ability, String binding, List<String> recipe,
                        int x, int y, int z, boolean earth) {}
    private static final Map<UUID, Draw> DRAWS = new HashMap<>();
    // Clearing marks during shutdown must not initialize a new native search.
    private static final class Table {
        static final int[] PLAYER_OFFSETS, PATCH_OFFSETS, WALL_OFFSETS;
        static {
            int[] table = new int[13 * 13 * 7 * 4];
            int end = BloodRules.moving_offsets(table);
            PLAYER_OFFSETS = pack(table, end, 0);
            PATCH_OFFSETS = pack(table, end, 1);
            WALL_OFFSETS = pack(table, end, 2);
        }

        private static int[] pack(int[] table, int end, int region) {
            int[] xyz = new int[end / 4 * 3];
            int used = BloodRules.source_offsets(table, end, region, xyz);
            return java.util.Arrays.copyOf(xyz, used);
        }
    }
    private static final int[] ORIGIN = {0, 0, 0};

    private static boolean enabled(boolean earth) {
        return ConfigManager.getConfig().getBoolean(earth ? "Properties.Earth.DynamicSourcing" : "Properties.Water.DynamicSourcing", true);
    }

    public static void forget(Player player) { DRAWS.remove(player.getUniqueId()); }
    static void clear() { DRAWS.clear(); }

    static void slotChanged(Player player, int newSlot) {
        Draw draw = DRAWS.get(player.getUniqueId());
        if (draw == null) return;
        // A combo must traverse its own recipe again. No individual step inherits the draw.
        var profile = BendingPlayer.getBendingPlayer(player);
        String next = profile == null ? null : profile.getAbilities().get(newSlot + 1);
        if (!BloodRules.source_retain(true, draw.slot, newSlot, next != null && next.equals(draw.binding),
                next != null && draw.recipe.contains(next), true, true)) forget(player);
    }

    public static void remember(CoreAbility cast, Block block, Material original) {
        if (!cast.isRemoved()) recordDraw(cast, block, original);
    }

    /** WaterArms restores its original slot only when the temporary hotbar closes. */
    public static void restoredDraw(WaterAbility cast, int slot, Block block, Material original) {
        if (drawGate(cast, slot, true)) recordDraw(cast, block, original);
    }

    private static boolean drawGate(CoreAbility cast, int slot, boolean restoring) {
        Player player = cast.getPlayer();
        for (long plan = BloodRules.found_draw_gate(restoring); plan != 0; plan >>>= 4) {
            boolean allowed = switch ((int) (plan & 15)) {
                case BloodRules.FOUND_OP_ONLINE -> player.isOnline();
                case BloodRules.FOUND_OP_LIVING -> !player.isDead();
                case BloodRules.FOUND_OP_SAME_SLOT -> slot == player.getInventory().getHeldItemSlot();
                case BloodRules.FOUND_OP_SAME_BIND -> cast.getName().equalsIgnoreCase(cast.getBendingPlayer().getBoundAbilityName());
                case BloodRules.FOUND_OP_PROFILE -> cast.getBendingPlayer() == BendingPlayer.getBendingPlayer(player);
                case BloodRules.FOUND_OP_ARMED_AGAIN -> armed(player, cast.getName());
                case BloodRules.FOUND_OP_WEAPONS -> cast.getBendingPlayer().canCurrentlyBendWithWeapons();
                default -> throw new IllegalStateException("Unknown Blood draw gate");
            };
            if (!allowed) return false;
        }
        return true;
    }

    private static void recordDraw(CoreAbility cast, Block block, Material original) {
        Player player = cast.getPlayer();
        boolean earth = cast instanceof EarthAbility;
        boolean sameWorld = player.getWorld() == block.getWorld();
        var decision1103 = BloodGate.DynamicSources_recordDraw_decision1.observe(sameWorld);
        if (decision1103.probe == 2) decision1103 = decision1103.observe(enabled(earth));
        boolean enabled = decision1103.accept();
        var profile = enabled ? cast.getBendingPlayer() : null;
        var decision1104 = BloodGate.DynamicSources_recordDraw_decision2.observe(profile != null);
        if (decision1104.probe == 2) decision1104 = decision1104.observe(profile == BendingPlayer.getBendingPlayer(player));
        boolean owner = decision1104.accept();
        String binding = owner ? profile.getBoundAbilityName() : null;
        var decision1105 = BloodGate.DynamicSources_recordDraw_decision3.observe(owner);
        if (decision1105.probe == 2) decision1105 = decision1105.observe(cast.getName().equalsIgnoreCase(binding));
        boolean matches = decision1105.accept();
        var steps = owner && !matches && cast instanceof ComboAbility combo ? combo.getCombination() : null;
        int action = BloodRules.select_record(sameWorld, enabled, owner, matches, cast instanceof ComboAbility,
                steps != null && !steps.isEmpty() && steps.getLast().getAbilityName().equals(binding));
        if (action == 0) return;
        List<String> recipe = action == 2 ? steps.stream().map(step -> step.getAbilityName()).distinct().toList() : List.of();
        DRAWS.put(player.getUniqueId(), new Draw(block.getWorld().getUID(), player.getInventory().getHeldItemSlot(),
                cast.getName(), binding, recipe, block.getX(), block.getY(), block.getZ(), earth));
    }

    public static boolean armed(Player player, String name) {
        Draw draw = DRAWS.get(player.getUniqueId());
        var gate2323 = BloodGate.DynamicSources_armed_gate1.observe(draw == null);
        if (gate2323.probe == 2) gate2323 = gate2323.observe(draw.ability.equals(name));
        if (gate2323.accept()) return false;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        if (!BloodRules.source_retain(false, draw.slot, player.getInventory().getHeldItemSlot(),
                profile != null && draw.binding.equalsIgnoreCase(profile.getBoundAbilityName()), false,
                player.getWorld().getUID().equals(draw.world), enabled(draw.earth))) {
            forget(player);
            return false;
        }
        return true;
    }

    /**
     * Only an automatic mark made by sneaking into air can buffer an early punch.
     * Keep the request on that mark, so cancellation, re-selection or a slot change
     * drops it. Wait for the cooldown entry to retire before testing canBend again.
     */
    public static final class FollowUp {
        private final long[] deadline = {-1};

        public boolean press(CoreAbility cast) {
            boolean cooling = cast.getBendingPlayer().getCooldowns().containsKey(cast.getName());
            return BloodRules.moving_followup(true, CoreAbility.getCurrentTick(), cooling, deadline);
        }

        public boolean due(CoreAbility cast) {
            long tick = CoreAbility.getCurrentTick();
            var decision1106 = BloodGate.DynamicSources_due_decision1.observe(deadline[0] >= tick);
            if (decision1106.probe == 2) decision1106 = decision1106.observe(cast.getBendingPlayer().getCooldowns().containsKey(cast.getName()));
            boolean cooling = decision1106.accept();
            return BloodRules.moving_followup(false, tick, cooling, deadline);
        }

        public boolean valid(CoreAbility cast) {
            return drawGate(cast, 0, false);
        }
    }

    public static boolean lastSource(Player player, Block block) {
        Draw draw = DRAWS.get(player.getUniqueId());
        var decision1107 = BloodGate.DynamicSources_lastSource_decision1.observe(draw != null);
        if (decision1107.probe == 2) decision1107 = decision1107.observe(draw.x == block.getX());
        if (decision1107.probe == 3) decision1107 = decision1107.observe(draw.y == block.getY());
        if (decision1107.probe == 4) decision1107 = decision1107.observe(draw.z == block.getZ());
        if (decision1107.probe == 5) decision1107 = decision1107.observe(draw.world.equals(block.getWorld().getUID()));
        return decision1107.accept();
    }

    public static Block next(CoreAbility cast, double range, Predicate<Block> eligible) {
        return next(cast, range, 96, eligible);
    }

    private static long probe(Material type, boolean earth, int previous, int[] attempts) {
        return BloodRules.found_probe(earth, earth && ElementalAbility.isEarth(type),
                earth && ElementalAbility.isLava(type), earth && ElementalAbility.isMetal(type),
                earth && ElementalAbility.isSand(type), ElementalAbility.isMud(type),
                !earth && ElementalAbility.isIce(type),
                !earth && (ElementalAbility.isSnow(type) || type == Material.POWDER_SNOW_CAULDRON),
                !earth && ElementalAbility.isPlantSource(type), type == Material.WATER || type == Material.BUBBLE_COLUMN,
                previous, attempts);
    }

    /** Keep nearest-first order. A crowded patch cannot use up every other family's attempts. */
    public static Block next(CoreAbility cast, double range, int budget, Predicate<Block> eligible) {
        Player player = cast.getPlayer();
        long search = BloodRules.found_search(range, budget);
        var gate2324 = BloodGate.DynamicSources_next_gate1.observe(search == 0);
        if (gate2324.probe == 2) gate2324 = gate2324.observe(armed(player, cast.getName()));
        if (gate2324.accept()) return null;
        Draw draw = DRAWS.get(player.getUniqueId());
        // Related modes such as Surge's wave and wall share a bind, each with its own intake checks.
        if (draw.earth != (cast instanceof EarthAbility)) return null;
        boolean earth = cast instanceof EarthAbility;
        Location eye = GeneralMethods.getBendingEye(player);
        var world = player.getWorld();
        if (!BlockSource.loaded(eye)) return null;
        var feet = player.getLocation();
        var forward = eye.getDirection().setY(0);
        int[] attempts = new int[11];
        attempts[10] = budget;
        int previous = -1;
        // Aim is independent of the intake. Try another nearby cell before
        // reusing the last one, even if the original river is still available.
        for (; search != 0; search >>>= 4) {
            int area = (int) (search & 15);
            boolean original = area == BloodRules.FOUND_OP_ORIGINAL;
            boolean local = area == BloodRules.FOUND_OP_FEET;
            int x = local ? feet.getBlockX() : draw.x, y = local ? feet.getBlockY() : draw.y, z = local ? feet.getBlockZ() : draw.z;
            int[] offsets = original ? ORIGIN : local ? Table.PLAYER_OFFSETS : Table.PATCH_OFFSETS;
            for (int i : BloodGeometry.sources(offsets, x, y, z, feet, eye, forward, range, earth, area == BloodRules.FOUND_OP_PATCH)) {
                int p = i * 3;
                var gate2325 = BloodGate.DynamicSources_next_gate2.observe(cast.isRemoved());
                if (gate2325.probe == 2) gate2325 = gate2325.observe(player.getWorld() != world);
                if (gate2325.probe == 3) gate2325 = gate2325.observe(DRAWS.get(player.getUniqueId()) != draw);
                if (gate2325.accept()) return null;
                int bx = x + offsets[p], by = y + offsets[p+1], bz = z + offsets[p+2];
                var gate2326 = BloodGate.DynamicSources_next_gate3.observe(original);
                if (gate2326.probe == 2) gate2326 = gate2326.observe(bx == draw.x);
                if (gate2326.probe == 3) gate2326 = gate2326.observe(by == draw.y);
                if (gate2326.probe == 4) gate2326 = gate2326.observe(bz == draw.z);
                if (gate2326.probe == 5) gate2326 = gate2326.observe(by < world.getMinHeight());
                if (gate2326.probe == 6) gate2326 = gate2326.observe(by >= world.getMaxHeight());
                if (gate2326.probe == 7) gate2326 = gate2326.observe(!world.isChunkLoaded(bx >> 4, bz >> 4));
                if (gate2326.accept()) continue;
                Block candidate = world.getBlockAt(bx, by, bz);
                Material type = candidate.getType();
                if (type.isAir()) continue;
                // The new cell must pass this move's rules, regardless of what the previous shot used.
                long plan = probe(type, earth, previous, attempts);
                previous = -1;
                if (plan == 0) continue;
                int result = inspect(plan >>> 4, player, eye, candidate, range, eligible, cast, draw);
                if (result == 2) return candidate;
                if (result == 1) previous = (int) (plan & 15) - 1;
            }
        }
        return null;
    }

    // 0 skipped before eligibility, 1 charged and rejected, 2 accepted.
    private static int inspect(long plan, Player player, Location eye, Block cell, double range,
                               Predicate<Block> eligible, CoreAbility cast, Draw draw) {
        int cost = 0;
        for (; plan != 0; plan >>>= 4) {
            boolean allowed = switch ((int) (plan & 15)) {
                case BloodRules.FOUND_OP_EARTH_TYPE -> EarthAbility.isEarthbendable(cell.getType(), true, true, false);
                case BloodRules.FOUND_OP_WATER_SOURCE -> WaterAbility.isSource(player, cell);
                case BloodRules.FOUND_OP_VISIBLE_FACE -> visible(eye, cell, range);
                case BloodRules.FOUND_OP_EXPOSED_GROUND -> availableEarth(eye, cell, range);
                case BloodRules.FOUND_OP_PROTECTION -> BlockSource.permitted(player, cell);
                case BloodRules.FOUND_OP_ELIGIBILITY -> {
                    cost = 1;
                    yield eligible.test(cell);
                }
                case BloodRules.FOUND_OP_ALIVE -> !cast.isRemoved();
                case BloodRules.FOUND_OP_DRAW -> DRAWS.get(player.getUniqueId()) == draw;
                case BloodRules.FOUND_OP_ARMED -> armed(player, cast.getName());
                default -> throw new IllegalStateException("Unknown Blood source probe");
            };
            if (!allowed) return cost;
        }
        return 2;
    }

    private static boolean availableEarth(Location eye, Block cell, double range) {
        return visibleEarth(eye, cell, range) && cell.getWorld().getNearbyEntities(
                BoundingBox.of(cell).expand(0,.1,0), entity -> entity instanceof LivingEntity).isEmpty();
    }

    /** A recorded wall gesture can outlast the stone it pointed at. Check each
     * candidate in the original three-block patch, at most one level up or down. */
    static Block nearEarth(Player player, Block prior, double range, Predicate<Block> eligible) {
        var world = player.getWorld();
        Location eye = GeneralMethods.getBendingEye(player);
        if (world != prior.getWorld() || !BlockSource.loaded(eye)) return null;
        int[] offsets = Table.WALL_OFFSETS;
        long plan = BloodRules.found_wall();
        for (int p = 0; p < offsets.length; p += 3) {
            int x = prior.getX() + offsets[p], y = prior.getY() + offsets[p+1], z = prior.getZ() + offsets[p+2];
            var gate2327 = BloodGate.DynamicSources_nearEarth_gate1.observe(y < world.getMinHeight());
            if (gate2327.probe == 2) gate2327 = gate2327.observe(y >= world.getMaxHeight());
            if (gate2327.probe == 3) gate2327 = gate2327.observe(!world.isChunkLoaded(x >> 4, z >> 4));
            if (gate2327.accept()) continue;
            Block cell = world.getBlockAt(x, y, z);
            if (inspect(plan, player, eye, cell, range, eligible, null, null) == 2) return cell;
        }
        return null;
    }

    /** The top of an allowed snow layer can be the visible face of the selected ground. */
    public static boolean visibleEarth(Location eye, Block ground, double range) {
        if (visible(eye, ground, range)) return true;
        if (eye == null || !eye.isWorldLoaded()) return false;
        var gate2328 = BloodGate.DynamicSources_visibleEarth_gate1.observe(ground.getY() + 1 >= ground.getWorld().getMaxHeight());
        if (gate2328.probe == 2) gate2328 = gate2328.observe(BlockSource.loaded(ground.getLocation()));
        if (gate2328.probe == 3) gate2328 = gate2328.observe(eye.getWorld() != ground.getWorld());
        if (gate2328.probe == 4) gate2328 = gate2328.observe(eye.distanceSquared(ground.getLocation().add(.5,.5,.5)) > range * range);
        if (gate2328.accept()) return false;
        Block above = ground.getRelative(org.bukkit.block.BlockFace.UP);
        var decision1108 = BloodGate.DynamicSources_visibleEarth_decision1.observe(above.getType() == Material.SNOW);
        if (decision1108.probe == 2) decision1108 = decision1108.observe(visible(eye, above, range));
        return decision1108.accept();
    }

    /** Test the near face of an exposed block, including ground seen at a shallow angle. */
    public static boolean visible(Location eye, Block block, double range) {
        if (eye == null || !eye.isWorldLoaded()) return false;
        Location center = block.getLocation().add(.5, .5, .5);
        if (eye.getWorld() != block.getWorld() || !BlockSource.loaded(center)) return false;
        var start = eye.toVector();
        var box = BoundingBox.of(block);
        double[] unit = new double[3];
        int face = BloodRules.select_face(eye.getX(), eye.getY(), eye.getZ(),
                center.getX(), center.getY(), center.getZ(), range, box.contains(start), unit);
        if (face != 2) return face == 1;
        var direction = new org.bukkit.util.Vector(unit[0], unit[1], unit[2]);
        var hit = box.rayTrace(start, direction, range);
        var decision1109 = BloodGate.DynamicSources_visible_decision1.observe(hit != null);
        if (decision1109.probe == 2) decision1109 = decision1109.observe(BlockSource.clearAim(eye, direction, BloodRules.found_clearance(hit.getHitPosition().distance(start)), null));
        return decision1109.accept();
    }
}
