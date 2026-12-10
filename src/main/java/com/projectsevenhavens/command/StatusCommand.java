package com.projectsevenhavens.command;

import java.util.List;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;

public class StatusCommand extends BendingCommand {
    public StatusCommand() {
        super("status", "/b status", ConfigManager.languageConfig.get().getString(
                "Commands.Status.Description", "Show stamina and active cooldowns."),
                new String[] {"status", "s"});
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        if (!hasPermission(sender) || !correctLength(sender, args.size(), 0, 0) || !isPlayer(sender)) {
            return;
        }
        Player player = (Player) sender;
        BendingPlayer bending = BendingPlayer.getBendingPlayer(player);
        if (bending == null) {
            return;
        }
        long active = com.projectsevenhavens.ability.CoreAbility.getAbilitiesByInstances().stream()
                .filter(ability -> player.equals(ability.getPlayer()) && !(ability instanceof com.projectsevenhavens.ability.PassiveAbility))
                .map(com.projectsevenhavens.ability.CoreAbility::getName).distinct().count();
        var language = ConfigManager.languageConfig.get();
        String summary = language.getString("Commands.Status.Active", "{active} active").replace("{active}", Long.toString(active));
        if (Stamina.enabled()) {
            summary = language.getString("Commands.Status.Stamina", "Stamina {current}/{maximum} · {active}")
                    .replace("{current}", Long.toString(Math.round(Stamina.remaining(player))))
                    .replace("{maximum}", Long.toString(Math.round(Stamina.maximum())))
                    .replace("{active}", summary);
        }
        sender.sendMessage(summary);
        long now = System.currentTimeMillis();
        bending.getCooldowns().entrySet().stream()
                .filter(entry -> entry.getValue().getCooldown() > now)
                .sorted(java.util.Map.Entry.comparingByKey())
                .forEach(entry -> sender.sendMessage(language.getString("Commands.Status.Cooldown", "{ability}: {seconds}s")
                        .replace("{ability}", entry.getKey())
                        .replace("{seconds}", String.format(java.util.Locale.ROOT, "%.1f",
                                (entry.getValue().getCooldown() - now) / 1000.0))));
    }
}
