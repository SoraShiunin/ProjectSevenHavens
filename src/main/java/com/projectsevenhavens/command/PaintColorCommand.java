package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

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
    public boolean visibleTo(CommandSender sender) {
        return super.visibleTo(sender) && sender.hasPermission(PERMISSION);
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        if (!visibleTo(sender)) {
            sender.sendMessage(noPermissionMessage);
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(UiColors.WARNING + "Only players can choose a paint color.");
        } else {
            int rgb = args.size() == 1 ? BloodRules.chat_rgb(args.getFirst().chars().toArray(), false, false) : -1;
            if (rgb < 0) sender.sendMessage(UiColors.SETTING + getProperUse());
            else Paint.selectColor(player, rgb);
        }
    }

    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        return visibleTo(sender) && args.isEmpty() ? COLORS : List.of();
    }
}
