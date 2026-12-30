package com.projectsevenhavens.wilds;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        int[] order = new int[24];
        if (!BloodRules.hostile_controls(order)) throw new IllegalStateException("Invalid control order");
        var listeners = new java.util.ArrayList<WildsInput>(order.length);
        for (int id : order) {
            listeners.add(switch (id) {
                case 0 -> new AvatarInputs();
                case 1 -> new BloodInputs();
                case 2 -> new EnergyInputs();
                case 3 -> new FlameInputs();
                case 4 -> new FrostInputs();
                case 5 -> new GustInputs();
                case 6 -> new HeatInputs();
                case 7 -> new JetInputs();
                case 8 -> new LandInputs();
                case 9 -> new LavaInputs();
                case 10 -> new MetalInputs();
                case 11 -> new PlantInputs();
                case 12 -> new RiverInputs();
                case 13 -> new ScoutInputs();
                case 14 -> new ShapeInputs();
                case 15 -> new ShellInputs();
                case 16 -> new StoneInputs();
                case 17 -> new MartialInputs();
                case 18 -> new TechniqueInputs();
                case 19 -> new TideInputs();
                case 20 -> new ToolsInputs();
                case 21 -> new TrainingInputs();
                case 22 -> new TunnelInputs();
                case 23 -> new WindInputs();
                default -> throw new IllegalStateException("Unknown control");
            });
        }
        controls = List.copyOf(listeners);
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
        var effectGate582 = BloodGate.WildsControls_bindingChanged_effect1.observe(previous != null);
        if (effectGate582.probe == 2) effectGate582 = effectGate582.observe(BloodRules.hostile_slot(slot, player.getInventory().getHeldItemSlot(), true) != 0);
        if (effectGate582.accept())
            TechniqueInputs.interrupt(player, previous);
    }

    private static final class ReservationChecks {
        static final int ORDER = BloodRules.hostile_reservations();
    }

    public static boolean reserves(Player player) {
        for (int plan = ReservationChecks.ORDER; plan != 0; plan >>>= 4) {
            boolean reserved = switch (plan & 15) {
                case BloodRules.HOSTILE_OP_MEDITATE -> Meditate.charging(player);
                case BloodRules.HOSTILE_OP_SCOUT -> ScoutInputs.charging(player);
                case BloodRules.HOSTILE_OP_TUNNEL -> TunnelInputs.reserves(player);
                case BloodRules.HOSTILE_OP_FLAME -> FlameInputs.reserves(player);
                case BloodRules.HOSTILE_OP_RIVER -> RiverInputs.reserves(player);
                case BloodRules.HOSTILE_OP_CORRUPTION -> CoreAbility.hasAbility(player, LandCorruption.class);
                case BloodRules.HOSTILE_OP_PURITY -> CoreAbility.hasAbility(player, LandPurity.class);
                default -> throw new IllegalStateException("Unknown reservation");
            };
            if (reserved) return true;
        }
        return false;
    }

    public static boolean handle(BendingPlayer profile, Action action, Entity target, Block block) {
        if (profile == null) return false;
        Player player = profile.getPlayer();
        int plan = action == Action.SNEAK_UP
                ? BloodRules.hostile_input(action.ordinal(), false, false, false, false, false, false)
                : BloodRules.hostile_input(action.ordinal(), profile.canBendInWorld(), player.isDead(),
                        profile.isPermaRemoved(), Commands.isToggledForAll, profile.isToggled(), profile.isChiBlocked());
        String name = "";
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.HOSTILE_OP_HELD -> { if (BloodInputs.held(player)) return false; }
                case BloodRules.HOSTILE_OP_SELECT -> {
                    String overlay = MultiAbilityManager.getBoundMultiAbility(player);
                    String selected = overlay == null ? profile.getBoundAbilityName() : overlay;
                    name = selected == null ? "" : selected;
                }
                case BloodRules.HOSTILE_OP_WEAPON -> {
                    var gate3098 = BloodGate.WildsControls_handle_gate1.observe(name.isEmpty());
                    if (gate3098.probe == 2) gate3098 = gate3098.observe(profile.canCurrentlyBendWithWeapons());
                    if (gate3098.accept()) return false;
                }
                case BloodRules.HOSTILE_OP_OFFER -> {
                    for (WildsInput input : controls)
                        if (input.handle(player, name, action, target, block)) return true;
                }
                case BloodRules.HOSTILE_OP_BROADCAST -> {
                    boolean handled = false;
                    for (WildsInput input : controls) handled |= input.handle(player, name, action, target, block);
                    return handled;
                }
                default -> throw new IllegalStateException("Unknown input operation");
            }
        }
        return false;
    }
}
