package com.projectsevenhavens.command;

import java.util.List;
import java.util.UUID;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.avatar.EnergyLocks;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.UiColors;

/** Lift only an Energy lock, including one whose owner is offline. */
public final class EnergyCommand extends BendingCommand {
    public EnergyCommand() {
        super("energy", "/b energy restore <player>", "Lift EnergySeal or EnergySever without changing a profile.",
                new String[] { "energy" });
    }

    @Override public boolean visibleTo(CommandSender sender) {
        return EnergyLocks.canRestore(sender);
    }

    @Override protected boolean hasPermission(CommandSender sender) {
        if (visibleTo(sender)) return true;
        ChatUtil.sendBrandingMessage(sender, noPermissionMessage);
        return false;
    }

    @Override public void execute(CommandSender sender, List<String> args) {
        if (!hasPermission(sender)) return;
        if (args.size() != 2 || !args.get(0).equalsIgnoreCase("restore")) {
            help(sender, false);
            return;
        }
        String name = args.get(1);
        if (name.length() == 36) {
            try {
                UUID id = UUID.fromString(name);
                if (id.toString().equalsIgnoreCase(name)) {
                    finish(sender, id);
                    return;
                }
            } catch (IllegalArgumentException ignored) {
                // Reject malformed IDs without starting an offline name lookup.
            }
        }
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            help(sender, false);
            return;
        }
        // Exact online match or the standard asynchronous offline lookup.
        getPlayer(name).whenComplete((player, error) ->
                finish(sender, error == null && player != null ? player.getUniqueId() : null));
    }

    private void finish(CommandSender sender, UUID id) {
        if (instances.get(getName()) != this || sender instanceof Player p && !p.isOnline() || !hasPermission(sender)) return;
        if (id == null) {
            ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + "Could not resolve this player. Try their UUID.");
        } else if (EnergyLocks.restore(sender, id)) {
            ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + "Energy restriction lifted.");
        } else if (EnergyLocks.isLocked(id)) {
            ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + "Energy lock storage is unavailable. Try again shortly.");
        } else {
            ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + "No active Energy restriction for this player.");
        }
    }

    @Override protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        if (!visibleTo(sender)) return List.of();
        if (args.isEmpty()) return List.of("restore");
        if (args.size() == 1 && args.get(0).equalsIgnoreCase("restore")) return getOnlinePlayerNames(sender);
        return List.of();
    }
}
