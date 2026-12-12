package com.projectsevenhavens.command;

import java.util.ArrayList;
import java.util.List;

import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.PlayerChangeElementEvent.Result;

/**
 * Executor for /b remove. Extends {@link BendingCommand}.
 */
public class RemoveCommand extends BendingCommand {

	private final String succesfullyRemovedElementSelf, wrongElementSelf, invalidElement, playerNotFound, wrongElementTarget,
			succesfullyRemovedElementTarget, succesfullyRemovedElementTargetConfirm, succesfullyRemovedAllElementsTarget,
			succesfullyRemovedAllElementsTargetConfirm, noElements, noElementsTarget, noElementsTargetTemps;

	public RemoveCommand() {
		super("remove", "/b remove <Element> or /b remove <Player> [Element|all]", ConfigManager.languageConfig.get().getString("Commands.Remove.Description"), new String[] { "remove", "rm" });

		this.succesfullyRemovedElementSelf = ConfigManager.languageConfig.get().getString("Commands.Remove.RemovedElement");
		this.succesfullyRemovedAllElementsTarget = ConfigManager.languageConfig.get().getString("Commands.Remove.Other.RemovedAllElements");
		this.succesfullyRemovedAllElementsTargetConfirm = ConfigManager.languageConfig.get().getString("Commands.Remove.Other.RemovedAllElementsConfirm");
		this.succesfullyRemovedElementTarget = ConfigManager.languageConfig.get().getString("Commands.Remove.Other.RemovedElement");
		this.succesfullyRemovedElementTargetConfirm = ConfigManager.languageConfig.get().getString("Commands.Remove.Other.RemovedElementConfirm");
		this.invalidElement = ConfigManager.languageConfig.get().getString("Commands.Remove.InvalidElement");
		this.wrongElementSelf = ConfigManager.languageConfig.get().getString("Commands.Remove.WrongElement");
		this.wrongElementTarget = ConfigManager.languageConfig.get().getString("Commands.Remove.Other.WrongElement");
		this.playerNotFound = ConfigManager.languageConfig.get().getString("Commands.Remove.PlayerNotFound");
		this.noElements = ConfigManager.languageConfig.get().getString("Commands.Remove.NoElements");
		this.noElementsTarget = ConfigManager.languageConfig.get().getString("Commands.Remove.Other.NoElements");
		this.noElementsTargetTemps = ConfigManager.languageConfig.get().getString("Commands.Remove.Other.NoElementsWithTemps");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!hasPermission(sender) || !correctLength(sender, args.size(), 1, 2)) return;
		Element ownElement = args.size() == 1 ? Element.fromString(args.getFirst()) : null;
		if (ownElement != null && !isPlayer(sender)) return;
		boolean all = ownElement == null && (args.size() == 1 || args.get(1).equalsIgnoreCase("all"));
		Element element = all ? null : ownElement != null ? ownElement : Element.fromString(args.get(1));
		if (!all && (element == null || element == Element.GLOBAL)) {
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + invalidElement);
			return;
		}
		editProfile(sender, ownElement == null ? args.getFirst() : sender.getName(), playerNotFound, profile -> {
			if (!hasPermission(sender)) return;
			Player online = profile instanceof BendingPlayer active ? active.getPlayer() : null;
			boolean self = online == sender;
			if (ownElement != null && !self) return;
			if (all) {
				if (profile.getElements().isEmpty() && profile.getSubElements().isEmpty()) {
					String message = profile.hasTempElements() ? noElementsTargetTemps : self ? noElements : noElementsTarget;
					ChatUtil.sendBrandingMessage(sender, ChatColor.RED + message.replace("{target}", profile.getName()));
					return;
				}
			} else if (profile.hasTempElement(element)
					&& (profile.getTempElements().containsKey(element) || profile.getTempSubElements().containsKey(element))) {
				TempCommand.TEMP_COMMAND.removeElement(element, profile, sender, false);
				return;
			} else if (!(element instanceof SubElement ? profile.getSubElements().contains(element) : profile.getElements().contains(element))) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + (self ? wrongElementSelf : wrongElementTarget)
						.replace("{target}", profile.getName()));
				return;
			}
			if (!ElementEdits.change(sender, profile, element, Result.REMOVE, () -> currentProfile(sender, profile)
					&& sender.hasPermission("bending.command.remove"))) return;
			String color = all ? ChatColor.YELLOW.toString() : element.getColor().toString();
			String label = all ? "" : element.toString() + element.getType().getBending();
			if (!self) ChatUtil.sendBrandingMessage(sender, color + (all ? succesfullyRemovedAllElementsTargetConfirm : succesfullyRemovedElementTargetConfirm)
					.replace("{element}", label).replace("{target}", ChatColor.DARK_AQUA + profile.getName() + color));
			if (online != null) ChatUtil.sendBrandingMessage(online, color + (all ? succesfullyRemovedAllElementsTarget
					: self ? succesfullyRemovedElementSelf : succesfullyRemovedElementTarget)
					.replace("{element}", label).replace("{sender}", ChatColor.DARK_AQUA + sender.getName() + color));
		});
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (args.size() >= 2 || !sender.hasPermission("bending.command.remove")) return new ArrayList<>();
		List<String> result = args.isEmpty() ? getOnlinePlayerNames(sender) : new ArrayList<>();
		if (!args.isEmpty()) result.add("all");
		if (!args.isEmpty() || sender instanceof Player) {
			for (Element element : Element.getAllElements()) if (element != Element.GLOBAL) result.add(element.getName());
			for (SubElement child : Element.getAllSubElements()) result.add(child.getName());
		}
		return result;
	}
}
