package com.projectsevenhavens.earthbending;

import java.util.IdentityHashMap;
import java.util.Map;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.wilds.WildsInput;

/** All casts use their native progress loop. Only the reinforced item outlives its caster. */
public final class MetalInputs implements WildsInput {
    private record Credit(int before, ItemStack written) {}
    private final Map<PlayerItemDamageEvent, Credit> debits = new IdentityHashMap<>();

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        switch (name) {
            case "OrePull" -> {
                if (action == Action.PUNCH || action == Action.SNEAK_DOWN) new OrePull(player, action == Action.SNEAK_DOWN);
                else if (action == Action.SNEAK_UP) return release(player, OrePull.class);
                else return false;
            }
            case "QuickWeld" -> {
                if (action == Action.SNEAK_DOWN) new QuickWeld(player);
                else if (action == Action.SNEAK_UP) return release(player, QuickWeld.class);
                else return false;
            }
            case "MetalGloves" -> {
                if (action != Action.PUNCH && action != Action.SNEAK_DOWN) return false;
                MetalGloves.input(player, action == Action.SNEAK_DOWN);
            }
            case "MetalStrips" -> {
                if (action == Action.PUNCH) MetalStrips.punch(player);
                else if (action == Action.SNEAK_DOWN || action == Action.SNEAK_UP) {
                    var cast = CoreAbility.getAbility(player, MetalStrips.class);
                    if (cast == null) return false;
                    if (action == Action.SNEAK_DOWN) cast.beginPull();
                    else {
                        cast.endPull();
                        cast.releaseBoulders();
                    }
                } else return false;
            }
            case "Shrapnel" -> {
                if (action != Action.PUNCH) return false;
                Shrapnel.punch(player);
            }
            default -> { return false; }
        }
        return true;
    }

    private static boolean release(Player player, Class<? extends CoreAbility> type) {
        CoreAbility cast = CoreAbility.getAbility(player, type);
        if (cast == null || cast.isRemoved()) return false;
        cast.remove();
        return true;
    }

    @Override public void leave(Player player) {
        release(player, OrePull.class);
        release(player, QuickWeld.class);
        release(player, MetalGloves.class);
        release(player, MetalStrips.class);
        release(player, Shrapnel.class);
        MetalGloves.forget(player);
    }

    @Override public void clear() {
        debits.clear();
        MetalGloves.clearHands();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void switched(PlayerItemHeldEvent event) {
        if (event.getNewSlot() == event.getPreviousSlot()) return;
        release(event.getPlayer(), QuickWeld.class);
        release(event.getPlayer(), OrePull.class);
        var strips = CoreAbility.getAbility(event.getPlayer(), MetalStrips.class);
        if (strips != null) strips.interruptFocus();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void wear(PlayerItemDamageEvent event) {
        if (event.getDamage() <= 0 || !QuickWeld.supported(event.getItem())) return;
        Damageable damage = (Damageable) event.getItem().getItemMeta();
        int before = QuickWeld.reserve(damage);
        if (before == 0) return;
        int used = Math.min(before, event.getDamage());
        QuickWeld.reserve(damage, before - used);
        if (!event.getItem().setItemMeta(damage)) return;
        event.setDamage(event.getDamage() - used);
        debits.put(event, new Credit(before, event.getItem().clone()));
    }

    /** A later veto must not spend any credit or restore an item that has been replaced. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void settle(PlayerItemDamageEvent event) {
        Credit debit = debits.remove(event);
        if (debit == null || !event.isCancelled() || !debit.written.equals(event.getItem())) return;
        Damageable damage = (Damageable) event.getItem().getItemMeta();
        QuickWeld.reserve(damage, debit.before);
        event.getItem().setItemMeta(damage);
    }
}
