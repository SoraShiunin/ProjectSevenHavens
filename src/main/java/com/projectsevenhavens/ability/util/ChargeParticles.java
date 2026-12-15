package com.projectsevenhavens.ability.util;

import java.util.function.Consumer;
import org.bukkit.Location;

/** Cosmetic only. The caller owns the clock, readiness, and particle style. */
public final class ChargeParticles {
    private ChargeParticles() {}

    public static double progress(long elapsed, long duration) {
        return duration <= 0 ? 1 : Math.clamp((double) elapsed / duration, 0, 1);
    }

    /** A gathering spiral closes into a small ring on the first ready tick, then pulses slowly. */
    public static void gather(Location center, long age, long duration, boolean ready, int limit,
                              Consumer<Location> particle) {
        if (limit <= 0 || (ready ? (age - Math.max(1, duration)) % 5 != 0 : age % 2 != 0)) return;
        double fraction = progress(age, duration);
        int points = Math.min(limit, ready ? 6 : 1 + (int) (fraction * 3));
        double radius = ready ? .42 : .64 - .34 * fraction;
        double height = ready ? 0 : -.24 * (1 - fraction);
        for (int i = 0; i < points; i++) {
            double angle = age * .28 + i * Math.PI * 2 / points;
            Location point = center.clone().add(radius * Math.cos(angle), height, radius * Math.sin(angle));
            if (point.getY() >= point.getWorld().getMinHeight() && point.getY() < point.getWorld().getMaxHeight()
                    && point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) {
                particle.accept(point);
            }
        }
    }
}
