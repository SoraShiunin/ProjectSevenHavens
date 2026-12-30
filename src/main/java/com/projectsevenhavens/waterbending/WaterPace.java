package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.BloodTuning;

/**
 * Action speed after attributes have been applied. Do not scale permission checks,
 * resource costs, cooldowns, status durations, cleanup or the global ability clock.
 */
public enum WaterPace {
    UTILITY(BloodTuning.Water_UtilityRate), ATTACK(BloodTuning.Water_AttackRate);

    private final int rate;

    WaterPace(int rate) {
        this.rate = rate;
    }

    /** Continuous movement, measured in the original units. */
    public double scale(double amount) {
        return BloodRules.wave_pace(amount, rate, false);
    }

    /** A one-off windup or pulse interval, rounded once to the nearest tick. */
    public long ticks(long original) {
        return BloodRules.wave_ticks(original, rate);
    }

    /**
     * Budget for a whole number of cells per tick. The first step is responsive
     * and the leftover credit carries into later ticks, even when the rate changes.
     */
    public static final class Cadence {
        private final long[] state = {BloodTuning.Water_Credit, -1};

        public boolean due(long tick, long intervalMillis, WaterPace pace) {
            return BloodRules.wave_due(state, tick, intervalMillis, pace.rate);
        }

        public int budget(int original, WaterPace pace) {
            return BloodRules.wave_budget(state, original, pace.rate);
        }
    }
}
