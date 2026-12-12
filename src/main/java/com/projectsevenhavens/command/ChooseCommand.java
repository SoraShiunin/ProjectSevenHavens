package com.projectsevenhavens.command;

import java.util.ArrayList;
import java.util.List;

import com.projectsevenhavens.util.ChatUtil;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.PlayerChangeElementEvent.Result;
import com.projectsevenhavens.util.TimeUtil;

/**
 * Executor for /b choose. Extends {@link BendingCommand}.
 */
public class ChooseCommand extends BendingCommand {

	private final String invalidElement;
	private final String playerNotFound;
	private final String onCooldown;
	private final String chosenCFW;
	private final String chosenAE;
	private final String chosenOtherCFW;
	private final String chosenOtherAE;
	private final long cooldown;

	public ChooseCommand() {
		super("choose", "/b choose <Element> [Player]", ConfigManager.languageConfig.get().getString("Commands.Choose.Description"), new String[] { "choose", "ch" });

		this.playerNotFound = ConfigManager.languageConfig.get().getString("Commands.Choose.PlayerNotFound");
		this.invalidElement = ConfigManager.languageConfig.get().getString("Commands.Choose.InvalidElement");
		this.onCooldown = ConfigManager.languageConfig.get().getString("Commands.Choose.OnCooldown");
		this.chosenCFW = ConfigManager.languageConfig.get().getString("Commands.Choose.SuccessfullyChosenCFW");
		this.chosenAE = ConfigManager.languageConfig.get().getString("Commands.Choose.SuccessfullyChosenAE");
		this.chosenOtherCFW = ConfigManager.languageConfig.get().getString("Commands.Choose.Other.SuccessfullyChosenCFW");
		this.chosenOtherAE = ConfigManager.languageConfig.get().getString("Commands.Choose.Other.SuccessfullyChosenAE");
		this.cooldown = ConfigManager.defaultConfig.get().getLong("Properties.ChooseCooldown");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!correctLength(sender, args.size(), 1, 2)) return;
		boolean admin = args.size() == 2;
		if (admin) {
			if (!sender.hasPermission("bending.admin.choose")) {
				ChatUtil.sendBrandingMessage(sender, noPermissionMessage);
				return;
			}
		} else if (!hasPermission(sender) || !isPlayer(sender)) return;

		String key = args.getFirst().toLowerCase(java.util.Locale.ROOT);
		Element element = switch (key) {
			case "a" -> Element.AIR;
			case "e" -> Element.EARTH;
			case "f" -> Element.FIRE;
			case "w" -> Element.WATER;
			case "c" -> Element.CHI;
			default -> Element.getElement(key);
		};
		if (element == null || element == Element.GLOBAL || element instanceof SubElement || admin && element == Element.AVATAR) {
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + invalidElement);
			return;
		}
		String permission = element.getName().toLowerCase(java.util.Locale.ROOT);
		if (!admin && !hasPermission(sender, permission)) return;
		editProfile(sender, admin ? args.get(1) : sender.getName(), playerNotFound, profile -> {
			if (profile.isPermaRemoved()) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + ConfigManager.languageConfig.get().getString(
						admin ? "Commands.Preset.Other.BendingPermanentlyRemoved" : "Commands.Preset.BendingPermanentlyRemoved"));
				return;
			}
			if (!admin && !profile.getElements().isEmpty() && !sender.hasPermission("bending.command.rechoose")) {
				ChatUtil.sendBrandingMessage(sender, noPermissionMessage);
				return;
			}
			Player online = profile instanceof BendingPlayer active ? active.getPlayer() : null;
			boolean exempt = online != null && (online.hasPermission("bending.command.choose.ignorecooldown")
					|| online.hasPermission("bending.admin.choose"));
			if (!admin && !exempt && profile.isOnCooldown("ChooseElement")) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + onCooldown.replace("%cooldown%",
						TimeUtil.formatTime(profile.getCooldown("ChooseElement") - System.currentTimeMillis())));
				return;
			}
			if (!ElementEdits.change(sender, profile, element, Result.CHOOSE, () -> currentProfile(sender, profile)
					&& (admin ? sender.hasPermission("bending.admin.choose") : online == sender
					&& sender.hasPermission("bending.command.choose") && sender.hasPermission("bending.command.choose." + permission)
					&& (profile.getElements().isEmpty() || sender.hasPermission("bending.command.rechoose"))))) return;
			if (!currentProfile(sender, profile)) return;
			// Only a committed change starts recovery. A cancelled choice leaves the old deadline intact.
			if (exempt) {
				if (profile.isOnCooldown("ChooseElement")) profile.removeCooldown("ChooseElement");
			} else if (cooldown > 0) {
				profile.addCooldown("ChooseElement", cooldown, true);
				if (online == null && com.projectsevenhavens.ProjectSevenHavens.isDatabaseCooldownsEnabled()) profile.saveCooldowns();
			}
			boolean vowel = element == Element.AIR || element == Element.EARTH;
			String message = online == sender ? (vowel ? chosenAE : chosenCFW) : (vowel ? chosenOtherAE : chosenOtherCFW);
			ChatUtil.sendBrandingMessage(sender, element.getColor() + message
					.replace("{target}", ChatColor.DARK_AQUA + profile.getName() + element.getColor())
					.replace("{element}", element.getName() + element.getType().getBender()));
		});
	}

	public static boolean isVowel(final char c) {
		return "AEIOUaeiou".indexOf(c) != -1;
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (args.size() >= 2 || !sender.hasPermission("bending.command.choose") && !sender.hasPermission("bending.admin.choose")) {
			return new ArrayList<>();
		}

		final List<String> l = new ArrayList<String>();
		if (args.size() == 0) {

			l.add("Air");
			l.add("Earth");
			l.add("Fire");
			l.add("Water");
			l.add("Chi");
			for (final Element e : Element.getAddonElements()) {
				l.add(e.getName());
			}
		} else {
			if (sender.hasPermission("bending.admin.choose")) l.addAll(getOnlinePlayerNames(sender));
		}
		return l;
	}
}
