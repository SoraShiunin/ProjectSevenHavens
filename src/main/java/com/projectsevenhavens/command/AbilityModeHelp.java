package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.MultiAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Match the live hotbar order. Spirit forms own their slots without replacing binds. */
final class AbilityModeHelp {
    private AbilityModeHelp() {}

    private record Mode(String name, String control, ChatColor color) {
        Mode(String name, String control) { this(name, control, null); }
    }

    private static final List<Mode> LIGHT_FORM = List.of(
            new Mode("Shower", "Punch to toggle regeneration for you and nearby creatures (2 clusters)."),
            new Mode("Armor", "Punch to toggle Resistance II (2 clusters)."),
            new Mode("Attack", "Punch to toggle automatic Slowness and Mining Fatigue (1 cluster)."),
            new Mode("Hover", "Punch to toggle Slow Falling instead of Float (1 cluster)."),
            new Mode("Float", "Punch to rise instead of hovering. Uses stamina (2 clusters)."),
            new Mode("Shoot", "Punch to heal a target or harm undead (1 cluster). Gold clusters are busy. Reuse them as soon as they turn ivory in orbit."),
            new Mode("Exit", "Punch to leave the form. Spent clusters still need to recover."));

    private static final List<Mode> SELF_SCALE = List.of(
            new Mode("Huge", "Stay on this slot to grow to seven times your size. At full size, unarmed hits deal triple damage."),
            new Mode("Jump", "At full size, punch from the ground to leap and strike on landing."),
            new Mode("Break", "At full size, punch to wind up a forward smash that knocks targets back."),
            new Mode("Synergize", "At full size, punch to toggle doubled maximum health. Uses stamina."),
            new Mode("EnergyRelease", "While enlarged, hold Sneak to charge and sustain a beam. Firing restores your size and starts recovery for the whole form."),
            new Mode("Tiny", "Stay on this slot to shrink to one seventh of your size. At minimum size you move twice as fast and deal no damage."),
            new Mode("Exit", "Punch to restore your size. Move into open space if needed."));

    static List<String> lines(CommandSender viewer, CoreAbility ability) {
        return lines(viewer, ability, viewer instanceof Player player && ability.getName().equals("WaterArms")
                ? BendingPlayer.getBendingPlayer(player) : null);
    }

    static List<String> lines(CommandSender viewer, CoreAbility ability, BendingPlayer profile) {
        String name = ability.getName();
        // These choices cycle on one bind. Numbering them would suggest a slot change.
        boolean beam = name.equals("EnergyBeam");
        int kind = BloodRules.commands_modes(name.equals("DaggerThrow"), beam,
                beam && Wilds.flag(ability, "color-effects", BloodTuning.Wilds_AbilityModeHelp_ColorEffects), name.equals("LightForm"), name.equals("SelfScale"));
        if (kind == 0) return List.of();
        if (kind == 1) {
            return ConfigManager.languageConfig.get().getStringList(languagePath(ability) + ".Variants")
                    .stream().map(line -> UiColors.DOT + UiColors.TEXT + line).toList();
        }
        List<Mode> modes = switch (kind) {
            case 2 -> LIGHT_FORM;
            case 3 -> SELF_SCALE;
            default -> registeredModes(ability);
        };
        var lines = new ArrayList<String>(modes.size());
        for (int i = 0; i < modes.size(); i++) {
            Mode mode = modes.get(i);
            boolean locked = viewer instanceof Player player && (name.equals("WaterArms") || ability instanceof MultiAbility)
                    && ChatUtil.modeRestriction(player, profile, name, mode.name()) != null;
            ChatColor color = mode.color() != null ? mode.color() : ability.getElement().getColor();
            lines.add(UiColors.TITLE + Integer.toString(i + 1) + ". " + color + mode.name()
                    + (locked ? UiColors.WARNING + " (unavailable)" : "") + UiColors.DOT + UiColors.TEXT + mode.control());
        }
        return lines;
    }

    private static String languagePath(CoreAbility ability) {
        Element parent = ability.getElement() instanceof Element.SubElement sub ? sub.getParentElement() : ability.getElement();
        return "Abilities." + parent.getName() + "." + ability.getName();
    }

    private static List<Mode> registeredModes(CoreAbility ability) {
        String name = ability.getName();
        var info = MultiAbilityManager.getMultiAbility(name);
        if (info == null) return List.of();
        String path = languagePath(ability) + ".Modes.";
        var language = ConfigManager.languageConfig.get();
        return info.getAbilities().stream().map(slot -> {
            // Bukkit's two-argument getString skips bundled defaults until the first reload.
            String control = language.getString(path + slot.getName());
            return new Mode(slot.getName(), control != null ? control : defaultControl(name + "." + slot.getName()),
                    slot.getAbilityColor());
        }).toList();
    }

    private static String defaultControl(String key) {
        return switch (key) {
            case "Flight.Soar" -> "Steer with your view. Punch to cycle speeds.";
            case "Flight.Glide" -> "Look where you want to glide as you descend.";
            case "Flight.Levitate" -> "Use the normal flight controls to move, rise and descend.";
            case "Flight.Ending" -> "Select to stop flying and restore your binds.";
            case "WaterArms.Pull" -> "Punch to pull a target toward you.";
            case "WaterArms.Punch" -> "Punch to strike with a water arm.";
            case "WaterArms.Grapple" -> "Punch a surface to pull yourself toward it.";
            case "WaterArms.Grab" -> "Punch to grab, look to guide, then sneak and punch once to throw.";
            case "WaterArms.Freeze" -> "Punch to fire slowing ice. Requires icebending.";
            case "WaterArms.Spear" -> "Punch to launch a spear. Icebenders can trap the target.";
            case "WaterArms.Cling" -> "Punch a surface to cling. Sneak to detach.";
            case "WaterArms.Ending" -> "Select to recall the arms and recover intact bottle water.";
            default -> "Select this hotbar slot.";
        };
    }
}
