package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.BloodRules;

import java.util.function.Consumer;
import org.bukkit.Location;

/** Cosmetic only. The caller owns the clock, readiness, and particle style. */
public final class ChargeParticles {
    private ChargeParticles() {}

    public static double progress(long elapsed, long duration) {
        return BloodRules.combo_progress(elapsed, duration);
    }

    /** A gathering spiral closes into a small ring on the first ready tick, then pulses slowly. */
    public static void gather(Location center, long age, long duration, boolean ready, int limit,
                              Consumer<Location> particle) {
        double[] frame = new double[8];
        int points = BloodRules.combo_gather(age, duration, ready, limit, frame);
        double radius = frame[0], height = frame[1];
        for (int i = 0; i < points; i++) {
            double angle = frame[i + 2];
            Location point = center.clone().add(radius * Math.cos(angle), height, radius * Math.sin(angle));
            if (point.getY() >= point.getWorld().getMinHeight() && point.getY() < point.getWorld().getMaxHeight()
                    && point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) {
                particle.accept(point);
            }
        }
    }
}
