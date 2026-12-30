package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.util.TempArmor;

/** Payment and effects belong to the exact arrow selected before the launch callbacks. */
record DaggerAmmo(int index, ItemStack stack) {
    static DaggerAmmo find(PlayerInventory inventory) {
        ItemStack offhand = inventory.getItemInOffHand();
        ItemStack[] items = inventory.getStorageContents();
        int[] slots = new int[(items.length + 1) * 2];
        for (int i = -1; i < items.length; i++) {
            ItemStack item = i < 0 ? offhand : items[i];
            if (!usable(item)) continue;
            slots[2 * (i + 1)] = item.getAmount();
            slots[2 * (i + 1) + 1] = item.getMaxStackSize();
        }
        int index = BloodRules.tools_ammo(slots, inventory.getHeldItemSlot());
        if (index < -1) return null;
        return new DaggerAmmo(index, (index < 0 ? offhand : items[index]).clone());
    }

    private static boolean usable(ItemStack item) {
        if (item == null) return false;
        return switch (item.getType()) {
            case ARROW, SPECTRAL_ARROW, TIPPED_ARROW -> !TempArmor.isBorrowed(item);
            default -> false;
        };
    }

    boolean matches(PlayerInventory inventory) {
        return stack.equals(index < 0 ? inventory.getItemInOffHand() : inventory.getItem(index));
    }

    void consume(PlayerInventory inventory) {
        ItemStack remainder = stack.clone();
        remainder.setAmount(stack.getAmount() - 1);
        if (index < 0) inventory.setItemInOffHand(remainder.getAmount() == 0 ? null : remainder);
        else inventory.setItem(index, remainder.getAmount() == 0 ? null : remainder);
    }

    List<PotionEffect> effects() {
        if (stack.getType() == Material.SPECTRAL_ARROW)
            return List.of(new PotionEffect(PotionEffectType.GLOWING, 200, 0));
        if (!(stack.getItemMeta() instanceof PotionMeta potion)) return List.of();
        List<PotionEffect> result = new ArrayList<>();
        if (potion.getBasePotionType() != null) {
            double scale = potion.hasDurationScale() ? potion.getDurationScale() : .125;
            var effects = potion.getBasePotionType().getPotionEffects().toArray(PotionEffect[]::new);
            int[] durations = new int[effects.length];
            for (int i = 0; i < effects.length; i++) durations[i] = effects[i].getDuration();
            if (durations.length != 0) BloodRules.tools_arrow_effects(scale, durations);
            for (int i = 0; i < effects.length; i++) {
                var base = effects[i];
                int duration = durations[i];
                result.add(new PotionEffect(base.getType(), duration, base.getAmplifier(),
                        base.isAmbient(), base.hasParticles(), base.hasIcon()));
            }
        }
        result.addAll(potion.getCustomEffects());
        return List.copyOf(result);
    }
}
