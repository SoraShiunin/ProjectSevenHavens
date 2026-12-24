package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.team.CooperativeMove;

/**
 * Executor for /b bind. Extends {@link BendingCommand}.
 */
public class BindCommand extends BendingCommand {

	private final String abilityDoesntExist;
	private final String wrongNumber;
	private final String loadingInfo;
	private final String toggledElementOff;
	private final String noElement;
	private final String noElementAE;
	private final String noSubElement;
	private final String unbindable;

	public BindCommand() {
		super("bind", "/b bind <Ability> [Slot]", ConfigManager.languageConfig.get().getString("Commands.Bind.Description"), new String[] { "bind", "b" });

		this.abilityDoesntExist = ConfigManager.languageConfig.get().getString("Commands.Bind.AbilityDoesntExist");
		this.wrongNumber = ConfigManager.languageConfig.get().getString("Commands.Bind.WrongNumber");
		this.loadingInfo = ConfigManager.languageConfig.get().getString("Commands.Bind.LoadingInfo", "Bending data is still loading.");
		this.toggledElementOff = ConfigManager.languageConfig.get().getString("Commands.Bind.ElementToggledOff");
		this.noElement = ConfigManager.languageConfig.get().getString("Commands.Bind.NoElement");
		this.noElementAE = ConfigManager.languageConfig.get().getString("Commands.Bind.NoElementAE");
		this.noSubElement = ConfigManager.languageConfig.get().getString("Commands.Bind.NoSubElement");
		this.unbindable = ConfigManager.languageConfig.get().getString("Commands.Bind.Unbindable");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!this.hasPermission(sender) || !this.correctLength(sender, args.size(), 1, 2) || !this.isPlayer(sender)) {
			return;
		}

		final CoreAbility coreAbil = CoreAbility.getAbility(args.get(0));
		if (coreAbil == null || !coreAbil.isEnabled()) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.abilityDoesntExist.replace("{ability}", args.get(0)));
			return;
		} else if (coreAbil instanceof CooperativeMove recipe && sender.hasPermission("bending.command.help")
				&& HelpCommand.canViewTeamMove(sender, recipe)) {
			ChatUtil.sendBrandingMessage(sender, UiColors.TEXT + recipe.getName() + " is a Team Combo."
					+ UiColors.DOT + UiColors.LINK + "/b help " + recipe.getName());
			HelpCommand.showRoleBinds(sender, recipe);
			return;
		} else if (coreAbil instanceof PassiveAbility || coreAbil.isHiddenAbility()
				|| coreAbil instanceof ComboAbility && !ComboManager.canDebugBind((Player) sender, coreAbil)) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.unbindable.replace("{ability}", args.get(0)));
			return;
		}

		// bending bind [Ability].
		if (args.size() == 1) {
			this.bind(sender, args.get(0), ((Player) sender).getInventory().getHeldItemSlot() + 1);
		}

		// bending bind [ability] [#].
		if (args.size() == 2) {
			try {
				this.bind(sender, args.get(0), Integer.parseInt(args.get(1)));
			} catch (final NumberFormatException ex) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongNumber);
			}
		}
	}

	private void bind(final CommandSender sender, final String ability, final int slot) {
		if (!(sender instanceof Player)) {
			return;
		} else if (slot < 1 || slot > 9) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongNumber);
			return;
		}

		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer((Player) sender);
		final CoreAbility coreAbil = CoreAbility.getAbility(ability);
		if (bPlayer == null) {
			ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + this.loadingInfo);
			return;
		} else if (Preset.editingMode((Player) sender)) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Bind.CantEditBinds"));
			return;
		} else if (coreAbil == null || !bPlayer.canBind(coreAbil)) {
			if (coreAbil != null && coreAbil.getElement() != Element.AVATAR && !bPlayer.hasElement(coreAbil.getElement())) {
				if (coreAbil.getElement() instanceof SubElement) {
					final SubElement sub = (SubElement) coreAbil.getElement();
					if (!bPlayer.hasElement(sub.getParentElement())) {
						ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ("AEIOUaeiou".indexOf(sub.getParentElement().getName().charAt(0)) > -1 ? this.noElementAE : this.noElement).replace("{element}", sub.getParentElement().getDisplayName() + sub.getParentElement().getType().getBender()));
					} else {
						ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.noSubElement.replace("{subelement}", coreAbil.getElement().getName() + coreAbil.getElement().getType().getBending()));
					}
				} else {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ("AEIOUaeiou".indexOf(coreAbil.getElement().getName().charAt(0)) > -1 ? this.noElementAE : this.noElement).replace("{element}", coreAbil.getElement().getDisplayName() + coreAbil.getElement().getType().getBender()));
				}
			} else {
				ChatUtil.sendBrandingMessage(sender, super.noPermissionMessage);
			}
			return;
		} else if (!bPlayer.isElementToggled(coreAbil.getElement())) {
			ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + this.toggledElementOff);
		}

		bPlayer.bindAbility(ability, slot);
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (args.size() >= 2 || !sender.hasPermission("bending.command.bind") || !(sender instanceof Player)) {
			return new ArrayList<String>();
		}

		List<String> abilities = new ArrayList<String>();
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer((Player) sender);
		if (Preset.editingMode((Player) sender)) return List.of();
		if (args.size() == 0) {
			if (bPlayer != null) {
				for (final CoreAbility coreAbil : CoreAbility.getAbilitiesByName()) {
					if (coreAbil.isEnabled() && !coreAbil.isHiddenAbility() && !(coreAbil instanceof PassiveAbility)
							&& (!(coreAbil instanceof ComboAbility) || ComboManager.canDebugBind((Player) sender, coreAbil))
							&& bPlayer.canBindPreview(coreAbil)) {
						abilities.add(coreAbil.getName());
					}
				}
			}
		} else {
			abilities = Arrays.asList("123456789".split(""));
		}

		Collections.sort(abilities);
		return abilities;
	}
}
