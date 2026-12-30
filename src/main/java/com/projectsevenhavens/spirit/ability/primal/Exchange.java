package com.projectsevenhavens.spirit.ability.primal;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        var gate1968 = BloodGate.Exchange_Exchange_gate1.observe(bPlayer == null);
        if (gate1968.probe == 2) gate1968 = gate1968.observe(inventoryReady());
        if (gate1968.probe == 3) gate1968 = gate1968.observe(bPlayer.canBend(this));
        if (gate1968.accept()) return;
        var inventory = player.getInventory();
        var world = player.getWorld();
        int slot = inventory.getHeldItemSlot();
        ItemStack held = inventory.getItemInMainHand().clone();
        int recipe = BloodRules.shade_exchange(held.getType() == Material.IRON_ORE,
                held.getType() == Material.DIAMOND_ORE,
                !held.hasItemMeta() && held.isSimilar(new ItemStack(held.getType())),
                held.getAmount(), held.getMaxStackSize());
        if (recipe == 0) return;
        ItemStack result = recipe < 0 ? new ItemStack(Material.NETHER_STAR)
                : new ItemStack(Material.GOLD_ORE, recipe);

        // Capture every storage slot and the offhand before firing any start or attribute hooks.
        var before = inventory.getStorageContents();
        for (int i = 0; i < before.length; i++) if (before[i] != null) before[i] = before[i].clone();
        var offhand = inventory.getItemInOffHand().clone();
        int[] operations = new int[6];
        cooldown = BloodRules.statechange_exchange(SpiritModule.getConfig().getLong("Abilities.Spirits.Primal.Exchange.Cooldown", BloodTuning.Read_Spirits_Primal_Exchange_Cooldown), operations);
        if (!beginSelection()) return;
        try {
            for (int action : operations) {
                switch (action) {
                    case BloodRules.STATECHANGE_OP_READY -> {
                        var gate1969 = BloodGate.Exchange_Exchange_gate2.observe(bPlayer.canBend(this));
                        if (gate1969.probe == 2) gate1969 = gate1969.observe(inventoryReady());
                        if (gate1969.probe == 3) gate1969 = gate1969.observe(selectedAtOrigin(world));
                        if (gate1969.probe == 4) gate1969 = gate1969.observe(inventory.getHeldItemSlot() != slot);
                        if (gate1969.accept()) return;
                    }
                    case BloodRules.STATECHANGE_OP_SNAPSHOT -> {
                        var gate1970 = BloodGate.Exchange_Exchange_gate3.observe(held.equals(inventory.getItemInMainHand()));
                        if (gate1970.probe == 2) gate1970 = gate1970.observe(offhand.equals(inventory.getItemInOffHand()));
                        if (gate1970.probe == 3) gate1970 = gate1970.observe(Arrays.equals(before, inventory.getStorageContents()));
                        if (gate1970.accept()) return;
                    }
                    case BloodRules.STATECHANGE_OP_SPEND -> {
                        var gate1971 = BloodGate.Exchange_Exchange_gate4.observe(Stamina.spend(this, false));
                        if (gate1971.probe == 2) gate1971 = gate1971.observe(selectedAtOrigin(world));
                        if (gate1971.accept()) return;
                    }
                    case BloodRules.STATECHANGE_OP_INSTALL -> {
                        inventory.setItem(slot, result);
                        if (!result.equals(inventory.getItem(slot))) return;
                    }
                    case BloodRules.STATECHANGE_OP_COOL -> bPlayer.addCooldown(this);
                    default -> { return; }
                }
            }
        } finally {
            if (!isRemoved()) remove();
        }
    }

    private boolean inventoryReady() {
        var policy = BloodGate.Exchange_inventoryReady;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Bukkit.isPrimaryThread();
                case 2 -> player.isOnline();
                case 3 -> player.isDead();
                case 4 -> player.hasMetadata("NPC");
                case 5 -> Bukkit.getPlayer(player.getUniqueId()) == player;
                case 6 -> MultiAbilityManager.hasMultiAbilityBound(player);
                case 7 -> player.getGameMode() == GameMode.SURVIVAL;
                case 8 -> player.getGameMode() == GameMode.ADVENTURE;
                case 9 -> GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.Primal.Exchange.Enabled", BloodTuning.Read_Spirits_Primal_Exchange_Enabled);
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
        return com.projectsevenhavens.util.BloodCatalog.Exchange.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Exchange.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Exchange.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Exchange.isSneakAbility;
    }
}
