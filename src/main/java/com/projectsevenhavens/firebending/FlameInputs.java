package com.projectsevenhavens.firebending;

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
        return comet != null && comet.preparing() || CoreAbility.hasAbility(player, FireWave.class)
                || CoreAbility.hasAbility(player, FlameBreath.class);
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (action == Action.SNEAK_DOWN) {
            FlameRush rush = CoreAbility.getAbility(player, FlameRush.class);
            if (rush != null && rush.preparing()) {
                rush.requestLaunch();
                return true;
            }
            if ("FireComet".equalsIgnoreCase(name)) {
                new FireComet(player);
                return true;
            }
        }
        if (action == Action.SNEAK_UP) {
            FireComet comet = CoreAbility.getAbility(player, FireComet.class);
            if (comet != null && comet.preparing()) {
                comet.release();
                return true;
            }
            FlameBreath breath = CoreAbility.getAbility(player, FlameBreath.class);
            FireWave wave = CoreAbility.getAbility(player, FireWave.class);
            if (breath != null) breath.remove();
            if (wave != null) wave.remove();
            return breath != null || wave != null;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void changedSlot(PlayerItemHeldEvent event) {
        FireComet comet = CoreAbility.getAbility(event.getPlayer(), FireComet.class);
        if (comet != null && comet.preparing() && event.getNewSlot() != event.getPreviousSlot()) comet.remove();
    }

    @Override public void leave(Player player) {
        for (var cast : CoreAbility.getAbilities(player, FireComet.class)) cast.remove();
        for (var cast : CoreAbility.getAbilities(player, FireWave.class)) cast.remove();
        for (var cast : CoreAbility.getAbilities(player, FlameBreath.class)) cast.remove();
        for (var cast : CoreAbility.getAbilities(player, FlameRush.class)) cast.remove();
        for (var cast : CoreAbility.getAbilities(player, RagingFire.class)) cast.remove();
    }
}
