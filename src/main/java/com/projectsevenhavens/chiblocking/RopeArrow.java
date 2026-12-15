package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.UiColors;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TetherDisplay;

/** A paid, recoverable Chi grapple. The arrow flies under native gravity and never hooks a living target. */
public final class RopeArrow extends ChiAbility {
    private static final String CONFIG = "Abilities.Chi.RopeArrow.";
    private static final String HEAD = "psh_rope_head";
    private final TetherDisplay line = new TetherDisplay();
    private Arrow arrow;
    private ItemStack paid;
    private Location last;
    private Block anchor;
    private BlockData anchorData;
    private int slot, lifetime;
    private double range, speed;
    private long cooldown;
    private boolean closing;

    public static boolean punch(Player player) {
        RopeArrow current = getAbility(player, RopeArrow.class);
        if (current == null) return new RopeArrow(player).paid != null;
        // A melee contact and its arm animation can report the same click in either order.
        if (current.getRunningTicks() > 0) current.remove();
        return true;
    }

    public static void release(Player player) {
        RopeArrow current = getAbility(player, RopeArrow.class);
        if (current != null) current.remove();
    }

    public RopeArrow(Player player) {
        super(player);
        CastChecks.open(this, this::launch);
    }

    private void launch() {
        if (player.isInsideVehicle()) return;
        var inventory = player.getInventory();
        slot = inventory.getHeldItemSlot();
        Ammo ammo = Ammo.find(inventory);
        if (ammo == null) {
            ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.WARNING, "Carry an arrow to throw"), player);
            return;
        }
        last = GeneralMethods.getBendingEye(player);
        if (!CastChecks.permitted(this, last)) return;
        cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 1000));
        lifetime = Math.max(20, CastChecks.ticks(CONFIG + "Duration", 10000, 600));
        range = CastChecks.number(CONFIG + "PullRange", 20, 2, 64);
        speed = CastChecks.number(CONFIG + "PullSpeed", .65, .1, 1.2);
        double launchSpeed = CastChecks.number(CONFIG + "LaunchSpeed", 1.2, .2, 2);
        start(false);
        if (!CastChecks.active(this)) return;
        if (!sameLaunch() || !ammo.matches(inventory)) { remove(); return; }

        // Spawn an inert head first. Neither a vetoed launch nor a callback changing the slot can spend ammo.
        Arrow shot = last.getWorld().spawn(last, Arrow.class, head -> {
            head.addScoreboardTag(HEAD);
            head.setShooter(player);
            head.setGravity(true);
            head.setDamage(0);
            head.setCritical(false);
            head.setSilent(true);
            head.setInvulnerable(true);
            head.setPersistent(false);
            head.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            head.setVelocity(last.getDirection().multiply(launchSpeed));
        });
        if (isRemoved()) { shot.remove(); return; }
        arrow = shot;
        if (!CastChecks.permitted(this, last) || !bPlayer.canBend(this) || !sameLaunch()
                || !validArrow() || last.distanceSquared(arrow.getLocation()) > .0001
                || !ammo.matches(inventory) || !Stamina.spend(this, false)) {
            remove();
            return;
        }
        paid = ammo.take(inventory);
        PhysicalObjects.manage(arrow);
        ChatUtil.castStarted(this);
        last.getWorld().playSound(last, Sound.ENTITY_ARROW_SHOOT, .7f, 1);
    }

    private boolean sameLaunch() {
        return CastChecks.active(this) && player.getWorld() == last.getWorld() && !player.isInsideVehicle()
                && player.getInventory().getHeldItemSlot() == slot && CastChecks.bound(this, slot + 1)
                && player.getEyeLocation().distanceSquared(last) < .0001;
    }

    private boolean validArrow() {
        return arrow != null && arrow.isValid() && !arrow.isDead() && arrow.getWorld() == last.getWorld()
                && arrow.getShooter() == player && arrow.getScoreboardTags().contains(HEAD);
    }

    private record Ammo(int index, ItemStack stack) {
        static Ammo find(PlayerInventory inventory) {
            ItemStack hand = inventory.getItemInOffHand();
            if (usable(hand)) return new Ammo(-1, hand.clone());
            int held = inventory.getHeldItemSlot();
            var items = inventory.getStorageContents();
            if (usable(items[held])) return new Ammo(held, items[held].clone());
            for (int i = 0; i < items.length; i++) if (usable(items[i])) return new Ammo(i, items[i].clone());
            return null;
        }

        static boolean usable(ItemStack item) {
            if (item == null || item.getAmount() < 1 || item.getAmount() > item.getMaxStackSize()) return false;
            return switch (item.getType()) {
                case ARROW, SPECTRAL_ARROW, TIPPED_ARROW -> !TempArmor.isBorrowed(item);
                default -> false;
            };
        }

        boolean matches(PlayerInventory inventory) {
            return stack.equals(index == -1 ? inventory.getItemInOffHand() : inventory.getItem(index));
        }

        ItemStack take(PlayerInventory inventory) {
            ItemStack remaining = stack.clone();
            remaining.setAmount(stack.getAmount() - 1);
            if (index == -1) inventory.setItemInOffHand(remaining);
            else inventory.setItem(index, remaining.getAmount() == 0 ? null : remaining);
            stack.setAmount(1);
            return stack;
        }
    }

    private boolean attach(Block hit) {
        if (!CastChecks.permitted(this, hit.getLocation()) || !hit.getType().isSolid()) return false;
        anchor = hit;
        anchorData = hit.getBlockData();
        return true;
    }

    private boolean secure() {
        if (anchor == null) {
            if (!arrow.isInBlock()) return true;
            Block hit = arrow.getAttachedBlock();
            return hit != null && attach(hit);
        }
        return arrow.isInBlock() && CastChecks.permitted(this, anchor.getLocation())
                && anchorData.equals(anchor.getBlockData());
    }

    @Override public void progress() {
        if (paid == null || !CastChecks.maintain(this, true) || player.getInventory().getHeldItemSlot() != slot
                || player.isInsideVehicle() || getRunningTicks() > lifetime || !validArrow()) {
            remove();
            return;
        }
        Location head = arrow.getLocation();
        Vector travel = head.toVector().subtract(last.toVector());
        if (travel.lengthSquared() > 64 || !AirMovementRoute.permitted(this, last, travel)
                || !secure() || !validArrow()) { remove(); return; }
        last = head;
        if (player.isSneaking() && player.getEyeLocation().distanceSquared(head) > range * range) {
            ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.WARNING, "Too far to pull"), player);
            remove();
            return;
        }
        Location body = DisplayOrigin.body(player);
        if (!line.rope(body, head, getRunningTicks()) && !isRemoved()) {
            Vector delta = head.toVector().subtract(body.toVector());
            for (int i = 1; i < 24; i++) body.getWorld().spawnParticle(Particle.BLOCK,
                    body.clone().add(delta.clone().multiply(i / 24d)), 1, 0, 0, 0, 0, Material.BROWN_WOOL.createBlockData());
        }
        if (!isRemoved() && player.isSneaking()) pull(head.toVector().subtract(player.getLocation().add(0, 1, 0).toVector()));
    }

    private void pull(Vector delta) {
        double distance = delta.length();
        if (distance <= .85) return;
        Vector motion = delta.multiply(Math.min(speed, distance - .85) / distance);
        if (!AirMovementRoute.permitted(this, player.getLocation().add(0, .35, 0), motion)
                || !AirMovementRoute.permitted(this, player.getEyeLocation(), motion)) {
            remove();
            return;
        }
        // A solid obstruction pauses the reel. Never phase through a corner or redirect another entity.
        if (!CastChecks.canMove(this, player, motion)) motion.zero();
        Location before = player.getLocation();
        double maximum = motion.lengthSquared();
        GeneralMethods.tryDirectMotion(this, player, motion, (target, applied) ->
                target == player && applied.lengthSquared() <= maximum + 1e-8 && CastChecks.active(this)
                        && validArrow() && player.isSneaking() && player.getWorld() == before.getWorld()
                        && before.distanceSquared(player.getLocation()) < .0001 && CastChecks.canMove(this, player, applied));
    }

    @Override public void remove() {
        if (isRemoved() || closing) return;
        closing = true;
        try {
            line.close();
            if (arrow != null) {
                PhysicalObjects.release(arrow);
                if (paid == null) arrow.remove();
                else if (arrow.isValid() && !arrow.isDead()) {
                    // The original single item is returned by normal pickup, never by a second inventory grant.
                    arrow.setItem(paid);
                    arrow.setShooter(null);
                    arrow.setDamage(0);
                    arrow.setPickupStatus(AbstractArrow.PickupStatus.ALLOWED);
                    arrow.setInvulnerable(false);
                    arrow.setPersistent(true);
                    arrow.setGravity(true);
                }
            }
            if (paid != null && BendingPlayer.getBendingPlayer(player) == bPlayer) bPlayer.addCooldown(this);
        } finally { super.remove(); }
    }

    /** Keep even a detached, still-flying head harmless. Unrelated arrows keep their normal behavior. */
    public static final class Hits implements Listener {
        private static boolean ours(Entity entity) {
            return entity instanceof Arrow && entity.getScoreboardTags().contains(HEAD);
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void hit(ProjectileHitEvent event) {
            if (!ours(event.getEntity())) return;
            Arrow head = (Arrow) event.getEntity();
            if (event.getHitEntity() != null) event.setCancelled(true);
            if (!(head.getShooter() instanceof Player owner)) return;
            RopeArrow cast = getAbility(owner, RopeArrow.class);
            if (cast == null || cast.arrow != head) return;
            if (event.isCancelled() || event.getHitBlock() == null || !cast.attach(event.getHitBlock())) {
                event.setCancelled(true);
                cast.remove();
            }
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void damage(EntityDamageByEntityEvent event) {
            if (ours(event.getDamager())) event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void ignite(EntityCombustByEntityEvent event) {
            if (ours(event.getCombuster())) event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void drop(EntityDropItemEvent event) {
            if (ours(event.getEntity()) && event.getEntity() instanceof Arrow head
                    && head.getPickupStatus() == AbstractArrow.PickupStatus.DISALLOWED) event.setCancelled(true);
        }
    }

    @Override public String getName() { return "RopeArrow"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return last == null ? null : last.clone(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean consumesSustainedStamina() { return paid != null; }
}
