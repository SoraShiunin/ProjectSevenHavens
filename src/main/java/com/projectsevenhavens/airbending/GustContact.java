package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        var gate267 = BloodGate.GustContact_clear_gate1.observe(cast.isRemoved());
        if (gate267.probe == 2) gate267 = gate267.observe(from.getWorld() != to.getWorld());
        if (gate267.probe == 3) gate267 = gate267.observe(from.getWorld() != cast.getPlayer().getWorld());
        if (gate267.accept()) return false;
        Vector path = to.toVector().subtract(from.toVector());
        if (!AirMovementRoute.clearGust(cast, from, path, width)) return false;
        // A thin pane can fall between two samples of a narrow, fast shot.
        double length = BloodRules.pressure_ray(false, width, path.getX(), path.getY(), path.getZ());
        var gate268 = BloodGate.GustContact_clear_gate2.observe(length >= 0);
        if (gate268.probe == 2) gate268 = gate268.observe(BlockSource.openReach(from, path, length) < length);
        if (gate268.accept()) return false;
        var decision159 = BloodGate.GustContact_clear_decision1.observe(AirShield.blocksAttack(cast, from, to));
        if (decision159.probe == 2) decision159 = decision159.observe(FireShield.isWithinShield(to, cast.getPlayer()));
        if (decision159.probe == 3) decision159 = decision159.observe(cast.isRemoved());
        return decision159.accept();
    }

    static Location center(LivingEntity target) {
        return target.getBoundingBox().getCenter().toLocation(target.getWorld());
    }

    static boolean exposed(CoreAbility cast, Location at, LivingEntity target) {
        var policy = BloodGate.GustContact_exposed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> GeneralMethods.getEntityFilter().test(target);
                case 2 -> Wilds.hostile(cast, target);
                case 3 -> clear(cast, at, center(target), .02);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static boolean movable(CoreAbility cast, LivingEntity target) {
        if (!GeneralMethods.getEntityFilter().test(target)) return false;
        boolean immune = target.hasMetadata("BendingMovementImmunity");
        var decision160 = BloodGate.GustContact_movable_decision1.observe(immune);
        if (decision160.probe == 2) decision160 = decision160.observe(MovementHandler.isStopped(target));
        boolean stopped = decision160.accept();
        var decision161 = BloodGate.GustContact_movable_decision2.observe(immune);
        if (decision161.probe == 2) decision161 = decision161.observe(stopped);
        if (decision161.probe == 3) decision161 = decision161.observe(target.isInsideVehicle());
        boolean riding = decision161.accept();
        var decision162 = BloodGate.GustContact_movable_decision3.observe(immune);
        if (decision162.probe == 2) decision162 = decision162.observe(stopped);
        if (decision162.probe == 3) decision162 = decision162.observe(riding);
        if (decision162.probe == 4) decision162 = decision162.observe(target.getPassengers().isEmpty());
        boolean carrying = decision162.accept();
        var decision163 = BloodGate.GustContact_movable_decision4.observe(BloodRules.pressure_mobile(immune, stopped, riding, carrying));
        if (decision163.probe == 2) decision163 = decision163.observe(Wilds.hostile(cast, target));
        return decision163.accept();
    }

    /** A detached gust can reach a target after the caster moves out of view. */
    static boolean push(CoreAbility cast, LivingEntity target, Vector velocity, BooleanSupplier commit) {
        var gate269 = BloodGate.GustContact_push_gate1.observe(movable(cast, target));
        if (gate269.probe == 2) gate269 = gate269.observe(CastChecks.active(cast));
        if (gate269.probe == 3) gate269 = gate269.observe(GeneralMethods.isFinite(velocity));
        if (gate269.accept()) return false;
        Location before = target.getLocation();
        double requested = velocity.lengthSquared();
        return GeneralMethods.trySetVelocity(cast, target, velocity, (entity, actual) ->
                entity == target && CastChecks.active(cast) && movable(cast, target)
                && before.getWorld() == target.getWorld()
                && BloodRules.finalduration_stable(requested, target.getLocation().distanceSquared(before),
                        actual.getX(), actual.getY(), actual.getZ())
                && AirMovementRoute.permitsImpulse(cast, target, actual) && !cast.isRemoved()
                && commit.getAsBoolean() && CastChecks.active(cast));
    }

    static boolean visible(CoreAbility cast, Location center, Location at) {
        var gate270 = BloodGate.GustContact_visible_gate1.observe(CastChecks.permitted(cast, at));
        if (gate270.probe == 2) gate270 = gate270.observe(at.getBlock().isPassable());
        if (gate270.probe == 3) gate270 = gate270.observe(at.getWorld() != center.getWorld());
        if (gate270.accept()) return false;
        Vector path = at.toVector().subtract(center.toVector());
        double distance = BloodRules.pressure_ray(true, 0, path.getX(), path.getY(), path.getZ());
        var decision164 = BloodGate.GustContact_visible_decision1.observe(distance < 0);
        if (decision164.probe == 2) decision164 = decision164.observe(BlockSource.openReach(center, path, distance) >= distance);
        return decision164.accept();
    }

    static Vector side(Vector direction) {
        double[] side = { direction.getX(), direction.getY(), direction.getZ() };
        BloodRules.breeze_lateral(side);
        return new Vector(side[0], side[1], side[2]);
    }

    static Vector[] basis(Vector direction) {
        double[] axes = new double[6];
        BloodRules.pressure_basis(direction.getX(), direction.getY(), direction.getZ(), axes);
        return new Vector[] {new Vector(axes[0], axes[1], axes[2]), new Vector(axes[3], axes[4], axes[5])};
    }

    static double[] orbits(Vector side, Vector up, double[] angles, int start, int count, double radius) {
        double[] trig = new double[count*2], path = new double[count*6];
        for (int i = 0; i < count; i++) {
            trig[2*i] = Math.cos(angles[start+i]);
            trig[2*i+1] = Math.sin(angles[start+i]);
        }
        BloodRules.pressure_orbits(side.getX(), side.getY(), side.getZ(),
                up.getX(), up.getY(), up.getZ(), radius, trig, path);
        return path;
    }

    static Location sample(Location point, double[] path, int index) {
        int i = 6*index;
        return point.clone().add(path[i], path[i+1], path[i+2]).add(path[i+3], path[i+4], path[i+5]);
    }

    static Location orbit(Location point, Vector side, Vector up, double angle, double radius) {
        return sample(point, orbits(side, up, new double[]{angle}, 0, 1, radius), 0);
    }

    static void cloud(Location point, int count, double width) {
        point.getWorld().spawnParticle(Particle.CLOUD, point, count, width, width, width, 0);
    }
}
