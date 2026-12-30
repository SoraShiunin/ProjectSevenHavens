package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.util.Vector;

/** Per-cast aim history, newest at the hand and four ticks older at the tip. */
public final class BeamBend {
    private final double[] aims = new double[15];
    private int repeats = -1;
    private final double[] work = new double[15 + 4 * 6];

    /** Sample once each tick, including ticks when the beam is obstructed. */
    public void sample(Vector aim) {
        if (aim == null || !Double.isFinite(aim.lengthSquared())) return;
        repeats = BloodRules.impact_sample(aim.getX(), aim.getY(), aim.getZ(), repeats, aims);
    }

    /** Unit tangent at a fraction of the full, unobstructed arc length. The caller owns the result. */
    public Vector direction(double normalizedDistance) {
        System.arraycopy(aims, 0, work, 0, aims.length);
        double t = Double.isFinite(normalizedDistance) ? normalizedDistance : 0;
        int level = 5;
        while ((level = BloodRules.react_bend(level, repeats, t, work)) > 0) {
            // Keep the original Java trigonometric rounding, one batch per level.
            for (int i = 0; i < level; ++i) {
                int j = 15 + i * 6;
                double turn = Math.atan2(work[j + 3], work[j + 4]) * t;
                work[j + 3] = Math.cos(turn);
                work[j + 4] = Math.sin(turn);
            }
        }
        return new Vector(work[0], work[1], work[2]);
    }

    public void clear() {
        repeats = -1;
    }
}
