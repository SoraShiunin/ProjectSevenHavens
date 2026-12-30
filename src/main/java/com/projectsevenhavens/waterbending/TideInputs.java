package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.List;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fish;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.event.PlayerSwingEvent;
import com.projectsevenhavens.waterbending.combo.Whirlpool;
import com.projectsevenhavens.wilds.WildsInput;

/** Held water controls and the lifetime of a physical drop borrowed by TideParcel. */
public final class TideInputs implements WildsInput {
    private static final List<Class<? extends CoreAbility>> HELD =
            List.of(CurrentSkiff.class, TideParcel.class, Fishing.class);

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        boolean skiff = "CurrentSkiff".equals(name), fishing = "Fishing".equals(name);
        var gate2502 = BloodGate.TideInputs_handle_gate1.observe(skiff);
        if (gate2502.probe == 2) gate2502 = gate2502.observe(fishing);
        if (gate2502.probe == 3) gate2502 = gate2502.observe("TideParcel".equals(name));
        if (gate2502.accept()) return false;
        CoreAbility active = skiff ? CoreAbility.getAbility(player, CurrentSkiff.class)
                : fishing ? CoreAbility.getAbility(player, Fishing.class) : CoreAbility.getAbility(player, TideParcel.class);
        int operation = BloodRules.binds_tide(skiff, fishing, active != null, action == Action.JUMP,
                action == Action.SNEAK_DOWN, action == Action.SNEAK_UP, action == Action.PUNCH,
                target == null || target instanceof Fish);
        switch (operation) {
            case 1 -> { return true; }
            case 2 -> new CurrentSkiff(player);
            case 3 -> new Fishing(player);
            case 4 -> new TideParcel(player);
            case 5 -> active.remove();
            case 6 -> ((Fishing) active).punch((Fish) target);
            case 7 -> ((TideParcel) active).punch();
            default -> { return false; }
        }
        return true;
    }

    /** A direct melee gesture still reaches the ability first, without striking the fish. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectCatch(PlayerSwingEvent event) {
        var effectGate473 = BloodGate.TideInputs_protectCatch_effect1.observe(event.getContact() instanceof Fish);
        if (effectGate473.probe == 2) effectGate473 = effectGate473.observe(CoreAbility.hasAbility(event.getPlayer(), Fishing.class));
        if (effectGate473.accept())
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void switched(PlayerItemHeldEvent event) {
        if (event.getNewSlot() != event.getPreviousSlot()) release(event.getPlayer(), true, false);
    }

    private void release(Player player, boolean switched, boolean all) {
        if (all) TideParcel.clearMarks();
        else TideParcel.forgetMark(player);
        for (long plan = BloodRules.binds_cleanup(5, switched); plan != 0; plan >>>= 4) {
            int operation = (int) (plan & 15);
            Class<? extends CoreAbility> type = operation == 4 ? Whirlpool.class : HELD.get(operation - 1);
            if (all) List.copyOf(CoreAbility.getAbilities(type)).forEach(CoreAbility::remove);
            else {
                var active = CoreAbility.getAbility(player, type);
                if (active != null) active.remove();
            }
        }
    }

    @Override public void leave(Player player) { release(player, false, false); }

    @Override public void tick() { TideParcel.expireMarks(); }

    @Override public void clear() { release(null, false, true); }

    @EventHandler(ignoreCancelled = true)
    public void pickup(EntityPickupItemEvent event) {
        if (borrowed(event.getItem(), null)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void hopper(InventoryPickupItemEvent event) {
        if (borrowed(event.getItem(), null)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void merge(ItemMergeEvent event) {
        if (borrowed(event.getEntity(), event)) event.setCancelled(true);
    }

    private static boolean borrowed(Item item, ItemMergeEvent merge) {
        long plan = BloodRules.binds_parcel(merge != null, false, false);
        for (; plan != 0; plan >>>= 4) {
            if (TideParcel.holder((plan & 15) == 1 ? item : merge.getTarget()) != null) return true;
        }
        return false;
    }

    @EventHandler public void loaded(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) parcelEvent(entity, true);
    }

    @EventHandler public void unloading(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) parcelEvent(entity, false);
    }

    @EventHandler public void removed(EntityRemoveEvent event) {
        parcelEvent(event.getEntity(), false);
    }

    private void parcelEvent(Entity entity, boolean loading) {
        if (!(entity instanceof Item drop)) return;
        switch ((int) BloodRules.binds_parcel(false, loading, !loading)) {
            case 3 -> TideParcel.recover(drop);
            case 4 -> {
                TideParcel parcel = TideParcel.holder(drop);
                if (parcel != null) parcel.remove();
            }
        }
    }
}
