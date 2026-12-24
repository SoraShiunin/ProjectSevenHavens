package com.projectsevenhavens.waterbending.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import org.bukkit.Material;
import org.bukkit.block.Block;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume.Selection;

/** One finite ice cell pays for one unit. Never use a player's build to make up a shortfall in bent ice. */
final class IceDraw {
    private record Offset(int x, int y, int z) {
        int distance() { return Math.abs(x) + Math.abs(y) + Math.abs(z); }
    }

    private static final List<Offset> NEARBY = offsets();
    // Synchronous payment can fire another cast before the original layers have been released.
    private static final Set<Block> DRAWING = new HashSet<>();

    private IceDraw() {}

    private static List<Offset> offsets() {
        var result = new ArrayList<Offset>();
        for (int x = -3; x <= 3; x++)
            for (int y = -2; y <= 2; y++)
                for (int z = -3; z <= 3; z++)
                    if (x != 0 || y != 0 || z != 0) result.add(new Offset(x, y, z));
        result.sort(Comparator.comparingInt(Offset::distance));
        return List.copyOf(result);
    }

    static List<Selection> plan(CoreAbility ability, Block source, int units) {
        Selection first = Selection.capture(source);
        if (!eligible(ability, first)) return List.of();
        if (units == 1) return List.of(first);
        var cells = new ArrayList<Selection>(units);
        cells.add(first);
        var world = source.getWorld();
        for (Offset d : NEARBY) {
            int y = source.getY() + d.y();
            if (y < world.getMinHeight() || y >= world.getMaxHeight()
                    || !world.isChunkLoaded((source.getX() + d.x()) >> 4, (source.getZ() + d.z()) >> 4)) continue;
            Block cell = source.getRelative(d.x(), d.y(), d.z());
            if (!WaterSourceVolume.isIceMaterial(cell.getType())
                    || (first.layer() == null) != (TempBlock.get(cell) == null)
                    || (first.data().getMaterial() == Material.FROSTED_ICE) != (cell.getType() == Material.FROSTED_ICE)) continue;
            Selection next = Selection.capture(cell);
            if (eligible(ability, next)) cells.add(next);
            if (cells.size() == units) break;
        }
        return cells;
    }

    private static boolean intact(Selection cell) {
        return cell.matchesIce(cell.source()) && (cell.layer() == null
                ? !WaterSourceVolume.reusableIce(cell.source()) : cell.layer().surface() == ElementalPart.ICE);
    }

    private static boolean eligible(CoreAbility ability, Selection cell) {
        return intact(cell) && WaterSourceVolume.usable(ability, cell.source()) && intact(cell);
    }

    private static boolean valid(CoreAbility ability, List<Selection> cells) {
        if (ability.isRemoved() || !WaterSourceVolume.allowed(ability, ability.getPlayer())) return false;
        for (Selection cell : cells) if (!eligible(ability, cell)) return false;
        // A later region callback may have replaced an earlier cell.
        return !ability.isRemoved() && cells.stream().allMatch(IceDraw::intact);
    }

    static boolean consume(CoreAbility ability, List<Selection> cells, BooleanSupplier payment) {
        if (cells.isEmpty() || cells.stream().anyMatch(cell -> DRAWING.contains(cell.source()))) return false;
        for (Selection cell : cells) DRAWING.add(cell.source());
        try {
            if (!valid(ability, cells) || !payment.getAsBoolean() || !valid(ability, cells)) return false;
            if (cells.getFirst().layer() == null) return extractTerrain(ability, cells);
            for (Selection cell : cells) {
                // Let the owning cast remove its own entry and expose whatever was underneath.
                if (!intact(cell) || !cell.layer().releaseSurface(ElementalPart.ICE)) return false;
            }
            return true;
        } finally {
            for (Selection cell : cells) DRAWING.remove(cell.source());
        }
    }

    private static boolean extractTerrain(CoreAbility ability, List<Selection> cells) {
        var taken = new ArrayList<TempBlock>(cells.size());
        boolean complete = false;
        try {
            for (Selection cell : cells) {
                if (!intact(cell)) return false;
                var layer = new TempBlock(cell.source(), Material.AIR.createBlockData(), TempBlock.terrainRecoveryTime(), ability);
                taken.add(layer);
                if (!layer.isExposed()) return false;
            }
            complete = true;
            return true;
        } finally {
            if (!complete) taken.forEach(WaterSourceVolume::releaseLayer);
        }
    }
}
