package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.util.List;

import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.command.CommandSender;

import com.projectsevenhavens.configuration.ConfigManager;

/**
 * Executor for /b invincible. Extends {@link BendingCommand}.
 */
public class InvincibleCommand extends BendingCommand {

	public InvincibleCommand() {
		super("invincible", "/b invincible", ConfigManager.languageConfig.get().getString("Commands.Invincible.Description"), new String[] { "invincible", "inv", "i" });

	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!this.hasPermission(sender) || !this.isPlayer(sender) || !this.correctLength(sender, args.size(), 0, 0)) {
			return;
		}

		if (!Commands.invincible.contains(sender.getName())) {
			Commands.invincible.add(sender.getName());
			ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + ConfigManager.languageConfig.get().getString("Commands.Invincible.ToggledOn"));
		} else {
			Commands.invincible.remove(sender.getName());
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Invincible.ToggledOff"));
		}
	}

}
