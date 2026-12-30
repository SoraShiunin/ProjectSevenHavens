package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
        var policy = BloodGate.MetalSupply_ready;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Bukkit.isPrimaryThread();
                case 2 -> player != null;
                case 3 -> player.isOnline();
                case 4 -> player.isDead();
                case 5 -> Bukkit.getPlayer(player.getUniqueId()) == player;
                case 6 -> player.hasMetadata("NPC");
                case 7 -> player.getGameMode() == GameMode.SURVIVAL;
                case 8 -> player.getGameMode() == GameMode.ADVENTURE;
                case 9 -> Extraction.hasPending(player.getUniqueId());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static MetalSupply ingot(Player player) {
        return plain(player, 1, Material.IRON_INGOT, Material.IRON_INGOT);
    }

    static MetalSupply nuggets(Player player, int count) {
        return plain(player, count, Material.IRON_NUGGET, Material.GOLD_NUGGET);
    }

    private static MetalSupply plain(Player player, int count, Material first, Material second) {
        var gate822 = BloodGate.MetalSupply_plain_gate1.observe(ready(player));
        if (gate822.probe == 2) gate822 = gate822.observe(count < 1);
        if (gate822.probe == 3) gate822 = gate822.observe(count > 16);
        if (gate822.accept()) return null;
        MetalSupply plan = new MetalSupply(player);
        ItemStack[] storage = player.getInventory().getStorageContents();
        int[] debit = new int[storage.length];
        for (int i = 0; i < storage.length; i++) {
            ItemStack item = storage[i];
            var gate823 = BloodGate.MetalSupply_plain_gate2.observe(item == null);
            if (gate823.probe == 2) gate823 = gate823.observe(item.getType() != first);
            if (gate823.probe == 3) gate823 = gate823.observe(item.getType() != second);
            if (gate823.probe == 4) gate823 = gate823.observe(item.getAmount() < 1);
            if (gate823.probe == 5) gate823 = gate823.observe(item.hasItemMeta());
            if (gate823.accept()) continue;
            debit[i] = item.getAmount();
        }
        int[] remaining = new int[debit.length];
        if (!BloodRules.ore_debit(count, debit, remaining)) return null;
        for (int i = 0; i < debit.length; i++) {
            if (remaining[i] < 0) continue;
            int take = debit[i] - remaining[i];
            ItemStack item = storage[i];
            ItemStack after = item.clone();
            after.setAmount(remaining[i]);
            plan.changes.add(new Edit(i, item.clone(), remaining[i] == 0 ? null : after));
            for (int n = 0; n < take; n++) plan.units.add(item.getType());
        }
        return plan;
    }

    Material material(int index) { return units.get(index); }

    /** Prefer a plain ingot or nugget. A strip must never break, borrow, or replace a worn piece. */
    static MetalSupply strip(Player player, int wear) {
        MetalSupply plan = plain(player, 1, Material.IRON_INGOT, Material.IRON_NUGGET);
        var gate824 = BloodGate.MetalSupply_strip_gate1.observe(plan != null);
        if (gate824.probe == 2) gate824 = gate824.observe(ready(player));
        if (gate824.probe == 3) gate824 = gate824.observe(wear < 1);
        if (gate824.probe == 4) gate824 = gate824.observe(wear > 100);
        if (gate824.accept()) return plan;
        ItemStack[] armor = player.getInventory().getArmorContents();
        for (int index = 0; index < armor.length; index++) {
            ItemStack item = armor[index];
            if (item == null || item.getAmount() != 1 || !ARMOR.contains(item.getType())
                    || TempArmor.covers(player, index) || TempArmor.isBorrowed(item)
                    || !(item.getItemMeta() instanceof Damageable damage)) continue;
            int limit = damage.hasMaxDamage() ? damage.getMaxDamage() : item.getType().getMaxDurability();
            if (!BloodRules.ore_wear(limit, damage.getDamage(), wear, damage.isUnbreakable())) continue;
            // Stage wear on a private copy. A cancelled event cannot damage a real slot.
            ItemStack before = item.clone();
            ItemStack after = before.clone();
            var event = new PlayerItemDamageEvent(player, after, wear);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !QuickWeld.sameToolProperties(after, before)
                    || !(after.getItemMeta() instanceof Damageable updated)) return null;
            int next = BloodRules.rocks_strip_wear(QuickWeld.reserve(damage), QuickWeld.reserve(updated),
                    damage.getDamage(), updated.getDamage(), wear, event.getDamage());
            if (next < 0) return null;
            updated.setDamage(next);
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
        boolean active = CastChecks.active(cast);
        var decision495 = BloodGate.MetalSupply_commit_decision1.observe(active);
        if (decision495.probe == 2) decision495 = decision495.observe(cast.getPlayer() == player);
        boolean caster = decision495.accept();
        int payment = BloodRules.ore_payment(active, caster, caster && unchanged(), activation);
        boolean spent = switch (payment) {
            case 1 -> Stamina.spend(cast, false);
            case 2 -> Stamina.spendAmount(cast, extraCost);
            default -> false;
        };
        var gate825 = BloodGate.MetalSupply_commit_gate1.observe(spent);
        if (gate825.probe == 2) gate825 = gate825.observe(CastChecks.active(cast));
        if (gate825.probe == 3) gate825 = gate825.observe(unchanged());
        if (gate825.accept()) return false;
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
