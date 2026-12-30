package com.projectsevenhavens.util;

/**
 * Immutable decisions returned at load. Saturate the index at the overflow
 * entry supplied by Blood. No allocation or foreign call inside block loops.
 */
public final class BloodQuota {
    private final int[] decisions;

    BloodQuota(int count) {
        decisions = new int[Math.addExact(count, 2)];
        if (!BloodRules.capacity_slots(count, decisions)) {
            throw new IllegalStateException("Blood could not map collection limits");
        }
    }

    public boolean admit(int count) {
        return (decisions[Math.min(count, decisions.length - 1)] & 1) != 0;
    }

    public boolean retain(int count) {
        return (decisions[Math.min(count, decisions.length - 1)] & 2) != 0;
    }
}
