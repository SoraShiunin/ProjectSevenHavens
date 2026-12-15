package com.projectsevenhavens.command;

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
		if (!this.hasPermission(sender) || !this.isPlayer(sender) || !this.correctLength(sender, args.size(), 0, 1)) {
			return;
		}
		if (!args.isEmpty()) {
			if (!args.get(0).equalsIgnoreCase("stamina")) { sender.sendMessage(UiColors.SETTING + "/b board [stamina]"); return; }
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
		return args.isEmpty() && sender instanceof Player && sender.hasPermission("bending.command.board")
				? List.of("stamina") : List.of();
	}
}
