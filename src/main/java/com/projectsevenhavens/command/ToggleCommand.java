package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.configuration.ConfigManager;

/**
 * Executor for /b toggle. Extends {@link BendingCommand}.
 */
public class ToggleCommand extends BendingCommand {

	private final String toggledOffForAll, toggleOffSelf, toggleOnSelf, toggleOffAll, toggleOnAll, toggledOffSingleElement, toggledOnSingleElement, toggledOnSingleElementPassive, toggledOffSingleElementPassive, wrongElementOther, toggledOnOtherElementConfirm, toggledOffOtherElementConfirm, toggledOnOtherElement, toggledOffOtherElement, wrongElement, notFound, toggleAllPassivesOffSelf, toggleAllPassivesOnSelf;

	public ToggleCommand() {
		super("toggle", "/b toggle [all|element [player]|passives [element]]", ConfigManager.languageConfig.get().getString("Commands.Toggle.Description"), new String[] { "toggle", "t" });

		final FileConfiguration c = ConfigManager.languageConfig.get();

		this.toggledOffForAll = c.getString("Commands.Toggle.All.ToggledOffForAll");
		this.toggleOffSelf = c.getString("Commands.Toggle.ToggledOff");
		this.toggleOnSelf = c.getString("Commands.Toggle.ToggledOn");
		this.toggleOffAll = c.getString("Commands.Toggle.All.ToggleOff");
		this.toggleOnAll = c.getString("Commands.Toggle.All.ToggleOn");
		this.toggledOffSingleElement = c.getString("Commands.Toggle.ToggleOffSingleElement");
		this.toggledOnSingleElement = c.getString("Commands.Toggle.ToggleOnSingleElement");
		this.toggledOffSingleElementPassive = c.getString("Commands.Toggle.ToggleOffSingleElementPassive");
		this.toggledOnSingleElementPassive = c.getString("Commands.Toggle.ToggleOnSingleElementPassive");
		this.wrongElementOther = c.getString("Commands.Toggle.Other.WrongElement");
		this.toggledOnOtherElementConfirm = c.getString("Commands.Toggle.Other.ToggledOnElementConfirm");
		this.toggledOffOtherElementConfirm = c.getString("Commands.Toggle.Other.ToggledOffElementConfirm");
		this.toggledOnOtherElement = c.getString("Commands.Toggle.Other.ToggledOnElementByOther");
		this.toggledOffOtherElement = c.getString("Commands.Toggle.Other.ToggledOffElementByOther");
		this.wrongElement = c.getString("Commands.Toggle.WrongElement");
		this.notFound = c.getString("Commands.Toggle.Other.PlayerNotFound");
		this.toggleAllPassivesOffSelf = c.getString("Commands.Toggle.ToggledPassivesOff");
		this.toggleAllPassivesOnSelf =  c.getString("Commands.Toggle.ToggledPassivesOn");

	}

	private static boolean canToggleAll(CommandSender sender) {
		return sender.isOp() && sender.hasPermission("bending.command.toggle.all");
	}

	private static Element toggleElement(String name) {
		return name.equalsIgnoreCase("spiritualprojection") ? Element.SPIRITUAL : Element.fromString(name);
	}

