package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
import com.projectsevenhavens.earthbending.EarthInput.Intent;

/** Tunnel controls. A resolved combo consumes its final input before the ordinary Shockwave starts. */
public final class TunnelInputs implements WildsInput {
    public static boolean reserves(Player player) {
        var selection = CoreAbility.getAbility(player, Bulldoze.class);
        var decision565 = BloodGate.TunnelInputs_reserves_decision1.observe(selection != null);
        if (decision565.probe == 2) decision565 = decision565.observe(selection.preparing());
        if (decision565.probe == 3) decision565 = decision565.observe(CoreAbility.hasAbility(player, EarthMole.class));
        return decision565.accept();
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        var liveBranch401 = BloodGate.TunnelInputs_handle_branch1.observe(name == null);
        if (liveBranch401.probe == 2) liveBranch401 = liveBranch401.observe(action == Action.SNEAK_DOWN);
        if (liveBranch401.probe == 3) liveBranch401 = liveBranch401.observe(action == Action.SNEAK_UP);
        if (liveBranch401.accept()) throw new NullPointerException();
        var route = new EarthInput.Route(EarthInput.Family.TUNNEL, name, action);
        boolean releasing = route.queries() == BloodRules.ROCKCAST_OP_EXISTING;
        switch (route.technique()) {
            case Shockwave -> {
                var wave = releasing ? CoreAbility.getAbility(player, Shockwave.class) : null;
                var gate991 = BloodGate.TunnelInputs_handle_gate1.observe(route.intent(wave != null, false) != Intent.CLOSE_CRACK);
                if (gate991.probe == 2) gate991 = gate991.observe(Crevice.closeNearby(wave));
                if (gate991.accept()) return false;
                wave.remove();
            }
            case Bulldoze -> {
                var cast = releasing ? CoreAbility.getAbility(player, Bulldoze.class) : null;
                switch (route.intent(cast != null && cast.preparing(), false)) {
                    case START -> new Bulldoze(player);
                    case RELEASE -> cast.release();
                    default -> { return false; }
                }
            }
            case Dig -> {
                var cast = releasing ? CoreAbility.getAbility(player, Dig.class) : null;
                switch (route.intent(cast != null, false)) {
                    case START -> new Dig(player);
                    case REMOVE -> cast.remove();
                    default -> { return false; }
                }
            }
            case EarthMole -> {
                var cast = releasing ? CoreAbility.getAbility(player, EarthMole.class) : null;
                switch (route.intent(cast != null, false)) {
                    case START -> new EarthMole(player);
                    case RELEASE -> cast.release();
                    default -> { return false; }
                }
            }
            case null, default -> { return false; }
        }
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void changeSlot(PlayerItemHeldEvent event) {
        if (BloodRules.mining_slot(3, event.getNewSlot(), event.getPreviousSlot())) stop(event.getPlayer(), true);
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
        // Resolve each live cast after earlier callbacks have returned.
        for (long plan = BloodRules.mining_stop(surface); plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case 1 -> {
                    var selection = CoreAbility.getAbility(player, Bulldoze.class);
                    var liveBranch402 = BloodGate.TunnelInputs_stop_branch1.observe(selection != null);
                    if (liveBranch402.probe == 2) liveBranch402 = liveBranch402.observe(selection.preparing());
                    if (liveBranch402.accept()) selection.remove();
                }
                case 2 -> {
                    var dig = CoreAbility.getAbility(player, Dig.class);
                    if (dig != null) dig.remove();
                }
                case 3 -> {
                    var mole = CoreAbility.getAbility(player, EarthMole.class);
                    if (mole != null) mole.release();
                }
                case 4 -> {
                    var mole = CoreAbility.getAbility(player, EarthMole.class);
                    if (mole != null) mole.interrupt();
                }
            }
        }
    }

    @Override public void leave(Player player) { stop(player, false); }
}
