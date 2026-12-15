package com.projectsevenhavens.command;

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
		if (!this.hasPermission(sender) || !this.correctLength(sender, args.size(), 0, 1) || !this.isPlayer(sender)) {
			return;
		} else if (Preset.editingMode((Player) sender)) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.cantEditBinds);
			return;
		}

		BendingPlayer bPlayer = BendingPlayer.getBendingPlayer((Player) sender);
        if (bPlayer == null) {
            ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get()
                    .getString("Commands.Bind.LoadingInfo", "Bending data is still loading."));
            return;
        }
		if (args.size() == 0) {
			ChatUtil.sendBrandingMessage(sender, bPlayer.clearBindings()
					? UiColors.POSITIVE + this.cleared : UiColors.NEGATIVE + "Could not clear the whole loadout.");
		} else if (args.size() == 1) {
			try {
				final int slot = Integer.parseInt(args.get(0));
				if (slot < 1 || slot > 9) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongNumber);
					return;
				}

				if (bPlayer.getAbilities().get(slot) != null) {
					if (!bPlayer.clearBinding(slot)) return;
					ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + this.clearedSlot.replace("{slot}", UiColors.TITLE + String.valueOf(slot) + UiColors.POSITIVE));
				} else {
					ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + this.alreadyEmpty);
				}
			} catch (final NumberFormatException e) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.wrongNumber);
			}
		}
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (!args.isEmpty() || !sender.hasPermission("bending.command.clear")
				|| !(sender instanceof Player player) || Preset.editingMode(player)) {
			return new ArrayList<String>();
		}
		return Arrays.asList("123456789".split(""));
	}

}
