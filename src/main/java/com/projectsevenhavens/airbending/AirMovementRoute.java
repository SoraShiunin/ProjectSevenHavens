package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ProjectileContact;

/** Checks the width of a movement path without loading chunks. */
public final class AirMovementRoute {
    private AirMovementRoute() {}

    /** Only a collision with a block shape counts as a physical obstruction. */
    public enum Clearance {
        CLEAR, BLOCKED, DENIED;

        private static Clearance require(boolean allowed) {
            return allowed ? CLEAR : DENIED;
        }
    }

    static boolean loaded(Location point) {
        if (point == null || !Double.isFinite(point.getX()) || !Double.isFinite(point.getZ()) || !Double.isFinite(point.getY())) return false;
        var world = point.getWorld();
        return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.getWorldBorder().isInside(point) && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

    public static boolean clear(CoreAbility ability, Location start, Vector motion, double radius) {
        return clearance(ability, start, motion, radius) == Clearance.CLEAR;
    }

    public static Clearance clearance(CoreAbility ability, Location start, Vector motion, double radius) {
        return check(ability, null, start, motion, radius, true, false, null);
    }

    public static boolean clearGust(CoreAbility ability, Location start, Vector motion, double radius) {
        return clear(ability, null, start, motion, radius, true);
    }

    static boolean clearGustCorner(Location from, Location to) {
        return !GeneralMethods.crossesClosedCorner(from, to);
    }

    /** Sample the final, event-adjusted impulse without loading chunks or bypassing region hooks. */
    public static boolean permitted(CoreAbility ability, Location start, Vector motion) {
        return permitted(ability, null, start, motion);
    }

    /** The caster and a moved player must both be allowed across the requested route. */
    public static boolean permitsImpulse(CoreAbility ability, org.bukkit.entity.Entity target, Vector motion) {
        return target.getWorld() == ability.getPlayer().getWorld() && permitted(ability,
                target instanceof Player other && other != ability.getPlayer() ? other : null,
                target.getLocation(), motion);
    }

    // The gust particles spread by .275 on each axis. Keep the broader self-boost separate.
    static java.util.Collection<org.bukkit.entity.Entity> gustTargets(Player caster, Location previous, Location at, double range) {
        Location from = previous == null ? at : previous;
        double width = ProjectileContact.radius(range, .55);
        var eligible = GeneralMethods.getEntityFilter();
        return at.getWorld().getNearbyEntities(BoundingBox.of(from, at).expand(range), entity ->
                entity == caster || eligible.test(entity) && ProjectileContact.touches(from, at, width, entity.getBoundingBox()));
    }

    /** Ordinary gusts share a five-block movement limit. Preserve direction when limiting diagonal motion. */
    static Vector gustImpulse(Vector direction, Vector momentum, double power, boolean pull) {
        double[] push = {direction.getX(), direction.getY(), direction.getZ()};
        BloodRules.wind_gust(momentum.getX(), momentum.getY(), momentum.getZ(), power, pull, push);
        return new Vector(push[0], push[1], push[2]);
    }

    static Location aimGust(Player player, String ability, double range) {
        Location eye = GeneralMethods.getBendingEye(player);
        if (!loaded(eye) || !Double.isFinite(range)) return eye;
        Vector direction = eye.getDirection();
        Location previous = eye;
        double[] points = new double[1 + 3 * 24];
        points[0] = .2;
        int used;
        do {
            used = BloodRules.sky_aim(direction.getX(), direction.getY(), direction.getZ(), range, points);
            for (int i = 1; i < used; i += 3) {
                Location next = eye.clone().add(points[i], points[i+1], points[i+2]);
                var liveBranch29 = BloodGate.AirMovementRoute_aimGust_branch1.observe(loaded(next));
                if (liveBranch29.probe == 2) liveBranch29 = liveBranch29.observe(RegionProtection.isRegionProtected(player, next, ability));
                if (liveBranch29.probe == 3) liveBranch29 = liveBranch29.observe(eye.getWorld().isChunkLoaded(next.getBlockX() >> 4, previous.getBlockZ() >> 4));
                if (liveBranch29.probe == 4) liveBranch29 = liveBranch29.observe(eye.getWorld().isChunkLoaded(previous.getBlockX() >> 4, next.getBlockZ() >> 4));
                if (liveBranch29.probe == 5) liveBranch29 = liveBranch29.observe(previous.getWorld().rayTraceBlocks(previous, direction, .2, org.bukkit.FluidCollisionMode.ALWAYS, true) != null);
                if (liveBranch29.accept())
                    return previous;
                previous = next;
            }
        } while (used == points.length);
        return previous;
    }

    /** Ordinary gusts can only move loose drops and falling blocks. */
    static boolean loose(CoreAbility ability, org.bukkit.entity.Entity entity, Vector motion) {
        Player owner = ability.getPlayer();
        var decision116 = BloodGate.AirMovementRoute_loose_decision1.observe(entity instanceof org.bukkit.entity.Item);
        if (decision116.probe == 2) decision116 = decision116.observe(entity instanceof org.bukkit.entity.FallingBlock);
        if (decision116.probe == 3) decision116 = decision116.observe(entity.isValid());
        if (decision116.probe == 4) decision116 = decision116.observe(entity.isDead());
        if (decision116.probe == 5) decision116 = decision116.observe(entity.hasMetadata("BendingImmunity"));
        if (decision116.probe == 6) decision116 = decision116.observe(entity.isInsideVehicle());
        if (decision116.probe == 7) decision116 = decision116.observe(entity.getPassengers().isEmpty());
        if (decision116.probe == 8) decision116 = decision116.observe(entity.getWorld() == owner.getWorld());
        if (decision116.probe == 9) decision116 = decision116.observe(entity.getLocation().distanceSquared(owner.getLocation()) <= BloodTuning.Rule_AirMovementRoute_ReachSquared);
        if (decision116.probe == 10) decision116 = decision116.observe(motion.lengthSquared() <= 9);
        if (decision116.probe == 11) decision116 = decision116.observe(clear(ability, entity.getLocation(), motion, .15));
        return decision116.accept();
    }

    public static boolean permitted(CoreAbility ability, Player rider, Location start, Vector motion) {
        return check(ability, rider, start, motion, 0, false, false, null) == Clearance.CLEAR;
    }

    /** Flight passengers must be allowed through the route under their own permissions too. */
    public static boolean clear(CoreAbility ability, Player rider, Location start, Vector motion, double radius) {
        return clear(ability, rider, start, motion, radius, false);
    }

    private static boolean clear(CoreAbility ability, Player rider, Location start, Vector motion, double radius, boolean gust) {
        return clear(ability, rider, start, motion, radius, gust, null);
    }

    private static final class Path {
        // The first nine cells hold the ordered origin and travel checks.
        // Each physical sample then has six inclusive block limits.
        private final double[] offsets = new double[3 * 12];
        private final int[] cells;
        private final Vector motion;
        private final Location start;
        private final boolean physical, gust, rider;
        private final double radius;
        private final int steps;
        private int first;
        private double x, y, z, sx, sy, sz;

        Path(Location start, Vector motion, double radius, boolean physical, boolean gust, boolean rider) {
            this.start = start;
            this.motion = motion;
            this.radius = radius;
            this.physical = physical;
            this.gust = gust;
            this.rider = rider;
            cells = new int[physical ? 9 + 6 * 12 : 9];
            steps = fill(0, 0);
        }

        private int fill(int step, int count) {
            first = step;
            x = motion.getX();
            y = motion.getY();
            z = motion.getZ();
            sx = start.getX();
            sy = start.getY();
            sz = start.getZ();
            return BloodRules.forcecone_route(sx, sy, sz, x, y, z, radius, step, count,
                    physical, gust, rider, offsets, cells);
        }

        Location point(int step) {
            var liveBranch30 = BloodGate.AirMovementRoute_point_branch1.observe(step - first == offsets.length / 3);
            if (liveBranch30.probe == 2) liveBranch30 = liveBranch30.observe(x != motion.getX());
            if (liveBranch30.probe == 3) liveBranch30 = liveBranch30.observe(y != motion.getY());
            if (liveBranch30.probe == 4) liveBranch30 = liveBranch30.observe(z != motion.getZ());
            if (liveBranch30.probe == 5) liveBranch30 = liveBranch30.observe(sx != start.getX());
            if (liveBranch30.probe == 6) liveBranch30 = liveBranch30.observe(sy != start.getY());
            if (liveBranch30.probe == 7) liveBranch30 = liveBranch30.observe(sz != start.getZ());
            if (liveBranch30.accept())
                fill(step, steps);
            int i = (step - first) * 3;
            return start.clone().add(offsets[i], offsets[i+1], offsets[i+2]);
        }

        Clearance open(org.bukkit.World world, Location next, int step, org.bukkit.block.Block source) {
            int sample = step - first;
            int k = sample * 3;
            BoundingBox box = BoundingBox.of(next.toVector(), radius, radius, radius);
            // A region hook can adjust the sample itself. Rebuild that cell range
            // without moving the remaining samples or repeating any permission check.
            var liveBranch31 = BloodGate.AirMovementRoute_open_branch1.observe(next.getX() != sx + offsets[k]);
            if (liveBranch31.probe == 2) liveBranch31 = liveBranch31.observe(next.getY() != sy + offsets[k+1]);
            if (liveBranch31.probe == 3) liveBranch31 = liveBranch31.observe(next.getZ() != sz + offsets[k+2]);
            if (liveBranch31.accept()) {
                if (!BloodRules.forcecone_cells(next.getX(), next.getY(), next.getZ(), radius, sample, cells)) return Clearance.DENIED;
            }
            int j = 9 + sample * 6;
            for (int x = cells[j]; x <= cells[j+1]; x++) {
                for (int z = cells[j+2]; z <= cells[j+3]; z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return Clearance.DENIED;
                    for (int y = Math.max(world.getMinHeight(), cells[j+4]); y <= cells[j+5]; y++) {
                        var gate168 = BloodGate.AirMovementRoute_open_gate1.observe(y < world.getMinHeight());
                        if (gate168.probe == 2) gate168 = gate168.observe(y >= world.getMaxHeight());
                        if (gate168.accept()) return Clearance.DENIED;
                        var block = world.getBlockAt(x, y, z);
                        var gate169 = BloodGate.AirMovementRoute_open_gate2.observe(source != null);
                        if (gate169.probe == 2) gate169 = gate169.observe(source.equals(block));
                        if (gate169.accept()) continue;
                        if (block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z))) return Clearance.BLOCKED;
                    }
                }
            }
            return Clearance.CLEAR;
        }
    }

    /** A supply line can leave its solid source cell, but no other collision is exempt. */
    public static boolean clearFromSource(CoreAbility ability, Player rider, Location start, Vector motion, double radius) {
        var policy = BloodGate.AirMovementRoute_clearFromSource;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> loaded(start);
                case 2 -> clear(ability, rider, start, motion, radius, false, start.getBlock());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean clear(CoreAbility ability, Player rider, Location start, Vector motion, double radius,
                                 boolean gust, org.bukkit.block.Block source) {
        return check(ability, rider, start, motion, radius, true, gust, source) == Clearance.CLEAR;
    }

    private static Clearance check(CoreAbility ability, Player rider, Location start, Vector motion,
                                   double radius, boolean physical, boolean gust, org.bukkit.block.Block source) {
        if (start == null || motion == null) return Clearance.DENIED;
        var world = start.getWorld();
        if (world == null) return Clearance.DENIED;
        Path path = new Path(start, motion, radius, physical, gust, rider != null);
        if (path.steps == 0) return Clearance.DENIED;
        Location previous = start;
        for (int step = 0; step <= path.steps; step++) {
            Location next = path.point(step);
            int end = path.cells[step == 0 ? 0 : 1];
            for (int i = 2; i < end; i++) {
                Clearance result = switch (path.cells[i]) {
                    case 1 -> Clearance.require(loaded(next));
                    case 2 -> Clearance.require(loaded(next.clone().subtract(radius, radius, radius)));
                    case 3 -> Clearance.require(loaded(next.clone().add(radius, radius, radius)));
                    case 4 -> Clearance.require(!GeneralMethods.isRegionProtectedFromBuild(ability, next));
                    case 5 -> Clearance.require(!RegionProtection.isRegionProtected(rider, next, ability));
                    case 6 -> Clearance.require(clearGustCorner(previous, next));
                    case 7 -> path.open(world, next, step, source);
                    default -> throw new IllegalStateException("Unknown air route check");
                };
                if (result != Clearance.CLEAR) return result;
            }
            if (step != 0) previous = next;
        }
        return Clearance.CLEAR;
    }
}
