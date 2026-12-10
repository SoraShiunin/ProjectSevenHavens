package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;

public final class SpiritRelocation {
    private SpiritRelocation() {}

    public static boolean canOccupy(CoreAbility ability, LivingEntity entity, Location destination) {
        var world = destination.getWorld();
        if (world != entity.getWorld() || !world.getWorldBorder().isInside(destination)
                || GeneralMethods.isRegionProtectedFromBuild(ability, destination)) return false;
        var bounds = entity.getBoundingBox().shift(destination.toVector().subtract(entity.getLocation().toVector()));
        if (bounds.getMinY() < world.getMinHeight() || bounds.getMaxY() > world.getMaxHeight()) return false;
        for (int x = (int) Math.floor(bounds.getMinX()); x < bounds.getMaxX(); x++) {
            for (int z = (int) Math.floor(bounds.getMinZ()); z < bounds.getMaxZ(); z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                for (int y = (int) Math.floor(bounds.getMinY()); y < bounds.getMaxY(); y++) {
                    var block = world.getBlockAt(x, y, z);
                    if (!block.isPassable() && block.getBoundingBox().overlaps(bounds)) return false;
                }
            }
        }
        return true;
    }
}