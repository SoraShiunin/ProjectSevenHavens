package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.earthbending.metal.Extraction;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempArmor;

/** Stage only real debits. Nothing in flight is an item that can be picked up or refunded. */
final class MetalSupply {
    private static final Set<Material> ARMOR = Set.of(
            Material.IRON_BOOTS, Material.IRON_LEGGINGS, Material.IRON_CHESTPLATE, Material.IRON_HELMET,
            Material.CHAINMAIL_BOOTS, Material.CHAINMAIL_LEGGINGS, Material.CHAINMAIL_CHESTPLATE, Material.CHAINMAIL_HELMET);
    private record Edit(int slot, ItemStack before, ItemStack after) {
        boolean matches(PlayerInventory inventory, ItemStack expected) {
            ItemStack item = inventory.getItem(slot);
            return expected == null ? item == null || item.getType().isAir() : expected.equals(item);
        }
    }

    private final Player player;
    private final List<Edit> changes = new ArrayList<>();
    private final List<Material> units = new ArrayList<>();

    private MetalSupply(Player player) { this.player = player; }

    static boolean ready(Player player) {
        return Bukkit.isPrimaryThread() && player != null && player.isOnline() && !player.isDead()
                && Bukkit.getPlayer(player.getUniqueId()) == player && !player.hasMetadata("NPC")
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                && !Extraction.hasPending(player.getUniqueId());
    }

    static MetalSupply ingot(Player player) {
        return plain(player, 1, Material.IRON_INGOT, Material.IRON_INGOT);
    }

    static MetalSupply nuggets(Player player, int count) {
        return plain(player, count, Material.IRON_NUGGET, Material.GOLD_NUGGET);
    }

    private static MetalSupply plain(Player player, int count, Material first, Material second) {
        if (!ready(player) || count < 1 || count > 16) return null;
        MetalSupply plan = new MetalSupply(player);
        ItemStack[] storage = player.getInventory().getStorageContents();
        for (int i = 0; i < storage.length; i++) {
            ItemStack item = storage[i];
            if (item == null || item.getType() != first && item.getType() != second
                    || item.getAmount() < 1 || item.hasItemMeta()) continue;
            int take = Math.min(count, item.getAmount());
            ItemStack after = item.clone();
            after.setAmount(item.getAmount() - take);
            plan.changes.add(new Edit(i, item.clone(), take == item.getAmount() ? null : after));
            for (int n = 0; n < take; n++) plan.units.add(item.getType());
            count -= take;
            if (count == 0) return plan;
        }
        return null;
    }

    Material material(int index) { return units.get(index); }

    /** Prefer a plain ingot or nugget. A strip must never break, borrow, or replace a worn piece. */
    static MetalSupply strip(Player player, int wear) {
        MetalSupply plan = plain(player, 1, Material.IRON_INGOT, Material.IRON_NUGGET);
        if (plan != null || !ready(player) || wear < 1 || wear > 100) return plan;
        ItemStack[] armor = player.getInventory().getArmorContents();
        for (int index = 0; index < armor.length; index++) {
            ItemStack item = armor[index];
            if (item == null || item.getAmount() != 1 || !ARMOR.contains(item.getType())
                    || TempArmor.covers(player, index) || TempArmor.isBorrowed(item)
                    || !(item.getItemMeta() instanceof Damageable damage) || damage.isUnbreakable()) continue;
            int limit = damage.hasMaxDamage() ? damage.getMaxDamage() : item.getType().getMaxDurability();
            if (limit - damage.getDamage() <= wear) continue;
            // Stage wear on a private copy. A cancelled event cannot damage a real slot.
            ItemStack before = item.clone();
            ItemStack after = before.clone();
            var event = new PlayerItemDamageEvent(player, after, wear);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !QuickWeld.sameToolProperties(after, before)
                    || !(after.getItemMeta() instanceof Damageable updated)) return null;
            int credit = QuickWeld.reserve(damage) - QuickWeld.reserve(updated);
            if (credit < 0 || credit > wear || event.getDamage() != wear - credit
                    || updated.getDamage() != damage.getDamage()) return null;
            updated.setDamage(updated.getDamage() + event.getDamage());
            if (!after.setItemMeta(updated)) return null;
            plan = new MetalSupply(player);
            // Bukkit player storage occupies 0..35, followed by boots through helmet.
            plan.changes.add(new Edit(36 + index, before, after));
            return plan;
        }
        return null;
    }

    void repair(int slot, ItemStack before, ItemStack after) {
        changes.add(new Edit(slot, before.clone(), after.clone()));
    }

    private boolean unchanged() {
        return ready(player) && changes.stream().allMatch(edit -> edit.matches(player.getInventory(), edit.before));
    }

    boolean commit(CoreAbility cast, boolean activation, double extraCost) {
        // Run all permission, equipment and display callbacks before this final compare-and-spend.
        if (!CastChecks.active(cast) || cast.getPlayer() != player || !unchanged()) return false;
        if (!(activation ? Stamina.spend(cast, false) : Stamina.spendAmount(cast, extraCost))
                || !CastChecks.active(cast) || !unchanged()) return false;
        PlayerInventory inventory = player.getInventory();
        int applied = 0;
        boolean complete = false;
        try {
            for (Edit edit : changes) {
                if (!edit.matches(inventory, edit.before)) return false;
                applied++;
                inventory.setItem(edit.slot, edit.after == null ? null : edit.after.clone());
                if (!edit.matches(inventory, edit.after)) return false;
            }
            complete = true;
            if (activation) ChatUtil.castStarted(cast);
            return true;
        } finally {
            // Never write a captured inventory over a third party's unrelated or intervening changes.
            if (!complete) for (int i = applied - 1; i >= 0; i--) {
                Edit edit = changes.get(i);
                if (edit.matches(inventory, edit.after)) inventory.setItem(edit.slot, edit.before.clone());
            }
        }
    }
}
