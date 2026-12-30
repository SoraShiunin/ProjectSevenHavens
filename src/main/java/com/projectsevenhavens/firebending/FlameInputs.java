package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemHeldEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.wilds.WildsInput;

/** ComboManager owns the recipes. Only their continuations and the bound comet need routing. */
public final class FlameInputs implements WildsInput {
    /** A released comet is independent. A gathering rush still needs its next sneak. */
    public static boolean reserves(Player player) {
        FireComet comet = CoreAbility.getAbility(player, FireComet.class);
        long plan = BloodRules.binds_flame(comet != null && comet.preparing(), false, false);
        for (; plan != 0; plan >>>= 4) {
            var gate1286 = BloodGate.FlameInputs_reserves_gate1.observe((plan & 15) == 1);
            if (gate1286.probe == 2) gate1286 = gate1286.observe((plan & 15) == 2);
            if (gate1286.probe == 3) gate1286 = gate1286.observe(CoreAbility.hasAbility(player, FireWave.class));
            if (gate1286.probe == 4) gate1286 = gate1286.observe((plan & 15) == 3);
            if (gate1286.probe == 5) gate1286 = gate1286.observe(CoreAbility.hasAbility(player, FlameBreath.class));
            if (gate1286.accept()) return true;
        }
        return false;
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        boolean down = action == Action.SNEAK_DOWN;
        var gate1287 = BloodGate.FlameInputs_handle_gate1.observe(down);
        if (gate1287.probe == 2) gate1287 = gate1287.observe(action != Action.SNEAK_UP);
        if (gate1287.accept()) return false;
        FlameRush rush = down ? CoreAbility.getAbility(player, FlameRush.class) : null;
        FireComet comet = down ? null : CoreAbility.getAbility(player, FireComet.class);
        FlameBreath breath = down ? null : CoreAbility.getAbility(player, FlameBreath.class);
        FireWave wave = down ? null : CoreAbility.getAbility(player, FireWave.class);
        switch (BloodRules.heat_flame_input(down, rush != null && rush.preparing(),
                "FireComet".equalsIgnoreCase(name), comet != null && comet.preparing(), breath != null, wave != null)) {
            case 1 -> rush.requestLaunch();
            case 2 -> new FireComet(player);
            case 3 -> comet.release();
            case 4 -> breath.remove();
            case 5 -> wave.remove();
            case 6 -> { breath.remove(); wave.remove(); }
            default -> { return false; }
        }
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void changedSlot(PlayerItemHeldEvent event) {
        FireComet comet = CoreAbility.getAbility(event.getPlayer(), FireComet.class);
        if (BloodRules.binds_flame(comet != null && comet.preparing(), true, event.getNewSlot() != event.getPreviousSlot()) != 0) comet.remove();
    }

    @Override public void leave(Player player) {
        for (long plan = BloodRules.binds_cleanup(3, false); plan != 0; plan >>>= 4) {
            Class<? extends CoreAbility> type = switch ((int) (plan & 15)) {
                case 1 -> FireComet.class;
                case 2 -> FireWave.class;
                case 3 -> FlameBreath.class;
                case 4 -> FlameRush.class;
                case 5 -> RagingFire.class;
                default -> throw new IllegalStateException("Unknown flame cast");
            };
            for (var cast : CoreAbility.getAbilities(player, type)) cast.remove();
        }
    }
}
