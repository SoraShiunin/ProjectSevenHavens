package com.projectsevenhavens.waterbending;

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
        if ("CurrentSkiff".equals(name)) {
            CurrentSkiff active = CoreAbility.getAbility(player, CurrentSkiff.class);
            if (action == Action.JUMP) {
                if (active == null) new CurrentSkiff(player);
                else active.remove();
                return true;
            }
            if (action == Action.SNEAK_DOWN && active != null) {
                active.remove();
                return true;
            }
        }
        if ("Fishing".equals(name)) {
            Fishing active = CoreAbility.getAbility(player, Fishing.class);
            if (action == Action.SNEAK_DOWN) {
                if (active == null) new Fishing(player);
                return true;
            }
            if (active == null) return false;
            if (action == Action.SNEAK_UP) active.remove();
            else if (action == Action.PUNCH && (target == null || target instanceof Fish)) active.punch((Fish) target);
            else return false;
            return true;
        }
        if ("TideParcel".equals(name)) {
            TideParcel active = CoreAbility.getAbility(player, TideParcel.class);
            if (action == Action.SNEAK_DOWN) {
                if (active == null) new TideParcel(player);
                return true;
            }
            if (active == null) return false;
            if (action == Action.SNEAK_UP) active.remove();
            else if (action == Action.PUNCH) active.punch();
            else return false;
            return true;
        }
        return false;
    }

    /** A direct melee gesture still reaches the ability first, without striking the fish. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectCatch(PlayerSwingEvent event) {
        if (event.getContact() instanceof Fish && CoreAbility.hasAbility(event.getPlayer(), Fishing.class))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void switched(PlayerItemHeldEvent event) {
        if (event.getNewSlot() != event.getPreviousSlot()) release(event.getPlayer());
    }

    private void release(Player player) {
        TideParcel.forgetMark(player);
        for (var type : HELD) {
            var active = CoreAbility.getAbility(player, type);
            if (active != null) active.remove();
        }
    }

    @Override public void leave(Player player) {
        release(player);
        var whirlpool = CoreAbility.getAbility(player, Whirlpool.class);
        if (whirlpool != null) whirlpool.remove();
    }

    @Override public void tick() { TideParcel.expireMarks(); }

    @Override public void clear() {
        TideParcel.clearMarks();
        for (var type : HELD) List.copyOf(CoreAbility.getAbilities(type)).forEach(CoreAbility::remove);
        List.copyOf(CoreAbility.getAbilities(Whirlpool.class)).forEach(CoreAbility::remove);
    }

    @EventHandler(ignoreCancelled = true)
    public void pickup(EntityPickupItemEvent event) {
        if (TideParcel.holder(event.getItem()) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void hopper(InventoryPickupItemEvent event) {
        if (TideParcel.holder(event.getItem()) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void merge(ItemMergeEvent event) {
        if (TideParcel.holder(event.getEntity()) != null || TideParcel.holder(event.getTarget()) != null)
            event.setCancelled(true);
    }

    @EventHandler public void loaded(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) if (entity instanceof Item drop) TideParcel.recover(drop);
    }

    @EventHandler public void unloading(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) releaseItem(entity);
    }

    @EventHandler public void removed(EntityRemoveEvent event) {
        releaseItem(event.getEntity());
    }

    private void releaseItem(Entity entity) {
        if (entity instanceof Item drop) {
            TideParcel parcel = TideParcel.holder(drop);
            if (parcel != null) parcel.remove();
        }
    }
}
