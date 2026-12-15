package com.projectsevenhavens.firebending;

import java.util.Arrays;
import java.util.Objects;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;

import com.projectsevenhavens.ability.BlueFireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.wilds.Wilds;

/** A single-input furnace transaction. No slot (including the input) changes unless all output fits. */
public final class SuperHeat extends BlueFireAbility {
    private Match recipe;
    private int hand;
    private long next;
    private boolean paid;

    public SuperHeat(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!HeatInputs.inventoryReady(player)) return;
            hand = player.getInventory().getHeldItemSlot();
            recipe = select(player.getInventory().getItemInMainHand());
            if (recipe != null) start(false);
        });
    }

    private record Match(NamespacedKey key, RecipeChoice choice, ItemStack result) {
        boolean current(ItemStack input) {
            return safe(input, true) && accepts(choice, input) && Bukkit.getRecipe(key) instanceof FurnaceRecipe now
                    && now.getInputChoice().equals(choice) && now.getResult().equals(result);
        }
    }

    private static boolean safe(ItemStack item, boolean input) {
        if (item == null || item.getType().isAir() || !item.getType().isItem() || item.getAmount() < 1
                || item.getAmount() > item.getMaxStackSize() || item.getMaxStackSize() > 99
                || input && item.getType().getCraftingRemainingItem() != null || TempArmor.isBorrowed(item)) return false;
        var meta = item.getItemMeta();
        if (meta == null || meta instanceof BlockStateMeta || meta instanceof BundleMeta
                || input && meta.hasUseRemainder()) return false;
        if (!item.hasItemMeta()) return true;
        for (var key : meta.getPersistentDataContainer().getKeys()) {
            if (key.getKey().equals("borrowed-armor") || key.getKey().equals("temporary_mining_tool")) return false;
        }
        // An arbitrary base material may also carry container components via a data pack.
        String components = meta.getAsComponentString();
        return !components.contains("minecraft:container") && !components.contains("minecraft:bundle_contents")
                && !components.contains("minecraft:charged_projectiles");
    }

    private static boolean accepts(RecipeChoice choice, ItemStack input) {
        return (choice instanceof RecipeChoice.ExactChoice
                || !input.hasItemMeta() && choice instanceof RecipeChoice.MaterialChoice) && choice.test(input);
    }

    private static Match select(ItemStack input) {
        if (!safe(input, true)) return null;
        Match best = null;
        var recipes = Bukkit.recipeIterator();
        int inspected = 0;
        while (recipes.hasNext()) {
            if (++inspected > 16384) return null;
            if (!(recipes.next() instanceof FurnaceRecipe furnace)) continue;
            var choice = furnace.getInputChoice();
            if (!accepts(choice, input) || !safe(furnace.getResult(), false)) continue;
            boolean exact = choice instanceof RecipeChoice.ExactChoice;
            boolean priorExact = best != null && best.choice() instanceof RecipeChoice.ExactChoice;
            if (best == null || exact && !priorExact || exact == priorExact
                    && furnace.getKey().toString().compareTo(best.key().toString()) < 0) {
                best = new Match(furnace.getKey(), choice.clone(), furnace.getResult().clone());
            }
        }
        return best;
    }

    /** Work on copies only. Never spill output into the world or merge differently tagged stacks. */
    private ItemStack[] plan(ItemStack[] before, int maximum) {
        ItemStack[] after = before.clone();
        int left = before[hand].getAmount() - 1;
        after[hand] = left == 0 ? null : before[hand].clone();
        if (left > 0) after[hand].setAmount(left);
        ItemStack result = recipe.result();
        int remaining = result.getAmount();
        int limit = Math.min(maximum, result.getMaxStackSize());
        for (int i = 0; i < after.length && remaining > 0; i++) {
            ItemStack slot = after[i];
            if (slot == null || !slot.isSimilar(result) || slot.getAmount() >= limit) continue;
            int amount = Math.min(remaining, limit - slot.getAmount());
            after[i] = slot.clone();
            after[i].setAmount(slot.getAmount() + amount);
            remaining -= amount;
        }
        for (int i = 0; i < after.length && remaining > 0; i++) {
            if (after[i] != null && !after[i].getType().isAir()) continue;
            after[i] = result.clone();
            after[i].setAmount(Math.min(remaining, limit));
            remaining -= after[i].getAmount();
        }
        return remaining == 0 ? after : null;
    }

    private boolean ready() {
        return CastChecks.maintain(this, true) && HeatInputs.inventoryReady(player) && player.isSneaking()
                && player.getInventory().getHeldItemSlot() == hand && CastChecks.active(this);
    }

    private boolean smelt() {
        var inventory = player.getInventory();
        ItemStack[] before = Arrays.stream(inventory.getStorageContents())
                .map(item -> item == null ? null : item.clone()).toArray(ItemStack[]::new);
        if (!recipe.current(before[hand])) return false;
        int maximum = inventory.getMaxStackSize();
        ItemStack[] after = plan(before, maximum);
        if (after == null || !ready() || !Arrays.equals(before, inventory.getStorageContents())) return false;
        if (!(paid ? Stamina.spendAmount(this, .6) : CastChecks.pay(this))) return false;
        if (!ready() || !recipe.current(before[hand]) || maximum != inventory.getMaxStackSize()
                || !Arrays.equals(before, inventory.getStorageContents())) return false;
        if (!apply(inventory, before, after)) return false;
        paid = true;
        return true;
    }

    /** Debit first and write only the affected slots. An unrelated inventory item is never reserialized. */
    private boolean apply(PlayerInventory inventory, ItemStack[] before, ItemStack[] after) {
        boolean complete = false;
        try {
            inventory.setItem(hand, after[hand]);
            for (int i = 0; i < after.length; i++) {
                if (i != hand && before[i] != after[i]) inventory.setItem(i, after[i]);
            }
            complete = Arrays.equals(after, inventory.getStorageContents());
            return complete;
        } finally {
            if (!complete) {
                boolean reclaimed = true;
                for (int i = 0; i < after.length; i++) {
                    if (i == hand || before[i] == after[i]) continue;
                    if (Objects.equals(inventory.getItem(i), after[i])) inventory.setItem(i, before[i]);
                    reclaimed &= Objects.equals(inventory.getItem(i), before[i]);
                }
                if (reclaimed && Objects.equals(inventory.getItem(hand), after[hand])) inventory.setItem(hand, before[hand]);
            }
        }
    }

    @Override public void progress() {
        if (!ready() || getRunningTicks() > 1200) {
            remove();
            return;
        }
        if (getRunningTicks() < next) return;
        if (!smelt()) {
            remove();
            return;
        }
        next = getRunningTicks() + 6;
        Location point = player.getEyeLocation();
        point.add(point.getDirection().multiply(.5));
        point.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, point, 4, .1, .1, .1, 0);
        point.getWorld().spawnParticle(Particle.SMOKE, point, 2, .12, .12, .12, 0);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (paid) bPlayer.addCooldown(this);
    }

    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "SuperHeat"; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 300); }
}
