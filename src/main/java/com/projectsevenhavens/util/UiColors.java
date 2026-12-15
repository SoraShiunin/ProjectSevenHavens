package com.projectsevenhavens.util;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.TextComponent;

/** Text roles shared by chat, ability hints and the HUD. Element colors belong to language.yml. */
public final class UiColors {
    private UiColors() {}

    public static final ChatColor TITLE = ChatColor.of("#FFD477");
    public static final ChatColor TEXT = ChatColor.of("#F2F5FC");
    public static final ChatColor MUTED = ChatColor.of("#B2BFD2");
    public static final ChatColor DIVIDER = ChatColor.of("#919FBA");
    public static final ChatColor LINK = ChatColor.of("#83CDFF");
    public static final ChatColor SETTING = ChatColor.of("#D4B0FF");
    public static final ChatColor POSITIVE = ChatColor.of("#7CE9B0");
    public static final ChatColor WARNING = ChatColor.of("#FFB86B");
    public static final ChatColor NEGATIVE = ChatColor.of("#FF8989");
    public static final String DOT = DIVIDER + " · ";

    public static TextComponent text(String label, ChatColor color) {
        var part = new TextComponent(label);
        part.setColor(color);
        return part;
    }

    /** Keep selection recognizable without relying on color alone. */
    public static TextComponent selected(String label) {
        var part = text("[" + label + "]", TITLE);
        part.setBold(true);
        return part;
    }

    public static ChatColor command(String name) {
        return switch (name) {
            case "bind", "preset", "choose", "add", "copy", "spirit" -> POSITIVE;
            case "board", "firecolor", "paintcolor", "passive", "toggle", "invincible" -> SETTING;
            case "clear", "remove", "permaremove" -> NEGATIVE;
            case "cooldown", "temp", "reload", "extraction", "debug" -> WARNING;
            default -> LINK;
        };
    }

    public static ChatColor state(boolean enabled) {
        return enabled ? POSITIVE : NEGATIVE;
    }

    public static String hint(ChatColor element, String ability, ChatColor state, String detail) {
        return element + ability + DOT + state + detail;
    }
}
