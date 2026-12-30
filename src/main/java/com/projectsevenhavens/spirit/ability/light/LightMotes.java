package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import org.bukkit.Location;
import org.bukkit.Particle;

/** Warm motes around a validated point in a light ability. */
final class LightMotes {
    private LightMotes() {}

    static void glow(Location center, long age, int count, double spread) {
        var world = center.getWorld();
        double[] frame = new double[2 + 4 * Math.clamp(count, BloodTuning.Rule_LightMotes_Bounds_count_Min, BloodTuning.Rule_LightMotes_Bounds_count_Max)];
        int first = 0;
        do {
            int size = BloodRules.wear_motes(age, count, first, spread, frame);
            if (first == 0) {
                double scatter = frame[0];
                world.spawnParticle(Particle.END_ROD, center, (int)frame[1], scatter, scatter, scatter, 0);
            }
            for (int i = 0, p = 2; i < size; i++, p += 4) {
                double angle = frame[p], radius = frame[p + 1];
                Location point = center.clone().add(Math.cos(angle) * radius, Math.sin(frame[p + 2]) * spread * .45,
                        Math.sin(angle) * radius);
                world.spawnParticle(frame[p + 3] != 0 ? SpiritPalette.LIGHT.particle : Particle.WAX_OFF, point, 1, 0, 0, 0, 0);
            }
            first += size;
        } while (first < count);
    }
}
