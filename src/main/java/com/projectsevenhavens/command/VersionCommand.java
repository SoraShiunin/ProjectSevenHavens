package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.util.List;

import org.bukkit.command.CommandSender;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.configuration.ConfigManager;

/**
 * Executor for /b version. Extends {@link BendingCommand}.
 */
public class VersionCommand extends BendingCommand {

	public VersionCommand() {
		super("version", "/b version", ConfigManager.languageConfig.get().getString("Commands.Version.Description"), new String[] { "version", "v" });
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!this.hasPermission(sender) || !this.correctLength(sender, args.size(), 0, 0)) {
			return;
		}

		sender.sendMessage(UiColors.TITLE + "ProjectSevenHavens Version: " + UiColors.TEXT + ProjectSevenHavens.plugin.getDescription().getVersion());
		sender.sendMessage(UiColors.TEXT + "Founded by: " + UiColors.TITLE + "MistPhizzle");
		sender.sendMessage(UiColors.TEXT + "Special thanks to " + UiColors.TITLE + "Orion304 " + UiColors.TEXT + "for establishing this great community.");
	}

}
