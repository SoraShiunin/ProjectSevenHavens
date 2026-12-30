package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
        var liveBranch245 = BloodGate.SpiritCommand_execute_branch1.observe(isPlayer(sender));
        if (liveBranch245.probe == 2) liveBranch245 = liveBranch245.observe(hasPermission(sender));
        if (liveBranch245.accept()) return;
        if (BloodRules.admin_personal(4, args.size(), Commands.optionWord(args), false) != 1) {
            help(sender, true);
            return;
        }
        Player player = (Player) sender;
        var profile = BendingPlayer.getBendingPlayer(player);
        var liveBranch246 = BloodGate.SpiritCommand_execute_branch2.observe(profile != null);
        if (liveBranch246.probe == 2) liveBranch246 = liveBranch246.observe(profile.getPlayer() == player);
        if (liveBranch246.probe == 3) liveBranch246 = liveBranch246.observe(profile.spiritSwitch().keep());
        if (liveBranch246.accept()) {
            player.sendMessage(UiColors.POSITIVE + "Your current Spirit and ability bindings are now permanent.");
        } else {
            player.sendMessage(UiColors.WARNING + "You have no temporary Spirit change to keep.");
        }
    }

    @Override protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        return BloodRules.admin_suggestion(4, args.size(), sender instanceof Player) && sender.hasPermission("bending.command.spirit")
                ? List.of("keep") : List.of();
    }
}
