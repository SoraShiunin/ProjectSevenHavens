package com.projectsevenhavens.waterbending.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;

import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;

/** Prefer the selected source until lost or needed for a new tread. */
public final class ConnectedWater {
    private static final int CAP = 24;
    private record Offset(int x, int y, int z, int squared) {}
    private static final List<Offset> NEAREST = offsets();
    private final WaterAbility owner;
    private WaterSourceVolume.Selection selected;

    public ConnectedWater(WaterAbility owner) { this.owner = owner; }
    public Block source() { return selected == null ? null : selected.source(); }

    private static List<Offset> offsets() {
        var offsets = new ArrayList<Offset>();
        for (int x = -CAP; x <= CAP; x++) for (int z = -CAP; z <= CAP; z++) for (int y = -CAP; y <= CAP; y++) {
            int squared = x * x + y * y + z * z;
            if (squared <= (CAP + 1) * (CAP + 1)) offsets.add(new Offset(x, y, z, squared));
        }
        offsets.sort(Comparator.comparingInt(Offset::squared));
        return List.copyOf(offsets);
    }

    private boolean eligible(Block block, Location feet, double range) {
        if (block == null || block.getWorld() != feet.getWorld() || !BlockSource.loaded(block.getLocation())
                || block.getLocation().add(.5,.5,.5).distanceSquared(feet) > range * range) return false;
        Material type = block.getType();
        if (type != Material.BUBBLE_COLUMN && !WaterSourceVolume.isIceMaterial(type)
                && !(type == Material.WATER && block.getBlockData() instanceof Levelled level && level.getLevel() == 0)) return false;
        return WaterAbility.isSource(owner.getPlayer(), block) && !WaterSourceVolume.isFinite(owner, block)
                && CastChecks.permitted(owner, block.getLocation());
    }

    public boolean connected(double range) {
        return selected != null && selected.matches(selected.source())
                && eligible(selected.source(), owner.getPlayer().getLocation(), Math.clamp(range, 1, CAP));
    }

    public boolean connect(double range) {
        range = Math.clamp(range, 1, CAP);
        if (connected(range)) return true;
        Location feet = owner.getPlayer().getLocation();
        boolean reconnect = selected != null;
        selected = null;
        Block explicit = BlockSource.recentWater(owner.getPlayer(), range, false);
        if (eligible(explicit, feet, range)) {
            selected = WaterSourceVolume.Selection.capture(explicit);
            return true;
        }
        if (!DynamicSources.armed(owner.getPlayer(), owner.getName())) return false;
        if (reconnect) return nearest(feet, range, cell -> false);
        double reach = range;
        Block next = DynamicSources.next(owner, reach, cell -> eligible(cell, feet, reach));
        if (next == null) return false;
        selected = WaterSourceVolume.Selection.capture(next);
        return true;
    }

    /** Keep a reusable source beside the tread instead of leaving a hole in a lake.
     * If there isn't another source we keep the original water intact. */
    public boolean clearTread(double range, int x, int z, int dx, int dz, int minY, int maxY) {
        Block block = source();
        if (block == null || block.getType() != Material.WATER) return false;
        // Never bounce the supply between the two rows of the same step.
        Predicate<Block> tread = cell -> cell.getY() >= minY && cell.getY() <= maxY
                && (inRow(cell, x, z, dx, dz) || inRow(cell, x + dx, z + dz, dx, dz));
        return tread.test(block) && DynamicSources.armed(owner.getPlayer(), owner.getName()) && connected(range)
                && nearest(owner.getPlayer().getLocation(), Math.clamp(range, 1, CAP), tread);
    }

    private static boolean inRow(Block block, int x, int z, int dx, int dz) {
        return block.getX() == x && block.getZ() == z
                || block.getX() == x - dz && block.getZ() == z + dx;
    }

    private boolean nearest(Location feet, double range, Predicate<Block> excluded) {
        var world = feet.getWorld();
        int remaining = 128;
        for (Offset p : NEAREST) {
            if (p.squared > (range + 1) * (range + 1) || owner.isRemoved()) break;
            int x = feet.getBlockX() + p.x, y = feet.getBlockY() + p.y, z = feet.getBlockZ() + p.z;
            if (y < world.getMinHeight() || y >= world.getMaxHeight() || !world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block cell = world.getBlockAt(x, y, z);
            Material m = cell.getType();
            if (m != Material.WATER && m != Material.BUBBLE_COLUMN && !WaterSourceVolume.isIceMaterial(m)) continue;
            if (m == Material.WATER && cell.getBlockData() instanceof Levelled level && level.getLevel() != 0) continue;
            if (!excluded.test(cell) && eligible(cell, feet, range)
                    && DynamicSources.visible(owner.getPlayer().getEyeLocation(), cell, range)) {
                selected = WaterSourceVolume.Selection.capture(cell);
                return true;
            }
            if (--remaining <= 0) break;
        }
        return false;
    }
}
