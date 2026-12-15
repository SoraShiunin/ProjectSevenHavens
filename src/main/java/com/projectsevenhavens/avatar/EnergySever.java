package com.projectsevenhavens.avatar;

import org.bukkit.entity.Player;

/** Operator-only channel. The indefinite restriction is independent of every saved grant. */
public final class EnergySever extends EnergyChannel {
    public EnergySever(Player player) { super(player); }

    @Override public String getName() { return "EnergySever"; }
}
