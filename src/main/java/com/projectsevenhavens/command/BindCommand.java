package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
		var liveBranch142 = BloodGate.BindCommand_execute_branch1.observe(this.hasPermission(sender));
		if (liveBranch142.probe == 2) liveBranch142 = liveBranch142.observe(this.correctLength(sender, args.size(), 1, 2));
		if (liveBranch142.probe == 3) liveBranch142 = liveBranch142.observe(this.isPlayer(sender));
		if (liveBranch142.accept()) {
			return;
		}

		final CoreAbility coreAbil = CoreAbility.getAbility(args.get(0));
		boolean enabled = coreAbil != null && coreAbil.isEnabled();
		boolean help = enabled && coreAbil instanceof CooperativeMove team && sender.hasPermission("bending.command.help")
				&& HelpCommand.canViewTeamMove(sender, team);
		boolean passive = coreAbil instanceof PassiveAbility;
		boolean hidden = enabled && !help && !passive && coreAbil.isHiddenAbility();
		boolean combo = coreAbil instanceof ComboAbility;
		boolean debug = enabled && !help && !passive && !hidden && combo && ComboManager.canDebugBind((Player) sender, coreAbil);
		boolean supplied = args.size() == 2;
		int[] digits = supplied ? args.get(1).chars().map(ch -> ch == '+' ? 10 : Character.digit(ch, 10)).toArray() : new int[0];
		int route = BloodRules.choices_bind(enabled, help, passive, hidden, combo, debug, supplied, digits);
		if (route == -1) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.abilityDoesntExist.replace("{ability}", args.get(0)));
			return;
		} else if (route == -2) {
			CooperativeMove recipe = (CooperativeMove) coreAbil;
			ChatUtil.sendBrandingMessage(sender, UiColors.TEXT + recipe.getName() + " is a Team Combo."
					+ UiColors.DOT + UiColors.LINK + "/b help " + recipe.getName());
			HelpCommand.showRoleBinds(sender, recipe);
			return;
		} else if (route == -3) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.unbindable.replace("{ability}", args.get(0)));
			return;
		}

		if (route == -4) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongNumber);
			return;
		}
		if (route == 0) {
			this.bind(sender, args.getFirst(), ((Player) sender).getInventory().getHeldItemSlot() + 1);
			return;
		}
		try {
			this.bind(sender, args.getFirst(), route);
		} catch (final NumberFormatException ex) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongNumber);
		}
	}

	private void bind(final CommandSender sender, final String ability, final int slot) {
		if (!(sender instanceof Player)) {
			return;
		} else {
			var liveBranch143 = BloodGate.BindCommand_bind_branch1.observe(slot < 1);
			if (liveBranch143.probe == 2) liveBranch143 = liveBranch143.observe(slot > 9);
			if (liveBranch143.accept()) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongNumber);
			return;
		}
		}

		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer((Player) sender);
		final CoreAbility coreAbil = CoreAbility.getAbility(ability);
		boolean editing = bPlayer != null && Preset.editingMode((Player) sender);
		// Run the live binding hook only once. Denials use the element state after that hook.
		boolean ready = bPlayer != null && !editing && coreAbil != null;
		boolean allowed = ready && bPlayer.canBind(coreAbil);
		Element element = ready ? coreAbil.getElement() : null;
		boolean avatar = element == Element.AVATAR;
		boolean owned = !allowed && ready && !avatar && bPlayer.hasElement(element);
		SubElement child = element instanceof SubElement sub ? sub : null;
		boolean parent = !allowed && !owned && child != null && bPlayer.hasElement(child.getParentElement());
		int result = BloodRules.latch_bind(bPlayer != null, editing, allowed, allowed && bPlayer.isElementToggled(element),
				avatar, coreAbil == null || owned, child != null, parent);
		switch (result) {
			case -1 -> {
				ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + this.loadingInfo);
				return;
			}
			case -2 -> {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Bind.CantEditBinds"));
				return;
			}
			case 0 -> { }
			case 1 -> ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + this.toggledElementOff);
			case 3, 4 -> {
				Element missing = result == 4 ? child.getParentElement() : element;
				String template = ChooseCommand.isVowel(missing.getName().charAt(0)) ? this.noElementAE : this.noElement;
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + template.replace("{element}",
						missing.getDisplayName() + missing.getType().getBender()));
				return;
			}
			case 5 -> {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.noSubElement.replace("{subelement}",
						element.getName() + element.getType().getBending()));
				return;
			}
			default -> {
				ChatUtil.sendBrandingMessage(sender, super.noPermissionMessage);
				return;
			}
		}

		bPlayer.bindAbility(ability, slot);
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		var liveBranch144 = BloodGate.BindCommand_getTabCompletion_branch1.observe(args.size() >= 2);
		if (liveBranch144.probe == 2) liveBranch144 = liveBranch144.observe(sender.hasPermission("bending.command.bind"));
		if (liveBranch144.probe == 3) liveBranch144 = liveBranch144.observe(sender instanceof Player);
		if (liveBranch144.accept()) {
			return new ArrayList<String>();
		}

		List<String> abilities = new ArrayList<String>();
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer((Player) sender);
		if (Preset.editingMode((Player) sender)) return List.of();
		int[] slots = new int[9];
		int tab = BloodRules.latch_hotbar(true, args.size(), slots);
		if (tab == 3) {
			if (bPlayer != null) {
				for (final CoreAbility coreAbil : CoreAbility.getAbilitiesByName()) {
					var liveBranch145 = BloodGate.BindCommand_getTabCompletion_branch2.observe(coreAbil.isEnabled());
					if (liveBranch145.probe == 2) liveBranch145 = liveBranch145.observe(coreAbil.isHiddenAbility());
					if (liveBranch145.probe == 3) liveBranch145 = liveBranch145.observe(coreAbil instanceof PassiveAbility);
					if (liveBranch145.probe == 4) liveBranch145 = liveBranch145.observe(coreAbil instanceof ComboAbility);
					if (liveBranch145.probe == 5) liveBranch145 = liveBranch145.observe(ComboManager.canDebugBind((Player) sender, coreAbil));
					if (liveBranch145.probe == 6) liveBranch145 = liveBranch145.observe(bPlayer.canBindPreview(coreAbil));
					if (liveBranch145.accept()) {
						abilities.add(coreAbil.getName());
					}
				}
			}
		} else if (tab == 4) {
			abilities = Arrays.asList(Arrays.stream(slots).mapToObj(Integer::toString).toArray(String[]::new));
		}

		Collections.sort(abilities);
		return abilities;
	}
}
