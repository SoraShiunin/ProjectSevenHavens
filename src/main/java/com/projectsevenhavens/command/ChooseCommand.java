package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.OfflineBendingPlayer;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.PlayerChangeElementEvent.Result;
import com.projectsevenhavens.util.TimeUtil;

/**
 * Executor for /b choose. Extends {@link BendingCommand}.
 */
public class ChooseCommand extends BendingCommand {

	private final ElementEdits.Reviews reviews = new ElementEdits.Reviews();
	private final String invalidElement;
	private final String playerNotFound;
	private final String onCooldown;
	private final String chosenCFW;
	private final String chosenAE;
	private final String chosenOtherCFW;
	private final String chosenOtherAE;
	private final long cooldown;

	public ChooseCommand() {
		super("choose", "/b choose [Element] [Player]", ConfigManager.languageConfig.get().getString("Commands.Choose.Description"), new String[] { "choose", "ch" });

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
		if (args.isEmpty()) {
			showMenu(sender, null);
			return;
		}
		boolean confirming = args.getLast().equalsIgnoreCase(ElementEdits.Reviews.FLAG);
		int count = args.size() - (confirming ? 1 : 0);
		if (!correctLength(sender, count, 1, 2)) return;
		boolean admin = count == 2;
		if (admin) {
			if (!sender.hasPermission("bending.admin.choose")) {
				ChatUtil.sendBrandingMessage(sender, noPermissionMessage);
				return;
			}
		} else if (!hasPermission(sender) || !isPlayer(sender)) return;

		Element element = resolve(args.getFirst());
		if (element == null || element == Element.GLOBAL || element instanceof SubElement || admin && element == Element.AVATAR) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + invalidElement);
			return;
		}
		if (!admin && !hasPermission(sender, element.getName().toLowerCase(Locale.ROOT))) return;
		editProfile(sender, admin ? args.get(1) : sender.getName(), playerNotFound, profile -> {
			boolean replaces = !profile.savedElements().isEmpty() || !profile.getSubElements().isEmpty()
					|| !profile.savedBinds().isEmpty();
			if (replaces || confirming) {
				if (!admin && ElementMenu.selectable(element)) {
					showMenu(sender, element.getName());
					return;
				}
				if (admin && !sender.hasPermission("bending.admin.choose") || !eligible(sender, profile, admin)) return;
				String command = "/b choose " + element.getName() + (admin ? " " + profile.getName() : "");
				if (!reviews.confirmed(sender, profile, command, List.of(element), confirming,
						"Replace " + profile.getName() + "'s permanent elements with " + element.getDisplayName()
						+ "? Incompatible hotbar bindings will be removed.")) return;
			}
			choose(sender, profile, element, admin, () -> true);
		});
	}

	private static Element resolve(String name) {
		String key = name.toLowerCase(Locale.ROOT);
		return switch (key) {
			case "a" -> Element.AIR;
			case "e" -> Element.EARTH;
			case "f" -> Element.FIRE;
			case "w" -> Element.WATER;
			case "c" -> Element.CHI;
			default -> Element.getElement(key);
		};
	}

	void showMenu(CommandSender sender, String name) {
		if (!hasPermission(sender) || !isPlayer(sender)) return;
		Player player = (Player) sender;
		Element element = name == null ? null : resolve(name);
		if (name != null && !ElementMenu.selectable(element)) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + invalidElement);
			return;
		}
		if (element != null && !hasPermission(sender, element.getName().toLowerCase(Locale.ROOT))) return;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (!currentProfile(sender, profile) || profile.getPlayer() != player) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + playerNotFound);
			return;
		}
		if (eligible(sender, profile, false)) ElementMenu.open(this, player, profile, element);
	}

	static boolean exempt(Player player) {
		return player != null && (player.hasPermission("bending.command.choose.ignorecooldown")
				|| player.hasPermission("bending.admin.choose"));
	}

	private boolean eligible(CommandSender sender, OfflineBendingPlayer profile, boolean admin) {
		if (profile.isPermaRemoved()) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString(
					admin ? "Commands.Preset.Other.BendingPermanentlyRemoved" : "Commands.Preset.BendingPermanentlyRemoved"));
			return false;
		}
		if (!admin && !profile.getElements().isEmpty() && !sender.hasPermission("bending.command.rechoose")) {
			ChatUtil.sendBrandingMessage(sender, noPermissionMessage);
			return false;
		}
		if (!admin && !exempt((Player) sender) && profile.isOnCooldown("ChooseElement")) {
			ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + onCooldown.replace("%cooldown%",
					TimeUtil.formatTime(profile.getCooldown("ChooseElement") - System.currentTimeMillis())));
			return false;
		}
		return true;
	}

	void confirm(Player player, BendingPlayer profile, Element element, BooleanSupplier current) {
		if (current.getAsBoolean() && hasPermission(player) && hasPermission(player, element.getName().toLowerCase(Locale.ROOT))) {
			choose(player, profile, element, false, current);
		}
	}

	private void choose(CommandSender sender, OfflineBendingPlayer profile, Element element, boolean admin, BooleanSupplier current) {
		if (!eligible(sender, profile, admin)) return;
		String permission = element.getName().toLowerCase(Locale.ROOT);
		Player online = profile instanceof BendingPlayer active ? active.getPlayer() : null;
		if (!ElementEdits.change(sender, profile, element, Result.CHOOSE, () -> currentProfile(sender, profile)
				&& (admin ? sender.hasPermission("bending.admin.choose") : online == sender
				&& sender.hasPermission("bending.command.choose") && sender.hasPermission("bending.command.choose." + permission)
				&& (profile.getElements().isEmpty() || sender.hasPermission("bending.command.rechoose"))
				&& (exempt(online) || !profile.isOnCooldown("ChooseElement"))) && current.getAsBoolean())) return;
		if (!currentProfile(sender, profile)) return;
		// Only a committed change starts recovery. A cancelled choice leaves the old deadline intact.
		if (exempt(online)) {
			if (profile.isOnCooldown("ChooseElement")) profile.removeCooldown("ChooseElement");
		} else if (cooldown > 0) {
			profile.addCooldown("ChooseElement", cooldown, true);
			if (online == null && com.projectsevenhavens.ProjectSevenHavens.isDatabaseCooldownsEnabled()) profile.saveCooldowns();
		}
		boolean vowel = element == Element.AIR || element == Element.EARTH;
		String message = online == sender ? (vowel ? chosenAE : chosenCFW) : (vowel ? chosenOtherAE : chosenOtherCFW);
		ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + message
				.replace("{target}", UiColors.LINK + profile.getName() + UiColors.POSITIVE)
				.replace("{element}", element + element.getType().getBender() + UiColors.POSITIVE));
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

			for (final Element e : Element.getAllElements()) {
				if (e != Element.GLOBAL && e != Element.AVATAR && (sender.hasPermission("bending.admin.choose")
						|| sender.hasPermission("bending.command.choose." + e.getName().toLowerCase(Locale.ROOT)))) l.add(e.getName());
			}
		} else {
			if (sender.hasPermission("bending.admin.choose")) l.addAll(getOnlinePlayerNames(sender));
		}
		return l;
	}
}
