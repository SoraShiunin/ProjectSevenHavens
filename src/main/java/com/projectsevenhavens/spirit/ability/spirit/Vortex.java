package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.Comparator;

import com.projectsevenhavens.airbending.AirMovementRoute;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;

/** A stationary Wilds gravity well, not an instantaneous velocity reset. */
public class Vortex extends SpiritAbility {
    private static final String CONFIG = "Abilities.Spirits.Neutral.Vortex.";
    private Location origin;
    private long cooldown;
    private int durationTicks;
    private double radius, fullRadius;
    private double pull;
    private int effectLevel;
    private int pulseSlowTicks;

    public Vortex(Player player) {
        super(player);
        if (bPlayer == null || !player.isSneaking() || !bPlayer.canBendIgnoreBinds(this)
                || getAbilities(Vortex.class).size() >= 256 || hasAbility(player, Vortex.class)) return;
        Location center = player.getLocation();
        if (!permits(center)) return;
        var cfg = SpiritModule.getConfig();
        cooldown = Math.max(0, cfg.getLong(CONFIG + "Cooldown", 8500));
        long duration = cfg.getLong(CONFIG + "Duration", 3600);
        durationTicks = (int) Math.clamp(Math.ceil(duration / 50d), 1, 1200);
        radius = Math.clamp(cfg.getDouble(CONFIG + "Radius", 16), 0, 24);
        // Keep the installed configuration in hundredths of a block per tick; stock 14 now means .14.
        pull = Math.clamp(cfg.getDouble(CONFIG + "Pull", 14) / 100, 0, 1.5);
        effectLevel = Math.clamp(cfg.getInt(CONFIG + "EffectAmplifier", 1), 0, 255);
        long oldDuration = cfg.getLong(CONFIG + "EffectDuration", 1);
        int stockOrCustomTicks = oldDuration == 1 ? 3 : (int) Math.clamp(oldDuration * 20d, 1, 12000);
        pulseSlowTicks = Math.clamp(cfg.getInt(CONFIG + "PulseSlowTicks", stockOrCustomTicks), 1, 12000);
        if (!Double.isFinite(radius) || !Double.isFinite(pull) || radius <= 0) return;
        fullRadius = radius;
        origin = center;
        if (!beginSelection()) return;
        if (!selectedAtOrigin(center.getWorld()) || !player.isSneaking() || !bPlayer.canBend(this)
                || !permits(center) || isRemoved() || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
            remove();
            return;
        }
        committed = true;
        origin.getWorld().playSound(origin, Sound.BLOCK_BELL_RESONATE, .6f, 2f);
    }

