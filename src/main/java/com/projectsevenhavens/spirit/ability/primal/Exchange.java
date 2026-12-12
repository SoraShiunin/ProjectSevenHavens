package com.projectsevenhavens.spirit.ability.primal;

import java.util.Arrays;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;


import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Exchange extends SpiritAbility {

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    public Exchange(Player player) {
        super(player);
        if (bPlayer == null || !inventoryReady() || !bPlayer.canBend(this)) return;
        var inventory = player.getInventory();
        var world = player.getWorld();
        int slot = inventory.getHeldItemSlot();
        ItemStack held = inventory.getItemInMainHand().clone();
        if (held.hasItemMeta() || !held.isSimilar(new ItemStack(held.getType()))
                || held.getAmount() < 1 || held.getAmount() > held.getMaxStackSize()) return;
        ItemStack result;
        if (held.getType() == Material.IRON_ORE) {
            result = new ItemStack(Material.GOLD_ORE, held.getAmount());
        } else if (held.getType() == Material.DIAMOND_ORE && held.getAmount() == 64) {
            result = new ItemStack(Material.NETHER_STAR);
        } else {
            return;
        }

        // Capture every storage slot and the offhand before firing any start or attribute hooks.
        var before = inventory.getStorageContents();
        for (int i = 0; i < before.length; i++) if (before[i] != null) before[i] = before[i].clone();
        var offhand = inventory.getItemInOffHand().clone();
        cooldown = Math.max(0, SpiritModule.getConfig().getLong("Abilities.Spirits.Primal.Exchange.Cooldown", 1000));
        if (!beginSelection()) return;
        try {
            if (!bPlayer.canBend(this) || !inventoryReady() || !selectedAtOrigin(world)
                    || inventory.getHeldItemSlot() != slot || !held.equals(inventory.getItemInMainHand())
                    || !offhand.equals(inventory.getItemInOffHand()) || !Arrays.equals(before, inventory.getStorageContents())
                    || !Stamina.spend(this, false) || !selectedAtOrigin(world)
                    || !held.equals(inventory.getItemInMainHand()) || !offhand.equals(inventory.getItemInOffHand())
                    || !Arrays.equals(before, inventory.getStorageContents())) return;
            inventory.setItem(slot, result);
            if (result.equals(inventory.getItem(slot))) bPlayer.addCooldown(this);
        } finally {
            if (!isRemoved()) remove();
        }
    }

    private boolean inventoryReady() {
        return Bukkit.isPrimaryThread() && player.isOnline() && !player.isDead() && !player.hasMetadata("NPC")
                && Bukkit.getPlayer(player.getUniqueId()) == player && !MultiAbilityManager.hasMultiAbilityBound(player)
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
    }

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.Primal.Exchange.Enabled", true);
    }

    @Override
    public void progress() {}

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return player.getLocation();
    }

    @Override
    public String getName() {
        return "Exchange";
    }

    @Override
    public String getAbilityType() {
        return UTILITY;
    }

    @Override
    public boolean isExplosiveAbility() {
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public boolean isIgniteAbility() {
        return false;
    }

    @Override
    public boolean isSneakAbility() {
        return false;
    }
}
