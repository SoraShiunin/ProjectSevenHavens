package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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

    private static final class FurnacePolicy {
        static final int[] INPUT = new int[7], OUTPUT = new int[7];
        static final int LIMIT = BloodRules.heated_furnace(true, INPUT);
        static { BloodRules.heated_furnace(false, OUTPUT); }
    }

    private static boolean safe(ItemStack item, boolean input) {
        int[] policy = input ? FurnacePolicy.INPUT : FurnacePolicy.OUTPUT;
        var gate1365 = BloodGate.SuperHeat_safe_gate1.observe(item == null);
        if (gate1365.probe == 2) gate1365 = gate1365.observe(item.getType().isAir());
        if (gate1365.probe == 3) gate1365 = gate1365.observe(item.getType().isItem());
        if (gate1365.probe == 4) gate1365 = gate1365.observe(item.getAmount() < policy[0]);
        if (gate1365.probe == 5) gate1365 = gate1365.observe(item.getAmount() > item.getMaxStackSize());
        if (gate1365.probe == 6) gate1365 = gate1365.observe(item.getMaxStackSize() > policy[1]);
        if (gate1365.probe == 7) gate1365 = gate1365.observe(policy[2] != 0);
        if (gate1365.probe == 8) gate1365 = gate1365.observe(item.getType().getCraftingRemainingItem() != null);
        if (gate1365.probe == 9) gate1365 = gate1365.observe(TempArmor.isBorrowed(item));
        if (gate1365.accept()) return false;
        var meta = item.getItemMeta();
        if (meta == null) return false;
        for (int i = 3; i < policy.length; i++) {
            switch (policy[i]) {
                case 1 -> { var liveBranch492 = BloodGate.SuperHeat_safe_branch1.observe(meta instanceof BlockStateMeta);
                if (liveBranch492.probe == 2) liveBranch492 = liveBranch492.observe(meta instanceof BundleMeta);
                if (liveBranch492.accept()) return false; }
                case 2 -> { if (meta.hasUseRemainder()) return false; }
                case 3 -> {
                    if (!item.hasItemMeta()) return true;
                    for (var key : meta.getPersistentDataContainer().getKeys()) {
                        var gate1366 = BloodGate.SuperHeat_safe_gate2.observe(key.getKey().equals("borrowed-armor"));
                        if (gate1366.probe == 2) gate1366 = gate1366.observe(key.getKey().equals("temporary_mining_tool"));
                        if (gate1366.accept()) return false;
                    }
                }
                case 4 -> {
                    // A data pack can put a container on an arbitrary base material.
                    String components = meta.getAsComponentString();
                    var decision728 = BloodGate.SuperHeat_safe_decision1.observe(components.contains("minecraft:container"));
                    if (decision728.probe == 2) decision728 = decision728.observe(components.contains("minecraft:bundle_contents"));
                    if (decision728.probe == 3) decision728 = decision728.observe(components.contains("minecraft:charged_projectiles"));
                    return decision728.accept();
                }
            }
        }
        return false;
    }

    private static boolean accepts(RecipeChoice choice, ItemStack input) {
        var policy = BloodGate.SuperHeat_accepts;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> choice instanceof RecipeChoice.ExactChoice;
                case 2 -> input.hasItemMeta();
                case 3 -> choice instanceof RecipeChoice.MaterialChoice;
                case 4 -> choice.test(input);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static Match select(ItemStack input) {
        if (!safe(input, true)) return null;
        Match best = null;
        var recipes = Bukkit.recipeIterator();
        int inspected = 0;
        while (recipes.hasNext()) {
            if (++inspected > FurnacePolicy.LIMIT) return null;
            if (!(recipes.next() instanceof FurnaceRecipe furnace)) continue;
            var choice = furnace.getInputChoice();
            var gate1367 = BloodGate.SuperHeat_select_gate1.observe(accepts(choice, input));
            if (gate1367.probe == 2) gate1367 = gate1367.observe(safe(furnace.getResult(), false));
            if (gate1367.accept()) continue;
            boolean exact = choice instanceof RecipeChoice.ExactChoice;
            var decision729 = BloodGate.SuperHeat_select_decision1.observe(best != null);
            if (decision729.probe == 2) decision729 = decision729.observe(best.choice() instanceof RecipeChoice.ExactChoice);
            boolean priorExact = decision729.accept();
            int ordering = best != null && exact == priorExact
                    ? furnace.getKey().toString().compareTo(best.key().toString()) : 0;
            if (BloodRules.heated_prefer(best != null, exact, priorExact, ordering)) {
                best = new Match(furnace.getKey(), choice.clone(), furnace.getResult().clone());
            }
        }
        return best;
    }

    /** Work on copies only. Never spill output into the world or merge differently tagged stacks. */
    private ItemStack[] plan(ItemStack[] before, int maximum) {
        ItemStack[] after = before.clone();
        ItemStack result = recipe.result();
        int[] slots = new int[before.length], changes = new int[before.length];
        for (int i = 0; i < before.length; i++) {
            ItemStack slot = before[i];
            var effectGate239 = BloodGate.SuperHeat_plan_effect1.observe(slot != null);
            if (effectGate239.probe == 2) effectGate239 = effectGate239.observe(slot.getType().isAir());
            if (effectGate239.accept())
                slots[i] = slot.isSimilar(result) ? slot.getAmount() : -1;
        }
        if (!BloodRules.charge_smelt(hand, before[hand].getAmount(), result.getAmount(), maximum,
                result.getMaxStackSize(), slots, changes)) return null;
        for (int i = 0; i < after.length; i++) {
            if (changes[i] == 0) {
                if (i == hand) after[i] = null;
                continue;
            }
            after[i] = changes[i] < 0 ? result.clone() : before[i].clone();
            after[i].setAmount(Math.abs(changes[i]));
        }
        return after;
    }

    private boolean ready() {
        var policy = BloodGate.SuperHeat_ready;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.maintain(this, true);
                case 2 -> HeatInputs.inventoryReady(player);
                case 3 -> player.isSneaking();
                case 4 -> player.getInventory().getHeldItemSlot() == hand;
                case 5 -> CastChecks.active(this);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean smelt() {
        var inventory = player.getInventory();
        ItemStack[] before = Arrays.stream(inventory.getStorageContents())
                .map(item -> item == null ? null : item.clone()).toArray(ItemStack[]::new);
        if (!recipe.current(before[hand])) return false;
        int maximum = inventory.getMaxStackSize();
        ItemStack[] after = plan(before, maximum);
        if (after == null) return false;
        boolean active = ready();
        var decision730 = BloodGate.SuperHeat_smelt_decision1.observe(active);
        if (decision730.probe == 2) decision730 = decision730.observe(Arrays.equals(before, inventory.getStorageContents()));
        boolean unchanged = decision730.accept();
        int[] verify = new int[4];
        double cost = BloodRules.heated_debit(active, unchanged, paid, verify);
        var liveBranch493 = BloodGate.SuperHeat_smelt_branch1.observe(cost < 0);
        if (liveBranch493.probe == 2) liveBranch493 = liveBranch493.observe(cost == 0 ? CastChecks.pay(this) : Stamina.spendAmount(this, cost));
        if (liveBranch493.accept()) return false;
        for (int check : verify) {
            boolean valid = switch (check) {
                case 1 -> ready();
                case 2 -> recipe.current(before[hand]);
                case 3 -> maximum == inventory.getMaxStackSize();
                case 4 -> Arrays.equals(before, inventory.getStorageContents());
                default -> false;
            };
            if (!valid) return false;
        }
        if (!apply(inventory, before, after)) return false;
        paid = true;
        return true;
    }

    /** Debit first and write only the affected slots. An unrelated inventory item is never reserialized. */
    private boolean apply(PlayerInventory inventory, ItemStack[] before, ItemStack[] after) {
        int[] changed = new int[after.length], order = new int[after.length];
        for (int i = 0; i < after.length; i++) changed[i] = before[i] == after[i] ? 0 : 1;
        int count = BloodRules.heated_writes(hand, changed, order);
        if (count == 0) return false;
        boolean complete = false;
        try {
            for (int n = 0; n < count; n++) {
                int i = order[n];
                inventory.setItem(i, after[i]);
            }
            complete = Arrays.equals(after, inventory.getStorageContents());
            return complete;
        } finally {
            if (!complete) {
                boolean reclaimed = true;
                for (int n = 1; n < count; n++) {
                    int i = order[n];
                    if (Objects.equals(inventory.getItem(i), after[i])) inventory.setItem(i, before[i]);
                    reclaimed &= Objects.equals(inventory.getItem(i), before[i]);
                }
                int debit = order[0];
                var effectGate240 = BloodGate.SuperHeat_apply_effect1.observe(reclaimed);
                if (effectGate240.probe == 2) effectGate240 = effectGate240.observe(Objects.equals(inventory.getItem(debit), after[debit]));
                if (effectGate240.accept()) inventory.setItem(debit, before[debit]);
            }
        }
    }

    @Override public void progress() {
        boolean active = ready();
        long due = BloodRules.torches_smelt_tick(getRunningTicks(), next, active);
        if (due == 0) return;
        var gate1368 = BloodGate.SuperHeat_progress_gate1.observe(due < 0);
        if (gate1368.probe == 2) gate1368 = gate1368.observe(smelt());
        if (gate1368.accept()) {
            remove();
            return;
        }
        next = due;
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
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.SuperHeat.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.SuperHeat.isSneakAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.SuperHeat.isIgniteAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.SuperHeat.isCollidable; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.SuperHeat.getCooldown); }
}
