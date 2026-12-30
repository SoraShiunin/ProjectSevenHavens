package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.util.List;
import java.util.Locale;
import com.projectsevenhavens.ability.FireAbility;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import com.projectsevenhavens.ProjectSevenHavens;

public class FireColorCommand extends BendingCommand {

    public FireColorCommand() {
        super("firecolor", "/b firecolor [color|#RRGGBB|rainbow|reset]", "View or change your fire particles.", new String[]{"firecolor"});
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        var liveBranch197 = BloodGate.FireColorCommand_execute_branch1.observe(hasPermission(sender));
        if (liveBranch197.probe == 2) liveBranch197 = liveBranch197.observe(isPlayer(sender));
        if (liveBranch197.probe == 3) liveBranch197 = liveBranch197.observe(correctLength(sender, args.size(), 0, 1));
        if (liveBranch197.accept()) return;
        var data = ((Player)sender).getPersistentDataContainer();
        var key = new NamespacedKey("projectsevenhavens", "fire_color");
        if (!args.isEmpty()) {
            String name = args.get(0).toLowerCase(Locale.ROOT);
            String color = FireAbility.resolveParticleColor(name);
            if (name.equals("reset") || name.equals("default")) data.remove(key);
            else if (color.equals("rainbow") || BloodRules.chat_rgb(color.chars().toArray(), true, true) >= 0) data.set(key, PersistentDataType.STRING, name);
            else {
                sender.sendMessage(UiColors.WARNING + "Choose orange, blue, jade, violet, crimson, pearl, rainbow, #RRGGBB or reset.");
                return;
            }
        }
        String name = data.getOrDefault(key, PersistentDataType.STRING, "default");
        String color = FireAbility.resolveParticleColor(name);
        String sample = color.equals("rainbow") ? UiColors.NEGATIVE + " ■" + UiColors.TITLE + "■" + UiColors.POSITIVE + "■" + UiColors.LINK + "■" + UiColors.SETTING + "■"
                : BloodRules.chat_rgb(color.chars().toArray(), true, false) >= 0 ? " " + net.md_5.bungee.api.ChatColor.of(color) + "■" : "";
        sender.sendMessage(UiColors.SETTING + "Your fire particles: " + UiColors.TEXT + name + sample);
    }
    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        return sender instanceof Player && sender.hasPermission("bending.command.firecolor") && args.isEmpty()
                ? List.of("orange", "blue", "jade", "violet", "crimson", "pearl", "rainbow", "reset") : List.of();
    }
}