    private boolean committed;

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (committed) bPlayer.addCooldown(this);
    }

    @Override public boolean consumesSustainedStamina() { return committed && !isRemoved(); }

    @Override public void progress() {
        long age = getRunningTicks();
        if (origin == null || !player.isOnline() || player.isDead() || player.getWorld() != origin.getWorld()
                || age > durationTicks || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || !permits(origin)) {
            remove();
            return;
        }
        radius = EffectTravel.reach(age, 1, fullRadius);
        if (radius <= 0) return;
        if (!GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) pullTargets();
        if (!isRemoved() && (age == 1 || age % 4 == 0)) draw(age);
    }

    private void pullTargets() {
        var world = origin.getWorld();
        if (!permits(origin)) return;
        var from = origin.clone().add(0, 1, 0);
        var nearby = world.getNearbyEntities(origin, radius, radius, radius).stream()
                .filter(this::eligible).sorted(Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceSquared(origin.toVector())))
                .limit(128).toList();
        for (var entity : nearby) {
            if (isRemoved() || player.getWorld() != world) return;
            if (entity.getWorld() != world) continue;
            var struckAt = entity.getLocation();
            if (!permits(struckAt)) continue;
            var center = entity.getBoundingBox().getCenter().toLocation(world);
            if (center.distanceSquared(origin) >= radius * radius) continue;
            var direction = center.toVector().subtract(from.toVector());
            if (!permits(center) || !AirMovementRoute.clear(this, from, direction, .1)) continue;
            var proposal = Motion.nextVelocity(entity.getVelocity(), pull);
            var event = new AbilityVelocityAffectEntityEvent(this, entity, proposal);
            player.getServer().getPluginManager().callEvent(event);
            var approved = event.getVelocity();
            if (event.isCancelled() || event.getAffected() != entity || approved == null
                    || !Double.isFinite(approved.lengthSquared())) continue;
            approved = new Vector(Math.clamp(approved.getX(), -4, 4), Math.clamp(approved.getY(), -1.5, 4),
                    Math.clamp(approved.getZ(), -4, 4));
            if (approved.lengthSquared() > 25) approved.normalize().multiply(5);
            if (!permitsPull(entity, struckAt, approved)) continue;
            entity.setVelocity(approved);
            if (entity instanceof LivingEntity living) living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, pulseSlowTicks, effectLevel));
        }
    }

    private boolean permitsPull(Entity entity, Location struckAt, Vector impulse) {
        final var world = struckAt.getWorld();
        if (world == null || isRemoved() || origin == null || origin.getWorld() != world
                || !player.isOnline() || player.isDead() || player.getWorld() != world
                || entity.getWorld() != world || entity.getLocation().distanceSquared(struckAt) > .000001
                || !permits(origin) || !permits(player.getLocation()) || !permits(struckAt) || !eligible(entity)) return false;
        final int samples = Math.max(1, (int) Math.ceil(impulse.length() / .2));
        for (int i = 1; i <= samples; i++) {
            if (!permits(struckAt.clone().add(impulse.clone().multiply(i / (double) samples)))) return false;
        }
        return true;
    }

    private boolean permits(Location at) {
        final var world = at.getWorld();
        return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                && world.getWorldBorder().isInside(at) && !GeneralMethods.isRegionProtectedFromBuild(this, at);
    }

    static final class Motion {
        private Motion() {}
        static Vector nextVelocity(Vector initial, double downward) {
            Vector next = new Vector(initial.getX() * .95, Math.max(-1.5, initial.getY() - downward), initial.getZ() * .95);
            return next.lengthSquared() > 25 ? next.normalize().multiply(5) : next;
        }
    }

    private boolean eligible(Entity entity) {
        if (entity.equals(player) || !entity.isValid() || entity.isDead()
                || entity instanceof Display || entity instanceof ArmorStand || entity.hasMetadata("BendingImmunity")
                || entity.hasMetadata("BendingMovementImmunity") || entity instanceof LivingEntity && entity.isInvulnerable()
                || GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) return false;
        if (entity instanceof Player other
                && (other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR)) return false;
        if (entity instanceof Tameable tame && tame.getOwner() != null
                && tame.getOwner().getUniqueId().equals(player.getUniqueId())) return false;
        if (entity instanceof Projectile projectile && projectile.getShooter() instanceof LivingEntity shooter
                && !Methods.canTargetOpponent(player, shooter, this)) return false;
        return !(entity instanceof LivingEntity living) || Methods.canHarm(this, living);
    }

    private void draw(long age) {
        var world = origin.getWorld();
        for (int i = 0; i < 32; i++) {
            double phase = (age % 40) / 40d;
            double angle = (i % 8) * Math.PI / 4 + age * .06 + (i / 8) * .4;
            double r = radius * (.15 + .85 * ((i / 8 + 1 - phase) / 4));
            var point = origin.clone().add(Math.cos(angle) * r, .25 + (1 - r / radius) * 1.4, Math.sin(angle) * r);
            if (!world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                    || GeneralMethods.isRegionProtectedFromBuild(this, point)) continue;
            world.spawnParticle(Particle.REVERSE_PORTAL, point, 1, 0, 0, 0, 0);
            world.spawnParticle(Particle.ENCHANTED_HIT, point, 1, 0, 0, 0, .015);
            if (point.getBlock().isLiquid()) world.spawnParticle(Particle.CURRENT_DOWN, point, 1);
        }
    }

    @Override public String getName() { return "Vortex"; }
    @Override public Location getLocation() { return origin; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(CONFIG + "Enabled", true); }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
}
