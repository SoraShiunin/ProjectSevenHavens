package com.projectsevenhavens.command;

import java.util.List;
import java.util.Comparator;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.PassiveManager;

public class PassiveCommand extends BendingCommand {
    public PassiveCommand() {
        super("passive", "/b passive [ability on|off]", "List or toggle your individual passives.", new String[]{"passive", "passives", "pa"});
    }

    static boolean available(Player player, BendingPlayer bp, CoreAbility ability) {
        return bp != null && ability instanceof PassiveAbility && ability.isEnabled() && bp.hasElement(ability.getElement())
                && player.hasPermission("bending." + ability.getElement().getName() + ".passive")
                && player.hasPermission("bending.ability." + ability.getName());
    }

    static net.md_5.bungee.api.chat.TextComponent toggleLink(CoreAbility ability, BendingPlayer bp, boolean includeName) {
        boolean enabled = bp.individualPassiveEnabled(ability);
        var link = new net.md_5.bungee.api.chat.TextComponent((includeName ? ability.getName() + " · " : "  ") + (enabled ? "On" : "Off"));
        link.setColor(ability.getElement().getColor());
        link.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND,
                "/b passive " + ability.getName() + (enabled ? " off" : " on")));
        return link;
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        if (!hasPermission(sender) || !isPlayer(sender)) return;
        Player player = (Player)sender;
        BendingPlayer bp = BendingPlayer.getBendingPlayer(player);
        if (bp == null) {
            sender.sendMessage(com.projectsevenhavens.configuration.ConfigManager.languageConfig.get()
                    .getString("Commands.Bind.LoadingInfo", "Bending data is still loading."));
            return;
        }
        if (args.isEmpty()) {
            PassiveManager.getPassives().values().stream().filter(a -> available(player, bp, a))
                    .sorted(Comparator.comparing(CoreAbility::getName)).forEach(a ->
                        player.spigot().sendMessage(toggleLink(a, bp, true)));
            return;
        }
        if (args.size() != 2 || !(args.get(1).equalsIgnoreCase("on") || args.get(1).equalsIgnoreCase("off"))) {
            help(sender, false);
            return;
        }
        CoreAbility ability = CoreAbility.getAbility(args.get(0));
        if (!available(player, bp, ability)) {
            sender.sendMessage("That passive is unavailable.");
            return;
        }
        bp.setIndividualPassive(ability, args.get(1).equalsIgnoreCase("on"));
        player.spigot().sendMessage(toggleLink(ability, bp, true));
        if (instances.get("list") instanceof ListCommand list) list.refreshPassives(player);
    }

    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        if (!(sender instanceof Player player) || !player.hasPermission("bending.command.passive")) return List.of();
        BendingPlayer bp = BendingPlayer.getBendingPlayer(player);
        if (bp == null) return List.of();
        if (args.isEmpty()) return PassiveManager.getPassives().values().stream().filter(a -> available(player, bp, a))
                .map(CoreAbility::getName).distinct().sorted().toList();
        return args.size() == 1 && available(player, bp, CoreAbility.getAbility(args.get(0))) ? List.of("on", "off") : List.of();
    }
}
