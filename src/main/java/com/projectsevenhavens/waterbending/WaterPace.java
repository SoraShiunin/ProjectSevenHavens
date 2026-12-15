package com.projectsevenhavens.waterbending;

/**
 * Action speed after attributes have been applied. Do not scale permission checks,
 * resource costs, cooldowns, status durations, cleanup or the global ability clock.
 */
public enum WaterPace {
    UTILITY(17), ATTACK(16);

    private static final int PARTS = 20;
    private final int rate;

    WaterPace(int rate) {
        this.rate = rate;
    }

    /** Continuous movement, measured in the original units. */
    public double scale(double amount) {
        return amount * rate / PARTS;
    }

    /** A one-off windup or pulse interval, rounded once to the nearest tick. */
    public long ticks(long original) {
        return original <= 0 ? 0 : Math.round(original * (double) PARTS / rate);
    }

    /**
     * Budget for a whole number of cells per tick. The first step is responsive
     * and the leftover credit carries into later ticks, even when the rate changes.
     */
    public static final class Cadence {
        private long credit = PARTS - 1;
        private long previous = -1;

        public boolean due(long tick, long intervalMillis, WaterPace pace) {
            if (tick <= previous) return false;
            previous = tick;
            long cost = Math.max(1L, Math.ceilDiv(intervalMillis, 50L)) * PARTS;
            credit = Math.min(credit, cost - 1) + pace.rate;
            if (credit < cost) return false;
            credit -= cost;
            return true;
        }

        public int budget(int original, WaterPace pace) {
            credit += (long) Math.max(0, original) * pace.rate;
            int units = (int) (credit / PARTS);
            credit %= PARTS;
            return units;
        }
    }
}
