package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
    private record Credit(int before, ItemStack written, long settlement) {}
    private final Map<PlayerItemDamageEvent, Credit> debits = new IdentityHashMap<>();

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        int id = switch (name) {
            case "OrePull" -> 8;
            case "QuickWeld" -> 9;
            case "MetalGloves" -> 10;
            case "MetalStrips" -> 11;
            case "Shrapnel" -> 12;
            default -> 0;
        };
        if (id == 0) return false;
        MetalStrips cast = id == 11 && action != Action.PUNCH ? CoreAbility.getAbility(player, MetalStrips.class) : null;
        int gesture = action == Action.PUNCH ? 1 : action == Action.SNEAK_DOWN ? 2 : action == Action.SNEAK_UP ? 3 : 0;
        long plan = BloodRules.hardstone_input(id, gesture, cast != null);
        if (plan == 0) return false;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.HARDSTONE_OP_ORE -> new OrePull(player, false);
                case BloodRules.HARDSTONE_OP_RICH -> new OrePull(player, true);
                case BloodRules.HARDSTONE_OP_DROP_ORE -> { return release(player, OrePull.class); }
                case BloodRules.HARDSTONE_OP_WELD -> new QuickWeld(player);
                case BloodRules.HARDSTONE_OP_DROP_WELD -> { return release(player, QuickWeld.class); }
                case BloodRules.HARDSTONE_OP_THROW -> MetalGloves.input(player, false);
                case BloodRules.HARDSTONE_OP_COUNTER -> MetalGloves.input(player, true);
                case BloodRules.HARDSTONE_OP_STRIP -> MetalStrips.punch(player);
                case BloodRules.HARDSTONE_OP_PULL -> cast.beginPull();
                case BloodRules.HARDSTONE_OP_END_PULL -> cast.endPull();
                case BloodRules.HARDSTONE_OP_SHATTER -> cast.releaseBoulders();
                case BloodRules.HARDSTONE_OP_SPREAD -> Shrapnel.punch(player);
                default -> { return false; }
            }
        }
        return true;
    }

    private static boolean release(Player player, Class<? extends CoreAbility> type) {
        CoreAbility cast = CoreAbility.getAbility(player, type);
        var gate809 = BloodGate.MetalInputs_release_gate1.observe(cast == null);
        if (gate809.probe == 2) gate809 = gate809.observe(cast.isRemoved());
        if (gate809.accept()) return false;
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
        var gate810 = BloodGate.MetalInputs_wear_gate1.observe(event.getDamage() <= 0);
        if (gate810.probe == 2) gate810 = gate810.observe(QuickWeld.supported(event.getItem()));
        if (gate810.accept()) return;
        Damageable damage = (Damageable) event.getItem().getItemMeta();
        int before = QuickWeld.reserve(damage);
        if (before == 0) return;
        int[] receipt = new int[3];
        long settlement = BloodRules.hardstone_credit(before, event.getDamage(), receipt);
        QuickWeld.reserve(damage, receipt[0]);
        if (!event.getItem().setItemMeta(damage)) return;
        event.setDamage(event.getDamage() - receipt[1]);
        debits.put(event, new Credit(receipt[2], event.getItem().clone(), settlement));
    }

    /** A later veto must not spend any credit or restore an item that has been replaced. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void settle(PlayerItemDamageEvent event) {
        Credit debit = debits.remove(event);
        if (debit == null) return;
        for (long plan = debit.settlement; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.HARDSTONE_OP_CANCELLED -> { if (!event.isCancelled()) return; }
                case BloodRules.HARDSTONE_OP_SAME -> { if (!debit.written.equals(event.getItem())) return; }
                case BloodRules.HARDSTONE_OP_REFUND -> {
                    Damageable damage = (Damageable) event.getItem().getItemMeta();
                    QuickWeld.reserve(damage, debit.before);
                    event.getItem().setItemMeta(damage);
                }
            }
        }
    }
}
