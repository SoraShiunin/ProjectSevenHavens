package com.projectsevenhavens.chiblocking;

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
        if (usable(offhand)) return new DaggerAmmo(-1, offhand.clone());
        ItemStack[] items = inventory.getStorageContents();
        int hand = inventory.getHeldItemSlot();
        if (usable(items[hand])) return new DaggerAmmo(hand, items[hand].clone());
        for (int i = 0; i < items.length; i++) if (usable(items[i])) return new DaggerAmmo(i, items[i].clone());
        return null;
    }

    private static boolean usable(ItemStack item) {
        if (item == null || item.getAmount() < 1 || item.getAmount() > item.getMaxStackSize()
                || TempArmor.isBorrowed(item)) return false;
        return switch (item.getType()) {
            case ARROW, SPECTRAL_ARROW, TIPPED_ARROW -> true;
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
            for (var base : potion.getBasePotionType().getPotionEffects()) {
                int duration = Math.clamp((int) (base.getDuration() * scale), 1, 120000);
                result.add(new PotionEffect(base.getType(), duration, base.getAmplifier(),
                        base.isAmbient(), base.hasParticles(), base.hasIcon()));
            }
        }
        result.addAll(potion.getCustomEffects());
        return List.copyOf(result);
    }
}
