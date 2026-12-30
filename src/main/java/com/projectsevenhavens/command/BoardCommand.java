package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.util.List;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.configuration.ConfigManager;

/**
 * Executor for /b board. Extends {@link BendingCommand}.
 */
public class BoardCommand extends BendingCommand {

	public BoardCommand() {
		super("board", "/b board [stamina]", ConfigManager.languageConfig.get().getString("Commands.Board.Description"), new String[]{ "bendingboard", "board", "bb" });
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		var liveBranch146 = BloodGate.BoardCommand_execute_branch1.observe(this.hasPermission(sender));
		if (liveBranch146.probe == 2) liveBranch146 = liveBranch146.observe(this.isPlayer(sender));
		if (liveBranch146.accept()) return;
		int action = BloodRules.admin_personal(3, args.size(), Commands.optionWord(args), false);
		if (action < 0) {
			help(sender, false);
			return;
		}
		if (action == 0) {
			sender.sendMessage(UiColors.SETTING + "/b board [stamina]");
			return;
		}
		if (action == 2) {
			boolean enabled = Stamina.toggleBar((Player) sender);
			var language = ConfigManager.languageConfig.get();
			sender.sendMessage(UiColors.state(enabled) + (enabled ? language.getString("Commands.Board.StaminaOn", "Stamina bar preference enabled.")
					: language.getString("Commands.Board.StaminaOff", "Stamina bar hidden.")));
			return;
		}
		BendingBoardManager.toggleBoard((Player) sender, false);
	}

	@Override
	protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
		return BloodRules.admin_suggestion(3, args.size(), sender instanceof Player) && sender.hasPermission("bending.command.board")
				? List.of("stamina") : List.of();
	}
}
