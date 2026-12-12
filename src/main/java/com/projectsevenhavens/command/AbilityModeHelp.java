package com.projectsevenhavens.command;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.util.ChatUtil;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Match the live hotbar order. Spirit forms own their slots without replacing binds. */
final class AbilityModeHelp {
    private AbilityModeHelp() {}

    private record Mode(String name, String control) {}

    private static final List<Mode> LIGHT_FORM = List.of(
            new Mode("Shower", "Punch to toggle regeneration for you and nearby creatures (2 clusters)."),
            new Mode("Armor", "Punch to toggle Resistance II (2 clusters)."),
            new Mode("Attack", "Punch to toggle automatic Slowness and Mining Fatigue (1 cluster)."),
            new Mode("Hover", "Punch to toggle Slow Falling instead of Float (1 cluster)."),
            new Mode("Float", "Punch to rise instead of hovering. Uses stamina (2 clusters)."),
            new Mode("Shoot", "Punch to heal a target or harm undead. Wait for the light to return (1 cluster)."),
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
        List<Mode> modes = switch (name) {
            case "LightForm" -> LIGHT_FORM;
            case "SelfScale" -> SELF_SCALE;
            default -> registeredModes(name);
        };
        var lines = new ArrayList<String>(modes.size());
        for (int i = 0; i < modes.size(); i++) {
            Mode mode = modes.get(i);
            boolean locked = viewer instanceof Player player && (name.equals("WaterArms") || name.equals("Flight"))
                    && ChatUtil.modeRestriction(player, profile, name, mode.name()) != null;
            lines.add(ability.getElement().getColor() + Integer.toString(i + 1) + ". " + mode.name()
                    + (locked ? ChatColor.GRAY + " (unavailable)" : "") + ChatColor.WHITE + " · " + mode.control());
        }
        return lines;
    }

    private static List<Mode> registeredModes(String name) {
        var info = MultiAbilityManager.getMultiAbility(name);
        if (info == null) return List.of();
        return info.getAbilities().stream().map(slot -> new Mode(slot.getName(), switch (name + "." + slot.getName()) {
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
        })).toList();
    }
}
