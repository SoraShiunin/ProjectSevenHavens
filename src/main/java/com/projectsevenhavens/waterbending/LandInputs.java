package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.event.PlayerBindChangeEvent;
import com.projectsevenhavens.wilds.WildsInput;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemHeldEvent;

public final class LandInputs implements WildsInput {
    @Override
    public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (action == Action.SNEAK_UP) {
            LandConversion active = LandConversion.current(player);
            if (active == null) return false;
            if (!active.getName().equalsIgnoreCase(name)) {
                active.remove();
                return false;
            }
            active.release();
            return true;
        }
        if (action != Action.SNEAK_DOWN) return false;
        boolean purify = "LandPurity".equalsIgnoreCase(name);
        if (!purify && !"LandCorruption".equalsIgnoreCase(name)) return false;
        if (player.isOp()) {
            if (purify) new LandPurity(player);
            else new LandCorruption(player);
        }
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSlotChange(PlayerItemHeldEvent event) {
        if (event.getNewSlot() != event.getPreviousSlot()) leave(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBindChange(PlayerBindChangeEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        LandConversion active = LandConversion.current(player);
        if (active != null && (event.isMultiAbility() || event.getSlot() == active.slot()
                && (!event.isBinding() || !active.getName().equalsIgnoreCase(event.getAbility())))) active.remove();
    }

    @Override public void leave(Player player) {
        LandConversion active = LandConversion.current(player);
        if (active != null) active.remove();
    }

    @Override public void clear() {
        CoreAbility.getAbilities(LandPurity.class).forEach(CoreAbility::remove);
        CoreAbility.getAbilities(LandCorruption.class).forEach(CoreAbility::remove);
    }
}
