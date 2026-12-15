package com.projectsevenhavens.spirit.listeners;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.utilities.Methods;

import net.md_5.bungee.api.ChatColor;

/** Resolve permissions, element grants and owner templates on the main thread. */
public class SpiritBendingListener implements Listener {
	private static final Map<Player, String> FORMATS = Collections.synchronizedMap(new IdentityHashMap<>());
	private static final Pattern ELEMENT = Pattern.compile("(?i)\\{element}");
	private static final Pattern COLOR = Pattern.compile("(?i)\\{element_?color}");
	private static final Pattern PERCENT = Pattern.compile("%%|%(?:[12]\\$)?s|%");

	public static void refresh(Player player) {
		var language = ConfigManager.languageConfig.get();
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (!language.getBoolean("Chat.Enable") || profile == null || profile.getPlayer() != player || !player.isOnline()) {
			forget(player);
			return;
		}
		String name = "Nonbender";
		ChatColor color = ChatColor.WHITE;
		Element selected = null;
		if (!profile.isPermaRemoved()) {
			var elements = new ArrayList<>(profile.getElements());
			elements.remove(SpiritElement.NEUTRAL);
			if (Methods.isAvatar(profile)) selected = Element.AVATAR;
			else if (elements.size() == 2 && profile.hasElement(SpiritElement.DARK)
					&& profile.hasElement(SpiritElement.LIGHT)) selected = SpiritElement.NEUTRAL;
			else if (!elements.isEmpty()) selected = elements.getFirst();
			else if (profile.hasElement(SpiritElement.NEUTRAL)) selected = SpiritElement.NEUTRAL;
			else for (Element candidate : Element.getAllElements()) {
				if (profile.hasTempElement(candidate)) { selected = candidate; break; }
			}
			if (selected != null) {
				name = selected.getName();
				color = selected.getColor();
			}
		}

		// Spigot supplies the display name and message. Neither belongs inside the format string.
		String template = language.getString("Chat.Format", "<name>: <message>");
		String format = PERCENT.matcher(template).replaceAll(match ->
				Matcher.quoteReplacement(match.group().equals("%") ? "%%" : match.group()));
		format = format.replace("<message>", "%2$s").replace("<name>", color + "%1$s" + ChatColor.RESET);
		String prefix = language.getString("Chat.Prefixes." + name, "").replace("%", "%%");
		// A display name already carries its own icon. Also cover prefix-only chat formats.
		if (selected != null && !format.contains("%1$s")) prefix = selected.withIcon(prefix);
		format = ELEMENT.matcher(format).replaceAll(Matcher.quoteReplacement(color + prefix + ChatColor.RESET));
		format = COLOR.matcher(format).replaceAll(Matcher.quoteReplacement(color.toString()));
		FORMATS.put(player, format);
	}

	public static void forget(Player player) {
		FORMATS.remove(player);
	}

	public static void clear() {
		FORMATS.clear();
	}

	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onPlayerChat(final AsyncPlayerChatEvent event) {
		format(event);
	}

	public static void format(AsyncPlayerChatEvent event) {
		String format = FORMATS.get(event.getPlayer());
		if (format != null) event.setFormat(format);
	}
}
