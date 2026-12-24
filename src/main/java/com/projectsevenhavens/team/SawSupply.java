package com.projectsevenhavens.team;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** Keep the same inlet while the shared water rules allow another draw. */
final class SawSupply {
    private static final int RANGE = 6, INTERVAL = 20;
    private static final BlockFace[] NEIGHBORS = { BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH,
            BlockFace.WEST, BlockFace.DOWN, BlockFace.UP };
    private record Offset(int x, int y, int z) {
        int squared() { return x * x + y * y + z * z; }
    }
    private static final List<Offset> SEARCH = offsets();

    private final WaterSaw cast;
    private Location source;
    private int nextDraw = 1;

    SawSupply(WaterSaw cast) { this.cast = cast; }

    private static List<Offset> offsets() {
        List<Offset> cells = new ArrayList<>();
        for (int x = -RANGE; x <= RANGE; x++)
            for (int y = -RANGE; y <= RANGE; y++)
                for (int z = -RANGE; z <= RANGE; z++) {
                    Offset offset = new Offset(x, y, z);
                    if (offset.squared() <= (RANGE + 1) * (RANGE + 1)) cells.add(offset);
                }
        cells.sort(Comparator.comparingInt(Offset::squared));
        return List.copyOf(cells);
    }

    // The component casts and stamina have not been committed at this point.
    boolean start(Location nozzle) {
        source = find(nozzle);
        return source != null;
    }

    Location origin() { return source.clone(); }

    private boolean connected(Location at, Location nozzle) {
        if (!CastChecks.permitted(cast, at) || !CastChecks.permitted(cast, nozzle)) return false;
        var path = nozzle.toVector().subtract(at.toVector());
        return !GeneralMethods.checkDiagonalWall(at, path)
                && AirMovementRoute.clearFromSource(cast, cast.partner(), at, path, .035)
                && !AirShield.blocksAttack(cast, at, nozzle) && !cast.isRemoved();
    }

    private boolean partnerAllowed(Block cell) {
        return cast.solo() || !RegionProtection.isRegionProtected(cast.partner(), cell.getLocation(), cast);
    }

    private boolean usable(Location at, Location nozzle) {
        if (at.distanceSquared(nozzle) > RANGE * RANGE || !BlockSource.loaded(at)) return false;
        Block cell = at.getBlock();
        if (cell.getType().isAir() || !WaterAbility.isSource(cast.getPlayer(), cell)
                || !cast.solo() && !WaterAbility.isSource(cast.partner(), cell)) return false;
        var selected = WaterSourceVolume.Selection.capture(cell);
        Block root = PlantRegrowth.rootOf(cell);
        if (!partnerAllowed(root)) return false;
        if (root.getBlockData() instanceof org.bukkit.block.data.Bisected
                && root.getY() + 1 < root.getWorld().getMaxHeight()
                && root.getRelative(BlockFace.UP).getType() == root.getType()
                && !partnerAllowed(root.getRelative(BlockFace.UP))) return false;
        return connected(at, nozzle) && selected.matches(cell)
                && WaterSourceVolume.canFeed(cast, cell) && selected.matches(cell);
    }

    private Location find(Location nozzle) {
        // Keep the inlet on the same pool when possible. Never follow it beyond the crossing's range.
        if (source != null) {
            for (BlockFace side : NEIGHBORS) {
                Location at = source.clone().add(side.getModX(), side.getModY(), side.getModZ());
                if (usable(at, nozzle)) return at;
                if (cast.isRemoved()) return null;
            }
        }
        Location at = nozzle.clone();
        for (Offset d : SEARCH) {
            at.setX(nozzle.getBlockX() + d.x() + .5);
            at.setY(nozzle.getBlockY() + d.y() + .5);
            at.setZ(nozzle.getBlockZ() + d.z() + .5);
            if (usable(at, nozzle)) return at;
            if (cast.isRemoved()) break;
        }
        return null;
    }

    boolean sustain(Location nozzle, int tick) {
        if (source == null) return false;
        if (tick < nextDraw) return connected(source, nozzle);
        if (!usable(source, nozzle)) source = find(nozzle);
        if (source == null || !cast.maintained() || !cast.holdingChannel()) return false;
        if (!WaterSourceVolume.feed(cast, source.getBlock(),
                () -> cast.maintained() && cast.holdingChannel() && source != null
                        && connected(source, nozzle))) return false;
        nextDraw = tick + INTERVAL;
        return true;
    }

    void close() {
        // The shared water recovery system owns finite draws after the blade disappears.
        source = null;
    }
}
