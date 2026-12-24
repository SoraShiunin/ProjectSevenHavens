package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.spirit.SpiritElement;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Display;

/** Shared display materials and native particle accents. Never place these blocks in the world. */
public enum SpiritPalette {
    SPIRIT(Material.WARPED_STEM, Material.PRISMARINE_BRICKS, Material.DIAMOND_BLOCK, 0x4bafff, 12, Particle.GLOW),
    LIGHT(Material.PEARLESCENT_FROGLIGHT, Material.QUARTZ_BLOCK, Material.OCHRE_FROGLIGHT, 0xffdf8a, 15, Particle.WAX_ON),
    DARK(Material.CRYING_OBSIDIAN, Material.OBSIDIAN, Material.AMETHYST_BLOCK, 0x7d4bd2, 10, Particle.REVERSE_PORTAL);

    public final Material core;
    public final Material body;
    public final Material accent;
    public final Color color;
    public final Display.Brightness brightness;
    public final Particle particle;

    SpiritPalette(Material core, Material body, Material accent, int rgb, int light, Particle particle) {
        this.core = core;
        this.body = body;
        this.accent = accent;
        this.color = Color.fromRGB(rgb);
        this.brightness = new Display.Brightness(light, light);
        this.particle = particle;
    }

    public static Particle particleFor(Element element) {
        if (element == SpiritElement.LIGHT) return LIGHT.particle;
        if (element == SpiritElement.DARK) return DARK.particle;
        if (element == SpiritElement.PRIMAL) return Particle.PORTAL;
        return SPIRIT.particle;
    }

    /** The water spiral gains a splash when a conversion is ready to release. */
    public void conversion(Location point, boolean ready) {
        var world = point.getWorld();
        world.spawnParticle(particle, point, 1, 0, 0, 0, 0);
        if (ready) world.spawnParticle(Particle.SPLASH, point, 1, .02, .02, .02, 0);
    }

    public Material segment(int i) {
        return switch (Math.floorMod(i, 3)) {
            case 0 -> core;
            case 1 -> body;
            default -> accent;
        };
    }
}
