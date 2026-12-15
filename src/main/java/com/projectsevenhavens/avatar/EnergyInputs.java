package com.projectsevenhavens.avatar;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemHeldEvent;

import com.projectsevenhavens.wilds.WildsInput;

public final class EnergyInputs implements WildsInput {
    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        boolean sever = "EnergySever".equals(name);
        if (!sever && !"EnergySeal".equals(name)) return false;
        if (action == Action.SNEAK_UP) EnergyChannel.release(player);
        else if (action != Action.SNEAK_DOWN) return false;
        else if (sever) {
            if (player.isOp()) new EnergySever(player);
        } else new EnergySeal(player);
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void switched(PlayerItemHeldEvent event) {
        if (event.getNewSlot() != event.getPreviousSlot()) EnergyChannel.release(event.getPlayer());
    }

    public static void bindingChanged(Player player, int slot, String replacement) {
        EnergyChannel.bindingChanged(player, slot, replacement);
    }

    @Override public void leave(Player player) { EnergyChannel.endFor(player); }
    @Override public void clear() { EnergyChannel.endFor(null); }
    @Override public void tick() { EnergyLocks.tick(); }
}
