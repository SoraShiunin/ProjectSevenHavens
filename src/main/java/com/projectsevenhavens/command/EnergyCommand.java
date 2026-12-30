package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodRules;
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
        int kind = BloodRules.chat_identity(name.chars().toArray());
        if (kind == 2) {
            try {
                finish(sender, UUID.fromString(name));
                return;
            } catch (IllegalArgumentException ignored) {
                help(sender, false);
                return;
            }
        }
        if (kind == 0) {
            help(sender, false);
            return;
        }
        // Exact online match or the standard asynchronous offline lookup.
        getPlayer(name).whenComplete((player, error) ->
                finish(sender, error == null && player != null ? player.getUniqueId() : null));
    }

    private void finish(CommandSender sender, UUID id) {
        int plan = BloodRules.profilegate_energy(instances.get(getName()) == this, sender instanceof Player, id != null);
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.PROFILEGATE_OP_SESSION -> { if (!((Player) sender).isOnline()) return; }
                case BloodRules.PROFILEGATE_OP_ACCESS -> { if (!hasPermission(sender)) return; }
                case BloodRules.PROFILEGATE_OP_UNKNOWN ->
                        ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + "Could not resolve this player. Try their UUID.");
                case BloodRules.PROFILEGATE_OP_RESTORE -> {
                    if (EnergyLocks.restore(sender, id)) {
                        ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + "Energy restriction lifted.");
                        return;
                    }
                }
                case BloodRules.PROFILEGATE_OP_LOCKED -> {
                    if (EnergyLocks.isLocked(id)) {
                        ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + "Energy lock storage is unavailable. Try again shortly.");
                        return;
                    }
                }
                case BloodRules.PROFILEGATE_OP_UNLOCKED ->
                        ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + "No active Energy restriction for this player.");
            }
        }
    }

    @Override protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        if (!visibleTo(sender)) return List.of();
        if (args.isEmpty()) return List.of("restore");
        if (args.size() == 1 && args.get(0).equalsIgnoreCase("restore")) return getOnlinePlayerNames(sender);
        return List.of();
    }
}
