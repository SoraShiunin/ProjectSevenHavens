package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Visual attachment points only. Keep targeting, reach and collision on the traced path. */
public final class DisplayOrigin {
    private DisplayOrigin() {}

    /** Inside the torso, below the camera even when crouching or swimming. */
    public static Location body(Player player) {
        return player.getLocation().add(0, BloodRules.impact_origin(player.getHeight(), false), 0);
    }

    /** Combustion starts inside the head and peels away from the forehead. */
    public static Location forehead(Player player) {
        return player.getLocation().add(0, BloodRules.impact_origin(player.getHeight(), true), 0);
    }
}
