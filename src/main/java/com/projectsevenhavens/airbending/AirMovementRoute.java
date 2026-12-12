package com.projectsevenhavens.airbending;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.region.RegionProtection;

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

    /** Sample the final, event-adjusted impulse without loading chunks or bypassing region hooks. */
    public static boolean permitted(CoreAbility ability, Location start, Vector motion) {
        return permitted(ability, null, start, motion);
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
        if (start == null || motion == null) return false;
        var world = start.getWorld();
        double length = motion.lengthSquared();
        if (world == null || !Double.isFinite(length) || length > 128 * 128
                || !Double.isFinite(radius) || radius < 0 || radius > 4) return false;
        int steps = Math.max(1, (int) Math.ceil(Math.sqrt(length) / .2));
        for (int step = 0; step <= steps; step++) {
            Location next = start.clone().add(motion.clone().multiply(step / (double) steps));
            if (!loaded(next) || !loaded(next.clone().subtract(radius, radius, radius))
                    || !loaded(next.clone().add(radius, radius, radius))
                    || GeneralMethods.isRegionProtectedFromBuild(ability, next)
                    || rider != null && RegionProtection.isRegionProtected(rider, next, ability)) return false;
            if (step == 0) continue;
            BoundingBox box = BoundingBox.of(next.toVector(), radius, radius, radius);
            for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
                for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                    // Fences and walls can extend above the block they occupy.
                    for (int y = Math.max(world.getMinHeight(), (int) Math.floor(box.getMinY()) - 1); y <= Math.floor(box.getMaxY()); y++) {
                        if (y < world.getMinHeight() || y >= world.getMaxHeight()) return false;
                        var block = world.getBlockAt(x, y, z);
                        // Bukkit collision shapes are relative to the block, including individual stair steps.
                        if (block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z))) return false;
                    }
                }
            }
        }
        return true;
    }
}