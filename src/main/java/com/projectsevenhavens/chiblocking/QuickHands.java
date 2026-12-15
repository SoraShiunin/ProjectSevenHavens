package com.projectsevenhavens.chiblocking;

import java.util.Arrays;
import java.util.Comparator;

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
                craftTicks = Math.clamp(Wilds.ticks(this, "craft-time", 10), 1, 1200);
                start(false);
            } else {
                catchOne();
            }
        });
    }

    private boolean survival() {
        return player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE;
    }

    boolean crafting() { return crafting && !finishing; }

    private boolean ready() {
        return CastChecks.active(this) && bPlayer.canBend(this) && CastChecks.active(this)
                && survival() && slot == player.getInventory().getHeldItemSlot() && CastChecks.bound(this, slot + 1);
    }

    private void catchOne() {
        double range = Math.clamp(Wilds.number(this, "range", 3), .5, 8);
        Location eye = GeneralMethods.getBendingEye(player);
        var candidates = eye.getWorld().getNearbyEntities(eye, range, range, range).stream()
                .filter(object -> object instanceof Arrow || object instanceof SpectralArrow || object instanceof Snowball)
                .sorted(Comparator.comparingDouble(object -> object.getLocation().distanceSquared(eye))).toList();
        var inventory = player.getInventory();
        for (Entity object : candidates) {
            ItemStack item = catchable(object, range);
            if (item == null) continue;
            Plan plan = new Plan(inventory);
            if (!plan.insert(item)) continue;
            start(false);
            if (!CastChecks.active(this)) return;
            try {
                if (!ready() || !item.equals(catchable(object, range)) || !CastChecks.active(this)
                        || !plan.matches(inventory) || !PhysicalObjects.missile(object)) return;
                // During removal callbacks, no second catcher may claim this same entity.
                PhysicalObjects.manage(object);
                try {
                    if (!Stamina.spend(this, false)) return;
                    Location hit = object.getLocation();
                    plan.apply(inventory);
                    object.remove();
                    finish(hit, 1.5f);
                } finally {
                    PhysicalObjects.release(object);
                }
            } finally {
                remove();
            }
            return;
        }
    }

    private ItemStack catchable(Entity object, double range) {
        if (!PhysicalObjects.missile(object) || object.isOnGround() || object.getWorld() != player.getWorld()
                || !(object.getVelocity().lengthSquared() > .0001)) return null;
        Location eye = GeneralMethods.getBendingEye(player);
        Location at = object.getLocation();
        var direction = at.toVector().subtract(eye.toVector());
        double distance = direction.length();
        if (!(distance > .0001 && distance <= range) || eye.getDirection().dot(direction.normalize()) <= .25
                || !SourceExit.clear(this, eye, at, .02) || !BlockSource.clearAim(eye, direction, distance, null)
                || !PhysicalObjects.missile(object) || !at.equals(object.getLocation())) return null;
        ItemStack item;
        if (object instanceof AbstractArrow arrow && (arrow instanceof Arrow || arrow instanceof SpectralArrow)) {
            if (arrow.getPickupStatus() != AbstractArrow.PickupStatus.ALLOWED || arrow.isInBlock()) return null;
            item = arrow.getItem();
            if (item.getType() != Material.ARROW && item.getType() != Material.TIPPED_ARROW
                    && item.getType() != Material.SPECTRAL_ARROW) return null;
        } else if (object instanceof Snowball snowball) {
            item = snowball.getItem();
            if (item.getType() != Material.SNOWBALL) return null;
        } else return null;
        if (item.getAmount() < 1 || TempArmor.isBorrowed(item)) return null;
        ItemStack caught = item.clone();
        caught.setAmount(1);
        return caught;
    }

    @Override public void progress() {
        if (!crafting || finishing || isRemoved()) return;
        if (!ready() || !player.isSneaking()) {
            remove();
            return;
        }
        if (getRunningTicks() < craftTicks) return;
        finishing = true;
        try {
            var inventory = player.getInventory();
            Plan plan = Plan.craft(inventory);
            if (plan == null || !plan.matches(inventory) || !Stamina.spend(this, false)) return;
            plan.apply(inventory);
            finish(player.getEyeLocation(), 1.2f);
        } finally {
            remove();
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
        private boolean useOffhand;

        Plan(PlayerInventory inventory) {
            held = inventory.getHeldItemSlot();
            before = inventory.getStorageContents();
            for (int i = 0; i < before.length; i++) if (before[i] != null) before[i] = before[i].clone();
            after = before.clone();
            offhand = inventory.getItemInOffHand().clone();
        }

        static Plan craft(PlayerInventory inventory) {
            Plan plan = new Plan(inventory);
            if (!plain(plan.before[plan.held], Material.STICK)) return null;
            int flint = 0;
            while (flint < plan.before.length && !plain(plan.before[flint], Material.FLINT)) flint++;
            if (flint == plan.before.length) {
                if (!plain(plan.offhand, Material.FLINT)) return null;
                plan.useOffhand = true;
            } else plan.after[flint] = takeOne(plan.before[flint]);
            plan.after[plan.held] = takeOne(plan.before[plan.held]);
            return plan.insert(new ItemStack(Material.ARROW, 4)) ? plan : null;
        }

        private static boolean plain(ItemStack stack, Material type) {
            return stack != null && stack.getType() == type && !stack.hasItemMeta()
                    && stack.getAmount() > 0 && stack.getAmount() <= stack.getMaxStackSize();
        }

        private static ItemStack takeOne(ItemStack stack) {
            if (stack.getAmount() == 1) return null;
            ItemStack remaining = stack.clone();
            remaining.setAmount(stack.getAmount() - 1);
            return remaining;
        }

        boolean insert(ItemStack item) {
            int amount = item.getAmount();
            for (int i = 0; i < after.length && amount > 0; i++) {
                ItemStack existing = after[i];
                if (existing == null || !existing.isSimilar(item)) continue;
                int added = Math.min(amount, existing.getMaxStackSize() - existing.getAmount());
                if (added <= 0) continue;
                after[i] = existing.clone();
                after[i].setAmount(existing.getAmount() + added);
                amount -= added;
            }
            for (int i = 0; i < after.length && amount > 0; i++) {
                if (after[i] != null && !after[i].getType().isAir()) continue;
                after[i] = item.clone();
                after[i].setAmount(Math.min(amount, item.getMaxStackSize()));
                amount -= after[i].getAmount();
            }
            return amount == 0;
        }

        boolean matches(PlayerInventory inventory) {
            return inventory.getHeldItemSlot() == held && offhand.equals(inventory.getItemInOffHand())
                    && Arrays.equals(before, inventory.getStorageContents());
        }

        void apply(PlayerInventory inventory) {
            for (int i = 0; i < after.length; i++)
                if (before[i] != after[i]) inventory.setItem(i, after[i]);
            if (useOffhand) inventory.setItemInOffHand(takeOne(offhand));
        }
    }

    @Override public String getName() { return "QuickHands"; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 500); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
}
