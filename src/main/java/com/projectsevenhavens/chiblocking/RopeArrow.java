package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private double reachSquared, launchTolerance, routeHeight, blockedLimit;
    private long cooldown;
    private boolean closing;

    public static boolean punch(Player player) {
        RopeArrow current = getAbility(player, RopeArrow.class);
        if (current == null) return new RopeArrow(player).paid != null;
        // A melee contact and its arm animation can report the same click in either order.
        if (BloodRules.gates_rope_cancel(current.getRunningTicks())) current.remove();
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
        long recovery = getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_RopeArrow_Cooldown);
        int ttl = CastChecks.ticks(CONFIG + "Duration", BloodTuning.Limit_RopeArrow_Duration_Millis, BloodTuning.Limit_RopeArrow_Duration_Cap);
        range = CastChecks.number(CONFIG + "PullRange", BloodTuning.Limit_RopeArrow_PullRange_Initial, BloodTuning.Limit_RopeArrow_PullRange_Min, BloodTuning.Limit_RopeArrow_PullRange_Max);
        speed = CastChecks.number(CONFIG + "PullSpeed", BloodTuning.Limit_RopeArrow_PullSpeed_Initial, BloodTuning.Limit_RopeArrow_PullSpeed_Min, BloodTuning.Limit_RopeArrow_PullSpeed_Max);
        double launchSpeed = CastChecks.number(CONFIG + "LaunchSpeed", BloodTuning.Limit_RopeArrow_LaunchSpeed_Initial, BloodTuning.Limit_RopeArrow_LaunchSpeed_Min, BloodTuning.Limit_RopeArrow_LaunchSpeed_Max);
        double[] launch = new double[8];
        Vector facing = last.getDirection();
        cooldown = BloodRules.finaltraumas_grapple(recovery, ttl, launchSpeed, facing.getX(), facing.getY(), facing.getZ(), range, launch);
        reachSquared = launch[4];
        launchTolerance = launch[5];
        routeHeight = launch[6];
        blockedLimit = launch[7];
        lifetime = (int) launch[3];
        start(false);
        if (!CastChecks.active(this)) return;
        var gate500 = BloodGate.RopeArrow_launch_gate1.observe(sameLaunch());
        if (gate500.probe == 2) gate500 = gate500.observe(ammo.matches(inventory));
        if (gate500.accept()) { remove(); return; }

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
            head.setVelocity(new Vector(launch[0], launch[1], launch[2]));
        });
        if (isRemoved()) { shot.remove(); return; }
        arrow = shot;
        long payment = BloodRules.dagger_payment(true, false, 0);
        for (; payment != 0; payment >>>= 4) {
            boolean acceptedGate = switch ((int) (payment & 15)) {
                case BloodRules.DAGGER_OP_REGION -> CastChecks.permitted(this, last);
                case BloodRules.DAGGER_OP_BEND -> bPlayer.canBend(this);
                case BloodRules.DAGGER_OP_SAME -> sameLaunch();
                case BloodRules.DAGGER_OP_VISIBLE -> validArrow();
                case BloodRules.DAGGER_OP_BODY -> !(last.distanceSquared(arrow.getLocation()) > launchTolerance);
                case BloodRules.DAGGER_OP_AMMO -> ammo.matches(inventory);
                case BloodRules.DAGGER_OP_STAMINA -> Stamina.spend(this, false);
                case BloodRules.DAGGER_OP_DEBIT -> { paid = ammo.take(inventory); yield true; }
                default -> false;
            };
            if (!acceptedGate) { remove(); return; }
        }
        PhysicalObjects.manage(arrow);
        ChatUtil.castStarted(this);
        last.getWorld().playSound(last, Sound.ENTITY_ARROW_SHOOT, .7f, 1);
    }

    private boolean sameLaunch() {
        var policy = BloodGate.RopeArrow_sameLaunch;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.active(this);
                case 2 -> player.getWorld() == last.getWorld();
                case 3 -> player.isInsideVehicle();
                case 4 -> player.getInventory().getHeldItemSlot() == slot;
                case 5 -> CastChecks.bound(this, slot + 1);
                case 6 -> player.getEyeLocation().distanceSquared(last) < launchTolerance;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean validArrow() {
        var policy = BloodGate.RopeArrow_validArrow;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> arrow != null;
                case 2 -> arrow.isValid();
                case 3 -> arrow.isDead();
                case 4 -> arrow.getWorld() == last.getWorld();
                case 5 -> arrow.getShooter() == player;
                case 6 -> arrow.getScoreboardTags().contains(HEAD);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private record Ammo(int index, ItemStack stack) {
        static Ammo find(PlayerInventory inventory) {
            DaggerAmmo choice = DaggerAmmo.find(inventory);
            return choice == null ? null : new Ammo(choice.index(), choice.stack());
        }

        static boolean usable(ItemStack item) {
            var liveBranch122 = BloodGate.RopeArrow_usable_branch1.observe(item == null);
            if (liveBranch122.probe == 2) liveBranch122 = liveBranch122.observe(item.getAmount() < 1);
            if (liveBranch122.accept()) return false;
            int[] candidate = { item.getAmount(), item.getMaxStackSize() };
            if (BloodRules.tools_ammo(candidate, -1) != -1) return false;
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
            int[] amounts = new int[2];
            int destination = BloodRules.jabcast_debit(index, stack.getAmount(), amounts);
            remaining.setAmount(amounts[0]);
            switch (destination) {
                case BloodRules.JABCAST_OP_OFFHAND -> inventory.setItemInOffHand(remaining);
                case BloodRules.JABCAST_OP_EMPTY -> inventory.setItem(index, null);
                case BloodRules.JABCAST_OP_STORAGE -> inventory.setItem(index, remaining);
                default -> throw new IllegalStateException("Unknown rope arrow slot");
            }
            stack.setAmount(amounts[1]);
            return stack;
        }
    }

    private boolean attach(Block hit) {
        var gate501 = BloodGate.RopeArrow_attach_gate1.observe(CastChecks.permitted(this, hit.getLocation()));
        if (gate501.probe == 2) gate501 = gate501.observe(hit.getType().isSolid());
        if (gate501.accept()) return false;
        anchor = hit;
        anchorData = hit.getBlockData();
        return true;
    }

    @Override public void progress() {
        var gate502 = BloodGate.RopeArrow_progress_gate1.observe(paid == null);
        if (gate502.probe == 2) gate502 = gate502.observe(CastChecks.maintain(this, true));
        if (gate502.probe == 3) gate502 = gate502.observe(validArrow());
        if (gate502.accept()) {
            remove();
            return;
        }
        Location head = arrow.getLocation();
        double[] path = new double[3];
        var decision328 = BloodGate.RopeArrow_progress_decision1.observe(BloodRules.knife_tether(player.getInventory().getHeldItemSlot(), slot, player.isInsideVehicle(), getRunningTicks(), lifetime, head.getX(), head.getY(), head.getZ(), last.getX(), last.getY(), last.getZ(), path));
        if (decision328.probe == 2) decision328 = decision328.observe(AirMovementRoute.permitted(this, last, new Vector(path[0], path[1], path[2])));
        if (decision328.accept()) { remove(); return; }
        long plan = BloodRules.dagger_grapple(anchor != null, arrow.isInBlock());
        if (plan == 0) { remove(); return; }
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.DAGGER_OP_ATTACH -> {
                    Block hit = arrow.getAttachedBlock();
                    var gate503 = BloodGate.RopeArrow_progress_gate2.observe(hit == null);
                    if (gate503.probe == 2) gate503 = gate503.observe(attach(hit));
                    if (gate503.accept()) { remove(); return; }
                }
                case BloodRules.DAGGER_OP_ANCHOR -> {
                    var gate504 = BloodGate.RopeArrow_progress_gate3.observe(CastChecks.permitted(this, anchor.getLocation()));
                    if (gate504.probe == 2) gate504 = gate504.observe(anchorData.equals(anchor.getBlockData()));
                    if (gate504.accept()) {
                        remove();
                        return;
                    }
                }
                case BloodRules.DAGGER_OP_VERIFY -> { if (!validArrow()) { remove(); return; } }
                case BloodRules.DAGGER_OP_COMMIT -> {
                    last = head;
                    var gate505 = BloodGate.RopeArrow_progress_gate4.observe(player.isSneaking());
                    if (gate505.probe == 2) gate505 = gate505.observe(player.getEyeLocation().distanceSquared(head) > reachSquared);
                    if (gate505.accept()) {
                        ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.WARNING, "Too far to pull"), player);
                        remove();
                        return;
                    }
                }
                case BloodRules.DAGGER_OP_DRAW -> drawLine(head);
                case BloodRules.DAGGER_OP_REEL -> { var liveBranch123 = BloodGate.RopeArrow_progress_branch1.observe(isRemoved());
                if (liveBranch123.probe == 2) liveBranch123 = liveBranch123.observe(player.isSneaking());
                if (liveBranch123.accept()) pull(head); }
                default -> { return; }
            }
        }
    }

    private void drawLine(Location head) {
        Location body = DisplayOrigin.body(player);
        var gate506 = BloodGate.RopeArrow_drawLine_gate1.observe(line.rope(body, head, getRunningTicks()));
        if (gate506.probe == 2) gate506 = gate506.observe(isRemoved());
        if (gate506.accept()) {
            Vector delta = head.toVector().subtract(body.toVector());
            double[] rope = new double[69];
            int samples = BloodRules.knife_line(true, delta.getX(), delta.getY(), delta.getZ(), rope);
            for (int i = 0; i < samples * 3; i += 3) body.getWorld().spawnParticle(Particle.BLOCK,
                    body.clone().add(rope[i], rope[i+1], rope[i+2]), 1, 0, 0, 0, 0, Material.BROWN_WOOL.createBlockData());
        }
    }

    private void pull(Location head) {
        double[] pull = new double[4];
        Location at = player.getLocation();
        long checks = BloodRules.finaltraumas_reel(head.getX(), head.getY(), head.getZ(),
                at.getX(), at.getY(), at.getZ(), speed, pull);
        if (checks == 0) return;
        Vector motion = new Vector(pull[0], pull[1], pull[2]);
        var gate507 = BloodGate.RopeArrow_pull_gate1.observe(AirMovementRoute.permitted(this, player.getLocation().add(0, routeHeight, 0), motion));
        if (gate507.probe == 2) gate507 = gate507.observe(AirMovementRoute.permitted(this, player.getEyeLocation(), motion));
        if (gate507.accept()) {
            remove();
            return;
        }
        // A solid obstruction pauses the reel. Never phase through a corner or redirect another entity.
        boolean clear = CastChecks.canMove(this, player, motion);
        if (!clear) motion.zero();
        Location before = player.getLocation();
        double maximum = clear ? pull[3] : blockedLimit;
        GeneralMethods.tryDirectMotion(this, player, motion, (target, applied) -> {
            for (long plan = checks; plan != 0; plan >>>= 4) {
                boolean proceed = switch ((int) (plan & 15)) {
                    case BloodRules.FINALTRAUMAS_OP_SPEED -> target == player && applied.lengthSquared() <= maximum;
                    case BloodRules.FINALTRAUMAS_OP_OWNER -> CastChecks.active(this);
                    case BloodRules.FINALTRAUMAS_OP_ARROW -> validArrow();
                    case BloodRules.FINALTRAUMAS_OP_SNEAK -> player.isSneaking();
                    case BloodRules.FINALTRAUMAS_OP_ORIGIN -> player.getWorld() == before.getWorld()
                            && before.distanceSquared(player.getLocation()) < launchTolerance;
                    case BloodRules.FINALTRAUMAS_OP_CLEAR -> CastChecks.canMove(this, player, applied);
                    default -> false;
                };
                if (!proceed) return false;
            }
            return true;
        });
    }

    @Override public void remove() {
        var gate508 = BloodGate.RopeArrow_remove_gate1.observe(isRemoved());
        if (gate508.probe == 2) gate508 = gate508.observe(closing);
        if (gate508.accept()) return;
        closing = true;
        try {
            line.close();
            if (arrow != null) {
                PhysicalObjects.release(arrow);
                boolean valid = paid != null && arrow.isValid();
                int action = BloodRules.dagger_release(paid != null, valid, valid && arrow.isDead());
                if (action == 1) arrow.remove();
                else if (action == 2) {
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
            var effectGate80 = BloodGate.RopeArrow_remove_effect1.observe(paid != null);
            if (effectGate80.probe == 2) effectGate80 = effectGate80.observe(BendingPlayer.getBendingPlayer(player) == bPlayer);
            if (effectGate80.accept()) bPlayer.addCooldown(this);
        } finally { super.remove(); }
    }

    /** Keep even a detached, still-flying head harmless. Unrelated arrows keep their normal behavior. */
    public static final class Hits implements Listener {
        private static boolean ours(Entity entity) {
            var policy = BloodGate.RopeArrow_ours;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> entity instanceof Arrow;
                    case 2 -> entity.getScoreboardTags().contains(HEAD);
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void hit(ProjectileHitEvent event) {
            if (!ours(event.getEntity())) return;
            Arrow head = (Arrow) event.getEntity();
            RopeArrow cast = null;
            boolean allowed = false;
            for (long plan = BloodRules.jabcast_hit(event.getHitEntity() != null); plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.JABCAST_OP_CANCEL -> event.setCancelled(true);
                    case BloodRules.JABCAST_OP_OWNER -> {
                        if (!(head.getShooter() instanceof Player owner)) return;
                        cast = getAbility(owner, RopeArrow.class);
                        var gate509 = BloodGate.RopeArrow_hit_gate1.observe(cast == null);
                        if (gate509.probe == 2) gate509 = gate509.observe(cast.arrow != head);
                        if (gate509.accept()) return;
                    }
                    case BloodRules.JABCAST_OP_ALLOWED -> allowed = !event.isCancelled();
                    case BloodRules.JABCAST_OP_BLOCK -> allowed = allowed && event.getHitBlock() != null;
                    case BloodRules.JABCAST_OP_ATTACH -> { var liveBranch124 = BloodGate.RopeArrow_hit_branch1.observe(allowed);
                    if (liveBranch124.probe == 2) liveBranch124 = liveBranch124.observe(cast.attach(event.getHitBlock()));
                    if (liveBranch124.accept()) return; }
                    case BloodRules.JABCAST_OP_REMOVE -> cast.remove();
                    default -> { return; }
                }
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
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.RopeArrow.isCollidable; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.RopeArrow.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.RopeArrow.isSneakAbility; }
    @Override public boolean consumesSustainedStamina() { return BloodGate.RopeArrow_consumesSustainedStamina.observe(paid != null).accept(); }
}
