package com.projectsevenhavens.command;

import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.configuration.ConfigManager;

/**
 * Executor for /b reload. Extends {@link BendingCommand}.
 */
public class ReloadCommand extends BendingCommand {

	public ReloadCommand() {
		super("reload", "/b reload", ConfigManager.languageConfig.get().getString("Commands.Reload.Description"), new String[] { "reload", "r" });
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!this.hasPermission(sender) || !this.correctLength(sender, args.size(), 0, 0)) {
			return;
		}
		GeneralMethods.reloadPlugin(sender);
		sender.sendMessage(ChatColor.AQUA + ConfigManager.languageConfig.get().getString("Commands.Reload.SuccessfullyReloaded"));
	}

}
