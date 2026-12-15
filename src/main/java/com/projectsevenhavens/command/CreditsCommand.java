package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.util.List;
import org.bukkit.command.CommandSender;
import com.projectsevenhavens.configuration.ConfigManager;

public class CreditsCommand extends BendingCommand {
	public CreditsCommand() {
		super("credits", "/b credits", ConfigManager.languageConfig.get().getString("Commands.Credits.Description"), new String[] { "credits", "cr" });
	}

	@Override
	public void execute(CommandSender sender, List<String> args) {
		if (!hasPermission(sender) || !correctLength(sender, args.size(), 0, 0)) return;
		String message = ConfigManager.languageConfig.get().getString("Commands.Credits.Message", "");
        sender.sendMessage(UiColors.TEXT + message.replace("ProjectSevenHavens", UiColors.TITLE + "ProjectSevenHavens" + UiColors.TEXT));
	}
}
