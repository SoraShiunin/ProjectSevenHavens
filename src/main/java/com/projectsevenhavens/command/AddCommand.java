package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
		var liveBranch131 = BloodGate.AddCommand_execute_branch1.observe(all);
		if (liveBranch131.probe == 2) liveBranch131 = liveBranch131.observe(requested == null);
		if (liveBranch131.probe == 3) liveBranch131 = liveBranch131.observe(requested == Element.GLOBAL);
		if (liveBranch131.accept()) {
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
			var liveBranch132 = BloodGate.AddCommand_execute_branch2.observe(other);
			if (liveBranch132.probe == 2) liveBranch132 = liveBranch132.observe(self);
			if (liveBranch132.probe == 3) liveBranch132 = liveBranch132.observe(sender.hasPermission(base));
			if (liveBranch132.accept()) return;
			List<Element> wanted = all ? Arrays.asList(Element.getAllElements())
					: requested == Element.AVATAR ? ElementEdits.AVATAR : List.of(requested);
			var allowed = wanted.stream().filter(e -> e != Element.GLOBAL && e != Element.AVATAR && mayAdd(sender, e)).toList();
			// A temporary grant does not count as a permanent one.
			var existing = profile.savedElements();
			int[] owned = allowed.stream().mapToInt(e -> (e instanceof SubElement
					? profile.getSubElements().contains(e) : existing.contains(e)) ? 1 : 0).toArray();
			int[] indices = new int[owned.length];
			int plan = BloodRules.commands_grants(multiple, owned, indices);
			var grants = java.util.stream.IntStream.range(0, Math.abs(plan)).mapToObj(i -> allowed.get(indices[i])).toList();
			if (plan < 0) {
				String command = "/b add " + (all ? "all" : "avatar") + (other ? " " + profile.getName() : "");
				String names = String.join(", ", grants.stream().map(Element::getDisplayName).toList());
				if (!reviews.confirmed(sender, profile, command, grants, confirming,
						"Give " + profile.getName() + " these permanent elements? " + names)) return;
			}
			List<String> added = new ArrayList<>();
			for (Element element : grants) {
				if (ElementEdits.change(sender, profile, element, Result.ADD, () -> currentProfile(sender, profile)
						&& sender.hasPermission(base) && mayAdd(sender, element))) added.add(element.toString());
				var liveBranch133 = BloodGate.AddCommand_execute_branch3.observe(currentProfile(sender, profile));
				if (liveBranch133.probe == 2) liveBranch133 = liveBranch133.observe(profile.isPermaRemoved());
				if (liveBranch133.accept()) return;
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
		var liveBranch134 = BloodGate.AddCommand_getTabCompletion_branch1.observe(args.isEmpty());
		if (liveBranch134.probe == 2) liveBranch134 = liveBranch134.observe(others);
		if (liveBranch134.probe == 3) liveBranch134 = liveBranch134.observe(sender.hasPermission("bending.command.add"));
		if (liveBranch134.accept()) return List.of();
		List<String> result = new ArrayList<>();
		for (Element element : Element.getAllElements()) {
			var liveBranch135 = BloodGate.AddCommand_getTabCompletion_branch2.observe(element != Element.GLOBAL);
			if (liveBranch135.probe == 2) liveBranch135 = liveBranch135.observe(mayAdd(sender, element));
			if (liveBranch135.accept()) result.add(element.getName());
		}
		if (!result.isEmpty()) result.add("all");
		for (SubElement child : Element.getAllSubElements()) if (mayAdd(sender, child)) result.add(child.getName());
		return result;
	}
}
