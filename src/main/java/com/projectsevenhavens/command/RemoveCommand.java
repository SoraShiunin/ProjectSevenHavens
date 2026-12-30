package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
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
 * Executor for /b remove. Extends {@link BendingCommand}.
 */
public class RemoveCommand extends BendingCommand {

	private final String succesfullyRemovedElementSelf, wrongElementSelf, invalidElement, playerNotFound, wrongElementTarget,
			succesfullyRemovedElementTarget, succesfullyRemovedElementTargetConfirm, succesfullyRemovedAllElementsTarget,
			succesfullyRemovedAllElementsTargetConfirm, noElements, noElementsTarget, noElementsTargetTemps;

	public RemoveCommand() {
		super("remove", "/b remove <element|all> or /b remove <player> [element|all]", ConfigManager.languageConfig.get().getString("Commands.Remove.Description"), new String[] { "remove", "rm" });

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
		var liveBranch241 = BloodGate.RemoveCommand_execute_branch1.observe(hasPermission(sender));
		if (liveBranch241.probe == 2) liveBranch241 = liveBranch241.observe(correctLength(sender, args.size(), 1, 2));
		if (liveBranch241.accept()) return;
		boolean ownAll = args.size() == 1 && args.getFirst().equalsIgnoreCase("all");
		Element ownElement = args.size() == 1 && !ownAll ? Element.fromString(args.getFirst()) : null;
		int request = BloodRules.choices_remove_request(args.size(), ownAll, ownElement != null,
				args.size() == 2 && args.get(1).equalsIgnoreCase("all"));
		boolean own = request <= 2;
		var liveBranch242 = BloodGate.RemoveCommand_execute_branch2.observe(own);
		if (liveBranch242.probe == 2) liveBranch242 = liveBranch242.observe(isPlayer(sender));
		if (liveBranch242.accept()) return;
		boolean all = request == 1 || request == 3;
		Element element = request == 4 ? Element.fromString(args.get(1)) : ownElement;
		var liveBranch243 = BloodGate.RemoveCommand_execute_branch3.observe(all);
		if (liveBranch243.probe == 2) liveBranch243 = liveBranch243.observe(element == null);
		if (liveBranch243.probe == 3) liveBranch243 = liveBranch243.observe(element == Element.GLOBAL);
		if (liveBranch243.accept()) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + invalidElement);
			return;
		}
		editProfile(sender, own ? sender.getName() : args.getFirst(), playerNotFound, profile -> {
			if (!hasPermission(sender)) return;
			Player online = profile instanceof BendingPlayer active ? active.getPlayer() : null;
			boolean self = online == sender;
			if (own && !self) return;
			boolean parents = all && !profile.getElements().isEmpty();
			boolean children = all && !parents && !profile.getSubElements().isEmpty();
			boolean temporary = all ? !parents && !children && profile.hasTempElements() : profile.hasTempElement(element);
			boolean recorded = !all && temporary && (profile.getTempElements().containsKey(element)
					|| profile.getTempSubElements().containsKey(element));
			boolean permanent = !all && !recorded && (element instanceof SubElement
					? profile.getSubElements().contains(element) : profile.getElements().contains(element));
			int[] notices = new int[2];
			int route = BloodRules.latch_remove(all, parents, children, temporary, recorded, permanent, self, online != null, notices);
			if (route == -3) {
				TempCommand.TEMP_COMMAND.removeElement(element, profile, sender, false);
				return;
			}
			if (route < 0) {
				String message = switch (route) {
					case -1 -> noElementsTargetTemps;
					case -2 -> noElements;
					case -5 -> noElementsTarget;
					case -6 -> wrongElementTarget;
					default -> wrongElementSelf;
				};
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + message.replace("{target}", profile.getName()));
				return;
			}
			if (!ElementEdits.change(sender, profile, element, Result.REMOVE, () -> currentProfile(sender, profile)
					&& sender.hasPermission("bending.command.remove"))) return;
			String color = UiColors.WARNING.toString();
			String label = all ? "" : element.toString() + element.getType().getBending() + color;
			if (notices[0] != 0) ChatUtil.sendBrandingMessage(sender, color + (notices[0] == 1 ? succesfullyRemovedAllElementsTargetConfirm : succesfullyRemovedElementTargetConfirm)
					.replace("{element}", label).replace("{target}", UiColors.LINK + profile.getName() + color));
			if (notices[1] != 0) ChatUtil.sendBrandingMessage(online, color + (notices[1] == 1 ? succesfullyRemovedAllElementsTarget
					: notices[1] == 2 ? succesfullyRemovedElementSelf : succesfullyRemovedElementTarget)
					.replace("{element}", label).replace("{sender}", UiColors.LINK + sender.getName() + color));
		});
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		var liveBranch244 = BloodGate.RemoveCommand_getTabCompletion_branch1.observe(args.size() >= 2);
		if (liveBranch244.probe == 2) liveBranch244 = liveBranch244.observe(sender.hasPermission("bending.command.remove"));
		if (liveBranch244.accept()) return new ArrayList<>();
		int tab = BloodRules.choices_tab(4, args.size(), sender instanceof Player, false, false, false);
		List<String> result = tab == 6 ? new ArrayList<>() : getOnlinePlayerNames(sender);
		if (tab != 6) result.removeIf("all"::equalsIgnoreCase);
		if (tab != 8) {
			result.add("all");
			for (Element element : Element.getAllElements()) if (element != Element.GLOBAL) result.add(element.getName());
			for (SubElement child : Element.getAllSubElements()) result.add(child.getName());
		}
		return result;
	}
}
