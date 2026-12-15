package com.projectsevenhavens.spirit;

import org.bukkit.Color;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.configuration.ConfigManager;

import net.md_5.bungee.api.ChatColor;

public class SpiritElement extends Element {

    public static final SpiritElement NEUTRAL = new SpiritElement("Spirit", ChatColor.of("#8FAEFF"), "Neutral", 0x408fff);
    public static final SpiritElement LIGHT = new SpiritElement("LightSpirit", ChatColor.of("#FFF2A5"), "LightSpirit", 0xfffa63);
    public static final SpiritElement DARK = new SpiritElement("DarkSpirit", ChatColor.of("#BC9BFF"), "DarkSpirit", 0x4f00cf);
    public static final SpiritElement PRIMAL = new SpiritElement("Primal", ChatColor.of("#FF9ADD"), "Primal", 0x4f00cf); //146037168
    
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
