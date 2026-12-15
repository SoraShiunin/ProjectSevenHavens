package com.projectsevenhavens.waterbending;

import org.bukkit.entity.Player;

public final class LandPurity extends LandConversion {
    public LandPurity(Player player) {
        super(player, true);
    }

    @Override public String getName() { return "LandPurity"; }
}
