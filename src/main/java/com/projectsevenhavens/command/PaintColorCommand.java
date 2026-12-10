package com.projectsevenhavens.command;

import java.util.List;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.spirit.ability.spirit.Paint;

final class PaintColorCommand extends BendingCommand {
    private static final String PERMISSION = "bending.ability.paint";
    private static final List<String> COLORS = List.of("#8fc8f5", "#ffffff", "#e85d45", "#56b5ed", "#c4a565", "#ac83d1");

    PaintColorCommand() {
        super("paintcolor", "/b paintcolor <#RRGGBB>", "Choose the color of new Paint strokes.", new String[] {"paintcolor"});
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage(noPermissionMessage);
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can choose a paint color.");
        } else if (args.size() != 1 || !args.getFirst().matches("#?[0-9a-fA-F]{6}")) {
            sender.sendMessage(getProperUse());
        } else {
            Paint.selectColor(player, Integer.parseInt(args.getFirst().replace("#", ""), 16));
        }
    }

    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        return sender.hasPermission(PERMISSION) && args.isEmpty() ? COLORS : List.of();
    }
}
