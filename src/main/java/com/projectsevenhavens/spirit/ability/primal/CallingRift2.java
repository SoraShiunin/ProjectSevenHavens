package com.projectsevenhavens.spirit.ability.primal;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.PrimalAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.util.Vector;

/** Owned, bounded Primal summons; the native body is visual, not a vanilla attacking mob. */
public final class CallingRift2 extends PrimalAbility {
    private static final String PATH = "Abilities.Spirits.Primal.CallingRift2.";
    private static final Set<UUID> OWNED = new HashSet<>();
    private long cooldown;
    private double range;
    private int duration;
    private boolean large;
    private Location origin;
    private Mob terror;

    public CallingRift2(Player player, boolean large) {
        super(player);
        if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, CallingRift2.class)) return;
        this.large = large;
        var cfg = SpiritModule.getConfig();
        this.cooldown = Math.clamp(cfg.getLong(PATH + "Cooldown", 100), 0, 120000);
        this.duration = Math.clamp(cfg.getInt(PATH + "DurationTicks", 320), 1, 1200);
        this.range = Math.clamp(cfg.getDouble(PATH + "Range", 22), 2, 32);
        if (!Double.isFinite(range)) return;
        var max = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        if (max == null) return;
        double health = player.getHealth();
        double configured = cfg.getDouble(PATH + "HealthCost", 10);
        double cost = large ? Math.max(configured, health * .6) : configured;
        if (!Double.isFinite(cost) || cost < 0 || health - cost < 2 || large && health < max.getValue() * .75) return;
        Location eye = player.getEyeLocation();
        origin = player.getLocation().add(eye.getDirection().multiply(2)).add(0, 1, 0);
        if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()) || !allowed(origin)
                || !origin.getBlock().isPassable() || origin.getBlock().isLiquid() || !clear(eye, origin)) return;
        Location spawn = origin.clone().add(.6, 0, 0);
        if (!spawnSpace(spawn)) return;
        start();
        if (!isStarted() || isRemoved()) return;
        if (player.getHealth() - cost < 2) { remove(); return; }
        if (!spawnSpace(spawn)) { remove(); return; }
        if (large) terror = spawn.getWorld().spawn(spawn, Warden.class, CallingRift2::initialize);
        else terror = spawn.getWorld().spawn(spawn, Wither.class, CallingRift2::initialize);
        if (terror == null || !terror.isValid()) { remove(); return; }
        OWNED.add(terror.getUniqueId());
        player.setHealth(player.getHealth() - cost);
        bPlayer.addCooldown(this);
        spawn.getWorld().playSound(spawn, Sound.ENTITY_ENDERMAN_TELEPORT, 1, .5f);
    }

    private static void initialize(Mob mob) {
        mob.setAI(false);
        mob.setGravity(false);
        mob.setCollidable(false);
        mob.setPersistent(false);
        mob.setInvulnerable(true);
        mob.setSilent(true);
        mob.setRemoveWhenFarAway(false);
    }
    private boolean allowed(Location at) {
        var world = at.getWorld();
        return world == origin.getWorld() && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                && !GeneralMethods.isRegionProtectedFromBuild(this, at);
    }
    private boolean spawnSpace(Location at) {
        var world = at.getWorld();
        if (at.getBlockY() <= world.getMinHeight() || at.getBlockY() >= world.getMaxHeight() - 4
                || !world.getWorldBorder().isInside(at) || !allowed(at)) return false;
        var above = at.clone().add(0, 1, 0);
        if (!allowed(above)) return false;
        var base = at.getBlock();
        return base.isPassable() && !base.isLiquid() && above.getBlock().isPassable();
    }

    private static boolean clear(Location a, Location b) {
        Vector d = b.toVector().subtract(a.toVector());
        return d.lengthSquared() < .000001 || a.getWorld().rayTraceBlocks(a, d, d.length(),
                org.bukkit.FluidCollisionMode.NEVER, true) == null;
    }
    @Override public void progress() {
        if (terror == null || !terror.isValid() || terror.isDead() || !player.isOnline() || player.isDead()
                || player.getWorld() != origin.getWorld() || player.getGameMode() == GameMode.SPECTATOR
                || getRunningTicks() >= duration || !allowed(origin) || !allowed(terror.getLocation())
                || !bPlayer.canBendIgnoreBindsCooldowns(this)) { remove(); return; }
        long tick = getRunningTicks();
        if (tick % 4 == 0) {
            for (int i = 0; i < 16; i++) {
                double angle = i * Math.PI / 8 + tick * .06;
                Location point = origin.clone().add(Math.cos(angle), Math.sin(angle), 0);
                if (allowed(point)) point.getWorld().spawnParticle(Particle.REVERSE_PORTAL, point, 1, .04, .04, .04, 0);
            }
        }
        if (tick % (large ? 30 : 20) != 0) return;
        Location eye = player.getEyeLocation(), from = terror.getEyeLocation();
        LivingEntity best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        Vector aim = eye.getDirection();
        for (var candidate : eye.getWorld().getNearbyEntities(eye, range, range, range)) {
            if (!(candidate instanceof LivingEntity living) || living == player || OWNED.contains(living.getUniqueId())
                    || (living instanceof Player candidatePlayer && (!candidatePlayer.isOnline()
                        || candidatePlayer.getGameMode() == org.bukkit.GameMode.SPECTATOR
                        || candidatePlayer.getGameMode() == org.bukkit.GameMode.CREATIVE))
                        || !Methods.canTargetOpponent(player, living, this)) continue;
            Location at = living.getBoundingBox().getCenter().toLocation(eye.getWorld());
            Vector offset = at.toVector().subtract(eye.toVector());
            double distance = offset.length();
            if (distance < .001 || distance > range || !allowed(at) || !clear(eye, at) || !clear(from, at)
                    || AirShield.blocksAttack(this, from, at)) continue;
            double score = distance + (1 - aim.dot(offset.multiply(1 / distance))) * 3;
            if (score < bestScore) { bestScore = score; best = living; }
        }
        if (best == null) return;
        Location at = best.getBoundingBox().getCenter().toLocation(eye.getWorld());
        Vector delta = at.toVector().subtract(from.toVector());
        for (int i = 1; i <= 16; i++) {
            Location point = from.clone().add(delta.clone().multiply(i / 16d));
            if (!allowed(point)) return;
        }
        if (large) from.getWorld().spawnParticle(Particle.SONIC_BOOM, from, 1, 0, 0, 0, 0);
        else for (int i = 1; i <= 16; i++) {
            Location point = from.clone().add(delta.clone().multiply(i / 16d));
            point.getWorld().spawnParticle(Particle.ASH, point, 1, 0, 0, 0, 0);
        }
        double damage = SpiritModule.getConfig().getDouble(PATH + (large ? "LargeDamage" : "SmallDamage"), large ? 8 : 4);
        if (Double.isFinite(damage) && damage > 0) DamageHandler.damageEntity(best, Math.min(20, damage), this);
    }

    @Override public void remove() {
        if (terror != null) {
            OWNED.remove(terror.getUniqueId());
            terror.remove();
            terror = null;
        }
        super.remove();
    }
    @Override public String getName() { return "CallingRift2"; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public Location getLocation() { return origin; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }

    public static final class Controls implements Listener {
        private boolean bound(Player player) {
            var profile = BendingPlayer.getBendingPlayer(player);
            return profile != null && "CallingRift2".equalsIgnoreCase(profile.getBoundAbilityName())
                    && !com.projectsevenhavens.BendingListener.spiritInputReserved(player, profile.getBoundAbilityName());
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void punch(PlayerAnimationEvent event) {
            if (event.getAnimationType() == PlayerAnimationType.ARM_SWING && bound(event.getPlayer())
                    && !event.getPlayer().isSneaking()) new CallingRift2(event.getPlayer(), false);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void sneak(PlayerToggleSneakEvent event) {
            if (event.isSneaking() && bound(event.getPlayer())) new CallingRift2(event.getPlayer(), true);
        }
        @EventHandler(priority = EventPriority.HIGHEST)
        public void drops(EntityDeathEvent event) {
            if (!OWNED.contains(event.getEntity().getUniqueId())) return;
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void block(org.bukkit.event.entity.EntityChangeBlockEvent event) {
            if (OWNED.contains(event.getEntity().getUniqueId())) event.setCancelled(true);
        }
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void explosion(EntityExplodeEvent event) {
            if (OWNED.contains(event.getEntity().getUniqueId())) event.setCancelled(true);
        }
    }
}