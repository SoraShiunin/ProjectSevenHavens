package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.util.Vector;

/** Select two opponents and exchange their current movement, not their positions. */
public final class MomentumExchange extends SpiritAbility {
    private static final String CONFIG = "Abilities.Spirits.Neutral.MomentumExchange.";
    private World world;
    private UUID first;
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
        first = target.getUniqueId();
        start(false);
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
        return player.isOnline() && !player.isDead() && (world == null || player.getWorld() == world)
                && "MomentumExchange".equalsIgnoreCase(bPlayer.getBoundAbilityName())
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
    }

    private boolean valid(LivingEntity target, Location eye) {
        if (target instanceof ArmorStand || target.isInsideVehicle() || !target.getPassengers().isEmpty()
                || target.hasMetadata("BendingImmunity") || !Methods.canTargetOpponent(player, target, this)) return false;
        if (target instanceof Player other
                && (other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR)) return false;
        if (target instanceof Tameable tame && tame.getOwner() != null
                && tame.getOwner().getUniqueId().equals(player.getUniqueId())) return false;
        var center = target.getBoundingBox().getCenter().toLocation(world);
        var delta = center.toVector().subtract(eye.toVector());
        double distance = delta.length();
        return distance <= range && (distance < 1e-6
                || world.rayTraceBlocks(eye, delta, distance, FluidCollisionMode.NEVER, true) == null)
                && !GeneralMethods.isRegionProtectedFromBuild(this, center);
    }

    private LivingEntity aimedTarget() {
        Location eye = player.getEyeLocation();
        Vector axis = eye.getDirection().normalize();
        LivingEntity nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (var candidate : world.getNearbyEntities(eye, range, range, range)) {
            if (!(candidate instanceof LivingEntity living) || living.equals(player)
                    || living.getUniqueId().equals(first)) continue;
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

    private LivingEntity firstTarget() {
        return first != null && Bukkit.getEntity(first) instanceof LivingEntity living ? living : null;
    }

    @Override public void progress() {
        var selected = firstTarget();
        if (!canSelect() || !bPlayer.canBend(this) || getRunningTicks() > timeout
                || selected == null || !valid(selected, player.getEyeLocation())) {
            remove();
            return;
        }
        if (getRunningTicks() % 10 == 0) player.spawnParticle(Particle.END_ROD,
                selected.getLocation().add(0, selected.getHeight() + .2, 0), 1, 0, 0, 0, 0);
    }

    private void finish() {
        var one = firstTarget();
        if (!canSelect() || !bPlayer.canBend(this) || getRunningTicks() > timeout
                || one == null || !valid(one, player.getEyeLocation())) {
            remove();
            return;
        }
        var two = aimedTarget();
        if (two == null) return;
        var originalOne = one.getVelocity();
        var originalTwo = two.getVelocity();
        var moveOne = new AbilityVelocityAffectEntityEvent(this, one, Motion.bound(originalTwo, maxSpeed, maxVertical));
        var moveTwo = new AbilityVelocityAffectEntityEvent(this, two, Motion.bound(originalOne, maxSpeed, maxVertical));
        Bukkit.getPluginManager().callEvent(moveOne);
        if (!moveOne.isCancelled()) Bukkit.getPluginManager().callEvent(moveTwo);
        var proposedOne = moveOne.getVelocity();
        var proposedTwo = moveTwo.getVelocity();
        if (moveOne.isCancelled() || moveTwo.isCancelled() || proposedOne == null || proposedTwo == null
                || !Double.isFinite(proposedOne.lengthSquared()) || !Double.isFinite(proposedTwo.lengthSquared())
                || !canSelect() || !bPlayer.canBend(this) || !valid(one, player.getEyeLocation())
                || !valid(two, player.getEyeLocation()) || !Stamina.spend(this, false)) {
            remove();
            return;
        }
        bPlayer.addCooldown(this);
        one.setVelocity(Motion.bound(proposedOne, maxSpeed, maxVertical));
        two.setVelocity(Motion.bound(proposedTwo, maxSpeed, maxVertical));
        var origin = one.getLocation().add(0, 1, 0);
        var delta = two.getLocation().add(0, 1, 0).subtract(origin).toVector();
        for (int i = 1; i <= 6; i++) {
            var point = origin.clone().add(delta.clone().multiply(i / 6d));
            if (!GeneralMethods.isRegionProtectedFromBuild(this, point))
                world.spawnParticle(Particle.ENCHANT, point, 1, 0, 0, 0, 0);
        }
        remove();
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
