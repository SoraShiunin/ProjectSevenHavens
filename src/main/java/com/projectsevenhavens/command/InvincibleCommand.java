package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
		var liveBranch215 = BloodGate.InvincibleCommand_execute_branch1.observe(this.hasPermission(sender));
		if (liveBranch215.probe == 2) liveBranch215 = liveBranch215.observe(this.isPlayer(sender));
		if (liveBranch215.accept()) return;
		int action = BloodRules.admin_personal(2, args.size(), new int[0],
				args.isEmpty() && Commands.invincible.contains(sender.getName()));
		if (action < 0) {
			help(sender, false);
			return;
		}
		boolean enabled = action == 1;
		if (enabled) Commands.invincible.add(sender.getName());
		else Commands.invincible.remove(sender.getName());
		ChatUtil.sendBrandingMessage(sender, UiColors.state(enabled) + ConfigManager.languageConfig.get()
				.getString(enabled ? "Commands.Invincible.ToggledOn" : "Commands.Invincible.ToggledOff"));
	}

}
