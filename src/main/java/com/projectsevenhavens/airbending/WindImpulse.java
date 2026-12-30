package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.function.BooleanSupplier;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.CastChecks;

/** A gust needs a clear path to its victim. Native collision owns the victim's travel after the push. */
public final class WindImpulse {
    private WindImpulse() {}

    public static boolean push(CoreAbility cast, LivingEntity target, Vector motion, BooleanSupplier ready,
                               BooleanSupplier pay) {
        Location source = cast.getPlayer().getLocation();
        Location before = target.getLocation();
        var gate322 = BloodGate.WindImpulse_push_gate1.observe(exposed(cast, target));
        if (gate322.probe == 2) gate322 = gate322.observe(AirMovementRoute.permitsImpulse(cast, target, motion));
        if (gate322.accept()) return false;
        return GeneralMethods.trySetVelocity(cast, target, motion, (body, adjusted) ->
                body == target && adjusted.lengthSquared() > .000001 && ready.getAsBoolean()
                        && exposed(cast, target) && AirMovementRoute.permitsImpulse(cast, target, adjusted)
                        && source.getWorld() == cast.getPlayer().getWorld() && before.getWorld() == target.getWorld()
                        && BloodRules.breeze_stable(source.distanceSquared(cast.getPlayer().getLocation()),
                                before.distanceSquared(target.getLocation()), adjusted.lengthSquared(), true)
                        && CastChecks.active(cast) && pay.getAsBoolean() && CastChecks.active(cast));
    }

    private static boolean exposed(CoreAbility cast, LivingEntity target) {
        var policy = BloodGate.WindImpulse_exposed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> GustContact.movable(cast, target);
                case 2 -> GustContact.clear(cast, cast.getPlayer().getEyeLocation(), GustContact.center(target), .08);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
}
