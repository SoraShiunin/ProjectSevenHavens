package com.projectsevenhavens.hooks;

import com.projectsevenhavens.util.BloodRules;

import static java.util.stream.Collectors.joining;

import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.TimeUtil;
import me.clip.placeholderapi.PlaceholderAPI;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;

import java.util.Arrays;
import java.util.List;

public class PlaceholderAPIHook extends PlaceholderExpansion {

	private final ProjectSevenHavens plugin;

	public PlaceholderAPIHook(final ProjectSevenHavens plugin) {
		this.plugin = plugin;
	}

	private static int slot(BendingPlayer player, String token) {
		int current = player.getCurrentSlot();
		boolean explicit = !token.equals("slot");
		if (explicit && token.length() != 5) return -1;
		int digit = explicit ? Character.digit(token.charAt(4), 10) : 0;
		return digit < 0 ? -1 : BloodRules.records_slot(current, explicit, digit);
	}

	private static String cooldown(BendingPlayer player, String key) {
		return TimeUtil.formatTime(BloodRules.records_remaining(player.getCooldown(key), System.currentTimeMillis()));
	}

	@Override
	public String onPlaceholderRequest(final Player player, final String params) {
		if (player == null) return "";
		if (params.startsWith("spirit_")) {
			return com.projectsevenhavens.spirit.utilities.SpiritPlaceholder.resolve(player, params.substring("spirit_".length()));
		}
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return "";
		}

		if (params.startsWith("slot")) {
			int index = slot(bPlayer, params);
			if (index < 0) return null;
			final String ability = bPlayer.getAbilities().get(index);
			final CoreAbility coreAbil = CoreAbility.getAbility(ability);
			if (coreAbil == null) {
				return "";
			}
			return coreAbil.getElement().getColor() + coreAbil.getName();
		} else if (params.equals("element") || params.equals("elementcolor") || params.equals("element_title") || params.equals("element_prefix")) {
			String e = "Nonbender";
			ChatColor c = ChatColor.WHITE;
			String title = ConfigManager.languageConfig.get().getString("Chat.Prefixes.Nonbender", c + "[Nonbender]");
			boolean grant = player.hasPermission("bending.avatar");
			boolean air = !grant && bPlayer.hasElement(Element.AIR);
			boolean earth = air && bPlayer.hasElement(Element.EARTH);
			boolean fire = earth && bPlayer.hasElement(Element.FIRE);
			boolean water = fire && bPlayer.hasElement(Element.WATER);
			int identity = BloodRules.records_identity(false, bPlayer.getElements().size(), grant, air, earth, fire, water);
			if (identity == 2) {
				c = Element.AVATAR.getColor();
				e = Element.AVATAR.getName();
				title = ConfigManager.languageConfig.get().getString("Chat.Prefixes.Avatar", c + "[Avatar]");
			} else if (identity == 1) {
				c = bPlayer.getElements().get(0).getColor();
				e = bPlayer.getElements().get(0).getName();
				title = ConfigManager.languageConfig.get().getString("Chat.Prefixes." + e, c + "[" + e + "]");
			}
			if (params.equals("element")) {
				return e;
			} else if (params.equals("elementcolor")) {
				return c.toString();
			} else {
				return title;
			}
		} else if (params.equals("elements")) {
			return bPlayer.getElements().stream().map(item -> item.getColor() + item.getName()).collect(joining(" "));
		} else if (params.equals("subelements")) {
			return bPlayer.getSubElements().stream().map(item -> item.getColor() + item.getName()).collect(joining(" "));
		} else if (params.startsWith("cooldown_")) {
			String string = params.substring("cooldown_".length());

			if (string.startsWith("slot")) {
				int index = slot(bPlayer, string);
				if (index < 0) return null;
				final String ability = bPlayer.getAbilities().get(index);
				return cooldown(bPlayer, ability);
			} else if (string.equals("choose") || string.equals("rechoose")) {
				return cooldown(bPlayer, "RechooseCooldown");
			} else {
				CoreAbility abil = CoreAbility.getAbility(string);
				if (abil != null) {
					return cooldown(bPlayer, abil.getName());
				}
			}
		}

		return null;
	}

	@Override
	public boolean persist() {
		return true;
	}

	@Override
	public boolean canRegister() {
		return Bukkit.getPluginManager().isPluginEnabled("ProjectSevenHavens");
	}

	@Override
	public String getAuthor() {
		return this.plugin.getDescription().getAuthors().toString();
	}

	@Override
	public String getIdentifier() {
		return "projectsevenhavens";
	}

	@Override
	public String getVersion() {
		return this.plugin.getDescription().getVersion();
	}

	@Override
	public List<String> getPlaceholders() {
		return Arrays.asList("slot", "slot1", "slot2", "slot3", "slot4", "slot5", "slot6", "slot7", "slot8", "slot9",
				"element", "elementcolor", "elements", "subelements", "element_prefix",
				"cooldown_<ability>", "cooldown_slot", "cooldown_slot<1-9>", "cooldown_choose");
	}
}
