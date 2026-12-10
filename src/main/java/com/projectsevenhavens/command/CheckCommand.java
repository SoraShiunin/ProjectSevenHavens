package com.projectsevenhavens.command;

import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.configuration.ConfigManager;

/**
 * Executor for /b check. Extends {@link BendingCommand}.
 */
public class CheckCommand extends BendingCommand {

	private final String curVersion;

	public CheckCommand() {
		super("check", "/b check", "Shows the installed ProjectSevenHavens version.", new String[] { "check", "chk" });

		this.curVersion = ConfigManager.languageConfig.get().getString("Commands.Check.CurrentVersion");
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!this.hasPermission(sender)) {
			return;
		} else if (args.size() > 0) {
			this.help(sender, false);
			return;
		}
		final String version = ProjectSevenHavens.plugin.getDescription().getVersion();
		sender.sendMessage(ChatColor.YELLOW + this.curVersion.replace("{version}", version));
		sender.sendMessage(ChatColor.GRAY + "Automatic update checks are not configured for ProjectSevenHavens.");
	}

}
