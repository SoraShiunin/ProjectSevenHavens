package com.projectsevenhavens.waterbending;

import org.bukkit.entity.Player;

public final class LandCorruption extends LandConversion {
    public LandCorruption(Player player) {
        super(player, false);
    }

    @Override public String getName() { return "LandCorruption"; }
}
