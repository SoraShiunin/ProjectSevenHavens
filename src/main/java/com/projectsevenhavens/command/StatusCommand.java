package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.util.List;
import java.util.TreeMap;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoard;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;

public class StatusCommand extends BendingCommand {
    public StatusCommand() {
        super("status", "/b status [feedback]", ConfigManager.languageConfig.get().getString(
                "Commands.Status.Description", "Show your selected slot, stamina and cooldowns. Use /b status feedback to toggle cast hints for this session."),
                new String[] {"status", "s"});
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        var liveBranch248 = BloodGate.StatusCommand_execute_branch1.observe(hasPermission(sender));
        if (liveBranch248.probe == 2) liveBranch248 = liveBranch248.observe(correctLength(sender, args.size(), 0, 1));
        if (liveBranch248.probe == 3) liveBranch248 = liveBranch248.observe(isPlayer(sender));
        if (liveBranch248.accept()) {
            return;
        }
        Player player = (Player) sender;
        if (!args.isEmpty()) {
            if (!"feedback".equalsIgnoreCase(args.getFirst())) {
                help(sender, false);
                return;
            }
            boolean on = ChatUtil.toggleFeedback(player);
            player.sendMessage(UiColors.state(on) + (on ? "Cast feedback on" + UiColors.TEXT
                    + " until disconnect or reload. Use " + UiColors.SETTING + "/b status feedback"
                    + UiColors.TEXT + " to turn it off." : "Cast feedback off."));
            return;
        }
        BendingPlayer bending = ChatUtil.viewerProfile(player);
        if (bending == null) {
            sender.sendMessage(UiColors.WARNING + ConfigManager.languageConfig.get().getString("Commands.Bind.LoadingInfo", "Bending data is still loading."));
            return;
        }
        Player session = bending.getPlayer();
        long active = CoreAbility.getAbilitiesByInstances().stream()
                .filter(ability -> ability.getPlayer() == session && !(ability instanceof PassiveAbility))
                .map(CoreAbility::getName).distinct().count();
        var language = ConfigManager.languageConfig.get();
        String summary = language.getString("Commands.Status.Active", "{active} active").replace("{active}", UiColors.TITLE + Long.toString(active) + UiColors.MUTED);
        if (Stamina.enabled()) {
            summary = language.getString("Commands.Status.Stamina", "Stamina {current}/{maximum} · {active}")
                    .replace("{current}", Stamina.displayColor(session) + Long.toString(Math.round(Stamina.remaining(session))) + UiColors.DIVIDER)
                    .replace("{maximum}", UiColors.TEXT + Long.toString(Math.round(Stamina.maximum())) + UiColors.DIVIDER)
                    .replace("{active}", summary);
        }
        sender.sendMessage(UiColors.MUTED + summary);
        sender.sendMessage(ChatUtil.coloredStatus(player, bending));
        long now = System.currentTimeMillis();
        // Keep subactions beside their owner and show the longest timer for duplicate display labels.
        var timers = new TreeMap<String, Integer>(String.CASE_INSENSITIVE_ORDER);
        var entries = new java.util.ArrayList<>(bending.getCooldowns().entrySet());
        int[] labels = new int[entries.size()];
        long[] deadlines = new long[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            deadlines[i] = entry.getValue().getCooldown();
            labels[i] = deadlines[i] > now
                    ? timers.computeIfAbsent(BendingBoard.cooldownLabel(entry.getKey()), ignored -> timers.size()) : -1;
        }
        long[] remaining = new long[timers.size()];
        if (BloodRules.commands_status(now, labels, deadlines, remaining) > 0) ChatUtil.sectionBreak(sender);
        String format = language.getString("Commands.Status.Cooldown", "{ability}: {seconds}s");
        timers.forEach((label, group) -> sender.sendMessage(format.replace("{ability}", UiColors.TEXT + label + UiColors.DIVIDER)
                .replace("{seconds}", UiColors.WARNING + ChatUtil.cooldownSeconds(remaining[group]))));
    }

    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        return args.isEmpty() && sender instanceof Player && sender.hasPermission("bending.command.status")
                ? List.of("feedback") : List.of();
    }
}
