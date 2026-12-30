package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.OfflineBendingPlayer;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.PlayerCooldownChangeEvent;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.Cooldown;
import com.projectsevenhavens.util.TimeUtil;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CooldownCommand extends BendingCommand {

    private static final List<String> ACTIONS = List.of("", "view", "set", "reset");
    private static final Set<String> COOLDOWNS = new HashSet<>();

    public CooldownCommand() {
        super("cooldown", "/b cooldown view [player] | reset <player> <timer|all> | set <player> <timer> <time>", ConfigManager.languageConfig.get().getString("Commands.Cooldown.Description"), new String[] {"cooldown", "cooldowns", "cd"});

        COOLDOWNS.add("ChooseElement");

        Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> {
            for (CoreAbility ability : CoreAbility.getAbilities()) {
                var liveBranch159 = BloodGate.CooldownCommand_open_branch1.observe(ability.isHiddenAbility());
                if (liveBranch159.probe == 2) liveBranch159 = liveBranch159.observe(ability instanceof PassiveAbility);
                if (liveBranch159.probe == 3) liveBranch159 = liveBranch159.observe(ability.isEnabled());
                if (liveBranch159.accept()) continue;

                COOLDOWNS.add(ability.getName());
            }
        }, 1);
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        if (!hasPermission(sender)) return;
        int[] plan = new int[3];
        int verb = BloodRules.latch_request(args.isEmpty() ? new int[0]
                : args.getFirst().toLowerCase(java.util.Locale.ROOT).chars().toArray(), args.size(), plan);
        if (verb == 0) {
            help(sender, false);
            return;
        }
        String action = ACTIONS.get(verb);
        if (!hasPermission(sender, action)) return;
        if (plan[0] != 0) {
            if (isPlayer(sender)) _execute(sender, args, (Player) sender);
            return;
        }
        // View links can contain a literal multi-word key such as "MetalClips Shoot".
        List<String> list;
        if (plan[1] == 0) list = args;
        else {
            String key = String.join(" ", args.subList(2, plan[1]));
            list = plan[2] != 0 ? List.of(action, args.get(1), key, args.getLast())
                    : List.of(action, args.get(1), key);
        }

        this.getPlayer(list.get(1)).thenAccept(oPlayer -> {
            var liveBranch160 = BloodGate.CooldownCommand_execute_branch1.observe(oPlayer == null);
            if (liveBranch160.probe == 2) liveBranch160 = liveBranch160.observe(oPlayer.isOnline());
            if (liveBranch160.probe == 3) liveBranch160 = liveBranch160.observe(oPlayer.hasPlayedBefore());
            if (liveBranch160.accept()) {
                ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Cooldown.InvalidPlayer"));
                return;
            }
            _execute(sender, list, oPlayer);
        }).exceptionally(e -> {
            e.printStackTrace();
            return null;
        });
    }

    public void _execute(CommandSender sender, List<String> list, OfflinePlayer oPlayer) {

        BendingPlayer.getOrLoadOfflineAsync(oPlayer).thenAcceptAsync(bPlayer -> {
            var liveBranch161 = BloodGate.CooldownCommand__execute_branch1.observe(currentProfile(sender, bPlayer));
            if (liveBranch161.probe == 2) liveBranch161 = liveBranch161.observe(hasPermission(sender));
            if (liveBranch161.accept()) return;
            int verb = BloodRules.latch_dispatch(list.getFirst().toLowerCase(java.util.Locale.ROOT).chars().toArray(),
                    list.size(), list.size() > 2 && list.get(2).isBlank());
            if (verb == 0) {
                help(sender, false);
                return;
            }
            if (!hasPermission(sender, ACTIONS.get(verb))) return;
            if (verb == 1) {
                long now = System.currentTimeMillis();
                var snapshot = new ArrayList<>(bPlayer.getCooldowns().entrySet());
                long[] deadlines = snapshot.stream().mapToLong(e -> e.getValue().getCooldown()).toArray();
                int[] order = new int[11];
                int visible = BloodRules.latch_timers(now, deadlines, order);
                int count = Math.abs(visible);

                if (count == 0) {
                    String titleMessage = ConfigManager.languageConfig.get().getString("Commands.Cooldown.ViewNone").replace("{player}", oPlayer.getName());
                    ChatUtil.sendBrandingMessage(sender, UiColors.MUTED + titleMessage);
                    return;
                }

                String titleMessage = ConfigManager.languageConfig.get().getString("Commands.Cooldown.View");
                if (visible < 0) {
                    titleMessage = ConfigManager.languageConfig.get().getString("Commands.Cooldown.ViewMax");
                }
                titleMessage = titleMessage.replace("{player}", oPlayer.getName()).replace("{number}", String.valueOf(count));
                ChatUtil.sendBrandingMessage(sender, UiColors.TITLE + titleMessage);
                ChatUtil.sectionBreak(sender);
                for (int i = 0; i < count; i++) {
                    var entry = snapshot.get(order[i]);
                    String cooldownName = entry.getKey();
                    String message = UiColors.LINK + cooldownName + UiColors.DIVIDER + ": " + UiColors.WARNING +
                            TimeUtil.formatTime(entry.getValue().getCooldown() - now);
                    if (!sender.hasPermission("bending.command.cooldown.reset")) {
                        sender.sendMessage(message);
                        continue;
                    }
                    String showText = ConfigManager.languageConfig.get().getString("Commands.Cooldown.ResetPreview").replace("{cooldown}", cooldownName);
                    HoverEvent hoverEvent = new HoverEvent(HoverEvent.Action.SHOW_TEXT, TextComponent.fromLegacyText(UiColors.WARNING + showText));
                    ClickEvent clickEvent = new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/b cooldown reset " + oPlayer.getName() + " " + cooldownName);
                    TextComponent textComponent = new TextComponent(TextComponent.fromLegacyText(message));
                    textComponent.setClickEvent(clickEvent);
                    textComponent.setHoverEvent(hoverEvent);
                    sender.spigot().sendMessage(textComponent);
                }
                return;
            }

            String cooldown = list.get(2);
            long time = 0;
            if (verb == 2) {
                try {
                    time = TimeUtil.unformatTime(list.get(3));
                } catch (NumberFormatException e) {
                    time = -1;
                }
            }
            int[] plan = new int[2];
            int operation = BloodRules.latch_update(verb, cooldown.equals("*") || cooldown.equalsIgnoreCase("ALL"), time, plan);
            var liveBranch162 = BloodGate.CooldownCommand__execute_branch2.observe(plan[0] != 0);
            if (liveBranch162.probe == 2) liveBranch162 = liveBranch162.observe(hasPermission(sender, "reset"));
            if (liveBranch162.accept()) return;
            if (operation == -1) {
                ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get()
                        .getString("Commands.Cooldown.InvalidTime").replace("{value}", list.get(3)));
                return;
            }
            if (operation == -2) {
                ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get()
                        .getString("Commands.Cooldown.SetAll").replace("{player}", oPlayer.getName()));
                return;
            }
            if (operation == 1) {
                resetAll(sender, bPlayer, oPlayer);
                return;
            }
            String fixedCooldown = setCooldown(sender, bPlayer, cooldown, time);
            if (fixedCooldown == null) return;
            String message = ConfigManager.languageConfig.get().getString(plan[1] != 0 ? "Commands.Cooldown.Set" : "Commands.Cooldown.Reset")
                    .replace("{player}", oPlayer.getName()).replace("{cooldown}", fixedCooldown);
            if (plan[1] != 0) {
                message = message.replace("{value}", TimeUtil.formatTime(Math.max(0L,
                        bPlayer.getCooldown(fixedCooldown) - System.currentTimeMillis())));
            }
            ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + message);
        }, task -> {
            if (Bukkit.isPrimaryThread()) task.run();
            else Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, task);
        }).exceptionally(e -> {
            e.printStackTrace();
            return null;
        });
    }

    private void resetAll(CommandSender sender, OfflineBendingPlayer player, OfflinePlayer target) {
        var snapshot = new java.util.HashMap<>(player.getCooldowns());
        int[] sweep = new int[5], finish = new int[3];
        if (!BloodRules.registergate_reset(sweep, finish)) return;
        timers: for (var entry : snapshot.entrySet()) {
            for (int step : sweep) {
                boolean pass = switch (Math.abs(step)) {
                    case BloodRules.REGISTERGATE_OP_CURRENT -> currentProfile(sender, player);
                    case BloodRules.REGISTERGATE_OP_PERMISSION -> hasPermission(sender);
                    case BloodRules.REGISTERGATE_OP_RESET_PERMISSION -> hasPermission(sender, "reset");
                    case BloodRules.REGISTERGATE_OP_UNCHANGED -> player.getCooldowns().get(entry.getKey()) == entry.getValue();
                    case BloodRules.REGISTERGATE_OP_REMOVE -> {
                        player.removeCooldown(entry.getKey());
                        yield true;
                    }
                    default -> throw new IllegalStateException("Unknown cooldown reset step");
                };
                if (!pass) {
                    if (step < 0) break timers;
                    continue timers;
                }
            }
        }
        for (int step : finish) {
            switch (step) {
                case BloodRules.REGISTERGATE_OP_CURRENT -> { if (!currentProfile(sender, player)) return; }
                case BloodRules.REGISTERGATE_OP_PERSIST -> { if (ProjectSevenHavens.isDatabaseCooldownsEnabled()) player.saveCooldowns(); }
                case BloodRules.REGISTERGATE_OP_REPORT -> {
                    if (!player.getCooldowns().isEmpty()) {
                        ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + "Some cooldowns could not be reset.");
                        return;
                    }
                    ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + ConfigManager.languageConfig.get()
                            .getString("Commands.Cooldown.ResetAll").replace("{player}", target.getName()));
                }
            }
        }
    }

    private String setCooldown(CommandSender sender, OfflineBendingPlayer bPlayer, String cooldown, long time) {
        String fixedCooldown = java.util.stream.Stream.concat(bPlayer.getCooldowns().keySet().stream(), COOLDOWNS.stream())
                .filter(s -> s.equalsIgnoreCase(cooldown)).findFirst().orElse(null);
        if (fixedCooldown == null) {
            ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Cooldown.InvalidCooldown"));
            return null;
        }

        Cooldown previous = bPlayer.getCooldowns().get(fixedCooldown);
        final PlayerCooldownChangeEvent event = new PlayerCooldownChangeEvent(bPlayer.getPlayer(), fixedCooldown, time, time <= 0 ? PlayerCooldownChangeEvent.Result.REMOVED : PlayerCooldownChangeEvent.Result.SET);
        Bukkit.getServer().getPluginManager().callEvent(event);
        var liveBranch163 = BloodGate.CooldownCommand_setCooldown_branch1.observe(event.isCancelled());
        if (liveBranch163.probe == 2) liveBranch163 = liveBranch163.observe(currentProfile(sender, bPlayer));
        if (liveBranch163.probe == 3) liveBranch163 = liveBranch163.observe(hasPermission(sender));
        if (liveBranch163.probe == 4) liveBranch163 = liveBranch163.observe(bPlayer.getCooldowns().get(fixedCooldown) == previous);
        if (liveBranch163.accept()) {
            var liveBranch164 = BloodGate.CooldownCommand_setCooldown_branch2.observe(time > 0);
            if (liveBranch164.probe == 2) liveBranch164 = liveBranch164.observe(hasPermission(sender, "set"));
            if (liveBranch164.accept()) return null;
            long deadline = BloodRules.menu_cooldown_time(time, time > 0 ? event.getCooldown() : 0L, System.currentTimeMillis());
            if (deadline == 0) {
                if (!hasPermission(sender, "reset")) return null;
                bPlayer.getCooldowns().remove(fixedCooldown);
            } else {
                Cooldown cooldownObject = new Cooldown(deadline,
                        !bPlayer.isOnline() || (previous != null && previous.isDatabase()));
                bPlayer.getCooldowns().put(fixedCooldown, cooldownObject);
            }
            if (ProjectSevenHavens.isDatabaseCooldownsEnabled()) bPlayer.saveCooldowns();
            if (bPlayer instanceof BendingPlayer online) {
                var liveBranch165 = BloodGate.CooldownCommand_setCooldown_branch3.observe(online.getPlayer().isOnline());
                if (liveBranch165.probe == 2) liveBranch165 = liveBranch165.observe(BendingPlayer.getBendingPlayer(online.getPlayer()) == online);
                if (liveBranch165.accept()) {
                BendingBoardManager.updateBoard(online.getPlayer(), fixedCooldown, deadline > 0, 0);
            }
            }
            return fixedCooldown;
        }

        return null;
    }

    private static String actionName(String token) {
        return ACTIONS.get(BloodRules.latch_verb(token.toLowerCase(java.util.Locale.ROOT).chars().toArray()));
    }

    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        if (args.isEmpty()) return java.util.stream.Stream.of("view", "set", "reset")
                .filter(action -> sender.hasPermission("bending.command.cooldown." + action)).toList();
        String action = actionName(args.getFirst());
        var liveBranch166 = BloodGate.CooldownCommand_getTabCompletion_branch1.observe(action.isEmpty());
        if (liveBranch166.probe == 2) liveBranch166 = liveBranch166.observe(sender.hasPermission("bending.command.cooldown." + action));
        if (liveBranch166.accept()) return List.of();
        int tab = BloodRules.latch_timer_tab(action.equals("set"), action.equals("reset"), args.size(),
                args.size() > 2 && action.equals("set") && (args.get(2).equals("*") || args.get(2).equalsIgnoreCase("all")));
        if (tab == 1) return getOnlinePlayerNames(sender);
        if (tab == 2 || tab == 3) {
            var names = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
            names.addAll(COOLDOWNS);
            if (tab == 3) names.add("all");
            else {
                names.remove("*");
                names.remove("all");
            }
            return new ArrayList<>(names);
        }
        if (tab == 4
                && COOLDOWNS.stream().anyMatch(String.join(" ", args.subList(2, args.size()))::equalsIgnoreCase)) {
            return List.of("60s", "30m", "2h", "30d");
        }
        return List.of();
    }

    public static void addCooldownType(String cooldown) {
        COOLDOWNS.add(cooldown);
    }
}
