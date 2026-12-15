package com.projectsevenhavens.airbending;

import java.util.function.BooleanSupplier;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.wilds.Wilds;

/** Sweep the terrain separately from body contact and check event-adjusted motion again. */
final class GustContact {
    private GustContact() {}

    static boolean clear(CoreAbility cast, Location from, Location to, double width) {
        if (cast.isRemoved() || from.getWorld() != to.getWorld() || from.getWorld() != cast.getPlayer().getWorld()) return false;
        Vector path = to.toVector().subtract(from.toVector());
        if (!AirMovementRoute.clearGust(cast, from, path, width)) return false;
        // A thin pane can fall between two samples of a narrow, fast shot.
        double length = path.length();
        if (width < .1 && length > .001 && BlockSource.openReach(from, path, length) < length) return false;
        return !AirShield.blocksAttack(cast, from, to) && !FireShield.isWithinShield(to, cast.getPlayer())
                && !cast.isRemoved();
    }

    static Location center(LivingEntity target) {
        return target.getBoundingBox().getCenter().toLocation(target.getWorld());
    }

    static boolean exposed(CoreAbility cast, Location at, LivingEntity target) {
        return GeneralMethods.getEntityFilter().test(target) && Wilds.hostile(cast, target)
                && clear(cast, at, center(target), .02);
    }

    static boolean movable(CoreAbility cast, LivingEntity target) {
        return GeneralMethods.getEntityFilter().test(target)
                && !target.hasMetadata("BendingMovementImmunity") && !MovementHandler.isStopped(target)
                && !target.isInsideVehicle() && target.getPassengers().isEmpty() && Wilds.hostile(cast, target);
    }

    /** A detached gust can reach a target after the caster moves out of view. */
    static boolean push(CoreAbility cast, LivingEntity target, Vector velocity, BooleanSupplier commit) {
        if (!movable(cast, target) || !CastChecks.active(cast) || !GeneralMethods.isFinite(velocity)) return false;
        Location before = target.getLocation();
        boolean stationary = velocity.lengthSquared() <= .000001;
        return GeneralMethods.trySetVelocity(cast, target, velocity, (entity, actual) ->
                entity == target && CastChecks.active(cast) && movable(cast, target)
                && (actual.lengthSquared() > .000001 || stationary)
                && before.getWorld() == target.getWorld() && target.getLocation().distanceSquared(before) < .000001
                && AirMovementRoute.permitsImpulse(cast, target, actual) && !cast.isRemoved()
                && commit.getAsBoolean() && CastChecks.active(cast));
    }

    static boolean visible(CoreAbility cast, Location center, Location at) {
        if (!CastChecks.permitted(cast, at) || !at.getBlock().isPassable() || at.getWorld() != center.getWorld()) return false;
        Vector path = at.toVector().subtract(center.toVector());
        double distance = path.length();
        return distance < .001 || BlockSource.openReach(center, path, distance) >= distance;
    }

    static Vector side(Vector direction) {
        Vector lateral = direction.clone().crossProduct(new Vector(0, 1, 0));
        return lateral.lengthSquared() < 1e-8 ? new Vector(1, 0, 0) : lateral.normalize();
    }

    static Location orbit(Location point, Vector side, Vector up, double angle, double radius) {
        return point.clone().add(side.clone().multiply(radius * Math.cos(angle)))
                .add(up.clone().multiply(radius * Math.sin(angle)));
    }

    static void cloud(Location point, int count, double width) {
        point.getWorld().spawnParticle(Particle.CLOUD, point, count, width, width, width, 0);
    }
}
