package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;

/** Warm motes around a validated point in a light ability. */
final class LightMotes {
    private static final Particle.DustOptions GOLD = new Particle.DustOptions(Color.fromRGB(0xffd477), .55f);
    private static final Particle.DustOptions WHITE = new Particle.DustOptions(Color.fromRGB(0xfff4d4), .55f);

    private LightMotes() {}

    static void glow(Location center, long age, int count, double spread) {
        var world = center.getWorld();
        double scatter = spread * .4;
        world.spawnParticle(Particle.END_ROD, center, Math.max(1, count / 3), scatter, scatter, scatter, 0);
        for (int i = 0; i < count; i++) {
            double angle = i * 2.3999632297 + age * .07;
            double radius = spread * Math.sqrt((i + .5) / count);
            Location point = center.clone().add(Math.cos(angle) * radius, Math.sin(angle * .7) * spread * .45,
                    Math.sin(angle) * radius);
            world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, i % 3 == 0 ? GOLD : WHITE);
        }
    }
}
