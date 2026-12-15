package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.PlayerChangeElementEvent.Result;

/**
 * Executor for /b add. Extends {@link BendingCommand}.
 */
public class AddCommand extends BendingCommand {

	private final ElementEdits.Reviews reviews = new ElementEdits.Reviews();
	private final String playerNotFound;
	private final String invalidElement;
	private final String addedOtherCFW;
	private final String addedOtherAE;
	private final String addedCFW;
	private final String addedAE;
	private final String alreadyHasElementOther;
	private final String alreadyHasElement;
	private final String alreadyHasSubElementOther;
	private final String alreadyHasSubElement;
	private final String addedOtherAll;
	private final String addedAll;
	private final String alreadyHasAllElementsOther;
	private final String alreadyHasAllElements;

	public AddCommand() {
		super("add", "/b add <element|subelement|avatar|all> [player]", ConfigManager.languageConfig.get().getString("Commands.Add.Description"), new String[] { "add", "a" });

		this.playerNotFound = ConfigManager.languageConfig.get().getString("Commands.Add.PlayerNotFound");
		this.invalidElement = ConfigManager.languageConfig.get().getString("Commands.Add.InvalidElement");
		this.addedOtherCFW = ConfigManager.languageConfig.get().getString("Commands.Add.Other.SuccessfullyAddedCFW");
		this.addedOtherAE = ConfigManager.languageConfig.get().getString("Commands.Add.Other.SuccessfullyAddedAE");
		this.addedCFW = ConfigManager.languageConfig.get().getString("Commands.Add.SuccessfullyAddedCFW");
		this.addedAE = ConfigManager.languageConfig.get().getString("Commands.Add.SuccessfullyAddedAE");
		this.addedOtherAll = ConfigManager.languageConfig.get().getString("Commands.Add.Other.SuccessfullyAddedAll");
		this.addedAll = ConfigManager.languageConfig.get().getString("Commands.Add.SuccessfullyAddedAll");
		this.alreadyHasElementOther = ConfigManager.languageConfig.get().getString("Commands.Add.Other.AlreadyHasElement");
		this.alreadyHasElement = ConfigManager.languageConfig.get().getString("Commands.Add.AlreadyHasElement");
		this.alreadyHasSubElementOther = ConfigManager.languageConfig.get().getString("Commands.Add.Other.AlreadyHasSubElement");
		this.alreadyHasSubElement = ConfigManager.languageConfig.get().getString("Commands.Add.AlreadyHasSubElement");
		this.alreadyHasAllElementsOther = ConfigManager.languageConfig.get().getString("Commands.Add.Other.AlreadyHasAllElements");
		this.alreadyHasAllElements = ConfigManager.languageConfig.get().getString("Commands.Add.AlreadyHasAllElements");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		boolean confirming = !args.isEmpty() && args.getLast().equalsIgnoreCase(ElementEdits.Reviews.FLAG);
		int count = args.size() - (confirming ? 1 : 0);
		if (!correctLength(sender, count, 1, 2)) return;
		boolean other = count == 2;
		if (other ? !hasPermission(sender, "others") : !hasPermission(sender) || !isPlayer(sender)) return;
		boolean all = args.getFirst().equalsIgnoreCase("all");
		Element requested = all ? null : Element.fromString(args.getFirst());
		if (!all && (requested == null || requested == Element.GLOBAL)) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + invalidElement);
			return;
		}
		boolean multiple = all || requested == Element.AVATAR;
		if (confirming && !multiple) {
			help(sender, false);
			return;
		}
		editProfile(sender, other ? args.get(1) : sender.getName(), playerNotFound, profile -> {
			if (profile.isPermaRemoved()) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Preset.Other.BendingPermanentlyRemoved"));
				return;
			}
			Player online = profile instanceof BendingPlayer active ? active.getPlayer() : null;
			boolean self = online == sender;
			String base = other ? "bending.command.add.others" : "bending.command.add";
			if (!other && !self || !sender.hasPermission(base)) return;
			List<Element> wanted = all ? Arrays.asList(Element.getAllElements())
					: requested == Element.AVATAR ? ElementEdits.AVATAR : List.of(requested);
			var allowed = wanted.stream().filter(e -> e != Element.GLOBAL && e != Element.AVATAR && mayAdd(sender, e)).toList();
			// A temporary grant does not count as a permanent one.
			var existing = profile.savedElements();
			var grants = allowed.stream().filter(e -> e instanceof SubElement
					? !profile.getSubElements().contains(e) : !existing.contains(e)).toList();
			if (multiple && !grants.isEmpty()) {
				String command = "/b add " + (all ? "all" : "avatar") + (other ? " " + profile.getName() : "");
				String names = String.join(", ", grants.stream().map(Element::getDisplayName).toList());
				if (!reviews.confirmed(sender, profile, command, grants, confirming,
						"Give " + profile.getName() + " these permanent elements? " + names)) return;
			}
			List<String> added = new ArrayList<>();
			for (Element element : grants) {
				if (ElementEdits.change(sender, profile, element, Result.ADD, () -> currentProfile(sender, profile)
						&& sender.hasPermission(base) && mayAdd(sender, element))) added.add(element.toString());
				if (!currentProfile(sender, profile) || profile.isPermaRemoved()) return;
			}
			String target = UiColors.LINK + profile.getName() + UiColors.POSITIVE;
			if (allowed.isEmpty()) {
				ChatUtil.sendBrandingMessage(sender, noPermissionMessage);
			} else if (added.isEmpty()) {
				if (!grants.isEmpty()) return;
				String message = multiple ? (self ? alreadyHasAllElements : alreadyHasAllElementsOther)
						: requested instanceof SubElement ? (self ? alreadyHasSubElement : alreadyHasSubElementOther)
						: (self ? alreadyHasElement : alreadyHasElementOther);
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + message.replace("{target}", target));
			} else if (multiple) {
				String names = String.join(UiColors.DIVIDER + ", ", added);
				if (!self) ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + addedOtherAll.replace("{target}", target) + names);
				if (online != null) ChatUtil.sendBrandingMessage(online, UiColors.POSITIVE + addedAll + names);
			} else {
				boolean vowel = requested == Element.AIR || requested == Element.EARTH;
				String label = requested.toString() + requested.getType().getBender() + UiColors.POSITIVE;
				if (!self) ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + (vowel ? addedOtherAE : addedOtherCFW)
						.replace("{target}", UiColors.LINK + profile.getName() + UiColors.POSITIVE).replace("{element}", label));
				if (online != null) ChatUtil.sendBrandingMessage(online, UiColors.POSITIVE + (vowel ? addedAE : addedCFW).replace("{element}", label));
			}
		});
	}

	private static boolean mayAdd(CommandSender sender, Element element) {
		return sender.hasPermission("bending.command.add." + element.getName().toLowerCase(java.util.Locale.ROOT))
				|| !(element instanceof SubElement) && sender.hasPermission("bending.command.add.avatar");
	}

	public static boolean isVowel(final char c) {
		return "AEIOUaeiou".indexOf(c) != -1;
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		boolean others = sender.hasPermission("bending.command.add.others");
		if (args.size() == 1 && others) return getOnlinePlayerNames(sender);
		if (!args.isEmpty() || !others && !sender.hasPermission("bending.command.add")) return List.of();
		List<String> result = new ArrayList<>();
		for (Element element : Element.getAllElements()) {
			if (element != Element.GLOBAL && mayAdd(sender, element)) result.add(element.getName());
		}
		if (!result.isEmpty()) result.add("all");
		for (SubElement child : Element.getAllSubElements()) if (mayAdd(sender, child)) result.add(child.getName());
		return result;
	}
}
