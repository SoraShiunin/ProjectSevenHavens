package com.projectsevenhavens.command;

import java.util.List;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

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
			if (!args.get(0).equalsIgnoreCase("stamina")) { sender.sendMessage("/b board [stamina]"); return; }
			boolean enabled = com.projectsevenhavens.ability.util.Stamina.toggleBar((Player) sender);
			sender.sendMessage(enabled ? "Stamina bar preference enabled." : "Stamina bar hidden.");
			return;
		}
		BendingBoardManager.toggleBoard((Player) sender, false);
	}

	@Override
	protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
		return args.isEmpty() && hasPermission(sender) ? List.of("stamina") : List.of();
	}
}
