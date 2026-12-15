package com.projectsevenhavens.interaction;

import java.util.Arrays;
import org.bukkit.util.Vector;

/** Per-cast aim history, newest at the hand and four ticks older at the tip. */
public final class BeamBend {
    private final Vector[] aims = new Vector[5];
    private final Vector[] work = {new Vector(), new Vector(), new Vector(), new Vector(), new Vector()};

    /** Sample once each tick, including ticks when the beam is obstructed. */
    public void sample(Vector aim) {
        if (aim == null || !Double.isFinite(aim.lengthSquared()) || aim.lengthSquared() < 1e-12) return;
        Vector next = aim.clone().normalize();
        if (aims[0] == null) {
            Arrays.fill(aims, next);
            return;
        }
        // Reuse an identical sample so a settled beam can skip interpolation altogether.
        if (next.distanceSquared(aims[0]) < 1e-24) next = aims[0];
        System.arraycopy(aims, 0, aims, 1, aims.length - 1);
        aims[0] = next;
    }

    /** Unit tangent at a fraction of the full, unobstructed arc length. The caller owns the result. */
    public Vector direction(double normalizedDistance) {
        if (aims[0] == null) return new Vector(0, 0, 1);
        int last = aims.length - 1;
        if (aims[0] == aims[last] || !Double.isFinite(normalizedDistance) || normalizedDistance <= 0)
            return aims[0].clone();
        if (normalizedDistance >= 1) return aims[last].clone();

        // Spherical de Casteljau interpolation keeps the tangent smooth across all five aims.
        for (int i = 0; i <= last; i++) work[i].copy(aims[i]);
        for (int n = last; n > 0; n--) {
            for (int i = 0; i < n; i++) slerp(work[i], work[i + 1], normalizedDistance);
        }
        return work[0].clone();
    }

    private static void slerp(Vector a, Vector b, double t) {
        double cos = Math.clamp(a.dot(b), -1, 1);
        double x = b.getX() - cos * a.getX();
        double y = b.getY() - cos * a.getY();
        double z = b.getZ() - cos * a.getZ();
        double sin = Math.sqrt(x * x + y * y + z * z);
        double turn = Math.atan2(sin, cos) * t;
        if (sin < 1e-10) {
            if (cos > 0) return;
            // A half turn has no unique plane. Project a fixed axis onto the tangent plane
            // so opposite or vertical samples never cancel or choose a random side.
            boolean useX = Math.abs(a.getX()) < .9;
            double dot = useX ? a.getX() : a.getZ();
            x = (useX ? 1 : 0) - dot * a.getX();
            y = -dot * a.getY();
            z = (useX ? 0 : 1) - dot * a.getZ();
            sin = Math.sqrt(x * x + y * y + z * z);
        }
        double along = Math.cos(turn), across = Math.sin(turn) / sin;
        a.setX(along * a.getX() + across * x)
                .setY(along * a.getY() + across * y)
                .setZ(along * a.getZ() + across * z).normalize();
    }

    public void clear() {
        Arrays.fill(aims, null);
    }
}
