package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.bukkit.command.CommandSender;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.earthbending.metal.Extraction;

public class ExtractionCommand extends BendingCommand {
    private static final Set<String> RESOLUTIONS = Set.of("reconcile", "forfeit", "retire");

    public ExtractionCommand() {
        super("extraction", "/b extraction [list|inspect|reconcile|forfeit|retire]",
                "Use /b extraction list, then /b extraction inspect <id> to review the saved state.", new String[] {"extraction"});
    }

    private void explainResolutions(CommandSender sender) {
        if (!sender.hasPermission("bending.command.extraction.resolve")) return;
        sender.sendMessage(UiColors.WARNING + "Reconcile" + UiColors.TEXT + " checks the saved items and source. It may reapply the ore change.");
        sender.sendMessage(UiColors.WARNING + "Forfeit" + UiColors.TEXT + " unlocks the inventory without giving items. The source stays locked.");
        sender.sendMessage(UiColors.WARNING + "Retire" + UiColors.TEXT + " removes an eligible restored golem without drops and keeps the receipt.");
        sender.sendMessage(UiColors.LINK + "/b extraction <reconcile|forfeit|retire> <id> <review token> confirm");
    }

    @Override
    public void help(CommandSender sender, boolean description) {
        super.help(sender, description);
        if (description) explainResolutions(sender);
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        if (!hasPermission(sender)) return;
        String action = args.isEmpty() ? "list" : args.getFirst().toLowerCase(Locale.ROOT);
        if (RESOLUTIONS.contains(action) && !hasPermission(sender, "resolve")) return;
        List<String> request = new java.util.ArrayList<>(args);
        if (request.isEmpty()) request.add(action);
        else request.set(0, action);
        try {
            Extraction.recovery(sender, request).forEach(line -> sender.sendMessage(UiColors.TEXT + line));
            if (action.equals("inspect")) explainResolutions(sender);
        } catch (IllegalArgumentException error) {
            sender.sendMessage(UiColors.NEGATIVE + error.getMessage());
        } catch (IOException error) {
            ProjectSevenHavens.log.warning("Extraction receipt operation failed: " + error.getMessage());
            sender.sendMessage(UiColors.NEGATIVE + "Extraction could not read or save the receipt.");
        }
    }

    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        if (!sender.hasPermission("bending.command.extraction")) return List.of();
        boolean canResolve = sender.hasPermission("bending.command.extraction.resolve");
        if (args.isEmpty()) {
            return canResolve ? List.of("list", "inspect", "reconcile", "forfeit", "retire") : List.of("list", "inspect");
        }
        if (canResolve && args.size() == 3 && RESOLUTIONS.contains(args.getFirst().toLowerCase(Locale.ROOT))) {
            return List.of("confirm");
        }
        return List.of();
    }
}
