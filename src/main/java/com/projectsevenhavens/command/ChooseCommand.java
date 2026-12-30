package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
		boolean confirming = !args.isEmpty() && args.getLast().equalsIgnoreCase(ElementEdits.Reviews.FLAG);
		int request = BloodRules.choices_request(args.size(), confirming);
		if (request == 0) {
			showMenu(sender, null);
			return;
		}
		if (request < 0) {
			help(sender, false);
			return;
		}
		boolean admin = request == 2;
		if (admin) {
			if (!sender.hasPermission("bending.admin.choose")) {
				ChatUtil.sendBrandingMessage(sender, noPermissionMessage);
				return;
			}
		} else {
			var liveBranch147 = BloodGate.ChooseCommand_execute_branch1.observe(hasPermission(sender));
			if (liveBranch147.probe == 2) liveBranch147 = liveBranch147.observe(isPlayer(sender));
			if (liveBranch147.accept()) return;
		}

		Element element = resolve(args.getFirst());
		int access = BloodRules.choices_access(admin, element != null, element == Element.GLOBAL,
				element instanceof SubElement, element == Element.AVATAR);
		if (access < 0) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + invalidElement);
			return;
		}
		var liveBranch148 = BloodGate.ChooseCommand_execute_branch2.observe(access == 1);
		if (liveBranch148.probe == 2) liveBranch148 = liveBranch148.observe(hasPermission(sender, element.getName().toLowerCase(Locale.ROOT)));
		if (liveBranch148.accept()) return;
		editProfile(sender, admin ? args.get(1) : sender.getName(), playerNotFound, profile -> {
			int review = BloodRules.menu_choose_review(admin, !admin && ElementMenu.selectable(element), confirming,
					!profile.savedElements().isEmpty(), !profile.getSubElements().isEmpty(), !profile.savedBinds().isEmpty());
			if (review != 0) {
				if (review == 1) {
					showMenu(sender, element.getName());
					return;
				}
				var liveBranch149 = BloodGate.ChooseCommand_execute_branch3.observe(admin);
				if (liveBranch149.probe == 2) liveBranch149 = liveBranch149.observe(sender.hasPermission("bending.admin.choose"));
				if (liveBranch149.probe == 3) liveBranch149 = liveBranch149.observe(eligible(sender, profile, admin));
				if (liveBranch149.accept()) return;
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
		return switch (BloodRules.choices_element(key.chars().toArray())) {
			case 1 -> Element.AIR;
			case 2 -> Element.EARTH;
			case 3 -> Element.FIRE;
			case 4 -> Element.WATER;
			case 5 -> Element.CHI;
			default -> Element.getElement(key);
		};
	}

	void showMenu(CommandSender sender, String name) {
		var liveBranch150 = BloodGate.ChooseCommand_showMenu_branch1.observe(hasPermission(sender));
		if (liveBranch150.probe == 2) liveBranch150 = liveBranch150.observe(isPlayer(sender));
		if (liveBranch150.accept()) return;
		Player player = (Player) sender;
		Element element = name == null ? null : resolve(name);
		var liveBranch151 = BloodGate.ChooseCommand_showMenu_branch2.observe(name != null);
		if (liveBranch151.probe == 2) liveBranch151 = liveBranch151.observe(ElementMenu.selectable(element));
		if (liveBranch151.accept()) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + invalidElement);
			return;
		}
		var liveBranch152 = BloodGate.ChooseCommand_showMenu_branch3.observe(element != null);
		if (liveBranch152.probe == 2) liveBranch152 = liveBranch152.observe(hasPermission(sender, element.getName().toLowerCase(Locale.ROOT)));
		if (liveBranch152.accept()) return;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		var liveBranch153 = BloodGate.ChooseCommand_showMenu_branch4.observe(currentProfile(sender, profile));
		if (liveBranch153.probe == 2) liveBranch153 = liveBranch153.observe(profile.getPlayer() != player);
		if (liveBranch153.accept()) {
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
		boolean removed = profile.isPermaRemoved();
		boolean hasElements = !removed && !admin && !profile.getElements().isEmpty();
		boolean rechoose = hasElements && sender.hasPermission("bending.command.rechoose");
		boolean checkTimer = !removed && !admin && (!hasElements || rechoose);
		boolean bypass = checkTimer && exempt((Player) sender);
		int gate = BloodRules.menu_choose_gate(removed, admin, hasElements, rechoose, bypass,
				checkTimer && !bypass && profile.isOnCooldown("ChooseElement"));
		if (gate == 1) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString(
					admin ? "Commands.Preset.Other.BendingPermanentlyRemoved" : "Commands.Preset.BendingPermanentlyRemoved"));
			return false;
		}
		if (gate == 2) {
			ChatUtil.sendBrandingMessage(sender, noPermissionMessage);
			return false;
		}
		if (gate == 3) {
			ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + onCooldown.replace("%cooldown%",
					TimeUtil.formatTime(profile.getCooldown("ChooseElement") - System.currentTimeMillis())));
			return false;
		}
		return true;
	}

	void confirm(Player player, BendingPlayer profile, Element element, BooleanSupplier current) {
		var liveBranch154 = BloodGate.ChooseCommand_confirm_branch1.observe(current.getAsBoolean());
		if (liveBranch154.probe == 2) liveBranch154 = liveBranch154.observe(hasPermission(player));
		if (liveBranch154.probe == 3) liveBranch154 = liveBranch154.observe(hasPermission(player, element.getName().toLowerCase(Locale.ROOT)));
		if (liveBranch154.accept()) {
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
		boolean exempt = exempt(online);
		int plan = BloodRules.choices_commit(exempt, exempt && profile.isOnCooldown("ChooseElement"), cooldown,
				online != null, online == sender, element == Element.AIR || element == Element.EARTH);
		int recovery = plan % 10;
		if (recovery == 1) profile.removeCooldown("ChooseElement");
		if (recovery >= 2) {
			profile.addCooldown("ChooseElement", cooldown, true);
			var liveBranch155 = BloodGate.ChooseCommand_choose_branch1.observe(recovery == 3);
			if (liveBranch155.probe == 2) liveBranch155 = liveBranch155.observe(com.projectsevenhavens.ProjectSevenHavens.isDatabaseCooldownsEnabled());
			if (liveBranch155.accept()) profile.saveCooldowns();
		}
		String message = switch (plan / 10) {
			case 0 -> chosenCFW;
			case 1 -> chosenAE;
			case 2 -> chosenOtherCFW;
			default -> chosenOtherAE;
		};
		ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + message
				.replace("{target}", UiColors.LINK + profile.getName() + UiColors.POSITIVE)
				.replace("{element}", element + element.getType().getBender() + UiColors.POSITIVE));
	}

	public static boolean isVowel(final char c) {
		return "AEIOUaeiou".indexOf(c) != -1;
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		var liveBranch156 = BloodGate.ChooseCommand_getTabCompletion_branch1.observe(args.size() >= 2);
		if (liveBranch156.probe == 2) liveBranch156 = liveBranch156.observe(sender.hasPermission("bending.command.choose"));
		if (liveBranch156.probe == 3) liveBranch156 = liveBranch156.observe(sender.hasPermission("bending.admin.choose"));
		if (liveBranch156.accept()) {
			return new ArrayList<>();
		}

		final List<String> l = new ArrayList<String>();
		int tab = BloodRules.choices_tab(1, args.size(), sender instanceof Player,
				!args.isEmpty() && sender.hasPermission("bending.admin.choose"), false, false);
		if (tab == 1) {
			for (final Element e : Element.getAllElements()) {
				var liveBranch157 = BloodGate.ChooseCommand_getTabCompletion_branch2.observe(e != Element.GLOBAL);
				if (liveBranch157.probe == 2) liveBranch157 = liveBranch157.observe(e != Element.AVATAR);
				if (liveBranch157.probe == 3) liveBranch157 = liveBranch157.observe(sender.hasPermission("bending.admin.choose"));
				if (liveBranch157.probe == 4) liveBranch157 = liveBranch157.observe(sender.hasPermission("bending.command.choose." + e.getName().toLowerCase(Locale.ROOT)));
				if (liveBranch157.accept()) l.add(e.getName());
			}
		} else if (tab == 2) l.addAll(getOnlinePlayerNames(sender));
		return l;
	}
}
