package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.BloodRules;

/** Tick timing for player-owned ability windows; no registration or background state. */
public final class CastTiming {
    private CastTiming() {}

    public enum ChargeDecision { WAIT, CANCEL, RELEASE, FORFEIT }
    private static final ChargeDecision[] DECISIONS = ChargeDecision.values();

    /** Existing PSH millisecond settings are preserved, rounded up to whole game ticks. */
    public static long ticksFromMillis(long milliseconds) {
        return BloodRules.combo_ticks(milliseconds);
    }

    /** A damaged charge only misfires at expiry or when unequipped in the final quarter. */
    public static ChargeDecision charge(int age, int minimum, int maximum,
                                       boolean sneaking, boolean unequipped, boolean unstable) {
        return DECISIONS[BloodRules.combo_charge(age, minimum, maximum, sneaking, unequipped, unstable)];
    }
}
