package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AvatarAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

/** Contact with a body still needs an unobstructed path, even within a large impact. */
final class AvatarContact {
    private AvatarContact() {}

    static boolean visible(AvatarAbility owner, Location source, LivingEntity target) {
        var gate356 = BloodGate.AvatarContact_visible_gate1.observe(target.getWorld() != source.getWorld());
        if (gate356.probe == 2) gate356 = gate356.observe(target.isValid());
        if (gate356.probe == 3) gate356 = gate356.observe(target.isDead());
        if (gate356.probe == 4) gate356 = gate356.observe(CastChecks.permitted(owner, source));
        if (gate356.probe == 5) gate356 = gate356.observe(CastChecks.permitted(owner, target.getLocation()));
        if (gate356.accept()) return false;
        Location point = target.getBoundingBox().getCenter().toLocation(target.getWorld());
        double[] ray = new double[6];
        double length = BloodRules.force_sight(source.getX(), source.getY(), source.getZ(),
                point.getX(), point.getY(), point.getZ(), ray);
        if (AirShield.blocksAttack(owner, source, point)) return false;
        var decision264 = BloodGate.AvatarContact_visible_decision1.observe(length == 0);
        if (decision264.probe == 2) decision264 = decision264.observe(BlockSource.clearAim(source, new Vector(ray[0], ray[1], ray[2]), length, null));
        if (decision264.probe == 3) decision264 = decision264.observe(AirMovementRoute.permitted(owner, source, new Vector(ray[3], ray[4], ray[5])));
        if (decision264.probe == 4) decision264 = decision264.observe(owner.isRemoved());
        return decision264.accept();
    }

    static boolean enemy(AvatarAbility owner, Location source, LivingEntity target) {
        var policy = BloodGate.AvatarContact_enemy;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Wilds.hostile(owner, target);
                case 2 -> visible(owner, source, target);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static boolean movable(LivingEntity target) {
        boolean immune = target.hasMetadata("BendingMovementImmunity");
        var decision265 = BloodGate.AvatarContact_movable_decision1.observe(immune);
        if (decision265.probe == 2) decision265 = decision265.observe(MovementHandler.isStopped(target));
        boolean stopped = decision265.accept();
        var decision266 = BloodGate.AvatarContact_movable_decision2.observe(immune);
        if (decision266.probe == 2) decision266 = decision266.observe(stopped);
        if (decision266.probe == 3) decision266 = decision266.observe(target.isInsideVehicle());
        boolean riding = decision266.accept();
        return BloodRules.force_movable(immune, stopped, riding,
                !immune && !stopped && !riding && !target.getPassengers().isEmpty());
    }

    static void push(AvatarAbility owner, Location contact, LivingEntity target, Vector velocity) {
        if (!movable(target)) return;
        double[] impulse = { velocity.getX(), velocity.getY(), velocity.getZ() };
        if (!BloodRules.tools_impulse(impulse)) return;
        velocity.setX(impulse[0]).setY(impulse[1]).setZ(impulse[2]);
        if (!CastChecks.canMove(owner, target, velocity)) return;
        Location before = target.getLocation();
        GeneralMethods.tryDirectMotion(owner, target, velocity, (actual, adjusted) ->
                actual == target && CastChecks.active(owner) && movable(target)
                        && (target == owner.getPlayer() || enemy(owner, contact, target))
                        && target.getLocation().equals(before) && CastChecks.canMove(owner, target, adjusted));
    }
}
