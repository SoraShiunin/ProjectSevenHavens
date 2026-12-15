package com.projectsevenhavens.command;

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
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CooldownCommand extends BendingCommand {

    private static final Set<String> COOLDOWNS = new HashSet<>();

    public CooldownCommand() {
        super("cooldown", "/b cooldown view [player] | reset <player> <timer|all> | set <player> <timer> <time>", ConfigManager.languageConfig.get().getString("Commands.Cooldown.Description"), new String[] {"cooldown", "cooldowns", "cd"});

        COOLDOWNS.add("ChooseElement");

        Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> {
            for (CoreAbility ability : CoreAbility.getAbilities()) {
                if (ability.isHiddenAbility() || ability instanceof PassiveAbility || !ability.isEnabled()) continue;

                COOLDOWNS.add(ability.getName());
            }
        }, 1);
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        if (!hasPermission(sender)) return;
        String action = args.isEmpty() ? "" : actionName(args.getFirst());
        if (action.isEmpty() || action.equals("view") && args.size() > 2
                || action.equals("reset") && args.size() < 3 || action.equals("set") && args.size() < 4) {
            help(sender, false);
            return;
        }
        if (!hasPermission(sender, action)) return;
        if (args.size() == 1 && !isPlayer(sender)) return;
        // The view links use the real cooldown key, including spaces in e.g. "MetalClips Shoot".
        List<String> list = switch (action) {
            case "reset" -> args.size() > 3
                    ? List.of(action, args.get(1), String.join(" ", args.subList(2, args.size()))) : args;
            case "set" -> args.size() > 4
                    ? List.of(action, args.get(1), String.join(" ", args.subList(2, args.size() - 1)), args.getLast()) : args;
            default -> args;
        };

        if (list.size() == 1) {
            _execute(sender, list, (Player) sender);
            return;
        }

        this.getPlayer(list.get(1)).thenAccept(oPlayer -> {
            if (oPlayer == null || (!oPlayer.isOnline() && !oPlayer.hasPlayedBefore())) {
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
            if (!currentProfile(sender, bPlayer) || !hasPermission(sender)) return;
            if (Arrays.asList(new String[] {"view", "v"}).contains(list.get(0).toLowerCase(java.util.Locale.ROOT))) {
                if (!this.hasPermission(sender, "view")) {
                    return;
                }

                long now = System.currentTimeMillis();
                var cooldowns = bPlayer.getCooldowns().entrySet().stream()
                        .sorted(Comparator.comparingLong(entry -> entry.getValue().getCooldown()))
                        .filter(entry -> entry.getValue().getCooldown() > now)
                        .limit(11).toList();

                if (cooldowns.isEmpty()) {
                    String titleMessage = ConfigManager.languageConfig.get().getString("Commands.Cooldown.ViewNone").replace("{player}", oPlayer.getName());
                    ChatUtil.sendBrandingMessage(sender, UiColors.MUTED + titleMessage);
                    return;
                }

                String titleMessage = ConfigManager.languageConfig.get().getString("Commands.Cooldown.View");
                if (cooldowns.size() > 10) {
                    titleMessage = ConfigManager.languageConfig.get().getString("Commands.Cooldown.ViewMax");
                }
                titleMessage = titleMessage.replace("{player}", oPlayer.getName()).replace("{number}", Math.min(cooldowns.size(), 10) + "");
                ChatUtil.sendBrandingMessage(sender, UiColors.TITLE + titleMessage);
                ChatUtil.sectionBreak(sender);
                for (int i = 0; i < 10 && i < cooldowns.size(); i++) {
                    var entry = cooldowns.get(i);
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

            boolean set = Arrays.asList(new String[] {"set", "s"}).contains(list.get(0).toLowerCase(java.util.Locale.ROOT));

            if (list.size() != (set ? 4 : 3) || list.get(2).isBlank()) {
                help(sender, false);
                return;
            }
            String cooldown = list.get(2);
            if (set) {
                if (!this.hasPermission(sender, "set")) {
                    return;
                }

                long time;
                try {
                    time = TimeUtil.unformatTime(list.get(3));
					if (time < 0) throw new NumberFormatException("Negative cooldown");
                } catch (NumberFormatException e) {
                    ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Cooldown.InvalidTime").replace("{value}", list.get(3)));
                    return;
                }
                if (time == 0 && !hasPermission(sender, "reset")) return;
                if (cooldown.equals("*") || cooldown.equalsIgnoreCase("ALL")) {
                    if (time == 0) {
                        resetAll(sender, bPlayer, oPlayer);
                        return;
                    }
                    ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + ConfigManager.languageConfig.get().getString("Commands.Cooldown.SetAll").replace("{player}", oPlayer.getName()));
                    return;
                }

                String fixedCooldown = setCooldown(sender, bPlayer, cooldown, time);
                if (fixedCooldown == null) {
                    return;
                }

                String message = ConfigManager.languageConfig.get().getString("Commands.Cooldown.Set").replace("{player}",
                        oPlayer.getName()).replace("{cooldown}", fixedCooldown).replace("{value}", TimeUtil.formatTime(Math.max(0L, bPlayer.getCooldown(fixedCooldown) - System.currentTimeMillis())));
                ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + message);
            } else {
                if (!this.hasPermission(sender, "reset")) {
                    return;
                }
                if (cooldown.equals("*") || cooldown.equalsIgnoreCase("ALL")) {
                    resetAll(sender, bPlayer, oPlayer);
                    return;
                }

                String fixedCooldown = setCooldown(sender, bPlayer, cooldown, 0);
                if (fixedCooldown == null) {
                    return;
                }

                String message = ConfigManager.languageConfig.get().getString("Commands.Cooldown.Reset").replace("{player}",
                        oPlayer.getName()).replace("{cooldown}", fixedCooldown);
                ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + message);
            }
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
        for (var entry : snapshot.entrySet()) {
            if (!currentProfile(sender, player) || !hasPermission(sender) || !hasPermission(sender, "reset")) break;
            if (player.getCooldowns().get(entry.getKey()) == entry.getValue()) player.removeCooldown(entry.getKey());
        }
        if (!currentProfile(sender, player)) return;
        if (ProjectSevenHavens.isDatabaseCooldownsEnabled()) player.saveCooldowns();
        if (!player.getCooldowns().isEmpty()) {
            ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + "Some cooldowns could not be reset.");
            return;
        }
        ChatUtil.sendBrandingMessage(sender, UiColors.POSITIVE + ConfigManager.languageConfig.get()
                .getString("Commands.Cooldown.ResetAll").replace("{player}", target.getName()));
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
        if (!event.isCancelled() && currentProfile(sender, bPlayer) && hasPermission(sender)
                && bPlayer.getCooldowns().get(fixedCooldown) == previous) {
            if (time > 0 && !hasPermission(sender, "set")) return null;
            if (time > 0) time = event.getCooldown();
            if (time <= 0) {
                if (!hasPermission(sender, "reset")) return null;
                bPlayer.getCooldowns().remove(fixedCooldown);
            } else {
                long now = System.currentTimeMillis();
                Cooldown cooldownObject = new Cooldown(now + Math.min(time, Long.MAX_VALUE - now),
                        !bPlayer.isOnline() || (previous != null && previous.isDatabase()));
                bPlayer.getCooldowns().put(fixedCooldown, cooldownObject);
            }
            if (ProjectSevenHavens.isDatabaseCooldownsEnabled()) bPlayer.saveCooldowns();
            if (bPlayer instanceof BendingPlayer online && online.getPlayer().isOnline()
                    && BendingPlayer.getBendingPlayer(online.getPlayer()) == online) {
                BendingBoardManager.updateBoard(online.getPlayer(), fixedCooldown, time > 0, 0);
            }
            return fixedCooldown;
        }

        return null;
    }

    private static String actionName(String token) {
        return switch (token.toLowerCase(java.util.Locale.ROOT)) {
            case "v", "view" -> "view";
            case "s", "set" -> "set";
            case "r", "reset" -> "reset";
            default -> "";
        };
    }

    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        if (args.isEmpty()) return java.util.stream.Stream.of("view", "set", "reset")
                .filter(action -> sender.hasPermission("bending.command.cooldown." + action)).toList();
        String action = actionName(args.getFirst());
        if (action.isEmpty() || !sender.hasPermission("bending.command.cooldown." + action)) return List.of();
        if (args.size() < 2) return getOnlinePlayerNames(sender);
        if (action.equals("view")) return List.of();
        if (args.size() == 2) {
            var names = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
            names.addAll(COOLDOWNS);
            if (action.equals("reset")) names.add("all");
            else {
                names.remove("*");
                names.remove("all");
            }
            return new ArrayList<>(names);
        }
        if (action.equals("set") && !args.get(2).equals("*") && !args.get(2).equalsIgnoreCase("all")
                && COOLDOWNS.stream().anyMatch(String.join(" ", args.subList(2, args.size()))::equalsIgnoreCase)) {
            return List.of("60s", "30m", "2h", "30d");
        }
        return List.of();
    }

    public static void addCooldownType(String cooldown) {
        COOLDOWNS.add(cooldown);
    }
}
