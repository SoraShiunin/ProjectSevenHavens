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
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.configuration.ConfigManager;

/**
 * Executor for /b clear. Extends {@link BendingCommand}.
 */
public class ClearCommand extends BendingCommand {

	private final String cantEditBinds;
	private final String cleared;
	private final String wrongNumber;
	private final String clearedSlot;
	private final String alreadyEmpty;

	public ClearCommand() {
		super("clear", "/b clear [Slot]", ConfigManager.languageConfig.get().getString("Commands.Clear.Description"), new String[] { "clear", "cl", "c" });

		this.cantEditBinds = ConfigManager.languageConfig.get().getString("Commands.Clear.CantEditBinds");
		this.cleared = ConfigManager.languageConfig.get().getString("Commands.Clear.Cleared");
		this.wrongNumber = ConfigManager.languageConfig.get().getString("Commands.Clear.WrongNumber");
		this.clearedSlot = ConfigManager.languageConfig.get().getString("Commands.Clear.ClearedSlot");
		this.alreadyEmpty = ConfigManager.languageConfig.get().getString("Commands.Clear.AlreadyEmpty");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		var liveBranch158 = BloodGate.ClearCommand_execute_branch1.observe(this.hasPermission(sender));
		if (liveBranch158.probe == 2) liveBranch158 = liveBranch158.observe(this.correctLength(sender, args.size(), 0, 1));
		if (liveBranch158.probe == 3) liveBranch158 = liveBranch158.observe(this.isPlayer(sender));
		if (liveBranch158.accept()) {
			return;
		}
		Player player = (Player) sender;
		boolean editing = Preset.editingMode(player);
		BendingPlayer bPlayer = editing ? null : BendingPlayer.getBendingPlayer(player);
		int[] digits = bPlayer == null || args.isEmpty() ? new int[0] :
				args.getFirst().chars().map(ch -> ch == '+' ? 10 : Character.digit(ch, 10)).toArray();
		int[] occupied = new int[9];
		if (bPlayer != null && !args.isEmpty()) {
			var bar = bPlayer.getAbilities();
			for (int i = 0; i < occupied.length; i++) occupied[i] = bar.get(i + 1) != null ? 1 : 0;
		}
		int slot = BloodRules.latch_clear(bPlayer != null, editing, args.size(), digits, occupied);
		if (slot == -2) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cantEditBinds);
			return;
		}
		if (slot == -3) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get()
					.getString("Commands.Bind.LoadingInfo", "Bending data is still loading."));
			return;
		}
		if (slot == 0) {
			ChatUtil.sendBrandingMessage(sender, bPlayer.clearBindings()
					? UiColors.POSITIVE + this.cleared : UiColors.NEGATIVE + "Could not clear the whole loadout.");
		} else if (slot == -4) {
			ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + this.alreadyEmpty);
		} else if (slot < 0) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongNumber);
		} else {
			try {
				if (!bPlayer.clearBinding(slot)) return;
				ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + this.clearedSlot.replace("{slot}", UiColors.TITLE + String.valueOf(slot) + UiColors.POSITIVE));
			} catch (final NumberFormatException e) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongNumber);
			}
		}
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		int[] slots = new int[9];
		if (BloodRules.latch_hotbar(false, args.size(), slots) != 4
				|| !sender.hasPermission("bending.command.clear")
				|| !(sender instanceof Player player) || Preset.editingMode(player)) {
			return new ArrayList<String>();
		}
		return Arrays.asList(Arrays.stream(slots).mapToObj(Integer::toString).toArray(String[]::new));
	}

}
