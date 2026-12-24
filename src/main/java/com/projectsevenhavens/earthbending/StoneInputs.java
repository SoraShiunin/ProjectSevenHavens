package com.projectsevenhavens.earthbending;

import java.util.List;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemHeldEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.wilds.WildsInput;

/** Select and release only the prepared cast. Detached volleys keep their original trajectories. */
public final class StoneInputs implements WildsInput {
    private static final List<Class<? extends StoneCast>> TYPES = List.of(
            EarthKick.class, EarthLaunch.class, EarthLine.class, EarthShard.class, Toss.class);

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (name == null) return false;
        switch (name) {
            case "EarthKick" -> {
                if (action != Action.SNEAK_DOWN) return false;
                new EarthKick(player);
            }
            case "EarthLaunch" -> {
                EarthLaunch charge = pending(player, EarthLaunch.class);
                if (action == Action.SNEAK_DOWN) new EarthLaunch(player);
                else if (charge != null && action == Action.PUNCH) charge.release();
                else if (charge != null && action == Action.SNEAK_UP) charge.remove();
                else return false;
            }
            case "EarthLine" -> {
                EarthLine line = pending(player, EarthLine.class);
                if (action == Action.SNEAK_DOWN) {
                    // While the line is advancing, Sneak steers it. Falling debris alone never reserves the bind.
                    if (line == null && CoreAbility.getAbilities(player, EarthLine.class).stream()
                            .noneMatch(EarthLine::continues)) new EarthLine(player);
                } else if (line != null && action == Action.PUNCH) line.release();
                else return false;
            }
            case "EarthShard" -> {
                EarthShard volley = pending(player, EarthShard.class);
                if (action == Action.SNEAK_DOWN) {
                    // A missed return still owns this tap, even if the last volley already launched.
                    if (player.getCurrentInput().isBackward()) {
                        if (volley != null) volley.returnShard();
                    } else if (volley == null) new EarthShard(player);
                    else volley.addSource();
                } else if (volley != null && action == Action.PUNCH) volley.release();
                else return false;
            }
            default -> { return false; }
        }
        return true;
    }

    private static <T extends StoneCast> T pending(Player player, Class<T> type) {
        for (T cast : CoreAbility.getAbilities(player, type))
            if (!cast.isRemoved() && !cast.committed) return cast;
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void slotChanged(PlayerItemHeldEvent event) {
        for (var type : TYPES) {
            StoneCast cast = pending(event.getPlayer(), type);
            if (cast != null && cast.slot != event.getNewSlot()) cast.remove();
        }
    }

    @Override public void leave(Player player) {
        for (var type : TYPES) for (StoneCast cast : List.copyOf(CoreAbility.getAbilities(player, type))) cast.remove();
    }
}
