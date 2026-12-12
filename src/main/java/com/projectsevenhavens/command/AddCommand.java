package com.projectsevenhavens.command;

import java.util.ArrayList;
import java.util.Arrays;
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

/**
 * Executor for /b add. Extends {@link BendingCommand}.
 */
public class AddCommand extends BendingCommand {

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
		super("add", "/b add <Element/SubElement> [Player]", ConfigManager.languageConfig.get().getString("Commands.Add.Description"), new String[] { "add", "a" });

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
		if (!correctLength(sender, args.size(), 1, 2)) return;
		boolean other = args.size() == 2;
		if (other ? !hasPermission(sender, "others") : !hasPermission(sender) || !isPlayer(sender)) return;
		boolean all = args.getFirst().equalsIgnoreCase("all");
		Element requested = all ? null : Element.fromString(args.getFirst());
		if (!all && (requested == null || requested == Element.GLOBAL)) {
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + invalidElement);
			return;
		}
		editProfile(sender, other ? args.get(1) : sender.getName(), playerNotFound, profile -> {
			if (profile.isPermaRemoved()) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + ConfigManager.languageConfig.get().getString("Commands.Preset.Other.BendingPermanentlyRemoved"));
				return;
			}
			Player online = profile instanceof BendingPlayer active ? active.getPlayer() : null;
			boolean self = online == sender;
			String base = other ? "bending.command.add.others" : "bending.command.add";
			if (!other && !self || !sender.hasPermission(base)) return;
			List<Element> wanted = all ? Arrays.asList(Element.getAllElements())
					: requested == Element.AVATAR ? ElementEdits.AVATAR : List.of(requested);
			List<String> added = new ArrayList<>();
			boolean attempted = false;
			boolean allowed = false;
			for (Element element : wanted) {
				if (element == Element.GLOBAL || element == Element.AVATAR) continue;
				if (!mayAdd(sender, element)) continue;
				allowed = true;
				// Temporary access must not prevent a permanent grant or promote unrelated children.
				if (element instanceof SubElement ? profile.getSubElements().contains(element) : profile.getElements().contains(element)) continue;
				attempted = true;
				if (ElementEdits.change(sender, profile, element, Result.ADD, () -> currentProfile(sender, profile)
						&& sender.hasPermission(base) && mayAdd(sender, element))) added.add(element.toString());
				if (!currentProfile(sender, profile) || profile.isPermaRemoved()) return;
			}
			String target = ChatColor.DARK_AQUA + profile.getName() + ChatColor.YELLOW;
			boolean multiple = all || requested == Element.AVATAR;
			if (!allowed) {
				ChatUtil.sendBrandingMessage(sender, noPermissionMessage);
			} else if (added.isEmpty()) {
				if (attempted) return;
				String message = multiple ? (self ? alreadyHasAllElements : alreadyHasAllElementsOther)
						: requested instanceof SubElement ? (self ? alreadyHasSubElement : alreadyHasSubElementOther)
						: (self ? alreadyHasElement : alreadyHasElementOther);
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + message.replace("{target}", target));
			} else if (multiple) {
				String names = String.join(ChatColor.YELLOW + ", ", added);
				if (!self) ChatUtil.sendBrandingMessage(sender, ChatColor.YELLOW + addedOtherAll.replace("{target}", target) + names);
				if (online != null) ChatUtil.sendBrandingMessage(online, ChatColor.YELLOW + addedAll + names);
			} else {
				boolean vowel = requested == Element.AIR || requested == Element.EARTH;
				String label = requested.toString() + requested.getType().getBender();
				if (!self) ChatUtil.sendBrandingMessage(sender, requested.getColor() + (vowel ? addedOtherAE : addedOtherCFW)
						.replace("{target}", ChatColor.DARK_AQUA + profile.getName() + requested.getColor()).replace("{element}", label));
				if (online != null) ChatUtil.sendBrandingMessage(online, requested.getColor() + (vowel ? addedAE : addedCFW).replace("{element}", label));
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