	private static BendingPlayer loaded(Player player, CommandSender sender) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get()
					.getString("Commands.Bind.LoadingInfo", "Bending data is still loading."));
		}
		return profile;
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!this.correctLength(sender, args.size(), 0, 2)) {
			return;
		}
		boolean playerSender = sender instanceof Player;
		var liveBranch264 = BloodGate.ToggleCommand_execute_branch1.observe(args.isEmpty());
		if (liveBranch264.probe == 2) liveBranch264 = liveBranch264.observe(hasPermission(sender));
		if (liveBranch264.probe == 3) liveBranch264 = liveBranch264.observe(isPlayer(sender));
		if (liveBranch264.accept()) return;
		var liveBranch265 = BloodGate.ToggleCommand_execute_branch2.observe(args.size() == 1);
		if (liveBranch265.probe == 2) liveBranch265 = liveBranch265.observe(args.getFirst().equalsIgnoreCase("all"));
		if (liveBranch265.probe == 3) liveBranch265 = liveBranch265.observe(hasPermission(sender));
		if (liveBranch265.accept()) return;
		String token = args.isEmpty() ? "" : args.getFirst().toLowerCase(Locale.ROOT);
		boolean pair = args.size() == 2 && args.getFirst().equalsIgnoreCase("passives");
		Element adminElement = args.size() == 2 && playerSender && !pair ? Element.fromString(args.getFirst()) : null;
		boolean authorized = args.size() == 1 && token.equals("all") && canToggleAll(sender);
		int[] plan = new int[5];
		int route = BloodRules.latch_toggle(args.size(), playerSender, token.chars().toArray(), pair,
				adminElement != null && !(adminElement instanceof SubElement), authorized, Commands.isToggledForAll, plan);
		if (route == -3) {
			ChatUtil.sendBrandingMessage(sender, this.noPermissionMessage);
		} else if (route == -2) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.toggledOffForAll);
		} else if (route == 0) {
			BendingPlayer profile = loaded((Player) sender, sender);
			if (profile == null) return;
			boolean passive = plan[0] != 0;
			boolean on = passive ? !profile.isToggledPassives() : !profile.isToggled();
			String message = passive ? (on ? toggleAllPassivesOnSelf : toggleAllPassivesOffSelf)
					: (on ? toggleOnSelf : toggleOffSelf);
			ChatUtil.sendBrandingMessage(sender, UiColors.state(on) + message);
			if (passive) profile.toggleAllPassives();
			else profile.toggleBending();
		} else if (route == 1) {
			if (!hasPermission(sender)) return;
			Element element = toggleElement(args.get(1));
			if (element == null) help(sender, false);
			else execute(sender, List.of(element.getName() + "passives"));
		} else if (route == 3) {
			boolean on = plan[2] != 0;
			Commands.isToggledForAll = !on;
			if (plan[3] != 0) com.projectsevenhavens.ability.util.ComboManager.cleanupOldCombos();
			String message = UiColors.state(on) + (on ? toggleOnAll : toggleOffAll);
			for (Player player : Bukkit.getOnlinePlayers()) ChatUtil.sendBrandingMessage(player, message);
			if (plan[4] != 0) ChatUtil.sendBrandingMessage(sender, message);
		} else if (route == 6) {
			boolean passive = plan[0] != 0;
			Element element = toggleElement(token.substring(0, plan[1]));
			if (element == null) {
				help(sender, false);
				return;
			}
			BendingPlayer profile = loaded((Player) sender, sender);
			if (profile == null) return;
			if (!profile.hasElement(element)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongElement);
				return;
			}
			if (passive) profile.togglePassive(element);
			else profile.toggleElement(element);
			boolean on = passive ? profile.isToggledPassives() && profile.isPassiveToggled(element)
					: profile.isElementToggled(element);
			String message = passive ? (on ? toggledOnSingleElementPassive : toggledOffSingleElementPassive)
					: (on ? toggledOnSingleElement : toggledOffSingleElement);
			ChatUtil.sendBrandingMessage(sender, UiColors.state(on) + message.replace("{element}",
					element + element.getType().getBending() + UiColors.state(on)));
		} else if (route == 2) {
			Element e = adminElement;
			final Player target = Bukkit.getPlayerExact(args.get(1));
			if (!this.hasAdminPermission(sender)) {
				return;
			}
			var liveBranch266 = BloodGate.ToggleCommand_execute_branch3.observe(target == null);
			if (liveBranch266.probe == 2) liveBranch266 = liveBranch266.observe(target.hasMetadata("NPC"));
			if (liveBranch266.probe == 3) liveBranch266 = liveBranch266.observe(((Player) sender).canSee(target));
			if (liveBranch266.accept()) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.notFound);
				return;
			}
			final BendingPlayer bPlayer = loaded(target, sender);
			if (bPlayer == null) return;
			if (!bPlayer.hasElement(e)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongElementOther.replace("{target}", UiColors.LINK + target.getName() + UiColors.NEGATIVE));
				return;
			}
			boolean on = !bPlayer.isElementToggled(e);
            var color = UiColors.state(on);
            String elementName = e + (e.getType() != null ? e.getType().getBending() : "") + color;
            ChatUtil.sendBrandingMessage(sender, color + (on ? this.toggledOnOtherElementConfirm : this.toggledOffOtherElementConfirm)
                    .replace("{target}", UiColors.LINK + target.getName() + color).replace("{element}", elementName));
            ChatUtil.sendBrandingMessage(target, color + (on ? this.toggledOnOtherElement : this.toggledOffOtherElement)
                    .replace("{element}", elementName).replace("{sender}", UiColors.LINK + sender.getName() + color));
			bPlayer.toggleElement(e);
		} else {
			this.help(sender, false);
		}
	}

	public boolean hasAdminPermission(final CommandSender sender) {
		if (!sender.hasPermission("bending.admin.toggle")) {
			ChatUtil.sendBrandingMessage(sender, super.noPermissionMessage);
			return false;
		}
		return true;
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		var liveBranch267 = BloodGate.ToggleCommand_getTabCompletion_branch1.observe(args.size() >= 2);
		if (liveBranch267.probe == 2) liveBranch267 = liveBranch267.observe(sender.hasPermission("bending.command.toggle"));
		if (liveBranch267.accept()) {
			return new ArrayList<String>();
		}
		final List<String> l = new ArrayList<String>();
		boolean passive = !args.isEmpty() && args.getFirst().equalsIgnoreCase("passives");
		int tab = BloodRules.choices_tab(5, args.size(), sender instanceof Player,
				!args.isEmpty() && !passive && sender.hasPermission("bending.admin.toggle"),
				passive, !args.isEmpty() && args.getFirst().equalsIgnoreCase("all"));
		if (tab == 6 || tab == 7) {
			var elements = Stream.concat(Stream.of(Element.getAllElements()), Stream.of(Element.getAllSubElements()))
					.map(Element::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList();
			if (tab == 6) return elements;
			if (canToggleAll(sender)) l.add("All");
			l.add("Passives");
			l.addAll(elements);
			elements.forEach(name -> l.add(name + "Passives"));
		} else if (tab == 2) {
			for (final Player p : getOnlinePlayers(sender)) {
				if (p.hasMetadata("NPC")) continue;
				l.add(p.getName());
			}
		}
		return l;
	}
}
