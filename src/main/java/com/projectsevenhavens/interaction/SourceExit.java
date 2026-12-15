package com.projectsevenhavens.interaction;

import java.util.List;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.util.BlockSource;

/**
 * Pick a physical exit from a source cell. Move the entire model past the face
 * before turning. Never grant a collision grace period or ignore neighboring cells.
 */
public final class SourceExit {
    private static final List<BlockFace> FACES = List.of(BlockFace.UP, BlockFace.NORTH, BlockFace.SOUTH,
            BlockFace.WEST, BlockFace.EAST, BlockFace.DOWN);
    private static final double EPSILON = .012;

    private SourceExit() {}

    public static Location outside(Block cell, BlockFace face, double radius) {
        return cell.getLocation().add(.5, .5, .5).add(face.getDirection().multiply(.5 + radius + EPSILON));
    }

    /**
     * Preview an intact source before taking it. While emerging use the model's real width.
     * The projectile needs its full clearance at the turn. Only the exact source and its
     * validated cover can be borrowed, never the block beside or behind them.
     */
    public static Location lift(CoreAbility cast, Block cell, Block cover, Location aim,
            double modelRadius, double flightRadius) {
        Location center = cell.getLocation().add(.5,.5,.5);
        if (!CastChecks.permitted(cast, center) || aim == null || center.getWorld() != aim.getWorld()
                || !Double.isFinite(flightRadius) || flightRadius < 0 || flightRadius > 8) return null;
        double clearance = Math.max(modelRadius, flightRadius);
        double rise = Math.max(.5 + clearance + EPSILON, Math.min(2, cast.getPlayer().getEyeLocation().getY() - center.getY()));
        Location high = center.clone().add(0, rise, 0);
        if (canExit(cast, cell, cover, center, high, modelRadius, clearance)) return high;

        // A wall or overhang may have a clear outward face even though the top is blocked.
        Vector delta = aim.toVector().subtract(center.toVector());
        double best = .5 + clearance;
        Location exit = null;
        for (BlockFace face : FACES) {
            if (face == BlockFace.UP) continue;
            double distance = delta.dot(face.getDirection());
            if (distance <= best) continue;
            Location at = outside(cell, face, clearance);
            if (canExit(cast, cell, cover, center, at, modelRadius, clearance)) {
                best = distance;
                exit = at;
            }
        }
        return exit;
    }

    /** Preview a straight throw before borrowing either a ground row or an upright face. */
    public static boolean canThrow(CoreAbility cast, Block cell, Block cover, double lift, Vector direction, double radius) {
        Location center = cell.getLocation().add(.5, .5, .5);
        Location start = center.clone().add(0, lift, 0);
        if (lift > 0 && !canExit(cast, cell, cover, center, start, radius, radius)) return false;
        Location end = start.clone().add(direction.clone().multiply(.5 + radius));
        return canExit(cast, cell, cover, start, end, radius, radius);
    }

    private static boolean canExit(CoreAbility cast, Block cell, Block cover, Location from, Location to,
            double modelRadius, double clearance) {
        Vector path = to.toVector().subtract(from.toVector());
        if (!CastChecks.permitted(cast, to) || !AirMovementRoute.permitted(cast, from, path)) return false;
        int samples = Math.max(1, (int) Math.ceil(path.length() / .18));
        for (int i = 1; i <= samples; i++) {
            Vector point = from.toVector().add(path.clone().multiply(i / (double) samples));
            if (!GeneralMethods.projectileClear(from.getWorld(), point, i == samples ? clearance : modelRadius,
                    block -> block.equals(cell) || block.equals(cover))) return false;
        }
        return !cast.isRemoved();
    }

    /** Source has already been borrowed. The same test applies to the turn and the onward leg. */
    public static boolean clear(CoreAbility cast, Location from, Location to, double radius) {
        if (from.getWorld() != to.getWorld() || !CastChecks.permitted(cast, from)
                || !CastChecks.permitted(cast, to) || !Double.isFinite(radius) || radius < 0 || radius > 1) return false;
        Vector delta = to.toVector().subtract(from.toVector());
        if (radius == 0) {
            double length = delta.length();
            return length > EPSILON && AirMovementRoute.permitted(cast, from, delta)
                    && BlockSource.clearAim(from, delta.normalize(), length, null) && !cast.isRemoved();
        }
        return GeneralMethods.projectileClear(from.getWorld(), from.toVector(), radius)
                && AirMovementRoute.clear(cast, from, delta, radius) && !cast.isRemoved();
    }

    /**
     * Find a face looking toward the destination with room on both sides of the turn.
     * With a rooted stem the block remains intact and only the outside leg is traversed.
     */
    public static Location toward(CoreAbility cast, Block cell, Location end, double radius) {
        Location center = cell.getLocation().add(.5, .5, .5);
        if (!CastChecks.permitted(cast, center) || !CastChecks.permitted(cast, end)) return null;
        if (radius == 0 && cell.isPassable() && clear(cast, center, end, 0)) return center;
        Vector delta = end.toVector().subtract(center.toVector());
        double best = .5 + radius + EPSILON;
        Location exit = null;
        for (BlockFace face : FACES) {
            double outward = delta.dot(face.getDirection());
            if (outward <= best) continue;
            Location at = outside(cell, face, radius);
            if (radius > 0 && !clear(cast, center, at, radius)) continue;
            if (clear(cast, at, end, radius)) {
                best = outward;
                exit = at;
            }
        }
        return exit;
    }
}
