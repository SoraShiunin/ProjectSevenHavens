package com.projectsevenhavens.ability.util;

/** Tick timing for player-owned ability windows; no registration or background state. */
public final class CastTiming {
    private CastTiming() {}

    public enum ChargeDecision { WAIT, CANCEL, RELEASE, FORFEIT }

    /** Existing PSH millisecond settings are preserved, rounded up to whole game ticks. */
    public static long ticksFromMillis(long milliseconds) {
        return milliseconds <= 0 ? 1 : 1 + (milliseconds - 1) / 50;
    }

    /** A damaged charge only misfires at expiry or when unequipped in the final quarter. */
    public static ChargeDecision charge(int age, int minimum, int maximum,
                                       boolean sneaking, boolean unequipped, boolean unstable) {
        if (unstable) {
            return age >= maximum || unequipped && (long) age * 4 >= (long) maximum * 3
                    ? ChargeDecision.FORFEIT : ChargeDecision.WAIT;
        }
        if (age < maximum && sneaking && !unequipped) return ChargeDecision.WAIT;
        return age < minimum ? ChargeDecision.CANCEL : ChargeDecision.RELEASE;
    }
}
