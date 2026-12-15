package com.projectsevenhavens.airbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.joml.Quaternionf;

import com.projectsevenhavens.ability.SpiritualAbility;
import com.projectsevenhavens.interaction.MovingBlock;

/** Three small, lit wisps trace a rising spiral. They are visual only and retire on commitment. */
final class SpiritualCharge {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private final BlockDisplay[] parts = new BlockDisplay[3];

    void show(SpiritualAbility cast, Location from, Location center, double radius, double progress) {
        long age = cast.getRunningTicks();
        if (age % DisplayMotion.TICKS != 1) return;
        for (int i = 0; i < parts.length && !cast.isRemoved(); i++) {
            double angle = age * .19 + i * Math.PI * 2 / parts.length;
            Location at = center.clone().add(radius * Math.cos(angle), .08 * Math.sin(2 * angle), radius * Math.sin(angle));
            if (!AirMovementRoute.clear(cast, from, at.toVector().subtract(from.toVector()), .05)) {
                hide(i);
                continue;
            }
            float length = .12f + (float) progress * .12f;
            var rotation = new Quaternionf().rotateY((float) -angle).rotateX(-.35f);
            boolean draw = displayMotion.pose(i, parts[i], at, .055f, .07f, length, rotation);
            if (parts[i] == null) {
                var material = i == 0 ? Material.PEARLESCENT_FROGLIGHT : Material.LIGHT_BLUE_STAINED_GLASS;
                var wisp = MovingBlock.spawn(cast, at, material.createBlockData(), .07f);
                if (wisp == null) continue;
                parts[i] = wisp;
                wisp.setBrightness(new Display.Brightness(15, 15));
                wisp.addScoreboardTag("psh_spiritual_charge");
            } else if (!MovingBlock.move(cast, parts[i], at, draw) || parts[i].getWorld() != at.getWorld()
                    || (draw && parts[i].getLocation().distanceSquared(at) > .01)) {
                hide(i);
                continue;
            }
            if (draw) MovingBlock.pose(parts[i], .055f, .07f, length, rotation);
        }
    }

    private void hide(int index) {
        var wisp = parts[index];
        parts[index] = null;
        if (wisp != null) wisp.remove();
    }

    void clear() {
        for (int i = 0; i < parts.length; i++) hide(i);
    }
}
