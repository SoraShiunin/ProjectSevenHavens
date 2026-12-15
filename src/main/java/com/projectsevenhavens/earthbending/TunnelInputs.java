package com.projectsevenhavens.earthbending;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.wilds.WildsInput;

/** Tunnel controls. A resolved combo consumes its final input before the ordinary Shockwave starts. */
public final class TunnelInputs implements WildsInput {
    public static boolean reserves(Player player) {
        var selection = CoreAbility.getAbility(player, Bulldoze.class);
        return selection != null && selection.preparing() || CoreAbility.hasAbility(player, EarthMole.class);
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (action == Action.SNEAK_DOWN) {
            switch (name) {
                case "Bulldoze" -> new Bulldoze(player);
                case "Dig" -> new Dig(player);
                case "EarthMole" -> new EarthMole(player);
                default -> { return false; }
            }
            return true;
        }
        if (action != Action.SNEAK_UP) return false;
        switch (name) {
            case "Shockwave" -> {
                // The shared monitor dispatches only uncancelled taps, before EarthInput releases this charge.
                var wave = CoreAbility.getAbility(player, Shockwave.class);
                if (wave == null || !Crevice.closeNearby(wave)) return false;
                wave.remove();
            }
            case "Bulldoze" -> {
                var cast = CoreAbility.getAbility(player, Bulldoze.class);
                if (cast == null || !cast.preparing()) return false;
                cast.release();
            }
            case "Dig" -> {
                var cast = CoreAbility.getAbility(player, Dig.class);
                if (cast == null) return false;
                cast.remove();
            }
            case "EarthMole" -> {
                var cast = CoreAbility.getAbility(player, EarthMole.class);
                if (cast == null) return false;
                cast.release();
            }
            default -> { return false; }
        }
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void changeSlot(PlayerItemHeldEvent event) {
        if (event.getNewSlot() != event.getPreviousSlot()) stop(event.getPlayer(), true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent event) {
        stop(event.getPlayer(), false);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void disconnect(PlayerQuitEvent event) {
        stop(event.getPlayer(), false);
    }

    private static void stop(Player player, boolean surface) {
        var selection = CoreAbility.getAbility(player, Bulldoze.class);
        if (selection != null && selection.preparing()) selection.remove();
        var dig = CoreAbility.getAbility(player, Dig.class);
        if (dig != null) dig.remove();
        var mole = CoreAbility.getAbility(player, EarthMole.class);
        if (mole != null) {
            if (surface) mole.release();
            else mole.interrupt();
        }
    }

    @Override public void leave(Player player) { stop(player, false); }
}
