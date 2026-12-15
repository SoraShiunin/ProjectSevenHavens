package com.projectsevenhavens.spirit.utilities;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Display;

/** Shared material families for visuals only. Never place these blocks in the world. */
public enum SpiritPalette {
    SPIRIT(Material.WARPED_STEM, Material.PRISMARINE_BRICKS, Material.LIGHT_BLUE_CONCRETE, 0x4bafff, 12),
    LIGHT(Material.PEARLESCENT_FROGLIGHT, Material.QUARTZ_BLOCK, Material.OCHRE_FROGLIGHT, 0xffdf8a, 15),
    DARK(Material.CRYING_OBSIDIAN, Material.OBSIDIAN, Material.AMETHYST_BLOCK, 0x7d4bd2, 10);

    public final Material core;
    public final Material body;
    public final Material accent;
    public final Color color;
    public final Display.Brightness brightness;

    SpiritPalette(Material core, Material body, Material accent, int rgb, int light) {
        this.core = core;
        this.body = body;
        this.accent = accent;
        this.color = Color.fromRGB(rgb);
        this.brightness = new Display.Brightness(light, light);
    }

    public Material segment(int i) {
        return switch (Math.floorMod(i, 3)) {
            case 0 -> core;
            case 1 -> body;
            default -> accent;
        };
    }
}
