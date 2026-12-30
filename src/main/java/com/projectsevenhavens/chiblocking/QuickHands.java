package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.Arrays;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.SpectralArrow;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.wilds.Wilds;

/** Catch one free projectile, or spend a held stick and one flint after a continuous sneak. */
public final class QuickHands extends ChiAbility {
    private int slot;
    private int craftTicks;
    private boolean crafting;
    private boolean finishing;

    public QuickHands(Player player, boolean craft) {
        super(player);
        CastChecks.open(this, () -> {
            if (!survival()) return;
            slot = player.getInventory().getHeldItemSlot();
            if (craft) {
                if (Plan.craft(player.getInventory()) == null) return;
                crafting = true;
                craftTicks = Wilds.ticks(this, "craft-time", BloodTuning.Wilds_QuickHands_CraftTime);
                start(false);
            } else {
                catchOne();
            }
        });
    }

    private boolean survival() {
        var policy = BloodGate.QuickHands_survival;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.getGameMode() == GameMode.SURVIVAL;
                case 2 -> player.getGameMode() == GameMode.ADVENTURE;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    boolean crafting() {
        var policy = BloodGate.QuickHands_crafting;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> crafting;
                case 2 -> finishing;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean ready() {
        var policy = BloodGate.QuickHands_ready;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.active(this);
                case 2 -> bPlayer.canBend(this);
                case 3 -> CastChecks.active(this);
                case 4 -> survival();
                case 5 -> slot == player.getInventory().getHeldItemSlot();
                case 6 -> CastChecks.bound(this, slot + 1);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void catchOne() {
        double range = Math.clamp(Wilds.number(this, "range", BloodTuning.Wilds_QuickHands_Range), BloodTuning.Rule_QuickHands_Bounds_range_Min, BloodTuning.Rule_QuickHands_Bounds_range_Max);
        Location eye = GeneralMethods.getBendingEye(player);
        var candidates = eye.getWorld().getNearbyEntities(eye, range, range, range).stream()
                .filter(object -> object instanceof Arrow || object instanceof SpectralArrow || object instanceof Snowball)
                .toList();
        int n = candidates.size();
        if (n == 0) return;
        double[] distance = new double[n];
        if (n > 1) for (int i = 0; i < n; i++) distance[i] = candidates.get(i).getLocation().distanceSquared(eye);
        int[] order = new int[n];
        if (!BloodRules.stance_candidates(distance, order, new int[n])) return;
        var inventory = player.getInventory();
        for (int index : order) {
            Entity object = candidates.get(index);
            ItemStack item = catchable(object, range);
            if (item == null) continue;
            Plan plan = new Plan(inventory);
            if (!plan.insert(item)) continue;
            start(false);
            if (!CastChecks.active(this)) return;
            try {
                var gate492 = BloodGate.QuickHands_catchOne_gate1.observe(ready());
                if (gate492.probe == 2) gate492 = gate492.observe(item.equals(catchable(object, range)));
                if (gate492.probe == 3) gate492 = gate492.observe(CastChecks.active(this));
                if (gate492.accept()) return;
                commit(plan, inventory, object);
            } finally {
                remove();
            }
            return;
        }
    }

    private ItemStack catchable(Entity object, double range) {
        boolean missile = PhysicalObjects.missile(object);
        var decision325 = BloodGate.QuickHands_catchable_decision1.observe(missile);
        if (decision325.probe == 2) decision325 = decision325.observe(object.isOnGround());
        boolean grounded = decision325.accept();
        var decision326 = BloodGate.QuickHands_catchable_decision2.observe(missile);
        if (decision326.probe == 2) decision326 = decision326.observe(grounded);
        if (decision326.probe == 3) decision326 = decision326.observe(object.getWorld() == player.getWorld());
        boolean same = decision326.accept();
        if (!BloodRules.stance_missile(missile, grounded, same, same ? object.getVelocity().lengthSquared() : 0)) return null;
        Location eye = GeneralMethods.getBendingEye(player);
        Location at = object.getLocation();
        var delta = at.toVector().subtract(eye.toVector());
        var facing = eye.getDirection();
        double[] ray = new double[3];
        double distance = BloodRules.fists_catch(delta.getX(), delta.getY(), delta.getZ(),
                facing.getX(), facing.getY(), facing.getZ(), range, ray);
        if (distance == 0) return null;
        var direction = new org.bukkit.util.Vector(ray[0], ray[1], ray[2]);
        var gate493 = BloodGate.QuickHands_catchable_gate1.observe(SourceExit.clear(this, eye, at, .02));
        if (gate493.probe == 2) gate493 = gate493.observe(BlockSource.clearAim(eye, direction, distance, null));
        if (gate493.probe == 3) gate493 = gate493.observe(PhysicalObjects.missile(object));
        if (gate493.probe == 4) gate493 = gate493.observe(at.equals(object.getLocation()));
        if (gate493.accept()) return null;
        ItemStack item;
        if (object instanceof AbstractArrow arrow && (arrow instanceof Arrow || arrow instanceof SpectralArrow)) {
            var gate494 = BloodGate.QuickHands_catchable_gate2.observe(arrow.getPickupStatus() != AbstractArrow.PickupStatus.ALLOWED);
            if (gate494.probe == 2) gate494 = gate494.observe(arrow.isInBlock());
            if (gate494.accept()) return null;
            item = arrow.getItem();
            var gate495 = BloodGate.QuickHands_catchable_gate3.observe(item.getType() != Material.ARROW);
            if (gate495.probe == 2) gate495 = gate495.observe(item.getType() != Material.TIPPED_ARROW);
            if (gate495.probe == 3) gate495 = gate495.observe(item.getType() != Material.SPECTRAL_ARROW);
            if (gate495.accept()) return null;
        } else if (object instanceof Snowball snowball) {
            item = snowball.getItem();
            if (item.getType() != Material.SNOWBALL) return null;
        } else return null;
        var gate496 = BloodGate.QuickHands_catchable_gate4.observe(item.getAmount() < 1);
        if (gate496.probe == 2) gate496 = gate496.observe(TempArmor.isBorrowed(item));
        if (gate496.accept()) return null;
        ItemStack caught = item.clone();
        caught.setAmount(1);
        return caught;
    }

    @Override public void progress() {
        var gate497 = BloodGate.QuickHands_progress_gate1.observe(crafting);
        if (gate497.probe == 2) gate497 = gate497.observe(finishing);
        if (gate497.probe == 3) gate497 = gate497.observe(isRemoved());
        if (gate497.accept()) return;
        boolean valid = ready();
        int phase = BloodRules.fists_crafting(valid, valid && player.isSneaking(), getRunningTicks(), craftTicks);
        if (phase < 0) remove();
        if (phase <= 0) return;
        finishing = true;
        try {
            var inventory = player.getInventory();
            Plan plan = Plan.craft(inventory);
            if (plan != null) commit(plan, inventory, null);
        } finally {
            remove();
        }
    }

    private void commit(Plan plan, PlayerInventory inventory, Entity missile) {
        boolean matches = plan.matches(inventory);
        long actions = BloodRules.stance_commit(missile == null, matches,
                matches && missile != null && PhysicalObjects.missile(missile));
        boolean claimed = false;
        Location hit = null;
        try {
            while (actions != 0) {
                switch ((int) (actions & 15)) {
                    case BloodRules.STANCE_OP_CLAIM -> {
                        PhysicalObjects.manage(missile);
                        claimed = true;
                    }
                    case BloodRules.STANCE_OP_SPEND -> { if (!Stamina.spend(this, false)) return; }
                    case BloodRules.STANCE_OP_STORE -> {
                        if (missile != null) hit = missile.getLocation();
                        plan.apply(inventory);
                    }
                    case BloodRules.STANCE_OP_RETIRE -> missile.remove();
                    case BloodRules.STANCE_OP_FINISH -> {
                        if (missile != null) finish(hit, 1.5f);
                        else finish(player.getEyeLocation(), 1.2f);
                    }
                }
                actions >>>= 4;
            }
        } finally {
            if (claimed) PhysicalObjects.release(missile);
        }
    }

    private void finish(Location at, float pitch) {
        ChatUtil.castStarted(this);
        at.getWorld().playSound(at, Sound.ENTITY_ITEM_PICKUP, .6f, pitch);
        at.getWorld().spawnParticle(Particle.CRIT, at, 4, .08, .08, .08, .025);
        bPlayer.addCooldown(this);
    }

    /** All capacity checks run on copies. No partial recipe, overflow drops, or changed unrelated slots. */
    private static final class Plan {
        private final int held;
        private final ItemStack[] before, after;
        private final ItemStack offhand;
        private final int[] quantities;
        private boolean useOffhand;

        Plan(PlayerInventory inventory) {
            held = inventory.getHeldItemSlot();
            before = inventory.getStorageContents();
            for (int i = 0; i < before.length; i++) if (before[i] != null) before[i] = before[i].clone();
            after = before.clone();
            quantities = new int[after.length];
            offhand = inventory.getItemInOffHand().clone();
        }

        static Plan craft(PlayerInventory inventory) {
            Plan plan = new Plan(inventory);
            ItemStack arrows = new ItemStack(Material.ARROW, 4);
            int[] capacity = plan.capacity(arrows);
            int[] stock = new int[plan.before.length];
            for (int i = 0; i < stock.length; i++) {
                ItemStack stack = plan.before[i];
                var effectGate77 = BloodGate.QuickHands_craft_effect1.observe(i == plan.held);
                if (effectGate77.probe == 2) effectGate77 = effectGate77.observe(plain(stack, Material.STICK));
                if (effectGate77.accept()) stock[i] = -stack.getAmount();
                else if (plain(stack, Material.FLINT)) stock[i] = stack.getAmount();
            }
            int flint = BloodRules.stance_storage(true, plan.held, plain(plan.offhand, Material.FLINT), stock,
                    arrows.getAmount(), arrows.getMaxStackSize(), plan.quantities, capacity);
            if (flint < -1) return null;
            if (flint == -1) plan.useOffhand = true;
            else plan.after[flint] = takeOne(plan.before[flint]);
            plan.after[plan.held] = takeOne(plan.before[plan.held]);
            plan.place(arrows, capacity);
            return plan;
        }

        private static boolean plain(ItemStack stack, Material type) {
            var policy = BloodGate.QuickHands_plain;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> stack != null;
                    case 2 -> stack.getType() == type;
                    case 3 -> stack.hasItemMeta();
                    case 4 -> stack.getAmount() > 0;
                    case 5 -> stack.getAmount() <= stack.getMaxStackSize();
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        private static ItemStack takeOne(ItemStack stack) {
            if (stack.getAmount() == 1) return null;
            ItemStack remaining = stack.clone();
            remaining.setAmount(stack.getAmount() - 1);
            return remaining;
        }

        private int[] capacity(ItemStack item) {
            int[] slots = new int[after.length];
            for (int i = 0; i < after.length; i++) {
                ItemStack stack = after[i];
                var effectGate78 = BloodGate.QuickHands_capacity_effect1.observe(stack == null);
                if (effectGate78.probe == 2) effectGate78 = effectGate78.observe(stack.getType().isAir());
                if (effectGate78.accept()) slots[i] = -1;
                else if (stack.isSimilar(item)) {
                    slots[i] = stack.getMaxStackSize();
                    quantities[i] = stack.getAmount();
                }
            }
            return slots;
        }

        boolean insert(ItemStack item) {
            int[] slots = capacity(item);
            if (BloodRules.stance_storage(false, held, false, new int[0],
                    item.getAmount(), item.getMaxStackSize(), quantities, slots) < 0) return false;
            place(item, slots);
            return true;
        }

        private void place(ItemStack item, int[] slots) {
            for (int i = 0; i < slots.length; i++) {
                if (slots[i] <= 0) continue;
                ItemStack stack = after[i];
                var decision327 = BloodGate.QuickHands_place_decision1.observe(stack == null);
                if (decision327.probe == 2) decision327 = decision327.observe(stack.getType().isAir());
                boolean vacant = decision327.accept();
                after[i] = (vacant ? item : stack).clone();
                after[i].setAmount(slots[i]);
            }
        }

        boolean matches(PlayerInventory inventory) {
            var policy = BloodGate.QuickHands_matches;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> inventory.getHeldItemSlot() == held;
                    case 2 -> offhand.equals(inventory.getItemInOffHand());
                    case 3 -> Arrays.equals(before, inventory.getStorageContents());
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        void apply(PlayerInventory inventory) {
            for (int i = 0; i < after.length; i++)
                if (before[i] != after[i]) inventory.setItem(i, after[i]);
            if (useOffhand) inventory.setItemInOffHand(takeOne(offhand));
        }
    }

    @Override public String getName() { return "QuickHands"; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.QuickHands.isCollidable; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.QuickHands.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.QuickHands.isSneakAbility; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.QuickHands.consumesSustainedStamina; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.QuickHands.getCooldown); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
}
