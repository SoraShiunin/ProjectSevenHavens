package com.projectsevenhavens.earthbending;

import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.MetalAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.wilds.Wilds;

/** Reinforcement is item-bound credit. Native damage is never set below zero. */
public final class QuickWeld extends MetalAbility {
    private static final NamespacedKey RESERVE = new NamespacedKey("projectsevenhavens", "quickweld_reserve");
    private static final Set<Material> IRON = Set.of(Material.IRON_SWORD, Material.IRON_PICKAXE, Material.IRON_AXE,
            Material.IRON_SHOVEL, Material.IRON_HOE, Material.IRON_BOOTS, Material.IRON_LEGGINGS,
            Material.IRON_CHESTPLATE, Material.IRON_HELMET);
    private static final int CAP = 249;
    private ItemStack original;
    private int slot;
    private boolean paid;
    private long next;

    public QuickWeld(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!MetalSupply.ready(player)) return;
            slot = player.getInventory().getHeldItemSlot();
            original = player.getInventory().getItemInMainHand().clone();
            if (!supported(original) || MetalSupply.ingot(player) == null || !uniqueTool()) return;
            start(false);
            if (CastChecks.active(this) && !original.equals(player.getInventory().getItemInMainHand())) remove();
        });
    }

    static boolean supported(ItemStack item) {
        return item != null && item.getAmount() == 1 && IRON.contains(item.getType())
                && !TempArmor.isBorrowed(item) && item.getItemMeta() instanceof Damageable damage && !damage.isUnbreakable();
    }

    static int reserve(Damageable meta) {
        var data = meta.getPersistentDataContainer();
        if (!data.has(RESERVE, PersistentDataType.INTEGER)) return 0;
        return Math.clamp(data.getOrDefault(RESERVE, PersistentDataType.INTEGER, 0), 0, CAP);
    }

    static void reserve(Damageable meta, int amount) {
        if (amount <= 0) meta.getPersistentDataContainer().remove(RESERVE);
        else meta.getPersistentDataContainer().set(RESERVE, PersistentDataType.INTEGER, Math.min(CAP, amount));
    }

    private static ItemStack normalized(ItemStack item) {
        ItemStack copy = item.clone();
        Damageable meta = (Damageable) copy.getItemMeta();
        meta.setDamage(0);
        reserve(meta, 0);
        return copy.setItemMeta(meta) ? copy : null;
    }

    static boolean sameToolProperties(ItemStack item, ItemStack original) {
        if (item == null || item.getAmount() != 1 || item.getType() != original.getType()
                || !(item.getItemMeta() instanceof Damageable)) return false;
        ItemStack plain = normalized(item);
        return plain != null && plain.equals(normalized(original));
    }

    private boolean uniqueTool() {
        var inventory = player.getInventory();
        if (slot != inventory.getHeldItemSlot() || !supported(inventory.getItemInMainHand())
                || !sameToolProperties(inventory.getItemInMainHand(), original)) return false;
        ItemStack[] items = inventory.getContents();
        for (int i = 0; i < items.length; i++) {
            if (i != slot && sameToolProperties(items[i], original)) return false;
        }
        return true;
    }

    private boolean pulse() {
        MetalSupply plan = MetalSupply.ingot(player);
        if (plan == null || !uniqueTool()) return false;
        ItemStack before = player.getInventory().getItemInMainHand().clone();
        ItemStack after = before.clone();
        Damageable meta = (Damageable) after.getItemMeta();
        int remaining = meta.getDamage() - reserve(meta);
        if (remaining <= -CAP) return false;
        remaining -= Math.clamp((int) Wilds.number(this, "repair", 25), 1, 1024);
        meta.setDamage(Math.max(0, remaining));
        reserve(meta, Math.max(0, -remaining));
        if (!after.setItemMeta(meta)) return false;
        plan.repair(slot, before, after);
        if (!plan.commit(this, !paid, Wilds.number(this, "pulse-cost", 3))) return false;
        paid = true;
        Location eye = GeneralMethods.getBendingEye(player);
        Location spark = eye.clone().add(eye.getDirection().multiply(.55)).subtract(0, .35, 0);
        if (CastChecks.permitted(this, spark))
            spark.getWorld().spawnParticle(Particle.CRIT, spark, 5, .08, .08, .08, .02);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, .5f, 1f);
        return true;
    }

    @Override public void progress() {
        if (!player.isSneaking() || !CastChecks.maintain(this, true) || !MetalSupply.ready(player)
                || slot != player.getInventory().getHeldItemSlot()
                || !sameToolProperties(player.getInventory().getItemInMainHand(), original)) {
            remove();
            return;
        }
        if (getRunningTicks() < next) return;
        if (!pulse()) { remove(); return; }
        next = getRunningTicks() + Math.clamp(Wilds.ticks(this, "interval", 25), 1, 1200);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try {
            super.remove();
        } finally {
            if (paid && getCooldown() > 0) bPlayer.addCooldown(this);
        }
    }

    @Override public String getName() { return "QuickWeld"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, 1000); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
}
