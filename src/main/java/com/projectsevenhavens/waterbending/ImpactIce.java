package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodRules;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.block.Block;

import com.projectsevenhavens.GeneralMethods;

/** Fill outwards from the hit so a limited draw never becomes a slice along one edge. */
final class ImpactIce {
    private ImpactIce() {}

    static List<Block> nearestFirst(Location hit, double radius) {
        List<Block> cells = GeneralMethods.getBlocksAroundPoint(hit, radius);
        int count = cells.size();
        if (count < 2) return cells;
        double[] coordinates = new double[count * 3];
        int[] order = new int[count * 2];
        Block[] original = cells.toArray(Block[]::new);
        int p = 0;
        for (Block cell : original) {
            coordinates[p++] = cell.getX();
            coordinates[p++] = cell.getY();
            coordinates[p++] = cell.getZ();
        }
        int start = BloodRules.freeze_impact(hit.getX(), hit.getY(), hit.getZ(), coordinates, order);
        if (start < 0) throw new IllegalStateException("Invalid impact buffers");
        for (int i = 0; i < count; i++) cells.set(i, original[order[start + i]]);
        return cells;
    }
}
