package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import com.projectsevenhavens.spirit.ability.spirit.SelfScale;
import com.projectsevenhavens.spirit.utilities.Methods;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** LightForm hotbar modes without changing saved binds. */
public final class LightForm extends LightAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final String PATH = "Abilities.Spirits.LightSpirit.LightForm.";
    private static final int FREE = -1, RETURN = -2, ABSENT = -3, SHOT = 5, EXIT = 6;
    private static final double FOLLOW_STEP = .65;
    private static final int[] COST = {2, 2, 1, 1, 2, 1};
    private static final String[] NAMES = {"Shower", "Armor", "Attack", "Hover", "Float", "Shoot", "Exit"};
    private static final Map<UUID, Long> HINDERED = new HashMap<>();
    private static final java.util.Set<UUID> OPENING = new java.util.HashSet<>();
    private final Cluster[] clusters = new Cluster[4];
    private final World world;
    private final int oldSlot;
    private final long cooldown;
    private final int returnTicks;
    private double floatStart;
    private boolean committed;
    private boolean closed;

    private static final class Cluster {
        BlockDisplay fragment;
        boolean hidden;
        Location point;
        Vector direction;
        double travel;
        int job = FREE;
        Cluster(Location point) { this.point = point; }
    }

    public LightForm(Player player) {
        super(player);
        world = player == null ? null : player.getWorld();
        oldSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
        cooldown = integer("Cooldown", 2000, 0, 60000);
        returnTicks = integer("ReturnTicks", 50, 1, 1200);
        if (bPlayer == null || !bPlayer.canCurrentlyBendWithWeapons() || !bPlayer.canBend(this) || hasAbility(player, LightForm.class)
                || hasAbility(player, SelfScale.class) || MultiAbilityManager.hasMultiAbilityBound(player)
                || !allowed(player.getLocation())) return;
        for (int i = 0; i < clusters.length; i++) {
            Cluster c = clusters[i] = new Cluster(orbit(i));
            // An unfinished cluster from a previous form has no display to fly back.
            if (bPlayer.isOnCooldown(key(i))) c.job = ABSENT;
        }
        UUID id = player.getUniqueId();
        if (!OPENING.add(id)) return;
        try {
            start();
        } finally {
            OPENING.remove(id);
        }
        if (!isStarted() || isRemoved()) return;
        if (player.getWorld() != world || !bPlayer.canBend(this) || !allowed(player.getLocation())
                || player.getInventory().getHeldItemSlot() != oldSlot || hasAbility(player, SelfScale.class)
                || MultiAbilityManager.hasMultiAbilityBound(player)) { remove(); return; }
        committed = true;
        if (!live()) { remove(); return; }
        player.getInventory().setHeldItemSlot(0);
        show();
    }

    private static String key(int i) { return "LightFormFragment" + i; }
    private int mode() { return player.getInventory().getHeldItemSlot(); }
    private boolean live() {
        return committed && !closed && player.isOnline() && !player.isDead() && player.getWorld() == world
                && !MultiAbilityManager.hasMultiAbilityBound(player) && getName().equalsIgnoreCase(bPlayer.getAbilities().get(oldSlot + 1))
                && bPlayer.canBendIgnoreBindsCooldowns(this)
                && allowed(player.getLocation());
    }
    private boolean allowed(Location at) {
        return at.getWorld() == world && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.getWorldBorder().isInside(at) && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                && !GeneralMethods.isRegionProtectedFromBuild(this, at);
    }
    public static boolean ownsModeInput(Player player) {
        var form = getAbility(player, LightForm.class);
        return form != null && form.committed && !form.closed;
    }
    public static String modeName(int slot) {
        return slot >= 0 && slot < NAMES.length ? NAMES[slot] : "";
    }
    public boolean modeToggled(int slot) {
        return committed && !closed && slot >= 0 && slot < SHOT && active(slot);
    }
    public static boolean modeSlot(Player player, int slot) {
        return ownsModeInput(player);
    }
    private Location orbit(int i) {
        double angle = (isStarted() ? getRunningTicks() : 0) * .06 + i * Math.PI / 2;
        return player.getLocation().add(Math.cos(angle) * 1.1, 1.2 + Math.sin(angle * .5) * .15, Math.sin(angle) * 1.1);
    }
    private boolean active(int mode) {
        for (var c : clusters) if (c.job == mode) return true;
        return false;
    }
    private void show() {
        if (closed) return;
        BendingBoardManager.updateModeSlots(player);
    }
    // Keep a per-slot recovery for leaving the form. In a live form only the
    // cluster's own return to its moving orbit decides when it can be spent.
    private void recover(int index) {
        bPlayer.addCooldown(key(index), returnTicks * 50L, false);
    }
    private void arrive(int index, Location target) {
        Cluster c = clusters[index];
        c.point = target;
        c.job = FREE;
        if (bPlayer.isOnCooldown(key(index))) bPlayer.removeCooldown(key(index));
    }
    private void release(int job) {
        for (int i = 0; i < clusters.length; i++) if (clusters[i].job == job) {
            Location target = orbit(i);
            if (clusters[i].point.distanceSquared(target) <= .15 * .15) arrive(i, target);
            else {
                clusters[i].job = RETURN;
                recover(i);
            }
        }
        if (job == 1) clearBuff(PotionEffectType.RESISTANCE);
        if (job == 3) clearBuff(PotionEffectType.SLOW_FALLING);
        if (!closed && job == 4 && allowed(player.getLocation()))
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 40, 0, true, false, false));
    }
    private void punch() {
        int mode = mode();
        if (!live() || mode < 0 || mode >= NAMES.length) return;
        if (mode == EXIT) { remove(); return; }
        if (mode != SHOT && active(mode)) { release(mode); show(); return; }
        int opposite = mode == 4 ? 3 : mode == 3 ? 4 : -999;
        var available = new ArrayList<Integer>();
        for (int i = 0; i < clusters.length; i++)
            if (clusters[i].job == FREE || clusters[i].job == opposite) available.add(i);
        if (available.size() < COST[mode]) return;
        for (int j = 0; j < COST[mode]; j++) {
            int i = available.get(j);
            Cluster c = clusters[i];
            c.job = mode;
            if (mode == SHOT) {
                c.point = GeneralMethods.getBendingEye(player);
                c.direction = c.point.getDirection().normalize();
                c.travel = 0;
                recover(i);
            }
        }
        if (opposite >= 0) release(opposite);
        if (mode == 4) floatStart = player.getLocation().getY();
        show();
    }

    private void selfBuff(PotionEffectType type, int amplifier) {
        if (!closed) SpiritBuffs.maintain(player, this, type, amplifier);
    }
    private void clearBuff(PotionEffectType type) {
        SpiritBuffs.release(player, this, type);
    }
    private Location center(LivingEntity e) { return e.getBoundingBox().getCenter().toLocation(world); }
    private boolean clear(Location a, Location b) {
        Vector d = b.toVector().subtract(a.toVector());
        return AirMovementRoute.clear(this, a, d, .05);
    }
    private boolean hostile(LivingEntity target) {
        return !closed && target != player && target.isValid() && target.getWorld() == world
                && !target.isDead() && !target.isInvulnerable() && player.canSee(target)
                && !(target instanceof org.bukkit.entity.ArmorStand) && !target.hasMetadata("BendingImmunity")
                && (!(target instanceof Player other) || other.getGameMode() != org.bukkit.GameMode.CREATIVE
                    && other.getGameMode() != org.bukkit.GameMode.SPECTATOR)
                && Methods.canTargetOpponent(player, target, this);
    }
    private void shower() {
        double r = decimal("ShowerRadius", 4, 0, 32);
        Location feet = player.getLocation();
        for (var entity : world.getNearbyEntities(feet, r, r, r)) {
            if (closed || !active(0)) return;
            if (!(entity instanceof LivingEntity living) || living == player || !LightRecipients.eligible(player, living)) continue;
            Location at = center(living);
            if (allowed(living.getLocation()) && allowed(at) && clear(player.getEyeLocation(), at) && !closed)
                living.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 40, 0));
        }
        if (live() && active(0)) player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 40, 0));
    }
    private void hinder(long now) {
        HINDERED.entrySet().removeIf(entry -> entry.getValue() <= now);
        double r = decimal("AttackRange", 8, 0, 32);
        Location eye = player.getEyeLocation();
        LivingEntity chosen = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var entity : world.getNearbyEntities(eye, r, r, r)) {
            if (!(entity instanceof LivingEntity target) || HINDERED.containsKey(target.getUniqueId()) || !hostile(target)) continue;
            Location at = center(target);
            double distance = at.distanceSquared(eye);
            if (distance >= nearest || !allowed(at) || !clear(eye, at) || AirShield.blocksAttack(this, eye, at)) continue;
            nearest = distance;
            chosen = target;
        }
        if (chosen != null && !closed && hostile(chosen)) {
            HINDERED.put(chosen.getUniqueId(), now + integer("AttackRecoveryTicks", 100, 1, 1200));
            chosen.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 0));
            if (!closed && hostile(chosen)) chosen.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 60, 0));
        }
    }
    private static boolean harmsUndead(LivingEntity target) {
        return switch (target.getType().name()) {
            case "ZOMBIE","ZOMBIE_VILLAGER","HUSK","DROWNED","SKELETON","STRAY","BOGGED","WITHER_SKELETON",
                    "WITHER","ZOMBIFIED_PIGLIN","PHANTOM","ZOMBIE_HORSE","SKELETON_HORSE" -> true;
            default -> false;
        };
    }
    private void advanceShot(Cluster c) {
        double range = decimal("ShotRange", 16, .25, 64);
        double step = Math.min(range - c.travel, decimal("ShotSpeed", .55, .1, 2));
        if (step <= 0) { c.job = RETURN; return; }
        Location end = c.point.clone().add(c.direction.clone().multiply(step));
        if (!allowed(c.point) || !allowed(end) || !AirMovementRoute.clear(this, c.point, c.direction.clone().multiply(step), .1)
                || AirShield.blocksAttack(this, c.point, end) || closed) { c.job = RETURN; return; }
        var ray = world.rayTrace(c.point, c.direction, step, FluidCollisionMode.NEVER, true, .2,
                e -> e != player && e instanceof LivingEntity living && LightRecipients.eligible(player, living));
        if (ray != null) {
            c.point = ray.getHitPosition().toLocation(world);
            if (ray.getHitEntity() instanceof LivingEntity target && allowed(c.point) && allowed(target.getLocation()) && allowed(center(target))
                    && (!harmsUndead(target) || hostile(target))) {
                if (harmsUndead(target)) com.projectsevenhavens.util.DamageHandler.damageEntity(target, 6, this);
                else {
                    var max = target.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                    if (max != null && target.getHealth() < max.getValue()) {
                        var event = new org.bukkit.event.entity.EntityRegainHealthEvent(target, 4,
                                org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.MAGIC);
                        org.bukkit.Bukkit.getPluginManager().callEvent(event);
                        if (!event.isCancelled() && Double.isFinite(event.getAmount()) && event.getAmount() > 0
                                && live() && LightRecipients.eligible(player, target) && allowed(target.getLocation())
                                && allowed(center(target)) && target.getBoundingBox().expand(.21).contains(c.point.toVector()))
                            target.setHealth(Math.min(max.getValue(), target.getHealth() + event.getAmount()));
                    }
                }
            }
            c.job = RETURN;
        } else {
            c.point = end;
            c.travel += step;
            if (c.travel >= range) c.job = RETURN;
        }
    }

    // Each job owns a single visual throughout launch, travel and recovery.
    // A denied spawn or teleport leaves gameplay intact without retrying every tick.
    private void draw(int index, Cluster c, long tick) {
        if (!allowed(c.point) || closed) {
            if (c.fragment != null) { c.fragment.remove(); c.fragment = null; }
            return;
        }
        Location point = c.point.clone();
        point.setYaw(0);
        point.setPitch(0);
        var material = c.job == FREE ? SpiritPalette.LIGHT.core : SpiritPalette.LIGHT.accent;
        boolean draw = displayMotion.due() || c.fragment == null;
        if (c.fragment == null && !c.hidden) {
            BlockDisplay fragment = DisplaySpawn.block(point, display -> {
                display.setBlock(material.createBlockData());
                display.setBrightness(SpiritPalette.LIGHT.brightness);
                display.setPersistent(false);
                DisplayMotion.smooth(display);
            });
            if (closed || !fragment.isValid()) {
                fragment.remove();
                c.hidden = true;
                return;
            }
            c.fragment = fragment;
        }
        BlockDisplay fragment = c.fragment;
        if (fragment != null) {
            var rotation = draw ? new org.joml.Quaternionf().rotationYXZ((float) (tick * .05), (float) -Math.atan(.3), 0) : null;
            draw = draw && displayMotion.pose(index, fragment, point, .24f, .24f, .24f, rotation);
            if (!fragment.isValid() || (draw && !fragment.teleport(point)) || closed) {
                fragment.remove();
                c.fragment = null;
                c.hidden = true;
                return;
            }
            // Readiness is gameplay feedback. Keep it current between movement samples.
            if (fragment.getBlock().getMaterial() != material) fragment.setBlock(material.createBlockData());
            if (draw) {
                var transform = fragment.getTransformation();
                transform.getScale().set(.24f);
                transform.getLeftRotation().set(rotation);
                transform.getLeftRotation().transform(transform.getTranslation().set(-.12f));
                DisplayMotion.transform(fragment, transform);
            }
        }
        if (tick % 6 == 0) LightMotes.glow(point, tick, 1, .1);
    }

    @Override public void progress() {
        if (!live()) { remove(); return; }
        long tick = getRunningTicks();
        if (tick % 20 == 0) { show(); if (active(0)) shower(); }
        if (active(1)) selfBuff(PotionEffectType.RESISTANCE, 1);
        if (active(3)) selfBuff(PotionEffectType.SLOW_FALLING, 0);
        if (!closed && active(2) && tick % 10 == 0) hinder(getCurrentTick());
        if (closed) return;
        if (active(4)) {
            if (tick % 20 == 0 && !Stamina.spendForAction(this, "Float")) {
                if (!closed) { release(4); show(); }
            } else {
                Location eye = player.getEyeLocation(), above = eye.clone().add(0, .5, 0);
                if (allowed(above) && AirMovementRoute.clear(this, eye, new Vector(0, .5, 0), .3)) {
                    var v = player.getVelocity();
                    v.setY(player.getLocation().getY() - floatStart < decimal("FloatHeight", 16, 1, 32) ? .1 : 0);
                    if (GeneralMethods.tryDirectMotion(this, player, v, (affected, velocity) -> affected == player && live()
                            && active(4) && AirMovementRoute.permitted(this, player.getLocation(), velocity)
                            && AirMovementRoute.clear(this, player.getEyeLocation(), velocity, .3)))
                        player.setFallDistance(0);
                }
            }
        }
        for (int i = 0; i < clusters.length; i++) {
            if (closed) return;
            Cluster c = clusters[i];
            if (c.job == ABSENT) {
                if (bPlayer.isOnCooldown(key(i))) continue;
                arrive(i, orbit(i));
            } else if (c.job == FREE) c.point = orbit(i);
            else if (c.job == SHOT) advanceShot(c);
            else {
                Location target = orbit(i);
                if (c.job == 0) target = player.getLocation().add(i % 2 == 0 ? -.5 : .5, 2.7, 0);
                if (c.job == 1) target = player.getLocation().add(i % 2 == 0 ? -.4 : .4, 1, 0);
                if (c.job == 4) target.subtract(0, 1, 0);
                Vector delta = target.toVector().subtract(c.point.toVector());
                double length = delta.length();
                if (length > FOLLOW_STEP) c.point.add(delta.multiply(FOLLOW_STEP / length));
                else if (c.job == RETURN) arrive(i, target);
                else c.point = target;
            }
            if (!closed) draw(i, c, tick);
        }
    }
    @Override public void remove() {
        if (closed || isRemoved()) return;
        try {
            if (!committed) return;
            closed = true;
            for (Cluster cluster : clusters) if (cluster.fragment != null) cluster.fragment.remove();
            clearBuff(PotionEffectType.RESISTANCE);
            clearBuff(PotionEffectType.SLOW_FALLING);
            bPlayer.addCooldown(this);
            for (int i = 0; i < clusters.length; i++) {
                int job = clusters[i].job;
                if (job != FREE && job != ABSENT && !bPlayer.isOnCooldown(key(i))) recover(i);
            }
            if (player.isOnline() && !MultiAbilityManager.hasMultiAbilityBound(player)) {
                player.getInventory().setHeldItemSlot(oldSlot);
                BendingBoardManager.updateModeSlots(player);
            }
        } finally {
            super.remove();
        }
    }
    private static int integer(String key, int fallback, int min, int max) {
        return Math.clamp(SpiritModule.getConfig().getInt(PATH + key, fallback), min, max);
    }
    private static double decimal(String key, double fallback, double min, double max) {
        double raw = SpiritModule.getConfig().getDouble(PATH + key, fallback);
        return Double.isFinite(raw) ? Math.clamp(raw, min, max) : fallback;
    }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public String getName() { return "LightForm"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public boolean consumesSustainedStamina() { return committed && !closed; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }

    public static final class Controls implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void punch(PlayerAnimationEvent event) {
            if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
            Player player = event.getPlayer();
            if (SelfScale.ownsModeInput(player)) return;
            var active = getAbility(player, LightForm.class);
            if (active != null) { active.punch(); return; }
            var bender = BendingPlayer.getBendingPlayer(player);
            if (bender != null && "LightForm".equalsIgnoreCase(bender.getBoundAbilityName())
                    && !com.projectsevenhavens.BendingListener.spiritInputReserved(player, bender.getBoundAbilityName())) new LightForm(player);
        }
    }
}
