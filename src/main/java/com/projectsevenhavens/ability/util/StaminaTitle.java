package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.UiColors;
import java.lang.reflect.Method;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.boss.BossBar;

/** Send ordinary, colored literal text without the legacy parser's five redundant
 * style resets per span. The server still owns the bar, viewers and packets. */
final class StaminaTitle {
    private StaminaTitle() {}

    private record Access(Method handle, Method name, Method literal, Method color, Method append) {
        static Access resolve() {
            if (!Bukkit.getBukkitVersion().startsWith("26.3-") || !Bukkit.getVersion().contains("Spigot-"))
                return null;
            try {
                var handle = Class.forName("org.bukkit.craftbukkit.boss.CraftBossBar").getMethod("getHandle");
                var component = Class.forName("net.minecraft.network.chat.Component");
                var literal = component.getMethod("literal", String.class);
                var mutable = literal.getReturnType();
                return new Access(handle, handle.getReturnType().getMethod("setName", component), literal,
                        mutable.getMethod("withColor", int.class), mutable.getMethod("append", component));
            } catch (ReflectiveOperationException | SecurityException | LinkageError unsupported) {
                return null;
            }
        }

        Object span(String text, ChatColor tint) throws ReflectiveOperationException {
            return color.invoke(literal.invoke(null, text), tint.getColor().getRGB() & 0xFFFFFF);
        }
    }

    private static Access access = Access.resolve();

    static boolean set(BossBar bar, ChatColor tint, int amount, int total) {
        Access api = access;
        if (api == null) return false;
        try {
            Object root = api.span("Stamina: ", UiColors.TEXT);
            api.append.invoke(root, api.span(Integer.toString(amount), tint));
            api.append.invoke(root, api.span(" / ", UiColors.DIVIDER));
            api.append.invoke(root, api.span(Integer.toString(total), UiColors.MUTED));
            api.name.invoke(api.handle.invoke(bar), root);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unsupported) {
            access = null;
            return false; // Fall back to the exact Bukkit title, including on this update.
        }
    }
}
