package com.projectsevenhavens.spirit.listeners;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
	private static String compileTemplate(String source, ChatColor color) {
		if (source.isEmpty()) return source;
		int[] tokens = new int[source.length() * 2];
		int count = BloodRules.affinity_template(source.chars().toArray(), tokens);
		var out = new StringBuilder(source.length());
		for (int i = 0; i < count; i++) {
			switch (tokens[i]) {
				case -1 -> out.append(color).append("%1$s").append(ChatColor.RESET);
				case -2 -> out.append("%2$s");
				default -> out.append((char) tokens[i]);
			}
		}
		return out.toString();
	}

	public static void refresh(Player player) {
		var language = ConfigManager.languageConfig.get();
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		var gate2131 = BloodGate.SpiritBendingListener_refresh_gate1.observe(language.getBoolean("Chat.Enable"));
		if (gate2131.probe == 2) gate2131 = gate2131.observe(profile == null);
		if (gate2131.probe == 3) gate2131 = gate2131.observe(profile.getPlayer() != player);
		if (gate2131.probe == 4) gate2131 = gate2131.observe(player.isOnline());
		if (gate2131.accept()) {
			forget(player);
			return;
		}
		String name = "Nonbender";
		ChatColor color = ChatColor.WHITE;
		Element selected = null;
		if (!profile.isPermaRemoved()) {
			var elements = new ArrayList<>(profile.getElements());
			elements.remove(SpiritElement.NEUTRAL);
			boolean avatar = Methods.isAvatar(profile);
			var decision988 = BloodGate.SpiritBendingListener_refresh_decision1.observe(avatar);
			if (decision988.probe == 2) decision988 = decision988.observe(elements.size() == 2);
			if (decision988.probe == 3) decision988 = decision988.observe(profile.hasElement(SpiritElement.DARK));
			if (decision988.probe == 4) decision988 = decision988.observe(profile.hasElement(SpiritElement.LIGHT));
			boolean paired = decision988.accept();
			var decision989 = BloodGate.SpiritBendingListener_refresh_decision2.observe(avatar);
			if (decision989.probe == 2) decision989 = decision989.observe(elements.isEmpty());
			if (decision989.probe == 3) decision989 = decision989.observe(profile.hasElement(SpiritElement.NEUTRAL));
			boolean neutral = decision989.accept();
			switch (BloodRules.affinity_identity(avatar, elements.size(), paired, neutral)) {
				case 1 -> selected = Element.AVATAR;
				case 2 -> selected = SpiritElement.NEUTRAL;
				case 3 -> selected = elements.getFirst();
				case 0 -> {
					for (Element candidate : Element.getAllElements()) {
						if (profile.hasTempElement(candidate)) { selected = candidate; break; }
					}
				}
			}
			if (selected != null) {
				name = selected.getName();
				color = selected.getColor();
			}
		}

		// Spigot supplies the display name and message. Neither belongs inside the format string.
		String template = language.getString("Chat.Format", "<name>: <message>");
		String format = compileTemplate(template, color);
		String prefix = language.getString("Chat.Prefixes." + name, "").replace("%", "%%");
		// A display name already carries its own icon. Also cover prefix-only chat formats.
		var liveBranch613 = BloodGate.SpiritBendingListener_refresh_branch1.observe(selected != null);
		if (liveBranch613.probe == 2) liveBranch613 = liveBranch613.observe(format.contains("%1$s"));
		if (liveBranch613.accept()) prefix = selected.withIcon(prefix);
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
