package com.projectsevenhavens.avatar;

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
        if (target.getWorld() != source.getWorld() || !target.isValid() || target.isDead()
                || !CastChecks.permitted(owner, source) || !CastChecks.permitted(owner, target.getLocation())) return false;
        Location point = target.getBoundingBox().getCenter().toLocation(target.getWorld());
        Vector delta = point.toVector().subtract(source.toVector());
        return !AirShield.blocksAttack(owner, source, point)
                && (delta.lengthSquared() < .000001 || BlockSource.clearAim(source, delta.clone().normalize(), delta.length(), null)
                && AirMovementRoute.permitted(owner, source, delta)) && !owner.isRemoved();
    }

    static boolean enemy(AvatarAbility owner, Location source, LivingEntity target) {
        return Wilds.hostile(owner, target) && visible(owner, source, target);
    }

    static boolean movable(LivingEntity target) {
        return !target.hasMetadata("BendingMovementImmunity") && !MovementHandler.isStopped(target)
                && !target.isInsideVehicle() && target.getPassengers().isEmpty();
    }

    static void push(AvatarAbility owner, Location contact, LivingEntity target, Vector velocity) {
        if (!movable(target) || !Double.isFinite(velocity.lengthSquared()) || velocity.lengthSquared() < .000001) return;
        if (velocity.lengthSquared() > 25) velocity.normalize().multiply(4.99);
        if (!CastChecks.canMove(owner, target, velocity)) return;
        Location before = target.getLocation();
        GeneralMethods.tryDirectMotion(owner, target, velocity, (actual, adjusted) ->
                actual == target && CastChecks.active(owner) && movable(target)
                        && (target == owner.getPlayer() || enemy(owner, contact, target))
                        && target.getLocation().equals(before) && CastChecks.canMove(owner, target, adjusted));
    }
}
