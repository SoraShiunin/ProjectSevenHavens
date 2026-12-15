package com.projectsevenhavens.waterbending.util;

import java.util.function.BooleanSupplier;

import org.bukkit.entity.Player;

/** Only an actual borrowed bottle can be returned. No fallback stored-water credit. */
public final class ParcelBottle {
    private final Player owner;
    private boolean borrowed;

    public ParcelBottle(Player player) { this.owner = player; }

    public boolean draw(BooleanSupplier payment) {
        if (borrowed) return false;
        borrowed = WaterReturn.drawBottle(owner, payment);
        return borrowed;
    }

    public void release() {
        if (!borrowed) return;
        borrowed = false;
        if (owner.isOnline() && !owner.isDead()) WaterReturn.refill(owner, () -> true);
    }
}
