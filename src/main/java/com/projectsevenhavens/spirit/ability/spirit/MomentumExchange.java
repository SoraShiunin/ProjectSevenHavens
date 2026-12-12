package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;
import com.projectsevenhavens.airbending.AirMovementRoute;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Select two opponents and exchange their current movement, not their positions. */
public final class MomentumExchange extends SpiritAbility {
    private static final String CONFIG = "Abilities.Spirits.Neutral.MomentumExchange.";
    private World world;
    private LivingEntity first;
    private boolean resolving;
    private double range, maxSpeed, maxVertical;
    private int timeout;
    private long cooldown;

    private MomentumExchange(Player player) {
        super(player);
        if (bPlayer == null || !bPlayer.canBend(this) || !canSelect()) return;
        var cfg = SpiritModule.getConfig();
        world = player.getWorld();
        range = finite(cfg.getDouble(CONFIG + "Range", 10), 10, 1, 32);
        maxSpeed = finite(cfg.getDouble(CONFIG + "MaximumSpeed", .9), .9, .1, 1.5);
        maxVertical = finite(cfg.getDouble(CONFIG + "MaximumVertical", .5), .5, .1, .7);
        timeout = Math.clamp(cfg.getInt(CONFIG + "SelectionTimeoutTicks", 160), 1, 180);
        cooldown = Math.max(0, cfg.getLong(CONFIG + "Cooldown", 6000));
        LivingEntity target = aimedTarget();
        if (target == null) return;
        first = target;
        if (beginSelection() && !live()) remove();
    }

    public static void punch(Player player) {
        var active = getAbility(player, MomentumExchange.class);
        if (active == null) new MomentumExchange(player);
        else active.finish();
    }

    public static void cancel(Player player) {
        var active = getAbility(player, MomentumExchange.class);
        if (active != null) active.remove();
    }

    private boolean canSelect() {
        return selectedAtOrigin(world == null ? player.getWorld() : world)
                && SpiritRelocation.allowed(this, player.getLocation());
    }

    private boolean valid(LivingEntity target, Location eye) {
        if (!SpiritRelocation.opponent(this, target) || com.projectsevenhavens.util.MovementHandler.isStopped(target)
                || com.projectsevenhavens.waterbending.blood.Bloodbending.isBloodbent(target)) return false;
        var center = target.getBoundingBox().getCenter().toLocation(world);
        var delta = center.toVector().subtract(eye.toVector());
        return delta.lengthSquared() <= range * range && SpiritRelocation.allowed(this, center)
                && AirMovementRoute.clear(this, eye, delta, .1);
    }

    private LivingEntity aimedTarget() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector axis = eye.getDirection().normalize();
        LivingEntity nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (var candidate : world.getNearbyEntities(eye, range, range, range)) {
            if (!(candidate instanceof LivingEntity living) || living.equals(player)
                    || first != null && living.getUniqueId().equals(first.getUniqueId())) continue;
            var center = living.getBoundingBox().getCenter().subtract(eye.toVector());
            double distance = center.lengthSquared();
            if (distance >= nearestDistance || distance > range * range
                    || !Motion.aimed(axis, center, range, living.getBoundingBox().getWidthX() / 2 + .25)
                    || !valid(living, eye)) continue;
            nearest = living;
            nearestDistance = distance;
        }
        return nearest;
    }

    private boolean live() {
        return canSelect() && getRunningTicks() <= timeout && bPlayer.canBend(this)
                && valid(first, player.getEyeLocation()) && !isRemoved() && getAbility(player, MomentumExchange.class) == this;
    }

    @Override public void progress() {
        if (!live()) {
            remove();
            return;
        }
        if (getRunningTicks() % 10 == 0) {
            var cue = first.getLocation().add(0, first.getHeight() + .2, 0);
            if (SpiritRelocation.allowed(this, cue)) player.spawnParticle(Particle.END_ROD, cue, 1, 0, 0, 0, 0);
        }
    }

    private void finish() {
        if (resolving) return;
        resolving = true;
        boolean attempted = false;
        try {
            if (!live()) {
                remove();
                return;
            }
            var second = aimedTarget();
            if (second == null) return; // A miss leaves the first selection intact.
            attempted = true;
            Vector toFirst = Motion.bound(second.getVelocity(), maxSpeed, maxVertical);
            Vector toSecond = Motion.bound(first.getVelocity(), maxSpeed, maxVertical);
            if (!impulse(first, toFirst) || !impulse(second, toSecond)) return;
            var moveOne = new AbilityVelocityAffectEntityEvent(this, first, toFirst);
            var moveTwo = new AbilityVelocityAffectEntityEvent(this, second, toSecond);
            Bukkit.getPluginManager().callEvent(moveOne);
            if (moveOne.isCancelled() || moveOne.getAffected() != first || !finiteMotion(moveOne.getVelocity())
                    || !live() || !valid(second, player.getEyeLocation()) || isRemoved()) return;
            Bukkit.getPluginManager().callEvent(moveTwo);
            if (moveOne.isCancelled() || moveTwo.isCancelled() || moveOne.getAffected() != first
                    || moveTwo.getAffected() != second || !finiteMotion(moveOne.getVelocity())
                    || !finiteMotion(moveTwo.getVelocity())) return;
            // Hooks may change both movements or terminate this exact preparation.
            toFirst = Motion.bound(moveOne.getVelocity(), maxSpeed, maxVertical);
            toSecond = Motion.bound(moveTwo.getVelocity(), maxSpeed, maxVertical);
            if (!live() || !valid(second, player.getEyeLocation()) || !impulse(first, toFirst)
                    || !impulse(second, toSecond) || isRemoved() || !Stamina.spend(this, false)) return;
            first.setVelocity(toFirst);
            second.setVelocity(toSecond);
            bPlayer.addCooldown(this);
            if (first.getWorld() != world || second.getWorld() != world) return;
            var origin = first.getLocation().add(0, 1, 0);
            var delta = second.getLocation().add(0, 1, 0).subtract(origin).toVector();
            for (int i = 1; i <= 6; i++) {
                var point = origin.clone().add(delta.clone().multiply(i / 6d));
                if (SpiritRelocation.allowed(this, point)) world.spawnParticle(Particle.ENCHANT, point, 1, 0, 0, 0, 0);
            }
        } finally {
            resolving = false;
            if (attempted && !isRemoved()) remove();
        }
    }

    private static boolean finiteMotion(Vector velocity) {
        return velocity != null && Double.isFinite(velocity.lengthSquared());
    }

    private boolean impulse(LivingEntity target, Vector velocity) {
        return finiteMotion(velocity) && SpiritRelocation.opponent(this, target)
                && AirMovementRoute.permitted(this, target.getLocation(), velocity);
    }

    private static double finite(double value, double fallback, double min, double max) {
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }

    static final class Motion {
        static boolean aimed(Vector axis, Vector center, double range, double width) {
            double along = Math.clamp(center.dot(axis), 0, range);
            return center.clone().subtract(axis.clone().multiply(along)).lengthSquared() < width * width;
        }

        static Vector bound(Vector original, double maximum, double vertical) {
            var velocity = original.clone();
            if (velocity.lengthSquared() > maximum * maximum) velocity.normalize().multiply(maximum);
            velocity.setY(Math.clamp(velocity.getY(), -vertical, vertical));
            return velocity;
        }
    }

    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(CONFIG + "Enabled", true); }
    @Override public String getName() { return "MomentumExchange"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
}
