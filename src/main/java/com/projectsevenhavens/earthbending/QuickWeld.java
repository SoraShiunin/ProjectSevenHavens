package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private static final int CAP = BloodTuning.Constant_QuickWeld_CAP;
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
            var gate845 = BloodGate.QuickWeld_QuickWeld_gate1.observe(supported(original));
            if (gate845.probe == 2) gate845 = gate845.observe(MetalSupply.ingot(player) == null);
            if (gate845.probe == 3) gate845 = gate845.observe(uniqueTool());
            if (gate845.accept()) return;
            start(false);
            var effectGate145 = BloodGate.QuickWeld_QuickWeld_effect1.observe(CastChecks.active(this));
            if (effectGate145.probe == 2) effectGate145 = effectGate145.observe(original.equals(player.getInventory().getItemInMainHand()));
            if (effectGate145.accept()) remove();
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
        var gate846 = BloodGate.QuickWeld_sameToolProperties_gate1.observe(item == null);
        if (gate846.probe == 2) gate846 = gate846.observe(item.getAmount() != 1);
        if (gate846.probe == 3) gate846 = gate846.observe(item.getType() != original.getType());
        if (gate846.probe == 4) gate846 = gate846.observe(item.getItemMeta() instanceof Damageable);
        if (gate846.accept()) return false;
        ItemStack plain = normalized(item);
        return plain != null && plain.equals(normalized(original));
    }

    private boolean uniqueTool() {
        var inventory = player.getInventory();
        var gate847 = BloodGate.QuickWeld_uniqueTool_gate1.observe(slot != inventory.getHeldItemSlot());
        if (gate847.probe == 2) gate847 = gate847.observe(supported(inventory.getItemInMainHand()));
        if (gate847.probe == 3) gate847 = gate847.observe(sameToolProperties(inventory.getItemInMainHand(), original));
        if (gate847.accept()) return false;
        ItemStack[] items = inventory.getContents();
        for (int i = 0; i < items.length; i++) {
            var gate848 = BloodGate.QuickWeld_uniqueTool_gate2.observe(i != slot);
            if (gate848.probe == 2) gate848 = gate848.observe(sameToolProperties(items[i], original));
            if (gate848.accept()) return false;
        }
        return true;
    }

    private boolean pulse() {
        MetalSupply plan = MetalSupply.ingot(player);
        var liveBranch362 = BloodGate.QuickWeld_pulse_branch1.observe(plan == null);
        if (liveBranch362.probe == 2) liveBranch362 = liveBranch362.observe(uniqueTool());
        if (liveBranch362.accept()) return false;
        ItemStack before = player.getInventory().getItemInMainHand().clone();
        ItemStack after = before.clone();
        Damageable meta = (Damageable) after.getItemMeta();
        int[] repair = new int[2];
        if (!BloodRules.ore_weld(meta.getDamage(), reserve(meta), (int) Wilds.number(this, "repair", BloodTuning.Wilds_QuickWeld_Repair), repair))
            return false;
        meta.setDamage(repair[0]);
        reserve(meta, repair[1]);
        if (!after.setItemMeta(meta)) return false;
        plan.repair(slot, before, after);
        if (!plan.commit(this, !paid, Wilds.number(this, "pulse-cost", BloodTuning.Wilds_QuickWeld_PulseCost))) return false;
        paid = true;
        Location eye = GeneralMethods.getBendingEye(player);
        var aim = eye.getDirection();
        double[] point = new double[3];
        BloodRules.ore_spark(eye.getX(), eye.getY(), eye.getZ(), aim.getX(), aim.getY(), aim.getZ(), point);
        Location spark = eye.clone();
        spark.setX(point[0]); spark.setY(point[1]); spark.setZ(point[2]);
        if (CastChecks.permitted(this, spark))
            spark.getWorld().spawnParticle(Particle.CRIT, spark, 5, .08, .08, .08, .02);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, .5f, 1f);
        return true;
    }

    @Override public void progress() {
        var decision504 = BloodGate.QuickWeld_progress_decision1.observe(player.isSneaking());
        if (decision504.probe == 2) decision504 = decision504.observe(CastChecks.maintain(this, true));
        if (decision504.probe == 3) decision504 = decision504.observe(MetalSupply.ready(player));
        if (decision504.probe == 4) decision504 = decision504.observe(slot == player.getInventory().getHeldItemSlot());
        if (decision504.probe == 5) decision504 = decision504.observe(sameToolProperties(player.getInventory().getItemInMainHand(), original));
        boolean valid = decision504.accept();
        long state = BloodRules.cliffs_weld_tick(getRunningTicks(), valid, next, false, 0);
        if (state < 0) { remove(); return; }
        if (state == 0) return;
        if (!pulse()) { remove(); return; }
        next = BloodRules.cliffs_weld_tick(getRunningTicks(), true, next, true, Wilds.ticks(this, "interval", BloodTuning.Wilds_QuickWeld_Interval));
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try {
            super.remove();
        } finally {
            var effectGate146 = BloodGate.QuickWeld_remove_effect1.observe(paid);
            if (effectGate146.probe == 2) effectGate146 = effectGate146.observe(getCooldown() > 0);
            if (effectGate146.accept()) bPlayer.addCooldown(this);
        }
    }

    @Override public String getName() { return "QuickWeld"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.QuickWeld.getCooldown); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.QuickWeld.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.QuickWeld.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.QuickWeld.isHarmlessAbility; }
}
