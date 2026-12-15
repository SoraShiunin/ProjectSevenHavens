package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.util.List;
import java.util.Comparator;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;

public class PassiveCommand extends BendingCommand {
    public PassiveCommand() {
        super("passive", "/b passive [ability on|off]", "List or toggle your individual passives.", new String[]{"passive", "passives", "pa"});
    }

    static boolean available(Player player, BendingPlayer bp, CoreAbility ability) {
        return bp != null && ability instanceof PassiveAbility && ability.isEnabled() && bp.hasElement(ability.getElement())
                && player.hasPermission("bending." + ability.getElement().getName() + ".passive")
                && player.hasPermission("bending.ability." + ability.getName());
    }

    private static String message(String key, String fallback) {
        return ConfigManager.languageConfig.get().getString("Commands.Passive." + key, fallback);
    }

    private static String suppression(BendingPlayer bp, CoreAbility ability) {
        if (bp.passivesDisabledByToggle()) return message("BendingDisabled", "Bending disabled");
        if (!bp.isToggledPassives()) return message("AllDisabled", "All passives disabled");
        var element = ability.getElement();
        // Both accessors include every parent of a subelement.
        if (!bp.isElementToggled(element) || !bp.isPassiveToggled(element)) {
            return message("ElementDisabled", "Disabled for this element");
        }
        return bp.canBendPassiveIgnoringPreference(ability) ? null : message("Inactive", "Temporarily inactive");
    }

    private static String nextToggle(BendingPlayer profile, Element element) {
        if (profile.passivesDisabledByToggle()) return Commands.isToggledForAll ? null : "/b toggle";
        if (!profile.isToggledPassives()) return "/b toggle passives";
        if (element instanceof Element.MultiSubElement multi) {
            for (Element parent : multi.getParentElements()) {
                String parentToggle = nextToggle(profile, parent);
                if (parentToggle != null) return parentToggle;
            }
        } else if (element instanceof Element.SubElement child) {
            String parentToggle = nextToggle(profile, child.getParentElement());
            if (parentToggle != null) return parentToggle;
        }
        if (!profile.isElementToggled(element)) return "/b toggle " + element.getName();
        if (!profile.isPassiveToggled(element)) return "/b toggle passives " + element.getName();
        return null;
    }

    enum View { BROWSER, LIST, UPDATED }

    static TextComponent status(Player viewer, BendingPlayer bp, CoreAbility ability, View view) {
        boolean saved = bp.individualPassiveEnabled(ability);
        String blocked = suppression(bp, ability);
        String label = blocked != null ? blocked : saved ? message("On", "On") : message("Off", "Off");
        if (blocked != null && view == View.UPDATED) {
            // A typed command can still change the saved preference underneath a group switch.
            label += " · " + (saved ? message("SavedOn", "Saved preference on") : message("SavedOff", "Saved preference off"));
        }
        if (blocked != null && view != View.BROWSER) {
            if (bp.passivesDisabledByToggle() && Commands.isToggledForAll) label += " · Server-wide";
            else if (viewer.hasPermission("bending.command.toggle")) {
                String toggle = nextToggle(bp, ability.getElement());
                if (toggle != null) label += " · Enable with " + toggle;
            }
        }
        var text = new TextComponent();
        if (view != View.BROWSER) {
            text.addExtra(UiColors.text(ability.getElement().withIcon(ability.getName()), ability.getElement().getColor()));
        }
        text.addExtra(UiColors.text(" · ", UiColors.DIVIDER));
        text.addExtra(UiColors.text(label, blocked != null ? UiColors.WARNING : UiColors.state(saved)));
        if (blocked == null && viewer.hasPermission("bending.command.passive")) {
            text.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                    "/b passive " + ability.getName() + (saved ? " off" : " on")));
            String hint = saved ? message("TurnOff", "Turn off {ability}") : message("TurnOn", "Turn on {ability}");
            text.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(hint.replace("{ability}", ability.getName()))));
        }
        return text;
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        if (!hasPermission(sender) || !isPlayer(sender)) return;
        Player player = (Player)sender;
        BendingPlayer bp = ChatUtil.viewerProfile(player);
        if (bp == null) {
            sender.sendMessage(UiColors.WARNING + ConfigManager.languageConfig.get()
                    .getString("Commands.Bind.LoadingInfo", "Bending data is still loading."));
            return;
        }
        if (args.isEmpty()) {
            PassiveManager.getPassives().values().stream().filter(a -> available(player, bp, a))
                    .sorted(Comparator.comparing(CoreAbility::getName)).forEach(a ->
                        player.spigot().sendMessage(status(player, bp, a, View.LIST)));
            return;
        }
        if (args.size() != 2 || !(args.get(1).equalsIgnoreCase("on") || args.get(1).equalsIgnoreCase("off"))) {
            help(sender, false);
            return;
        }
        CoreAbility ability = CoreAbility.getAbility(args.get(0));
        if (!available(player, bp, ability)) {
            sender.sendMessage(UiColors.WARNING + message("Unavailable", "That passive is unavailable."));
            return;
        }
        bp.setIndividualPassive(ability, args.get(1).equalsIgnoreCase("on"));
        player.spigot().sendMessage(status(player, bp, ability, View.UPDATED));
        if (instances.get("list") instanceof ListCommand list) list.refreshPassives(player);
    }

    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        if (!(sender instanceof Player player) || !player.hasPermission("bending.command.passive")) return List.of();
        BendingPlayer bp = ChatUtil.viewerProfile(player);
        if (bp == null) return List.of();
        if (args.isEmpty()) return PassiveManager.getPassives().values().stream().filter(a -> available(player, bp, a))
                .filter(a -> suppression(bp, a) == null).map(CoreAbility::getName).distinct().sorted().toList();
        if (args.size() != 1) return List.of();
        CoreAbility ability = CoreAbility.getAbility(args.getFirst());
        return available(player, bp, ability) && suppression(bp, ability) == null ? List.of("on", "off") : List.of();
    }
}
