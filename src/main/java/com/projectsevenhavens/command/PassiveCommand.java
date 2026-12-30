package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
        boolean disabled = bp.passivesDisabledByToggle();
        boolean group = !disabled && bp.isToggledPassives();
        var element = group ? ability.getElement() : null;
        boolean enabled = group && bp.isElementToggled(element);
        return switch (BloodRules.commands_passive(disabled, group, enabled, enabled && bp.isPassiveToggled(element))) {
            case 1 -> message("BendingDisabled", "Bending disabled");
            case 2 -> message("AllDisabled", "All passives disabled");
            case 3 -> message("ElementDisabled", "Disabled for this element");
            default -> bp.canBendPassiveIgnoringPreference(ability) ? null : message("Inactive", "Temporarily inactive");
        };
    }

    private static String nextToggle(BendingPlayer profile, Element element) {
        boolean disabled = profile.passivesDisabledByToggle();
        int plan = BloodRules.profilegate_toggle(disabled, disabled && Commands.isToggledForAll,
                !disabled && profile.isToggledPassives(), element instanceof Element.MultiSubElement,
                element instanceof Element.SubElement);
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.PROFILEGATE_OP_BENDING -> { return "/b toggle"; }
                case BloodRules.PROFILEGATE_OP_PASSIVES -> { return "/b toggle passives"; }
                case BloodRules.PROFILEGATE_OP_PARENTS -> {
                    for (Element parent : ((Element.MultiSubElement) element).getParentElements()) {
                        String toggle = nextToggle(profile, parent);
                        if (toggle != null) return toggle;
                    }
                }
                case BloodRules.PROFILEGATE_OP_PARENT -> {
                    String toggle = nextToggle(profile, ((Element.SubElement) element).getParentElement());
                    if (toggle != null) return toggle;
                }
                case BloodRules.PROFILEGATE_OP_ELEMENT -> {
                    if (!profile.isElementToggled(element)) return "/b toggle " + element.getName();
                }
                case BloodRules.PROFILEGATE_OP_INDIVIDUALS -> {
                    if (!profile.isPassiveToggled(element)) return "/b toggle passives " + element.getName();
                }
            }
        }
        return null;
    }

    enum View { BROWSER, LIST, UPDATED }

    static TextComponent status(Player viewer, BendingPlayer bp, CoreAbility ability, View view) {
        boolean saved = bp.individualPassiveEnabled(ability);
        String blocked = suppression(bp, ability);
        String label = blocked;
        var text = new TextComponent();
        int plan = BloodRules.profilegate_status(blocked != null, saved, view == View.BROWSER, view == View.UPDATED);
        for (; plan != 0; plan >>>= 4) {
            int operation = plan & 15;
            switch (operation) {
                case BloodRules.PROFILEGATE_OP_ON -> label = message("On", "On");
                case BloodRules.PROFILEGATE_OP_OFF -> label = message("Off", "Off");
                case BloodRules.PROFILEGATE_OP_SAVED_ON -> label += " · " + message("SavedOn", "Saved preference on");
                case BloodRules.PROFILEGATE_OP_SAVED_OFF -> label += " · " + message("SavedOff", "Saved preference off");
                case BloodRules.PROFILEGATE_OP_REMEDY -> {
                    var liveBranch230 = BloodGate.PassiveCommand_status_branch1.observe(bp.passivesDisabledByToggle());
                    if (liveBranch230.probe == 2) liveBranch230 = liveBranch230.observe(Commands.isToggledForAll);
                    if (liveBranch230.accept()) label += " · Server-wide";
                    else if (viewer.hasPermission("bending.command.toggle")) {
                        String toggle = nextToggle(bp, ability.getElement());
                        if (toggle != null) label += " · Enable with " + toggle;
                    }
                }
                case BloodRules.PROFILEGATE_OP_TITLE ->
                        text.addExtra(UiColors.text(ability.getElement().withIcon(ability.getName()), ability.getElement().getColor()));
                case BloodRules.PROFILEGATE_OP_LABEL -> {
                    text.addExtra(UiColors.text(" · ", UiColors.DIVIDER));
                    text.addExtra(UiColors.text(label, blocked != null ? UiColors.WARNING : UiColors.state(saved)));
                }
                case BloodRules.PROFILEGATE_OP_TURN_ON, BloodRules.PROFILEGATE_OP_TURN_OFF -> {
                    if (!viewer.hasPermission("bending.command.passive")) continue;
                    boolean on = operation == BloodRules.PROFILEGATE_OP_TURN_ON;
                    text.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                            "/b passive " + ability.getName() + (on ? " on" : " off")));
                    String hint = on ? message("TurnOn", "Turn on {ability}") : message("TurnOff", "Turn off {ability}");
                    text.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(hint.replace("{ability}", ability.getName()))));
                }
            }
        }
        return text;
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        var liveBranch231 = BloodGate.PassiveCommand_execute_branch1.observe(hasPermission(sender));
        if (liveBranch231.probe == 2) liveBranch231 = liveBranch231.observe(isPlayer(sender));
        if (liveBranch231.accept()) return;
        Player player = (Player)sender;
        BendingPlayer bp = ChatUtil.viewerProfile(player);
        int count = bp == null ? 0 : args.size();
        String option = count == 2 ? args.get(1) : "";
        int plan = BloodRules.profilegate_passive(bp != null, count, option.equalsIgnoreCase("on"), option.equalsIgnoreCase("off"));
        CoreAbility ability = null;
        for (; plan != 0; plan >>>= 4) {
            int operation = plan & 15;
            switch (operation) {
                case BloodRules.PROFILEGATE_OP_LOADING -> sender.sendMessage(UiColors.WARNING + ConfigManager.languageConfig.get()
                        .getString("Commands.Bind.LoadingInfo", "Bending data is still loading."));
                case BloodRules.PROFILEGATE_OP_LIST -> PassiveManager.getPassives().values().stream()
                        .filter(a -> available(player, bp, a)).sorted(Comparator.comparing(CoreAbility::getName))
                        .forEach(a -> player.spigot().sendMessage(status(player, bp, a, View.LIST)));
                case BloodRules.PROFILEGATE_OP_USAGE -> help(sender, false);
                case BloodRules.PROFILEGATE_OP_AVAILABLE -> {
                    ability = CoreAbility.getAbility(args.get(0));
                    if (!available(player, bp, ability)) {
                        sender.sendMessage(UiColors.WARNING + message("Unavailable", "That passive is unavailable."));
                        return;
                    }
                }
                case BloodRules.PROFILEGATE_OP_ENABLE, BloodRules.PROFILEGATE_OP_DISABLE ->
                        bp.setIndividualPassive(ability, operation == BloodRules.PROFILEGATE_OP_ENABLE);
                case BloodRules.PROFILEGATE_OP_UPDATED -> player.spigot().sendMessage(status(player, bp, ability, View.UPDATED));
                case BloodRules.PROFILEGATE_OP_REFRESH -> {
                    if (instances.get("list") instanceof ListCommand list) list.refreshPassives(player);
                }
            }
        }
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
