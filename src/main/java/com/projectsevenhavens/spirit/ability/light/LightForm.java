package com.projectsevenhavens.spirit.ability.light;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.spirit.SelfScale;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.util.ActionBar;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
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
    private static final String PATH = "Abilities.Spirits.LightSpirit.LightForm.";
    private static final int FREE = -1, RETURN = -2, SHOT = 5, EXIT = 6;
    private static final int[] COST = {2, 2, 1, 1, 2, 1};
    private static final String[] NAMES = {"Shower", "Armor", "Attack", "Hover", "Float", "Shoot", "Exit"};
    private record Buff(long applied, int amplifier, int duration) {}
    private final Map<PotionEffectType, Buff> owned = new HashMap<>();
    private final Map<UUID, Long> hindered = new HashMap<>();
    private final Cluster[] clusters = new Cluster[4];
    private final World world;
    private final int oldSlot;
    private final long cooldown;
    private final int returnTicks;
    private double floatStart;
    private boolean committed;
    private boolean closed;

    private static final class Cluster {
        Location point;
        Vector direction;
        double travel;
        long ready;
        int job = FREE;
        Cluster(Location point) { this.point = point; }
    }

    public LightForm(Player player) {
        super(player);
        world = player == null ? null : player.getWorld();
        oldSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
        cooldown = integer("Cooldown", 2000, 0, 60000);
        returnTicks = integer("ReturnTicks", 50, 1, 1200);
        if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, LightForm.class)
                || hasAbility(player, SelfScale.class) || MultiAbilityManager.hasMultiAbilityBound(player)
                || !allowed(player.getLocation())) return;
        for (int i = 0; i < clusters.length; i++) {
            Cluster c = clusters[i] = new Cluster(orbit(i));
            if (bPlayer.isOnCooldown(key(i))) {
                c.ready = getRunningTicks() + returnTicks;
                c.job = RETURN;
            }
        }
        start();
        if (!isStarted() || isRemoved()) return;
        committed = true;
        bPlayer.addCooldown(this);
        player.getInventory().setHeldItemSlot(0);
        show();
    }

    private static String key(int i) { return "LightFormFragment" + i; }
    private int mode() { return player.getInventory().getHeldItemSlot(); }
    private boolean live() {
        return committed && !closed && player.isOnline() && !player.isDead() && player.getWorld() == world
                && !MultiAbilityManager.hasMultiAbilityBound(player) && bPlayer.canBendIgnoreBindsCooldowns(this)
                && allowed(player.getLocation());
    }
    private boolean allowed(Location at) {
        return at.getWorld() == world && !GeneralMethods.isRegionProtectedFromBuild(this, at);
    }
    public static boolean ownsModeInput(Player player) {
        var form = getAbility(player, LightForm.class);
        return form != null && form.committed && !form.closed && form.mode() < NAMES.length;
    }
    private Location orbit(int i) {
        double angle = getRunningTicks() * .06 + i * Math.PI / 2;
        return player.getLocation().add(Math.cos(angle) * 1.1, 1.2 + Math.sin(angle * .5) * .15, Math.sin(angle) * 1.1);
    }
    private boolean active(int mode) {
        for (var c : clusters) if (c.job == mode) return true;
        return false;
    }
    private void show() {
        int free = 0;
        for (var c : clusters) if (c.job == FREE) free++;
        ActionBar.sendActionBar("LightForm | 1 Shower · 2 Armor · 3 Attack · 4 Hover · 5 Float · 6 Shoot · 7 Exit | " + free + "/4", player);
    }
    private void recover(int index) {
        Cluster c = clusters[index];
        c.ready = getRunningTicks() + returnTicks;
        bPlayer.addCooldown(key(index), returnTicks * 50L, false);
    }
    private void release(int job) {
        for (int i = 0; i < clusters.length; i++) if (clusters[i].job == job) {
            clusters[i].job = RETURN;
            recover(i);
        }
        if (job == 1) clearBuff(PotionEffectType.RESISTANCE);
        if (job == 3) clearBuff(PotionEffectType.SLOW_FALLING);
        if (job == 4 && allowed(player.getLocation()))
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 40, 0, true, false, false));
    }
    private void punch() {
        int mode = mode();
        if (!live() || mode >= NAMES.length) return;
        if (mode == EXIT) { remove(); return; }
        if (mode != SHOT && active(mode)) { release(mode); return; }
        int opposite = mode == 4 ? 3 : mode == 3 ? 4 : -999;
        var available = new ArrayList<Integer>();
        for (int i = 0; i < clusters.length; i++)
            if (clusters[i].job == FREE || clusters[i].job == opposite) available.add(i);
        if (available.size() < COST[mode]) { ActionBar.sendActionBar("LightForm: wait for light fragments to return.", player); return; }
        for (int j = 0; j < COST[mode]; j++) {
            int i = available.get(j);
            Cluster c = clusters[i];
            c.job = mode;
            if (mode == SHOT) {
                c.point = player.getEyeLocation();
                c.direction = c.point.getDirection().normalize();
                c.travel = 0;
                recover(i);
            }
        }
        if (opposite >= 0) release(opposite);
        if (mode == 4) floatStart = player.getLocation().getY();
    }

    private boolean matches(PotionEffect current, Buff buff) {
        return current != null && buff != null && current.isAmbient() && !current.hasParticles() && !current.hasIcon()
                && current.getAmplifier() == buff.amplifier()
                && Math.abs(current.getDuration() - (buff.duration() - (getRunningTicks() - buff.applied()))) <= 2;
    }
    private void selfBuff(PotionEffectType type, int amplifier) {
        PotionEffect before = player.getPotionEffect(type);
        Buff old = owned.get(type);
        if (before != null && !matches(before, old)) { owned.remove(type); return; }
        if (before != null && before.getDuration() > 5) return;
        if (player.addPotionEffect(new PotionEffect(type, 15, amplifier, true, false, false)))
            owned.put(type, new Buff(getRunningTicks(), amplifier, 15));
    }
    private void clearBuff(PotionEffectType type) {
        if (matches(player.getPotionEffect(type), owned.remove(type))) player.removePotionEffect(type);
    }
    private Location center(LivingEntity e) { return e.getBoundingBox().getCenter().toLocation(world); }
    private boolean clear(Location a, Location b) {
        Vector d = b.toVector().subtract(a.toVector());
        return d.lengthSquared() < .000001 || world.rayTraceBlocks(a, d, d.length(), FluidCollisionMode.NEVER, true) == null;
    }
    private boolean hostile(LivingEntity target) {
        return target != player && !target.isDead() && Methods.canTargetOpponent(player, target, this);
    }
    private void shower() {
        double r = decimal("ShowerRadius", 4, .25, 16);
        Location feet = player.getLocation();
        for (var entity : world.getNearbyEntities(feet, r, r, r)) {
            if (!(entity instanceof LivingEntity living) || living == player || living.isDead()) continue;
            Location at = center(living);
            if (at.distanceSquared(feet) <= r*r && allowed(at) && clear(player.getEyeLocation(), at))
                living.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 40, 0));
        }
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 40, 0));
    }
    private void hinder(long tick) {
        hindered.entrySet().removeIf(entry -> entry.getValue() <= tick);
        double r = decimal("AttackRange", 8, .25, 24);
        Location eye = player.getEyeLocation();
        for (var entity : world.getNearbyEntities(eye, r, r, r)) {
            if (!(entity instanceof LivingEntity target) || hindered.containsKey(target.getUniqueId()) || !hostile(target)) continue;
            Location at = center(target);
            if (at.distanceSquared(eye) > r*r || !allowed(at) || !clear(eye, at) || AirShield.blocksAttack(this, eye, at)) continue;
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 0));
            target.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 60, 0));
            hindered.put(target.getUniqueId(), tick + integer("AttackRecoveryTicks", 100, 1, 1200));
            break;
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
        if (!allowed(end) || AirShield.blocksAttack(this, c.point, end)) { c.job = RETURN; return; }
        var ray = world.rayTrace(c.point, c.direction, step, FluidCollisionMode.NEVER, true, .2,
                e -> e != player && e instanceof LivingEntity && !e.isDead());
        if (ray != null) {
            c.point = ray.getHitPosition().toLocation(world);
            if (ray.getHitEntity() instanceof LivingEntity target && allowed(c.point) && allowed(target.getLocation())
                    && (!harmsUndead(target) || hostile(target))) {
                if (harmsUndead(target)) com.projectsevenhavens.util.DamageHandler.damageEntity(target, 6, this);
                else {
                    var max = target.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                    if (max != null && target.getHealth() < max.getValue()) {
                        var event = new org.bukkit.event.entity.EntityRegainHealthEvent(target, 4,
                                org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.MAGIC);
                        org.bukkit.Bukkit.getPluginManager().callEvent(event);
                        if (!event.isCancelled() && Double.isFinite(event.getAmount()) && event.getAmount() > 0 && !target.isDead())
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

    @Override public void progress() {
        if (!live()) { remove(); return; }
        long tick = getRunningTicks();
        if (tick % 20 == 0) { show(); if (active(0)) shower(); }
        if (active(1)) selfBuff(PotionEffectType.RESISTANCE, 1);
        if (active(3)) selfBuff(PotionEffectType.SLOW_FALLING, 0);
        if (active(2) && tick % 10 == 0) hinder(tick);
        if (active(4)) {
            if (tick % 20 == 0 && !Stamina.spendForAction(this, "Float")) release(4);
            else {
                Location eye = player.getEyeLocation(), above = eye.clone().add(0, .5, 0);
                if (allowed(above) && clear(eye, above)) {
                    var v = player.getVelocity();
                    player.setVelocity(v.setY(player.getLocation().getY() - floatStart < decimal("FloatHeight", 16, 1, 32) ? .1 : 0));
                    player.setFallDistance(0);
                }
            }
        }
        for (int i = 0; i < clusters.length; i++) {
            Cluster c = clusters[i];
            if (c.job == SHOT) advanceShot(c);
            else {
                Location target = orbit(i);
                if (c.job == 0) target = player.getLocation().add(i % 2 == 0 ? -.5 : .5, 2.7, 0);
                if (c.job == 1) target = player.getLocation().add(i % 2 == 0 ? -.4 : .4, 1, 0);
                if (c.job == 4) target.subtract(0, 1, 0);
                Vector delta = target.toVector().subtract(c.point.toVector());
                double length = delta.length();
                if (length > .65) delta.multiply(.65 / length);
                c.point.add(delta);
                if (c.job == RETURN && length < .15 && tick >= c.ready) c.job = FREE;
            }
            if (tick % 3 == 0 && allowed(c.point)) world.spawnParticle(Particle.END_ROD, c.point, 2, .08, .08, .08, .01);
        }
    }
    @Override public void remove() {
        if (!closed && committed) {
            closed = true;
            clearBuff(PotionEffectType.RESISTANCE);
            clearBuff(PotionEffectType.SLOW_FALLING);
            for (int i = 0; i < clusters.length; i++) if (clusters[i].job != FREE) recover(i);
            if (player.isOnline() && !player.isDead() && player.getWorld() == world && mode() < NAMES.length)
                player.getInventory().setHeldItemSlot(oldSlot);
        }
        super.remove();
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
            var active = getAbility(player, LightForm.class);
            if (active != null) { active.punch(); return; }
            var bender = BendingPlayer.getBendingPlayer(player);
            if (bender != null && "LightForm".equalsIgnoreCase(bender.getBoundAbilityName())
                    && !com.projectsevenhavens.BendingListener.spiritInputReserved(player, bender.getBoundAbilityName())) new LightForm(player);
        }
    }
}