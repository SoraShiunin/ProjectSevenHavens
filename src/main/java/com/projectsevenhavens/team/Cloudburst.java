package com.projectsevenhavens.team;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.WaterPace;

/** A second punch by the air partner fixes the cloud in place and releases its water. */
public final class Cloudburst extends StormCloud {
    private static final Vector DROP = new Vector(0, -WaterPace.ATTACK.scale(.3), 0);
    private final List<Location> rain = new ArrayList<>();
    private boolean steering;
    private int falling;

    public Cloudburst(Player player) { super(player); }

    @Override protected ElementalPart charge() { return ElementalPart.AIR_SHOT; }

    @Override protected boolean acceptsPunch(Player actor) {
        return steering && actor == partner();
    }

    @Override protected void trigger(Player actor) {
        if (!permitted(cloud)) { remove(); return; }
        steering = false;
        WaterAbility.playWaterbendingSound(cloud);
        rain.add(cloud.clone());
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI * i / 6;
            double radius = (i & 1) == 0 ? .7 : 1.32;
            Location start = cloud.clone().add(radius * Math.cos(angle), 0, radius * Math.sin(angle));
            if (permitted(start) && AirMovementRoute.clear(this, partner(), cloud,
                    start.toVector().subtract(cloud.toVector()), .05) && !AirShield.blocksAttack(this, cloud, start))
                rain.add(start);
        }
    }

    @Override protected void storm(int age) {
        if (age == 1) {
            steering = true;
            ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.TEXT,
                    "Look to steer · Punch to release rain"), partner());
        }
        if (steering) {
            if (age > 120) { remove(); return; }
            steer();
            return;
        }
        // Each stream ends at its own first obstruction. One eave can shelter part of the footprint.
        rain.removeIf(front -> !fall(front));
        if (rain.isEmpty() || ++falling >= 16) remove();
    }

    private boolean fall(Location front) {
        if (!permitted(front)) return false;
        Location from = front.clone();
        boolean stopped = false;
        for (int n = 0; n < 4; n++) {
            Location next = front.clone().add(DROP);
            if (!permitted(next) || !AirMovementRoute.clear(this, partner(), front, DROP, .01)
                    || AirShield.blocksAttack(this, front, next)
                    || reactAt(next, ElementalPart.WATER_SHOT, DROP) || next.getBlock().isLiquid()) {
                stopped = true;
                break;
            }
            front.add(DROP);
            if (n % 2 == 0) front.getWorld().spawnParticle(Particle.RAIN, front, 3, .11, .13, .11, 0);
        }
        if (isRemoved()) return false;
        front.getWorld().spawnParticle(stopped ? Particle.SPLASH : Particle.FALLING_WATER, front,
                stopped ? 7 : 3, .14, .06, .14, .02);
        if (!from.equals(front)) hit(from, front, .26, 5);
        return !stopped && !isRemoved();
    }
}
