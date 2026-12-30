package com.projectsevenhavens.spirit;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Color;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.configuration.ConfigManager;

import net.md_5.bungee.api.ChatColor;

public class SpiritElement extends Element {

    private static final int[] DEFAULTS = new int[8];
    static {
        BloodRules.affinity_colors(DEFAULTS);
    }

    private static SpiritElement create(int index, String name, String config) {
        String rgb = String.format(java.util.Locale.ROOT, "#%06X", DEFAULTS[index * 2]);
        return new SpiritElement(name, ChatColor.of(rgb), config, DEFAULTS[index * 2 + 1]);
    }

    public static final SpiritElement NEUTRAL = create(0, "Spirit", "Neutral");
    public static final SpiritElement LIGHT = create(1, "LightSpirit", "LightSpirit");
    public static final SpiritElement DARK = create(2, "DarkSpirit", "DarkSpirit");
    public static final SpiritElement PRIMAL = create(3, "Primal", "Primal");

    private ChatColor defaultColor;
    private String configName;
    private int dust;
    private Color dustColor;

    public SpiritElement(String name, ChatColor defaultColor, String configName, int dustColor) {
        super(name, ElementType.NO_SUFFIX, SpiritModule.getInstance());
        this.defaultColor = defaultColor;
        this.configName = configName;
        this.dust = dustColor;
        this.dustColor = Color.fromRGB(dustColor);
    }

    @Override
    public ChatColor getColor() {
        return configuredColor(getName(), getDefaultColor());
    }

    @Override
    public ChatColor getSubColor() {
        return configuredColor(getName() + "Sub", getColor());
    }

    private static ChatColor configuredColor(String name, ChatColor fallback) {
        String color = ConfigManager.languageConfig.get().getString("Chat.Colors." + name);
        try {
            return color == null ? fallback : ChatColor.of(color);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    public ChatColor getDefaultColor() {
        return defaultColor;
    }

    public int getDustHexColor() {
        return dust;
    }

    public String getConfigName() {
        return configName;
    }

    public Color getDustColor() {
        return dustColor;
    }
}
