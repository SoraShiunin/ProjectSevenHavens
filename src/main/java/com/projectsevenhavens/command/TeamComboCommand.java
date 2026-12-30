package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;
import net.md_5.bungee.api.chat.ClickEvent;

/** Consent is for the saved partnership. Only unanswered invitations belong to this session. */
public final class TeamComboCommand extends BendingCommand {
    private static final String PERMISSION = "bending.command.teamcombo";
    private static final String LEAVE = UiColors.DOT + UiColors.LINK + "/b teamcombo leave";
    private static final List<String> VERBS = List.of("leave", "solo", "accept", "decline", "invite");
    private static final Map<UUID, Long> lastSent = new HashMap<>();
    // Index both participants so a second invitation cannot replace either side of the first.
    private static final Map<UUID, Invite> pending = new HashMap<>();

    private record Invite(UUID from, UUID to, String code, long sent) {
        Player other(UUID id) {
            return Bukkit.getPlayer(id.equals(to) ? from : to);
        }

        void clear() {
            pending.remove(from, this);
            pending.remove(to, this);
        }

        void show(Player recipient, Player inviter) {
            long seconds = BloodRules.commands_invite_time(System.nanoTime(), sent, false);
            recipient.sendMessage(UiColors.TEXT + "Pair with " + inviter.getName() + " for Team Combos until /b teamcombo leave?");
            String yes = "/b teamcombo accept " + code;
            String no = "/b teamcombo decline " + code;
            var accept = UiColors.text("[Accept]", UiColors.POSITIVE);
            var decline = UiColors.text("[Decline]", UiColors.NEGATIVE);
            accept.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, yes));
            decline.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, no));
            var line = UiColors.text("", UiColors.TEXT);
            line.addExtra(accept);
            line.addExtra(" ");
            line.addExtra(decline);
            line.addExtra(UiColors.text(" (" + seconds + "s)", UiColors.MUTED));
            recipient.spigot().sendMessage(line);
            recipient.sendMessage(UiColors.LINK + yes + UiColors.DOT + UiColors.LINK + no);
        }
    }

    TeamComboCommand() {
        super("teamcombo", "/b teamcombo [player|solo|leave]", "Pair up for Team Combos. Operators can play solo.",
                new String[] { "teamcombo" });
    }

    public static void forget(Player player) {
        UUID id = player.getUniqueId();
        Invite invite = pending.get(id);
        if (invite != null) invite.clear();
        lastSent.remove(id);
    }

    public static void clearInvites() {
        pending.clear();
        lastSent.clear();
    }

    private static Invite current(UUID id) {
        Invite invite = pending.get(id);
        if (invite == null || BloodRules.commands_invite_time(System.nanoTime(), invite.sent, false) > 0) return invite;
        invite.clear();
        return null;
    }

    @Override public void execute(CommandSender sender, List<String> args) {
        var liveBranch249 = BloodGate.TeamComboCommand_execute_branch1.observe(hasPermission(sender));
        if (liveBranch249.probe == 2) liveBranch249 = liveBranch249.observe(isPlayer(sender));
        if (liveBranch249.probe == 3) liveBranch249 = liveBranch249.observe(correctLength(sender, args.size(), 0, 2));
        if (liveBranch249.accept()) return;
        Player player = (Player) sender;
        int verb = args.isEmpty() ? -1 : VERBS.indexOf(args.getFirst().toLowerCase(Locale.ROOT));
        switch (BloodRules.commands_team_action(args.size(), verb)) {
            case 0 -> status(player);
            case 1 -> leave(player);
            case 2 -> solo(player);
            case 3 -> invite(player, args.getFirst());
            case 4 -> respond(player, args.get(1), true);
            case 5 -> respond(player, args.get(1), false);
            case 6 -> invite(player, args.get(1));
            default -> help(player, false);
        }
    }

    private static void status(Player player) {
        UUID id = player.getUniqueId();
        UUID partner = TeamLinks.partner(id);
        if (id.equals(partner)) {
            player.sendMessage(UiColors.SETTING + (TeamLinks.solo(player) ? "Solo Team Combos on" : "Solo requires operator status") + LEAVE);
        } else if (partner != null) {
            Player other = Bukkit.getPlayer(partner);
            player.sendMessage(UiColors.POSITIVE + (other != null && player.canSee(other)
                    ? "Paired with " + other.getName() : "Partner offline") + LEAVE);
        } else {
            Invite invite = current(id);
            if (invite != null) {
                Player other = invite.other(id);
                if (available(player, other)) {
                    if (id.equals(invite.to)) invite.show(player, other);
                    else player.sendMessage(UiColors.TEXT + "Waiting for " + other.getName() + LEAVE);
                    return;
                }
                invite.clear();
            }
            player.sendMessage(UiColors.MUTED + "No partner" + UiColors.DOT + UiColors.LINK + "/b teamcombo <player>"
                    + (player.isOp() ? UiColors.DOT + UiColors.LINK + "/b teamcombo solo" : ""));
        }
    }

    private static boolean available(Player player, Player other) {
        return other != null && player.isOnline() && other.isOnline() && player.canSee(other) && other.canSee(player)
                && other.hasPermission(PERMISSION) && TeamLinks.partner(other.getUniqueId()) == null;
    }

    private static void invite(Player player, String name) {
        UUID id = player.getUniqueId();
        if (TeamLinks.partner(id) != null || current(id) != null) {
            status(player);
            return;
        }
        Player target = Bukkit.getPlayerExact(name);
        if (target != null && id.equals(target.getUniqueId())) {
            player.sendMessage(UiColors.WARNING + "Choose another player." + (player.isOp() ? " For solo, use /b teamcombo solo." : ""));
            return;
        }
        var liveBranch250 = BloodGate.TeamComboCommand_invite_branch1.observe(available(player, target));
        if (liveBranch250.probe == 2) liveBranch250 = liveBranch250.observe(current(target.getUniqueId()) != null);
        if (liveBranch250.accept()) {
            player.sendMessage(UiColors.WARNING + "That player is unavailable for Team Combos.");
            return;
        }
        long now = System.nanoTime();
        Long last = lastSent.get(id);
        if (last != null && BloodRules.commands_invite_time(now, last, true) > 0) {
            player.sendMessage(UiColors.WARNING + "Wait a few seconds before inviting again.");
            return;
        }
        Invite invite = new Invite(id, target.getUniqueId(), UUID.randomUUID().toString().substring(0, 8), now);
        pending.put(id, invite);
        pending.put(invite.to, invite);
        lastSent.put(id, now);
        invite.show(target, player);
        player.sendMessage(UiColors.TEXT + "Invited " + target.getName() + ". Expires in 60s" + LEAVE);
    }

    private static void respond(Player player, String code, boolean accept) {
        UUID id = player.getUniqueId();
        Invite invite = current(id);
        int[] steps = new int[4];
        boolean recipient = invite != null && invite.to.equals(id);
        int count = BloodRules.registergate_reply(recipient, recipient && invite.code.equalsIgnoreCase(code), accept, steps);
        if (count == 0) {
            player.sendMessage(UiColors.WARNING + "Invalid or expired invitation. Check /b teamcombo.");
            return;
        }
        Player other = null;
        for (int i = 0; i < count; i++) {
            switch (steps[i]) {
                case BloodRules.REGISTERGATE_OP_CONSUME -> {
                    invite.clear();
                    other = Bukkit.getPlayer(invite.from);
                }
                case BloodRules.REGISTERGATE_OP_AVAILABLE -> {
                    var liveBranch251 = BloodGate.TeamComboCommand_respond_branch1.observe(available(player, other));
                    if (liveBranch251.probe == 2) liveBranch251 = liveBranch251.observe(TeamLinks.partner(id) != null);
                    if (liveBranch251.accept()) {
                        player.sendMessage(UiColors.WARNING + "That invitation is no longer available.");
                        return;
                    }
                }
                case BloodRules.REGISTERGATE_OP_DECLINE -> {
                    player.sendMessage(UiColors.TEXT + "Invitation declined.");
                    other.sendMessage(UiColors.TEXT + player.getName() + " declined your invitation.");
                }
                case BloodRules.REGISTERGATE_OP_PAIR -> {
                    if (!TeamLinks.pair(other, player)) {
                        player.sendMessage(UiColors.NEGATIVE + "Could not save your partnership.");
                        other.sendMessage(UiColors.NEGATIVE + "Could not save your partnership.");
                        return;
                    }
                }
                case BloodRules.REGISTERGATE_OP_NOTIFY -> {
                    changed(player, "Paired with " + other.getName());
                    changed(other, "Paired with " + player.getName());
                }
            }
        }
    }

    private static void solo(Player player) {
        if (!player.isOp()) {
            player.sendMessage(UiColors.WARNING + "Only operators can use solo Team Combos.");
        } else if (TeamLinks.partner(player.getUniqueId()) != null || current(player.getUniqueId()) != null) {
            status(player);
        } else if (TeamLinks.enableSolo(player)) {
            changed(player, "Solo Team Combos on");
        } else {
            player.sendMessage(UiColors.NEGATIVE + "Could not save solo mode.");
        }
    }

    private static void changed(Player player, String message) {
        BendingBoardManager.updateModeSlots(player);
        player.sendMessage(UiColors.POSITIVE + message + LEAVE);
    }

    private static void leave(Player player) {
        UUID id = player.getUniqueId();
        UUID partner = TeamLinks.partner(id);
        Invite invite = partner == null ? current(id) : null;
        int[] steps = new int[3];
        int count = BloodRules.registergate_leave(partner != null, id.equals(partner), invite != null, steps);
        for (int i = 0; i < count; i++) {
            switch (steps[i]) {
                case BloodRules.REGISTERGATE_OP_STATUS -> status(player);
                case BloodRules.REGISTERGATE_OP_CANCEL -> {
                    invite.clear();
                    Player other = invite.other(id);
                    player.sendMessage(UiColors.TEXT + "Invitation canceled.");
                    if (available(player, other)) other.sendMessage(UiColors.TEXT + "Team Combo invitation canceled.");
                }
                case BloodRules.REGISTERGATE_OP_UNLINK -> {
                    if (!TeamLinks.leave(player)) {
                        player.sendMessage(UiColors.NEGATIVE + "Could not save that change. Your link is still active.");
                        return;
                    }
                }
                case BloodRules.REGISTERGATE_OP_LEAVE -> {
                    TeamComboManager.leave(player);
                    BendingBoardManager.updateModeSlots(player);
                    player.sendMessage(UiColors.TEXT + "Team Combo mode off.");
                }
                case BloodRules.REGISTERGATE_OP_PARTNER -> {
                    Player other = Bukkit.getPlayer(partner);
                    if (other != null) {
                        TeamComboManager.leave(other);
                        BendingBoardManager.updateModeSlots(other);
                        other.sendMessage(UiColors.TEXT + "Your partner left Team Combo mode.");
                    }
                }
            }
        }
    }

    @Override protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        if (!(sender instanceof Player player) || !visibleTo(player)) return List.of();
        UUID id = player.getUniqueId();
        if (TeamLinks.partner(id) != null) return args.isEmpty() ? List.of("leave") : List.of();
        Invite invite = current(id);
        if (invite != null) {
            if (id.equals(invite.from)) return args.isEmpty() ? List.of("leave") : List.of();
            if (args.isEmpty()) return List.of("accept", "decline");
            return args.size() == 1 && (args.getFirst().equalsIgnoreCase("accept") || args.getFirst().equalsIgnoreCase("decline"))
                    ? List.of(invite.code) : List.of();
        }
        if (!args.isEmpty() && !(args.size() == 1 && args.getFirst().equalsIgnoreCase("invite"))) return List.of();
        List<String> options = new ArrayList<>();
        var liveBranch252 = BloodGate.TeamComboCommand_getTabCompletion_branch1.observe(args.isEmpty());
        if (liveBranch252.probe == 2) liveBranch252 = liveBranch252.observe(player.isOp());
        if (liveBranch252.accept()) options.add("solo");
        for (Player other : getOnlinePlayers(player)) {
            var liveBranch253 = BloodGate.TeamComboCommand_getTabCompletion_branch2.observe(id.equals(other.getUniqueId()));
            if (liveBranch253.probe == 2) liveBranch253 = liveBranch253.observe(other.canSee(player));
            if (liveBranch253.accept()) continue;
            String name = other.getName();
            boolean reserved = List.of("solo", "leave", "accept", "decline").contains(name.toLowerCase(Locale.ROOT));
            options.add(args.isEmpty() && reserved ? "invite " + name : name);
        }
        return options;
    }
}
