package com.projectsevenhavens.command;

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
		} else if (args.size() == 0) { // bending toggle,
			if (!this.hasPermission(sender) || !this.isPlayer(sender)) {
				return;
			}
			if (Commands.isToggledForAll) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.toggledOffForAll);
				return;
			}
			BendingPlayer bPlayer = loaded((Player) sender, sender);
			if (bPlayer == null) return;

			if (bPlayer.isToggled()) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.toggleOffSelf);
				bPlayer.toggleBending();
			} else {
				ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + this.toggleOnSelf);
				bPlayer.toggleBending();
			}
		} else if (args.size() == 2 && args.get(0).equalsIgnoreCase("passives") && sender instanceof Player) {
            if (!this.hasPermission(sender)) return;
			Element element = toggleElement(args.get(1));
			if (element == null) {
				help(sender, false);
				return;
			}
			execute(sender, java.util.List.of(element.getName() + "passives"));
		} else if (args.size() == 1) {
            if (!args.getFirst().equalsIgnoreCase("all") && !this.hasPermission(sender)) return;
			String toggleableParam = args.get(0).toLowerCase(Locale.ROOT);
			if (toggleableParam.equals("all")) { // bending toggle all.
				if (!canToggleAll(sender)) {
					ChatUtil.sendBrandingMessage(sender, this.noPermissionMessage);
					return;
				}
				if (Commands.isToggledForAll) { // Bending is toggled off for all players.
					Commands.isToggledForAll = false;
					for (final Player player : Bukkit.getOnlinePlayers()) {
						ChatUtil.sendBrandingMessage(player, UiColors.POSITIVE + this.toggleOnAll);
					}
					if (!(sender instanceof Player)) {
						ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + this.toggleOnAll);
					}

				} else {
					Commands.isToggledForAll = true;
					com.projectsevenhavens.ability.util.ComboManager.cleanupOldCombos();
					for (final Player player : Bukkit.getOnlinePlayers()) {
						ChatUtil.sendBrandingMessage(player, UiColors.NEGATIVE + this.toggleOffAll);
					}
					if (!(sender instanceof Player)) {
						ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.toggleOffAll);
					}
				}
			} else if (sender instanceof Player player && !toggleableParam.equals("passives")) {
				boolean passives = toggleableParam.endsWith("passives");
				Element e = toggleElement(passives ? toggleableParam.substring(0, toggleableParam.length() - 8) : toggleableParam);
				if (e == null) {
					help(sender, false);
					return;
				}
				BendingPlayer bPlayer = loaded(player, sender);
				if (bPlayer == null) return;
				if (!bPlayer.hasElement(e)) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongElement);
					return;
				}
				String message;
				boolean on;
				if (passives) {
					bPlayer.togglePassive(e);
					on = bPlayer.isToggledPassives() && bPlayer.isPassiveToggled(e);
					message = on
							? this.toggledOnSingleElementPassive : this.toggledOffSingleElementPassive;
				} else {
					bPlayer.toggleElement(e);
					on = bPlayer.isElementToggled(e);
					message = on ? this.toggledOnSingleElement : this.toggledOffSingleElement;
				}
				ChatUtil.sendBrandingMessage(sender, UiColors.state(on) + message.replace("{element}", e + e.getType().getBending() + UiColors.state(on)));
			} else if (sender instanceof Player player) {
				BendingPlayer bPlayer = loaded(player, sender);
				if (bPlayer == null) return;

				if (bPlayer.isToggledPassives()) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.toggleAllPassivesOffSelf);
				} else {
					ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + this.toggleAllPassivesOnSelf);
				}
				bPlayer.toggleAllPassives();
			} else {
				this.help(sender, false);
			}

		} else if (sender instanceof Player && args.size() == 2 && Element.fromString(args.get(0)) != null && !(Element.fromString(args.get(0)) instanceof SubElement)) {
			Element e = Element.fromString(args.get(0));
			final Player target = Bukkit.getPlayerExact(args.get(1));
			if (!this.hasAdminPermission(sender)) {
				return;
			}
			if (target == null || target.hasMetadata("NPC") || !((Player) sender).canSee(target)) {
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
		if (args.size() >= 2 || !sender.hasPermission("bending.command.toggle")) {
			return new ArrayList<String>();
		}
		final List<String> l = new ArrayList<String>();
		if (args.isEmpty() || args.getFirst().equalsIgnoreCase("passives")) {
			var elements = Stream.concat(Stream.of(Element.getAllElements()), Stream.of(Element.getAllSubElements()))
					.map(Element::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList();
			if (!args.isEmpty()) return elements;
			if (canToggleAll(sender)) l.add("All");
			l.add("Passives");
			l.addAll(elements);
			elements.forEach(name -> l.add(name + "Passives"));
		} else if (sender.hasPermission("bending.admin.toggle") && !args.getFirst().equalsIgnoreCase("all")) {
			for (final Player p : getOnlinePlayers(sender)) {
				if (p.hasMetadata("NPC")) continue;
				l.add(p.getName());
			}
		}
		return l;
	}
}
