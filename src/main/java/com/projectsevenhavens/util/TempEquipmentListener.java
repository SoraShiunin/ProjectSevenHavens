package com.projectsevenhavens.util;

import com.projectsevenhavens.ProjectSevenHavens;

import org.bukkit.Bukkit;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseArmorEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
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
    private static final int TRANSFER = 0, EDIT = 1, SWAP = 2, EQUIP = 3, DISPENSE = 4;

    private static void guard(Cancellable event, int kind, boolean primary, boolean secondary, boolean alternate) {
        switch (BloodRules.wear_guard(kind, primary, secondary, alternate)) {
            case 1 -> event.setCancelled(true);
            case 2 -> ((PlayerInteractEvent)event).setUseItemInHand(Event.Result.DENY);
        }
    }

    private static void transfer(Cancellable event, ItemStack item) {
        guard(event, TRANSFER, TempArmor.isBorrowed(item), false, false);
    }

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
        var gate2376 = BloodGate.TempEquipmentListener_replacesBorrowed_gate1.observe(item == null);
        if (gate2376.probe == 2) gate2376 = gate2376.observe(item.getType().isAir());
        if (gate2376.probe == 3) gate2376 = gate2376.observe(entity.getEquipment() == null);
        if (gate2376.accept()) return false;
        var meta = item.hasItemMeta() ? item.getItemMeta() : null;
        var position = meta != null && meta.hasEquippable() ? meta.getEquippable().getSlot() : item.getType().getEquipmentSlot();
        int slot = switch (position) {
            case FEET -> 0;
            case LEGS -> 1;
            case CHEST -> 2;
            case HEAD -> 3;
            default -> -1;
        };
        var decision1141 = BloodGate.TempEquipmentListener_replacesBorrowed_decision1.observe(slot >= 0);
        if (decision1141.probe == 2) decision1141 = decision1141.observe(TempArmor.isBorrowed(entity.getEquipment().getItem(TempArmor.SLOTS[slot])));
        return decision1141.accept();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        boolean current = TempArmor.isBorrowed(event.getCurrentItem());
        var decision1142 = BloodGate.TempEquipmentListener_click_decision1.observe(current);
        if (decision1142.probe == 2) decision1142 = decision1142.observe(TempArmor.isBorrowed(event.getCursor()));
        boolean cursor = decision1142.accept();
        var decision1143 = BloodGate.TempEquipmentListener_click_decision2.observe(current);
        if (decision1143.probe == 2) decision1143 = decision1143.observe(cursor);
        if (decision1143.probe == 3) decision1143 = decision1143.observe(event.getHotbarButton() >= 0);
        if (decision1143.probe == 4) decision1143 = decision1143.observe(TempArmor.isBorrowed(event.getWhoClicked().getInventory().getItem(event.getHotbarButton())));
        boolean hotbar = decision1143.accept();
        guard(event, EDIT, current, cursor, hotbar);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drag(InventoryDragEvent event) {
        boolean cursor = TempArmor.isBorrowed(event.getOldCursor());
        var decision1144 = BloodGate.TempEquipmentListener_drag_decision1.observe(cursor);
        if (decision1144.probe == 2) decision1144 = decision1144.observe(event.getNewItems().values().stream().anyMatch(TempArmor::isBorrowed));
        boolean incoming = decision1144.accept();
        boolean occupied = !cursor && !incoming && event.getRawSlots().stream()
                .anyMatch(slot -> TempArmor.isBorrowed(event.getView().getItem(slot)));
        guard(event, EDIT, cursor, incoming, occupied);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drop(PlayerDropItemEvent event) {
        transfer(event, event.getItemDrop().getItemStack());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void move(InventoryMoveItemEvent event) {
        transfer(event, event.getItem());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void hopper(InventoryPickupItemEvent event) {
        transfer(event, event.getItem().getItemStack());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void pickup(EntityPickupItemEvent event) {
        transfer(event, event.getItem().getItemStack());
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
        boolean borrowed = TempArmor.isBorrowed(event.getMainHandItem());
        guard(event, SWAP, borrowed, !borrowed && TempArmor.isBorrowed(event.getOffHandItem()), false);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void equip(PlayerInteractEvent event) {
        var gate2377 = BloodGate.TempEquipmentListener_equip_gate1.observe(event.getAction() != Action.RIGHT_CLICK_AIR);
        if (gate2377.probe == 2) gate2377 = gate2377.observe(event.getAction() != Action.RIGHT_CLICK_BLOCK);
        if (gate2377.accept()) return;
        boolean borrowed = TempArmor.isBorrowed(event.getItem());
        guard(event, EQUIP, borrowed, !borrowed && replacesBorrowed(event.getPlayer(), event.getItem()), false);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void equipEntity(PlayerInteractEntityEvent event) {
        transfer(event, event.getPlayer().getInventory().getItem(event.getHand()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void manipulate(PlayerArmorStandManipulateEvent event) {
        boolean borrowed = TempArmor.isBorrowed(event.getPlayerItem());
        guard(event, SWAP, borrowed, !borrowed && TempArmor.isBorrowed(event.getArmorStandItem()), false);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void dispense(BlockDispenseArmorEvent event) {
        boolean borrowed = TempArmor.isBorrowed(event.getItem());
        guard(event, DISPENSE, borrowed, !borrowed && replacesBorrowed(event.getTargetEntity(), event.getItem()), false);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(PlayerItemDamageEvent event) {
        transfer(event, event.getItem());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void mode(PlayerGameModeChangeEvent event) {
        for (TempArmor armor : TempArmor.getTempArmorList(event.getPlayer())) armor.revert();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void removed(EntityRemoveEvent event) {
        if (event.getEntity() instanceof ArmorStand stand) TempArmorStand.forget(stand);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void unload(EntitiesUnloadEvent event) {
        for (var entity : event.getEntities()) {
            if (entity instanceof LivingEntity living)
                for (TempArmor armor : TempArmor.getTempArmorList(living)) armor.revert();
        }
    }
}
