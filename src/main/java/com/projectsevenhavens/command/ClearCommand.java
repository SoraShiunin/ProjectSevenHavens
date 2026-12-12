package com.projectsevenhavens.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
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
		} else if (MultiAbilityManager.hasMultiAbilityBound((Player) sender)) {
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.cantEditBinds);
			return;
		}

		BendingPlayer bPlayer = BendingPlayer.getBendingPlayer((Player) sender);
        if (bPlayer == null) {
            ChatUtil.sendBrandingMessage(sender, ChatColor.RED + ConfigManager.languageConfig.get()
                    .getString("Commands.Bind.LoadingInfo", "Bending data is still loading."));
            return;
        }
		if (args.size() == 0) {
            boolean cancelled = false;
			for (int i = 1; i <= 9; i++) {
				if (!bPlayer.getAbilities().containsKey(i)) {
					continue;
				}

				if (!bPlayer.clearBinding(i)) cancelled = true;
			}
			ChatUtil.sendBrandingMessage(sender, cancelled ? ChatColor.RED + "Some slots could not be cleared." : ChatColor.YELLOW + this.cleared);
		} else if (args.size() == 1) {
			try {
				final int slot = Integer.parseInt(args.get(0));
				if (slot < 1 || slot > 9) {
					ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.wrongNumber);
					return;
				}

				if (bPlayer.getAbilities().get(slot) != null) {
					if (!bPlayer.clearBinding(slot)) return;
					ChatUtil.sendBrandingMessage(sender, ChatColor.YELLOW + this.clearedSlot.replace("{slot}", String.valueOf(slot)));
				} else {
					ChatUtil.sendBrandingMessage(sender, ChatColor.YELLOW + this.alreadyEmpty);
				}
			} catch (final NumberFormatException e) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.wrongNumber);
			}
		}
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (args.size() >= 1 || !sender.hasPermission("bending.command.clear")) {
			return new ArrayList<String>();
		}
		return Arrays.asList("123456789".split(""));
	}

}
