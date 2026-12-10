package com.projectsevenhavens.command;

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
                "Review or resolve Extraction receipts.", new String[] {"extraction"});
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
            Extraction.recovery(sender, request).forEach(sender::sendMessage);
        } catch (IllegalArgumentException error) {
            sender.sendMessage(error.getMessage());
        } catch (IOException error) {
            ProjectSevenHavens.log.warning("Extraction receipt operation failed: " + error.getMessage());
            sender.sendMessage("Extraction could not read or save the receipt.");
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
