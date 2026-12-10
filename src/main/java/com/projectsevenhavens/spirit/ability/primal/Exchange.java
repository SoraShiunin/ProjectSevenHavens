package com.projectsevenhavens.spirit.ability.primal;



import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;


import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Exchange extends SpiritAbility {

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    public Exchange(Player player) {
        super(player);
        if (!inventoryReady() || !bPlayer.canBend(this)) return;
        var inventory = player.getInventory();
        int slot = inventory.getHeldItemSlot();
        ItemStack held = inventory.getItemInMainHand().clone();
        if (held.hasItemMeta()) return;

        ItemStack result;
        if (held.getType() == Material.IRON_ORE && held.getAmount() > 0) {
            result = new ItemStack(Material.GOLD_ORE, held.getAmount());
        } else if (held.getType() == Material.DIAMOND_ORE && held.getAmount() == 64) {
            result = new ItemStack(Material.NETHER_STAR);
        } else {
            return;
        }

        cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Primal.Exchange.Cooldown");
        start();
        if (!isStarted() || isRemoved()) return;
        if (inventoryReady() && inventory.getHeldItemSlot() == slot && held.equals(inventory.getItemInMainHand())) {
            inventory.setItemInMainHand(result);
            bPlayer.addCooldown(this);
        }
        remove();
    }

    private boolean inventoryReady() {
        return player.isOnline() && !player.isDead()
                && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
    }

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.Primal.Exchange.Enabled", true);
    }

    @Override
    public void progress() {}

    @Override    public long getCooldown() {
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