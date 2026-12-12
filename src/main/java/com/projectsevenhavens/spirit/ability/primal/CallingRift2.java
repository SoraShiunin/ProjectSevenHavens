package com.projectsevenhavens.spirit.ability.primal;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.PrimalAbility;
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
import org.bukkit.util.Vector;

/** Charged primal rift with a visual body and owner-attributed attacks. */
public final class CallingRift2 extends PrimalAbility {
    private static final String PATH = "Abilities.Spirits.Primal.CallingRift2.";
    private long cooldown;
    private double range;
    private int duration, charge;
    private long opened = -1;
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
        this.charge = Math.clamp(cfg.getInt(PATH + "PortalChargeTicks", 0), 0, 1200);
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
        if (!player.isOnline() || player.isDead() || player.getWorld() != origin.getWorld() || !bPlayer.canBend(this)
                || player.getHealth() - cost < 2 || large && player.getHealth() < max.getValue() * .75
                || !spawnSpace(spawn) || isRemoved()) { remove(); return; }
        if (charge == 0 && !open(spawn)) { remove(); return; }
        if (isRemoved() || player.getWorld() != origin.getWorld() || player.isDead() || !player.isOnline()
                || player.getHealth() - cost < 2 || large && player.getHealth() < max.getValue() * .75) { remove(); return; }
        player.setHealth(player.getHealth() - cost);
        bPlayer.addCooldown(this);
    }

    private boolean open(Location spawn) {
        if (!spawnSpace(spawn)) return false;
        terror = large ? SpiritSummons.spawn(this, spawn, Warden.class, duration, this::eligible, CallingRift2::initialize)
                : SpiritSummons.spawn(this, spawn, Wither.class, duration, this::eligible, CallingRift2::initialize);
        if (terror == null) return false;
        opened = getRunningTicks();
        spawn.getWorld().playSound(spawn, Sound.ENTITY_ENDERMAN_TELEPORT, 1, .5f);
        spawn.getWorld().spawnParticle(Particle.NAUTILUS, spawn, 2, .2, .2, .2, 0);
        return true;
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

    private boolean clear(Location a, Location b) {
        return a.getWorld() == b.getWorld() && AirMovementRoute.clear(this, a,
                b.toVector().subtract(a.toVector()), b == origin ? .3 : .08);
    }

    private boolean eligible(LivingEntity victim) {
        return SpiritSummons.canHunt(this, victim)
                && victim.getBoundingBox().getCenter().distanceSquared(player.getEyeLocation().toVector()) <= range * range;
    }

    @Override public void progress() {
        if (!player.isOnline() || player.isDead() || player.getWorld() != origin.getWorld()
                || player.getGameMode() == GameMode.SPECTATOR || !allowed(origin)
                || !bPlayer.canBendIgnoreBindsCooldowns(this)) { remove(); return; }
        long tick = getRunningTicks();
        if (tick % 4 == 0) {
            for (int i = 0; i < 16; i++) {
                double angle = i * Math.PI / 8 + tick * .06;
                Location point = origin.clone().add(Math.cos(angle), Math.sin(angle), 0);
                if (allowed(point)) point.getWorld().spawnParticle(Particle.REVERSE_PORTAL, point, 1, .04, .04, .04, 0);
            }
        }
        if (tick < charge) return;
        if (opened < 0 && !open(origin.clone().add(.6, 0, 0))) { remove(); return; }
        if (terror == null || !terror.isValid() || terror.isDead() || tick - opened >= duration
                || terror.getWorld() != origin.getWorld() || !allowed(terror.getLocation())) { remove(); return; }
        Location eye = player.getEyeLocation(), from = terror.getEyeLocation();
        LivingEntity best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        Vector aim = eye.getDirection();
        for (var candidate : eye.getWorld().getNearbyEntities(eye, range, range, range)) {
            if (!(candidate instanceof LivingEntity living)) continue;
            Location at = living.getBoundingBox().getCenter().toLocation(eye.getWorld());
            Vector offset = at.toVector().subtract(eye.toVector());
            double distance = offset.length();
            if (distance < .001 || distance > range || distance >= bestScore) continue;
            double score = distance + (1 - aim.dot(offset.multiply(1 / distance))) * 3;
            if (score < bestScore && eligible(living) && allowed(at) && clear(eye, at) && clear(from, at)
                    && !AirShield.blocksAttack(this, from, at)) { bestScore = score; best = living; }
        }
        SpiritSummons.direct(terror, best);
        if (best == null || tick <= opened || (tick - opened) % (large ? 30 : 20) != 0
                || isRemoved() || terror == null || !SpiritSummons.focused(this, terror, best)) return;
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
        strike(best);
    }

    public void strike(LivingEntity victim) {
        if (isRemoved() || terror == null || !SpiritSummons.focused(this, terror, victim)) return;
        Location from = terror.getEyeLocation(), at = victim.getBoundingBox().getCenter().toLocation(victim.getWorld());
        if (!clear(player.getEyeLocation(), at) || !clear(from, at) || AirShield.blocksAttack(this, from, at)) return;
        double damage = SpiritModule.getConfig().getDouble(PATH + (large ? "LargeDamage" : "SmallDamage"), large ? 8 : 4);
        if (Double.isFinite(damage) && damage > 0) DamageHandler.damageEntity(victim, Math.min(20, damage), this);
    }

    @Override public void remove() {
        if (terror != null) {
            SpiritSummons.release(terror);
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

}
