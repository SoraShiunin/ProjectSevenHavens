package com.projectsevenhavens.airbending;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ProjectileContact;

/** Checks the width of a movement path without loading chunks. */
public final class AirMovementRoute {
    private AirMovementRoute() {}

    static boolean loaded(Location point) {
        if (point == null || !Double.isFinite(point.getX()) || !Double.isFinite(point.getZ()) || !Double.isFinite(point.getY())) return false;
        var world = point.getWorld();
        return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.getWorldBorder().isInside(point) && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

    public static boolean clear(CoreAbility ability, Location start, Vector motion, double radius) {
        return clear(ability, null, start, motion, radius);
    }

    public static boolean clearGust(CoreAbility ability, Location start, Vector motion, double radius) {
        return clear(ability, null, start, motion, radius, true);
    }

    static boolean clearGustCorner(Location from, Location to) {
        return !GeneralMethods.crossesClosedCorner(from, to);
    }

    /** Sample the final, event-adjusted impulse without loading chunks or bypassing region hooks. */
    public static boolean permitted(CoreAbility ability, Location start, Vector motion) {
        return permitted(ability, null, start, motion);
    }

    /** The caster and a moved player must both be allowed across the requested route. */
    public static boolean permitsImpulse(CoreAbility ability, org.bukkit.entity.Entity target, Vector motion) {
        return target.getWorld() == ability.getPlayer().getWorld() && permitted(ability,
                target instanceof Player other && other != ability.getPlayer() ? other : null,
                target.getLocation(), motion);
    }

    // The gust particles spread by .275 on each axis. Keep the broader self-boost separate.
    static java.util.Collection<org.bukkit.entity.Entity> gustTargets(Player caster, Location previous, Location at, double range) {
        Location from = previous == null ? at : previous;
        double width = ProjectileContact.radius(range, .55);
        var eligible = GeneralMethods.getEntityFilter();
        return at.getWorld().getNearbyEntities(BoundingBox.of(from, at).expand(range), entity ->
                entity == caster || eligible.test(entity) && ProjectileContact.touches(from, at, width, entity.getBoundingBox()));
    }

    /** Ordinary gusts share a five-block movement limit. Preserve direction when limiting diagonal motion. */
    static Vector gustImpulse(Vector direction, Vector momentum, double power, boolean pull) {
        Vector unit = direction.clone().normalize();
        Vector push = unit.clone().multiply(power);
        if (Math.abs(momentum.dot(push)) > power && (pull || momentum.clone().normalize().dot(unit) < .5)) {
            Vector mixed = unit.add(momentum);
            if (mixed.lengthSquared() > .000001) push = (pull ? mixed.normalize() : mixed).multiply(power);
        }
        return push.lengthSquared() > 25 ? push.normalize().multiply(5) : push;
    }

    static Location aimGust(Player player, String ability, double range) {
        Location eye = GeneralMethods.getBendingEye(player);
        if (!loaded(eye) || !Double.isFinite(range)) return eye;
        Vector direction = eye.getDirection();
        Location previous = eye;
        for (double d = .2; d <= Math.clamp(range, .25, 128); d += .2) {
            Location next = eye.clone().add(direction.clone().multiply(d));
            if (!loaded(next) || RegionProtection.isRegionProtected(player, next, ability)
                    || !eye.getWorld().isChunkLoaded(next.getBlockX() >> 4, previous.getBlockZ() >> 4)
                    || !eye.getWorld().isChunkLoaded(previous.getBlockX() >> 4, next.getBlockZ() >> 4)
                    || previous.getWorld().rayTraceBlocks(previous, direction, .2, org.bukkit.FluidCollisionMode.ALWAYS, true) != null) break;
            previous = next;
        }
        return previous;
    }

    /** Ordinary gusts can only move loose drops and falling blocks. */
    static boolean loose(CoreAbility ability, org.bukkit.entity.Entity entity, Vector motion) {
        Player owner = ability.getPlayer();
        return (entity instanceof org.bukkit.entity.Item || entity instanceof org.bukkit.entity.FallingBlock)
                && entity.isValid() && !entity.isDead() && !entity.hasMetadata("BendingImmunity")
                && !entity.isInsideVehicle() && entity.getPassengers().isEmpty()
                && entity.getWorld() == owner.getWorld() && entity.getLocation().distanceSquared(owner.getLocation()) <= 64 * 64
                && motion.lengthSquared() <= 9 && clear(ability, entity.getLocation(), motion, .15);
    }

    public static boolean permitted(CoreAbility ability, Player rider, Location start, Vector motion) {
        if (start == null || motion == null) return false;
        var world = start.getWorld();
        double length = motion.lengthSquared();
        if (world == null || !Double.isFinite(length) || length > 128 * 128) return false;
        int steps = Math.max(1, (int) Math.ceil(Math.sqrt(length) / .2));
        for (int step = 0; step <= steps; step++) {
            Location next = start.clone().add(motion.clone().multiply(step / (double) steps));
            if (!loaded(next)
                    || GeneralMethods.isRegionProtectedFromBuild(ability, next)
                    || rider != null && RegionProtection.isRegionProtected(rider, next, ability)) return false;
        }
        return true;
    }

    /** Flight passengers must be allowed through the route under their own permissions too. */
    public static boolean clear(CoreAbility ability, Player rider, Location start, Vector motion, double radius) {
        return clear(ability, rider, start, motion, radius, false);
    }

    private static boolean clear(CoreAbility ability, Player rider, Location start, Vector motion, double radius, boolean gust) {
        return clear(ability, rider, start, motion, radius, gust, null);
    }

    /** A supply line can leave its solid source cell, but no other collision is exempt. */
    public static boolean clearFromSource(CoreAbility ability, Player rider, Location start, Vector motion, double radius) {
        return loaded(start) && clear(ability, rider, start, motion, radius, false, start.getBlock());
    }

    private static boolean clear(CoreAbility ability, Player rider, Location start, Vector motion, double radius,
                                 boolean gust, org.bukkit.block.Block source) {
        if (start == null || motion == null) return false;
        var world = start.getWorld();
        double length = motion.lengthSquared();
        if (world == null || !Double.isFinite(length) || length > 128 * 128
                || !Double.isFinite(radius) || radius < 0 || radius > 4) return false;
        int steps = Math.max(1, (int) Math.ceil(Math.sqrt(length) / .2));
        Location previous = start;
        for (int step = 0; step <= steps; step++) {
            Location next = start.clone().add(motion.clone().multiply(step / (double) steps));
            if (!loaded(next) || !loaded(next.clone().subtract(radius, radius, radius))
                    || !loaded(next.clone().add(radius, radius, radius))
                    || GeneralMethods.isRegionProtectedFromBuild(ability, next)
                    || rider != null && RegionProtection.isRegionProtected(rider, next, ability)) return false;
            if (step == 0) continue;
            if (gust && !clearGustCorner(previous, next)) return false;
            previous = next;
            BoundingBox box = BoundingBox.of(next.toVector(), radius, radius, radius);
            for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
                for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                    // Fences and walls can extend above the block they occupy.
                    for (int y = Math.max(world.getMinHeight(), (int) Math.floor(box.getMinY()) - 1); y <= Math.floor(box.getMaxY()); y++) {
                        if (y < world.getMinHeight() || y >= world.getMaxHeight()) return false;
                        var block = world.getBlockAt(x, y, z);
                        if (source != null && source.equals(block)) continue;
                        // Bukkit collision shapes are relative to the block, including individual stair steps.
                        if (block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z))) return false;
                    }
                }
            }
        }
        return true;
    }
}
