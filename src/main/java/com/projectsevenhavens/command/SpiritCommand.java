package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.BendingPlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public final class SpiritCommand extends BendingCommand {
    public SpiritCommand() {
        super("spirit", "/b spirit keep", "Keep your current Spirit and hotbar after Corrupt or Purify. "
                + "Otherwise they return to normal on death or logout.", new String[]{"spirit"});
    }

    @Override public void execute(CommandSender sender, List<String> args) {
        if (!isPlayer(sender) || !hasPermission(sender)) return;
        if (args.size() != 1 || !args.getFirst().equalsIgnoreCase("keep")) {
            help(sender, true);
            return;
        }
        Player player = (Player) sender;
        var profile = BendingPlayer.getBendingPlayer(player);
        if (profile != null && profile.getPlayer() == player && profile.spiritSwitch().keep()) {
            player.sendMessage(UiColors.POSITIVE + "Your current Spirit and ability bindings are now permanent.");
        } else {
            player.sendMessage(UiColors.WARNING + "You have no temporary Spirit change to keep.");
        }
    }

    @Override protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        return args.isEmpty() && sender instanceof Player && sender.hasPermission("bending.command.spirit")
                ? List.of("keep") : List.of();
    }
}
