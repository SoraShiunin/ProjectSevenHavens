package com.projectsevenhavens.airbending;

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
        if (!exposed(cast, target) || !AirMovementRoute.permitsImpulse(cast, target, motion)) return false;
        return GeneralMethods.trySetVelocity(cast, target, motion, (body, adjusted) ->
                body == target && adjusted.lengthSquared() > .000001 && ready.getAsBoolean()
                        && exposed(cast, target) && AirMovementRoute.permitsImpulse(cast, target, adjusted)
                        && source.getWorld() == cast.getPlayer().getWorld() && before.getWorld() == target.getWorld()
                        && source.distanceSquared(cast.getPlayer().getLocation()) < .000001
                        && before.distanceSquared(target.getLocation()) < .000001
                        && CastChecks.active(cast) && pay.getAsBoolean() && CastChecks.active(cast));
    }

    private static boolean exposed(CoreAbility cast, LivingEntity target) {
        return GustContact.movable(cast, target)
                && GustContact.clear(cast, cast.getPlayer().getEyeLocation(), GustContact.center(target), .08);
    }
}
