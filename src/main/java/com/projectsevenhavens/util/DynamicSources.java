package com.projectsevenhavens.util;

import java.util.ArrayList;
import java.util.Comparator;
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

    private enum Area { PLAYER, PATCH, ORIGINAL }
    private static final List<Area> SEARCH = List.of(Area.PLAYER, Area.PATCH, Area.ORIGINAL);
    private record Draw(UUID world, int slot, String ability, String binding, List<String> recipe,
                        int x, int y, int z, boolean earth) {}
    private record Offset(int x, int y, int z, int distance) {}
    private static final Map<UUID, Draw> DRAWS = new HashMap<>();
    private static final List<Offset> NEARBY = offsets();

    private static List<Offset> offsets() {
        var result = new ArrayList<Offset>();
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) for (int y = -3; y <= 3; y++) {
            int distance = x*x + y*y + z*z;
            if (distance <= 36) result.add(new Offset(x, y, z, distance));
        }
        result.sort(Comparator.comparingInt(Offset::distance));
        return List.copyOf(result);
    }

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
        if (next == null || !draw.recipe.contains(next)
                || next.equals(draw.binding) && newSlot != draw.slot) forget(player);
    }

    public static void remember(CoreAbility cast, Block block, Material original) {
        if (!cast.isRemoved()) recordDraw(cast, block, original);
    }

    /** WaterArms restores its original slot only when the temporary hotbar closes. */
    public static void restoredDraw(WaterAbility cast, int slot, Block block, Material original) {
        var player = cast.getPlayer();
        if (player.isOnline() && !player.isDead() && slot == player.getInventory().getHeldItemSlot()
                && cast.getName().equalsIgnoreCase(cast.getBendingPlayer().getBoundAbilityName()))
            recordDraw(cast, block, original);
    }

    private static void recordDraw(CoreAbility cast, Block block, Material original) {
        Player player = cast.getPlayer();
        boolean earth = cast instanceof EarthAbility;
        if (player.getWorld() != block.getWorld() || !enabled(earth) || cast.getBendingPlayer() == null
                || cast.getBendingPlayer() != BendingPlayer.getBendingPlayer(player)) return;
        String binding = cast.getBendingPlayer().getBoundAbilityName();
        List<String> recipe = List.of();
        if (!cast.getName().equalsIgnoreCase(binding)) {
            if (!(cast instanceof ComboAbility combo)) return;
            var steps = combo.getCombination();
            if (steps == null || steps.isEmpty() || !steps.getLast().getAbilityName().equals(binding)) return;
            recipe = steps.stream().map(step -> step.getAbilityName()).distinct().toList();
        }
        DRAWS.put(player.getUniqueId(), new Draw(block.getWorld().getUID(), player.getInventory().getHeldItemSlot(),
                cast.getName(), binding, recipe, block.getX(), block.getY(), block.getZ(), earth));
    }

    public static boolean armed(Player player, String name) {
        Draw draw = DRAWS.get(player.getUniqueId());
        if (draw == null || !draw.ability.equals(name)) return false;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        if (profile == null || !draw.binding.equalsIgnoreCase(profile.getBoundAbilityName())
                || draw.slot != player.getInventory().getHeldItemSlot() || !player.getWorld().getUID().equals(draw.world)
                || !enabled(draw.earth)) {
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
        private long deadline = -1;

        public boolean press(CoreAbility cast) {
            if (!cast.getBendingPlayer().getCooldowns().containsKey(cast.getName())) return true;
            deadline = CoreAbility.getCurrentTick() + 12;
            return false;
        }

        public boolean due(CoreAbility cast) {
            return deadline >= CoreAbility.getCurrentTick()
                    && !cast.getBendingPlayer().getCooldowns().containsKey(cast.getName());
        }

        public boolean valid(CoreAbility cast) {
            Player player = cast.getPlayer();
            return player.isOnline() && cast.getBendingPlayer() == BendingPlayer.getBendingPlayer(player)
                    && armed(player, cast.getName()) && cast.getBendingPlayer().canCurrentlyBendWithWeapons();
        }
    }

    public static boolean lastSource(Player player, Block block) {
        Draw draw = DRAWS.get(player.getUniqueId());
        return draw != null && draw.x == block.getX() && draw.y == block.getY() && draw.z == block.getZ()
                && draw.world.equals(block.getWorld().getUID());
    }

    public static Block next(CoreAbility cast, double range, Predicate<Block> eligible) {
        return next(cast, range, 96, eligible);
    }

    private enum Family { WATER, ICE, SNOW, PLANT, MUD, OTHER, EARTH, SAND, METAL, LAVA }

    private static Family family(Material type, boolean earth) {
        if (earth) {
            if (ElementalAbility.isLava(type)) return Family.LAVA;
            if (ElementalAbility.isMetal(type)) return Family.METAL;
            if (ElementalAbility.isSand(type)) return Family.SAND;
            return ElementalAbility.isMud(type) ? Family.MUD : Family.EARTH;
        }
        if (ElementalAbility.isIce(type)) return Family.ICE;
        if (ElementalAbility.isSnow(type) || type == Material.POWDER_SNOW_CAULDRON) return Family.SNOW;
        if (ElementalAbility.isPlantSource(type)) return Family.PLANT;
        if (ElementalAbility.isMud(type)) return Family.MUD;
        return type == Material.WATER || type == Material.BUBBLE_COLUMN ? Family.WATER : Family.OTHER;
    }

    /** Keep nearest-first order. A crowded patch cannot use up every other family's attempts. */
    public static Block next(CoreAbility cast, double range, int budget, Predicate<Block> eligible) {
        Player player = cast.getPlayer();
        if (!Double.isFinite(range) || range <= 0 || budget <= 0 || !armed(player, cast.getName())) return null;
        Draw draw = DRAWS.get(player.getUniqueId());
        // Related modes such as Surge's wave and wall share a bind, each with its own intake checks.
        if (draw.earth != (cast instanceof EarthAbility)) return null;
        boolean earth = cast instanceof EarthAbility;
        Location eye = GeneralMethods.getBendingEye(player);
        var world = player.getWorld();
        if (!BlockSource.loaded(eye)) return null;
        var feet = player.getLocation();
        var forward = eye.getDirection().setY(0);
        int[] attempts = new int[Family.values().length];
        // Aim is independent of the intake. Try another nearby cell before
        // reusing the last one, even if the original river is still available.
        for (Area area : SEARCH) {
            boolean original = area == Area.ORIGINAL;
            boolean local = area == Area.PLAYER;
            int x = local ? feet.getBlockX() : draw.x, y = local ? feet.getBlockY() : draw.y, z = local ? feet.getBlockZ() : draw.z;
            int radius2 = original ? 0 : local ? 36 : 9;
            for (Offset d : NEARBY) {
                if (d.distance > radius2) break;
                if (cast.isRemoved() || player.getWorld() != world || DRAWS.get(player.getUniqueId()) != draw) return null;
                int bx = x + d.x, by = y + d.y, bz = z + d.z;
                if (!original && bx == draw.x && by == draw.y && bz == draw.z
                        || by < world.getMinHeight() || by >= world.getMaxHeight() || !world.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                if (area == Area.PATCH && nearPlayer(feet, bx, by, bz)) continue; // already checked
                if (earth && (bx == feet.getBlockX() && bz == feet.getBlockZ()
                        || (bx + .5 - feet.getX()) * forward.getX() + (bz + .5 - feet.getZ()) * forward.getZ() < -.01)) continue;
                Block candidate = world.getBlockAt(bx, by, bz);
                Material type = candidate.getType();
                if (type.isAir()) continue;
                // The new cell must pass this move's rules, regardless of what the previous shot used.
                if (earth && !EarthAbility.isEarthbendable(type, true, true, true)) continue;
                int family = family(type, earth).ordinal();
                if (budget <= 0 && attempts[family] >= 3) continue;
                if (!earth && !WaterAbility.isSource(player, candidate)) continue;
                if (earth ? !availableEarth(eye, candidate, range) : !visible(eye, candidate, range)) continue;
                if (!BlockSource.permitted(player, candidate)) continue;
                attempts[family]++;
                budget--;
                if (eligible.test(candidate) && !cast.isRemoved()
                        && DRAWS.get(player.getUniqueId()) == draw && armed(player, cast.getName())) return candidate;
            }
        }
        return null;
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
        for (Offset d : NEARBY) {
            if (d.distance > 9) break;
            if (d.distance == 0 || Math.abs(d.y) > 1) continue;
            int x = prior.getX() + d.x, y = prior.getY() + d.y, z = prior.getZ() + d.z;
            if (y < world.getMinHeight() || y >= world.getMaxHeight() || !world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block cell = world.getBlockAt(x, y, z);
            if (EarthAbility.isEarthbendable(cell.getType(), true, true, false)
                    && availableEarth(eye, cell, range) && eligible.test(cell)) return cell;
        }
        return null;
    }

    private static boolean nearPlayer(Location feet, int bx, int by, int bz) {
        double x = bx - feet.getBlockX(), y = by - feet.getBlockY(), z = bz - feet.getBlockZ();
        return Math.abs(y) <= 3 && x*x + y*y + z*z <= 36;
    }

    /** The top of an allowed snow layer can be the visible face of the selected ground. */
    public static boolean visibleEarth(Location eye, Block ground, double range) {
        if (visible(eye, ground, range)) return true;
        if (ground.getY() + 1 >= ground.getWorld().getMaxHeight() || !BlockSource.loaded(ground.getLocation())
                || eye.getWorld() != ground.getWorld() || eye.distanceSquared(ground.getLocation().add(.5,.5,.5)) > range * range) return false;
        Block above = ground.getRelative(org.bukkit.block.BlockFace.UP);
        return above.getType() == Material.SNOW && visible(eye, above, range);
    }

    /** Test the near face of an exposed block, including ground seen at a shallow angle. */
    public static boolean visible(Location eye, Block block, double range) {
        Location center = block.getLocation().add(.5, .5, .5);
        if (eye.getWorld() != block.getWorld() || !BlockSource.loaded(center) || eye.distanceSquared(center) > range * range) return false;
        var start = eye.toVector();
        if (BoundingBox.of(block).contains(start)) return true;
        if (center.getY() + .5 < eye.getY()) center.add(0, .499, 0);
        var direction = center.toVector().subtract(start).normalize();
        var hit = BoundingBox.of(block).rayTrace(start, direction, range);
        return hit != null && BlockSource.clearAim(eye, direction, Math.max(0, hit.getHitPosition().distance(start) - .001), null);
    }
}
