package com.projectsevenhavens.waterbending;

import java.util.Comparator;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.block.Block;

import com.projectsevenhavens.GeneralMethods;

/** Fill outwards from the hit so a limited draw never becomes a slice along one edge. */
final class ImpactIce {
    private ImpactIce() {}

    static List<Block> nearestFirst(Location hit, double radius) {
        List<Block> cells = GeneralMethods.getBlocksAroundPoint(hit, radius);
        cells.sort(Comparator.comparingDouble(cell -> {
            double x = cell.getX() + .5 - hit.getX();
            double y = cell.getY() + .5 - hit.getY();
            double z = cell.getZ() + .5 - hit.getZ();
            return x * x + y * y + z * z;
        }));
        return cells;
    }
}
