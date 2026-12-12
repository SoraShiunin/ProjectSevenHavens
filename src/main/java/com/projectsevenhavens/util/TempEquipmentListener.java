package com.projectsevenhavens.util;

import com.projectsevenhavens.ProjectSevenHavens;

import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseArmorEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.ItemStack;

/** Guard the borrowed pieces, leaving ordinary equipment and unrelated inventory slots alone. */
public final class TempEquipmentListener implements Listener {
    private static void recoverAfterLoad(Player player) {
        Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, () -> TempArmor.recover(player));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void join(PlayerJoinEvent event) {
        TempArmor.recover(event.getPlayer());
        recoverAfterLoad(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void respawn(PlayerRespawnEvent event) {
        recoverAfterLoad(event.getPlayer());
    }

    private static boolean replacesBorrowed(LivingEntity entity, ItemStack item) {
        if (item == null || item.getType().isAir() || entity.getEquipment() == null) return false;
        var meta = item.hasItemMeta() ? item.getItemMeta() : null;
        var position = meta != null && meta.hasEquippable() ? meta.getEquippable().getSlot() : item.getType().getEquipmentSlot();
        int slot = switch (position) {
            case FEET -> 0;
            case LEGS -> 1;
            case CHEST -> 2;
            case HEAD -> 3;
            default -> -1;
        };
        return slot >= 0 && TempArmor.isBorrowed(entity.getEquipment().getItem(TempArmor.SLOTS[slot]));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        if (TempArmor.isBorrowed(event.getCurrentItem()) || TempArmor.isBorrowed(event.getCursor())
                || event.getHotbarButton() >= 0 && TempArmor.isBorrowed(
                        event.getWhoClicked().getInventory().getItem(event.getHotbarButton())))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drag(InventoryDragEvent event) {
        if (TempArmor.isBorrowed(event.getOldCursor())
                || event.getNewItems().values().stream().anyMatch(TempArmor::isBorrowed)
                || event.getRawSlots().stream().anyMatch(slot -> TempArmor.isBorrowed(event.getView().getItem(slot))))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drop(PlayerDropItemEvent event) {
        if (TempArmor.isBorrowed(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void move(InventoryMoveItemEvent event) {
        if (TempArmor.isBorrowed(event.getItem())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void hopper(InventoryPickupItemEvent event) {
        if (TempArmor.isBorrowed(event.getItem().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void pickup(EntityPickupItemEvent event) {
        if (TempArmor.isBorrowed(event.getItem().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void recoverOnDeath(PlayerDeathEvent event) {
        // Extraction has selected its keep policy. Only inactive slots may be
        // settled here, before live layers settle at NORMAL and drops are filtered.
        EquipmentRecovery.recover(event.getEntity(), event.getDrops(), event.getKeepInventory());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void death(PlayerDeathEvent event) {
        // Live layers have already settled their exact drops at NORMAL. Do not
        // let an unresolved or duplicated temporary piece enter the drop pool.
        event.getDrops().removeIf(TempArmor::isBorrowed);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void swap(PlayerSwapHandItemsEvent event) {
        if (TempArmor.isBorrowed(event.getMainHandItem()) || TempArmor.isBorrowed(event.getOffHandItem()))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void equip(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (TempArmor.isBorrowed(event.getItem()) || replacesBorrowed(event.getPlayer(), event.getItem()))
            event.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void equipEntity(PlayerInteractEntityEvent event) {
        if (TempArmor.isBorrowed(event.getPlayer().getInventory().getItem(event.getHand()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void manipulate(PlayerArmorStandManipulateEvent event) {
        if (TempArmor.isBorrowed(event.getPlayerItem()) || TempArmor.isBorrowed(event.getArmorStandItem()))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void dispense(BlockDispenseArmorEvent event) {
        if (TempArmor.isBorrowed(event.getItem()) || replacesBorrowed(event.getTargetEntity(), event.getItem()))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(PlayerItemDamageEvent event) {
        if (TempArmor.isBorrowed(event.getItem())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void mode(PlayerGameModeChangeEvent event) {
        for (TempArmor armor : TempArmor.getTempArmorList(event.getPlayer())) armor.revert();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void unload(EntitiesUnloadEvent event) {
        for (var entity : event.getEntities()) {
            if (entity instanceof LivingEntity living)
                for (TempArmor armor : TempArmor.getTempArmorList(living)) armor.revert();
        }
    }
}
