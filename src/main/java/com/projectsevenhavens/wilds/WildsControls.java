package com.projectsevenhavens.wilds;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.airbending.GustInputs;
import com.projectsevenhavens.airbending.Meditate;
import com.projectsevenhavens.airbending.ScoutInputs;
import com.projectsevenhavens.airbending.WindInputs;
import com.projectsevenhavens.avatar.AvatarInputs;
import com.projectsevenhavens.avatar.EnergyInputs;
import com.projectsevenhavens.chiblocking.MartialInputs;
import com.projectsevenhavens.chiblocking.ToolsInputs;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.MetalInputs;
import com.projectsevenhavens.earthbending.ShapeInputs;
import com.projectsevenhavens.earthbending.ShellInputs;
import com.projectsevenhavens.earthbending.StoneInputs;
import com.projectsevenhavens.earthbending.TunnelInputs;
import com.projectsevenhavens.earthbending.lava.LavaInputs;
import com.projectsevenhavens.firebending.FlameInputs;
import com.projectsevenhavens.firebending.HeatInputs;
import com.projectsevenhavens.firebending.JetInputs;
import com.projectsevenhavens.firebending.TrainingInputs;
import com.projectsevenhavens.waterbending.BloodInputs;
import com.projectsevenhavens.waterbending.FrostInputs;
import com.projectsevenhavens.waterbending.LandCorruption;
import com.projectsevenhavens.waterbending.LandInputs;
import com.projectsevenhavens.waterbending.LandPurity;
import com.projectsevenhavens.waterbending.RiverInputs;
import com.projectsevenhavens.waterbending.TideInputs;
import com.projectsevenhavens.waterbending.plant.PlantInputs;
import com.projectsevenhavens.wilds.WildsInput.Action;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.List;

/** Shares the existing listener's accepted gestures, after ordinary combo arbitration. */
public final class WildsControls {
    private WildsControls() {}

    private static List<WildsInput> controls = List.of();

    public static void register(ProjectSevenHavens plugin) {
        // A held river or a tunnel exit can own the next input even on a different slot.
        controls = List.of(new RiverInputs(), new FrostInputs(), new TunnelInputs(),
                new LandInputs(), new TideInputs(), new BloodInputs(), new PlantInputs(),
                new ScoutInputs(), new GustInputs(), new WindInputs(),
                new ShellInputs(), new StoneInputs(), new ShapeInputs(), new MetalInputs(), new LavaInputs(),
                new FlameInputs(), new HeatInputs(), new JetInputs(), new TrainingInputs(),
                new MartialInputs(), new ToolsInputs(), new AvatarInputs(), new EnergyInputs(), new TechniqueInputs());
        for (WildsInput input : controls) plugin.getServer().getPluginManager().registerEvents(input, plugin);
    }

    public static void tick() {
        for (WildsInput input : controls) input.tick();
    }

    public static void clear() {
        for (WildsInput input : controls) input.clear();
        controls = List.of();
    }

    public static void leave(Player player) {
        for (WildsInput input : controls) input.leave(player);
    }

    public static void bindingChanged(Player player, int slot, String previous) {
        if (previous != null && slot == player.getInventory().getHeldItemSlot() + 1)
            TechniqueInputs.interrupt(player, previous);
    }

    public static boolean reserves(Player player) {
        return Meditate.charging(player) || ScoutInputs.charging(player) || TunnelInputs.reserves(player)
                || FlameInputs.reserves(player) || RiverInputs.reserves(player)
                || CoreAbility.hasAbility(player, LandCorruption.class)
                || CoreAbility.hasAbility(player, LandPurity.class);
    }

    public static boolean handle(BendingPlayer profile, Action action, Entity target, Block block) {
        if (profile == null) return false;
        Player player = profile.getPlayer();
        boolean release = action == Action.SNEAK_UP;
        if (!release && (!profile.canBendInWorld() || player.isDead() || profile.isPermaRemoved()
                || Commands.isToggledForAll || !profile.isToggled() || profile.isChiBlocked()
                || BloodInputs.held(player))) return false;
        String overlay = MultiAbilityManager.getBoundMultiAbility(player);
        String selected = overlay == null ? profile.getBoundAbilityName() : overlay;
        String name = selected == null ? "" : selected;
        if (!release && !name.isEmpty() && !profile.canCurrentlyBendWithWeapons()) return false;
        boolean handled = false;
        for (WildsInput input : controls) {
            if (input.handle(player, name, action, target, block)) {
                if (!release) return true;
                // Notify all owners of an accepted release, including holds from an earlier slot.
                handled = true;
            }
        }
        return handled;
    }
}
