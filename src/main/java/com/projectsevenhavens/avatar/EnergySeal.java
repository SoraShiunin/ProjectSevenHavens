package com.projectsevenhavens.avatar;

import org.bukkit.entity.Player;

/** A temporary Energy restriction with a wall-clock expiry, including time spent offline. */
public final class EnergySeal extends EnergyChannel {
    public EnergySeal(Player player) { super(player); }

    @Override public String getName() { return "EnergySeal"; }
}
