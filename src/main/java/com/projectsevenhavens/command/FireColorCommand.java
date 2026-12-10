package com.projectsevenhavens.command;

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
        if (!hasPermission(sender) || !isPlayer(sender) || !correctLength(sender, args.size(), 0, 1)) return;
        var data = ((Player)sender).getPersistentDataContainer();
        var key = new NamespacedKey("projectsevenhavens", "fire_color");
        if (!args.isEmpty()) {
            String name = args.get(0).toLowerCase(Locale.ROOT);
            String color = FireAbility.resolveParticleColor(name);
            if (name.equals("reset") || name.equals("default")) data.remove(key);
            else if (color.equals("rainbow") || color.matches("#[0-9a-f]{6}")) data.set(key, PersistentDataType.STRING, name);
            else {
                sender.sendMessage("Choose orange, blue, jade, violet, crimson, pearl, rainbow, #RRGGBB or reset.");
                return;
            }
        }
        sender.sendMessage("Your fire particles: " + data.getOrDefault(key, PersistentDataType.STRING, "default"));
    }
    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        return sender instanceof Player && sender.hasPermission("bending.command.firecolor") && args.isEmpty()
                ? List.of("orange", "blue", "jade", "violet", "crimson", "pearl", "rainbow", "reset") : List.of();
    }
}
