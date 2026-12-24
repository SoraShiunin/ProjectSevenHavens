package com.projectsevenhavens.waterbending.blood;

import java.util.function.Predicate;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.BloodAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.wilds.Wilds;

/** Blood attacks share the server's bloodless list and the original bloodbender immunities. */
final class BloodTargets {
    private static final String BASE = "Abilities.Water.Bloodbending.";

    private BloodTargets() {}

    private static final BlockData BLOOD = Material.REDSTONE_BLOCK.createBlockData();

    /** A selection reserves no victim. Only a pulse that reaches the original body can take hold. */
    static final class Pulse {
        private final EffectTravel.Flight flight;
        private final long launched = CoreAbility.getCurrentTick();

        Pulse(BloodAbility cast) {
            flight = new EffectTravel.Flight(GeneralMethods.getBendingEye(cast.getPlayer()), 1);
        }

        boolean advance(BloodAbility cast, LivingEntity target, double range) {
            if (CoreAbility.getCurrentTick() - launched > 2 * range + 12 || !reachable(cast, target, range)
                    || !flight.advance(cast, center(target))) return false;
            pulse(flight.head());
            return true;
        }

        boolean arrived() { return flight.arrived(); }
    }

    static void pulse(Location head) {
        head.getWorld().spawnParticle(Particle.BLOCK, head, 2, .035, .035, .035, 0, BLOOD);
    }

    static boolean eligible(BloodAbility cast, LivingEntity target) {
        if (target == null || target instanceof ArmorStand || target.hasMetadata("BloodImmunity")
                || !Wilds.hostile(cast, target) || !cast.getPlayer().canSee(target)
                || !CastChecks.permitted(cast, center(target))) return false;
        for (var type : Bloodbending.getBloodlessEntities()) if (target.getType() == type) return false;
        if (!CoreAbility.getConfig().getBoolean(BASE + "CanBeUsedOnUndeadMobs", true)
                && GeneralMethods.isUndead(target)) return false;
        if (!(target instanceof Player other)) return true;
        var profile = BendingPlayer.getBendingPlayer(other);
        return profile != null && profile.getPlayer() == other && !profile.isAvatarState()
                && profile.canBeBloodbent() && (CoreAbility.getConfig().getBoolean(BASE + "CanBloodbendOtherBloodbenders")
                || !profile.canBloodbend());
    }

    static Location center(LivingEntity target) {
        return target.getBoundingBox().getCenter().toLocation(target.getWorld());
    }

    static boolean clear(BloodAbility cast, Location from, Location to) {
        return from.getWorld() == to.getWorld() && from.getWorld() == cast.getPlayer().getWorld()
                && AirMovementRoute.clear(cast, from, to.toVector().subtract(from.toVector()), .01);
    }

    /** Test the real body as well as the padded aim ray, so its padding cannot protrude through cover. */
    static boolean reachable(BloodAbility cast, LivingEntity target, double range) {
        Location eye = GeneralMethods.getBendingEye(cast.getPlayer());
        if (target.getWorld() != eye.getWorld()) return false;
        var box = target.getBoundingBox();
        Location nearest = new Location(eye.getWorld(), Math.clamp(eye.getX(), box.getMinX(), box.getMaxX()),
                Math.clamp(eye.getY(), box.getMinY(), box.getMaxY()), Math.clamp(eye.getZ(), box.getMinZ(), box.getMaxZ()));
        return nearest.distanceSquared(eye) <= range * range
                && (clear(cast, eye, nearest) || clear(cast, eye, center(target)));
    }

    /** Add looks past already held bodies. Kill can select only a body in the current group. */
    static LivingEntity select(BloodControl cast, double range, Predicate<LivingEntity> selectable) {
        Location eye = GeneralMethods.getBendingEye(cast.getPlayer());
        var hit = eye.getWorld().rayTraceEntities(eye, eye.getDirection(), range, .45, entity ->
                entity instanceof LivingEntity living && selectable.test(living) && eligible(cast, living));
        if (hit == null || !(hit.getHitEntity() instanceof LivingEntity target)
                || !clear(cast, eye, hit.getHitPosition().toLocation(eye.getWorld()))
                || !reachable(cast, target, range + .45)) return null;
        return target;
    }

    /** Keep the original close-focus cone. A nearer immune body cannot be used to aim through it. */
    static LivingEntity focus(BloodAbility cast, double range) {
        Player player = cast.getPlayer();
        Location eye = GeneralMethods.getBendingEye(player);
        Vector aim = eye.getDirection();
        LivingEntity nearest = null;
        double best = range * range;
        for (var entity : eye.getWorld().getNearbyEntities(eye, range, range, range)) {
            if (!(entity instanceof LivingEntity target) || target == player || target.isDead() || !target.isValid()
                    || target instanceof ArmorStand || !player.canSee(target)) continue;
            Location center = center(target);
            Vector delta = center.toVector().subtract(eye.toVector());
            double distance = delta.lengthSquared();
            if (distance > best) continue;
            double radius = Math.max(.8, target.getWidth() * .5);
            double along = Math.clamp(delta.dot(aim), 0, range);
            if (distance - along * along > radius * radius || !clear(cast, eye, center)) continue;
            best = distance;
            nearest = target;
        }
        return nearest != null && eligible(cast, nearest) ? nearest : null;
    }
}
