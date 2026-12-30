package com.projectsevenhavens.util;

import org.bukkit.Location;
import org.bukkit.util.Vector;

/** One Surge frame. The ability still visits every sample, in order, even at the center. */
public final class SurgeGeometry {
    private static final int ANGLES = 36;
    private static final int STRIDE = ANGLES * 3;
    private static final double[] TRIG = new double[ANGLES * 2];

    static {
        for (int i = 0; i < ANGLES; i++) {
            double radians = Math.toRadians(i * 10);
            TRIG[i * 2] = Math.cos(radians);
            TRIG[i * 2 + 1] = Math.sin(radians);
        }
    }

    private Vector axis;
    private double[] offsets;

    private SurgeGeometry(Vector direction, int rings) {
        refresh(direction, rings);
    }

    public static SurgeGeometry disk(Vector direction, double limit) {
        if (!Double.isFinite(limit) || limit * 2 >= Integer.MAX_VALUE / STRIDE)
            throw new IllegalArgumentException("Invalid Surge radius: " + limit);
        return new SurgeGeometry(direction, Math.max(0, (int) (limit * 2)) + 1);
    }

    private void refresh(Vector direction, int rings) {
        Vector snapshot = new Vector(direction.getX(), direction.getY(), direction.getZ());
        double[] basis = new double[Math.multiplyExact(rings, 6)];
        fillBasis(snapshot, basis);
        double[] points = BloodGeometry.disk(basis, TRIG);
        axis = snapshot;
        offsets = points;
    }

    private static void fillBasis(Vector axis, double[] basis) {
        double lengthSquared = axis.lengthSquared();
        // A degenerate direction collapses the disk to the center. Blood still rotates every ring.
        if (!(lengthSquared > 0) || !Double.isFinite(lengthSquared)) return;

        // Match GeneralMethods.getOrthogonalVector and rotateVectorAroundVector.
        // Cross the scaled vector and retain its measured length to preserve block boundaries.
        Vector ortho = new Vector(axis.getY(), -axis.getX(), 0);
        if (ortho.lengthSquared() < lengthSquared * 1.0e-12)
            ortho = new Vector(axis.getZ(), 0, -axis.getX());
        if (!(ortho.lengthSquared() > 0)) return;
        ortho.normalize();
        Vector normal = axis.clone().normalize();
        for (int i = 1; i < basis.length / 6; i++) {
            Vector rot = ortho.clone().multiply(i * .5);
            Vector third = normal.clone().crossProduct(rot);
            third.normalize().multiply(rot.length());
            int n = i * 6;
            basis[n] = rot.getX();
            basis[n + 1] = rot.getY();
            basis[n + 2] = rot.getZ();
            basis[n + 3] = third.getX();
            basis[n + 4] = third.getY();
            basis[n + 5] = third.getZ();
        }
    }

    /** Read the live center and direction each time. Protection hooks may redirect or grow a wave. */
    public Location sample(Location center, Vector live, double radius, double angle) {
        int ring = (int) (radius * 2);
        int step = (int) angle / 10;
        if (ring < 0 || ring >= Integer.MAX_VALUE / STRIDE || radius != ring * .5
                || step < 0 || step >= ANGLES || angle != step * 10)
            throw new IllegalArgumentException("Sample outside the Surge grid");
        int rings = offsets.length / STRIDE;
        if (ring >= rings || Double.compare(axis.getX(), live.getX()) != 0
                || Double.compare(axis.getY(), live.getY()) != 0
                || Double.compare(axis.getZ(), live.getZ()) != 0) {
            refresh(live, Math.max(rings, ring + 1));
        }
        int n = ring * STRIDE + step * 3;
        double x = offsets[n], y = offsets[n + 1], z = offsets[n + 2];
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z))
            throw BloodGeometry.invalidDisk();
        return center.clone().add(x, y, z);
    }
}
