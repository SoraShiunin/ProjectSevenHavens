package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
    private SourceExit() {}

    public static Location outside(Block cell, BlockFace face, double radius) {
        return depart(cell.getLocation().add(.5, .5, .5), face.getDirection(), radius, true);
    }

    private static Location depart(Location start, Vector direction, double radius, boolean cell) {
        double[] offset = new double[3];
        BloodRules.flying_depart(direction.getX(), direction.getY(), direction.getZ(), radius, cell, offset);
        return start.add(offset[0], offset[1], offset[2]);
    }

    /**
     * Preview an intact source before taking it. While emerging use the model's real width.
     * The projectile needs its full clearance at the turn. Only the exact source and its
     * validated cover can be borrowed, never the block beside or behind them.
     */
    public static Location lift(CoreAbility cast, Block cell, Block cover, Location aim,
            double modelRadius, double flightRadius) {
        Location center = cell.getLocation().add(.5,.5,.5);
        var gate1592 = BloodGate.SourceExit_lift_gate1.observe(CastChecks.permitted(cast, center));
        if (gate1592.probe == 2) gate1592 = gate1592.observe(aim == null);
        if (gate1592.probe == 3) gate1592 = gate1592.observe(center.getWorld() != aim.getWorld());
        if (gate1592.accept()) return null;
        double[] plan = new double[2];
        if (!BloodRules.contact_lift(modelRadius, flightRadius, cast.getPlayer().getEyeLocation().getY() - center.getY(), plan)) return null;
        double clearance = plan[0], rise = plan[1];
        Location high = center.clone().add(0, rise, 0);
        if (canExit(cast, cell, cover, center, high, modelRadius, clearance)) return high;

        // A wall or overhang may have a clear outward face even though the top is blocked.
        return choose(cast, cell, cover, center, aim, modelRadius, clearance, true);
    }

    /** Preview a straight throw before borrowing either a ground row or an upright face. */
    public static boolean canThrow(CoreAbility cast, Block cell, Block cover, double lift, Vector direction, double radius) {
        Location center = cell.getLocation().add(.5, .5, .5);
        Location start = center.clone().add(0, lift, 0);
        var gate1593 = BloodGate.SourceExit_canThrow_gate1.observe(lift > 0);
        if (gate1593.probe == 2) gate1593 = gate1593.observe(canExit(cast, cell, cover, center, start, radius, radius));
        if (gate1593.accept()) return false;
        Location end = depart(start.clone(), direction, radius, false);
        return canExit(cast, cell, cover, start, end, radius, radius);
    }

    private static boolean canExit(CoreAbility cast, Block cell, Block cover, Location from, Location to,
            double modelRadius, double clearance) {
        Vector path = to.toVector().subtract(from.toVector());
        var gate1594 = BloodGate.SourceExit_canExit_gate1.observe(CastChecks.permitted(cast, to));
        if (gate1594.probe == 2) gate1594 = gate1594.observe(AirMovementRoute.permitted(cast, from, path));
        if (gate1594.accept()) return false;
        double[] sweep = new double[32 * 4];
        int done = 0, count;
        while ((count = BloodRules.flying_sweep(from.getX(), from.getY(), from.getZ(),
                path.getX(), path.getY(), path.getZ(),
                modelRadius, clearance, done, sweep)) > 0) {
            for (int i = 0; i < count * 4; i += 4) {
                Vector point = new Vector(sweep[i], sweep[i+1], sweep[i+2]);
                if (!GeneralMethods.projectileClear(from.getWorld(), point, sweep[i+3],
                        block -> block.equals(cell) || block.equals(cover))) return false;
            }
            done += count;
            if (count < sweep.length / 4) break;
        }
        return !cast.isRemoved();
    }

    /** Source has already been borrowed. The same test applies to the turn and the onward leg. */
    public static boolean clear(CoreAbility cast, Location from, Location to, double radius) {
        var gate1595 = BloodGate.SourceExit_clear_gate1.observe(from.getWorld() != to.getWorld());
        if (gate1595.probe == 2) gate1595 = gate1595.observe(CastChecks.permitted(cast, from));
        if (gate1595.probe == 3) gate1595 = gate1595.observe(CastChecks.permitted(cast, to));
        if (gate1595.accept()) return false;
        double[] path = new double[4];
        int route = BloodRules.flying_clear(from.getX(), from.getY(), from.getZ(),
                to.getX(), to.getY(), to.getZ(), radius, path);
        if (route == 0) return false;
        Vector delta = new Vector(path[0], path[1], path[2]);
        return switch (route) {
            case BloodRules.FLYING_OP_RAY -> AirMovementRoute.permitted(cast, from, delta)
                    && BlockSource.clearAim(from, delta.normalize(), path[3], null) && !cast.isRemoved();
            case BloodRules.FLYING_OP_VOLUME -> GeneralMethods.projectileClear(from.getWorld(), from.toVector(), radius)
                    && AirMovementRoute.clear(cast, from, delta, radius) && !cast.isRemoved();
            default -> throw new IllegalStateException("Unknown source route");
        };
    }

    /**
     * Find a face looking toward the destination with room on both sides of the turn.
     * With a rooted stem the block remains intact and only the outside leg is traversed.
     */
    public static Location toward(CoreAbility cast, Block cell, Location end, double radius) {
        Location center = cell.getLocation().add(.5, .5, .5);
        var gate1596 = BloodGate.SourceExit_toward_gate1.observe(CastChecks.permitted(cast, center));
        if (gate1596.probe == 2) gate1596 = gate1596.observe(CastChecks.permitted(cast, end));
        if (gate1596.accept()) return null;
        var gate1597 = BloodGate.SourceExit_toward_gate2.observe(radius == 0);
        if (gate1597.probe == 2) gate1597 = gate1597.observe(cell.isPassable());
        if (gate1597.probe == 3) gate1597 = gate1597.observe(clear(cast, center, end, 0));
        if (gate1597.accept()) return center;
        return choose(cast, cell, null, center, end, radius, radius, false);
    }

    private static Location choose(CoreAbility cast, Block cell, Block cover, Location center,
            Location end, double modelRadius, double radius, boolean lifting) {
        int[] jumps = new int[7];
        double[] offsets = new double[18];
        int queue = BloodRules.flying_faces(center.getX(), center.getY(), center.getZ(),
                end.getX(), end.getY(), end.getZ(), radius, lifting, jumps, offsets);
        Location exit = null;
        while (queue != 0) {
            int face = (queue & 7) - 1;
            int p = 3 * face;
            Location at = cell.getLocation().add(.5, .5, .5).add(offsets[p], offsets[p+1], offsets[p+2]);
            boolean open = switch (jumps[6]) {
                case BloodRules.FLYING_OP_LIFT -> canExit(cast, cell, cover, center, at, modelRadius, radius);
                case BloodRules.FLYING_OP_TURN -> clear(cast, center, at, radius) && clear(cast, at, end, radius);
                case BloodRules.FLYING_OP_STEM -> clear(cast, at, end, radius);
                default -> throw new IllegalStateException("Unknown source exit");
            };
            if (open) exit = at;
            queue = open ? jumps[face] : queue >>> 3;
        }
        return exit;
    }
}
