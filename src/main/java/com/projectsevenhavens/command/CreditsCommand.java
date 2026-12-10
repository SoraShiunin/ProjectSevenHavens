package com.projectsevenhavens.command;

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
		sender.sendMessage(ConfigManager.languageConfig.get().getString("Commands.Credits.Message"));
	}
}
