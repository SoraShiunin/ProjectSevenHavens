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
        switch (action.energy(name)) {
            case SEVER -> { if (player.isOp()) new EnergySever(player); }
            case SEAL -> new EnergySeal(player);
            case CHANNEL_RELEASE -> EnergyChannel.release(player);
            default -> { return false; }
        }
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
