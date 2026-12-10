package com.projectsevenhavens.airbending;

import org.bukkit.Location;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;

/** Checks the width of a movement path without loading chunks. */
public final class AirMovementRoute {
    private AirMovementRoute() {}

    public static boolean clear(CoreAbility ability, Location start, Vector motion, double radius) {
        var world = start.getWorld();
        int steps = (int) Math.ceil(motion.length() / .2);
        for (int step = 1; step <= steps; step++) {
            Location next = start.clone().add(motion.clone().multiply(step / (double) steps));
            if (GeneralMethods.isRegionProtectedFromBuild(ability, next)) return false;
            BoundingBox box = BoundingBox.of(next.toVector(), radius, radius, radius);
            for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
                for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                    for (int y = (int) Math.floor(box.getMinY()); y <= Math.floor(box.getMaxY()); y++) {
                        if (y < world.getMinHeight() || y >= world.getMaxHeight()) return false;
                        var block = world.getBlockAt(x, y, z);
                        if (!block.isPassable() && block.getBoundingBox().overlaps(box)) return false;
                    }
                }
            }
        }
        return true;
    }
}