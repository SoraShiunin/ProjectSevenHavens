package com.projectsevenhavens.airbending;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.MainHand;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** Steerable, penetrating gust. Its widening three-strand wake is cosmetic only. */
public final class GaleGust extends AirAbility {
    private record Wake(Location center, Vector side, Vector up, long born) {}
    private final ArrayDeque<Wake> wake = new ArrayDeque<>();
    private Location point;
    private Vector direction;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute("Push") private double push;
    @Attribute(Attribute.DAMAGE) private double damage;
    private boolean ended;

    public GaleGust(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            Location eye = GeneralMethods.getBendingEye(player);
            direction = eye.getDirection();
            Location feet = GeneralMethods.getBendingPosition(player);
            point = GeneralMethods.getRightSide(feet, player.getMainHand() == MainHand.RIGHT ? .55 : -.55)
                    .add(0, 1.2, 0);
            range = Math.clamp(Wilds.number(this, "range", 5), 0, 128);
            cooldown = Wilds.cooldown(this, 1500);
            radius = Math.clamp(Wilds.number(this, "radius", 1), .2, 3);
            speed = Math.clamp(Wilds.number(this, "speed", 1), 0, 3);
            push = Math.clamp(Wilds.number(this, "push", 1), 0, 4);
            damage = Math.clamp(Wilds.number(this, "damage", 4), 0, 1000);
            if (speed <= 0 || point.distanceSquared(feet) > range * range
                    || !GustContact.clear(this, eye, point, .1)) return;
            start();
            if (!CastChecks.active(this)) return;
            radius = Math.clamp(radius, .2, 3);
            bPlayer.addCooldown(this);
        });
    }

    @Override public void progress() {
        range = Math.clamp(range, 0, 128);
        radius = Math.clamp(radius, .2, 3);
        if (getRunningTicks() > 180 || !CastChecks.maintain(this, false)
                || point.distanceSquared(player.getLocation()) > range * range) { remove(); return; }
        if (!ended) advance();
        if (isRemoved()) return;
        long age = getRunningTicks();
        wake.removeIf(w -> (age - w.born() + 1) * .12 > radius);
        for (Wake w : wake) {
            double elapsed = age - w.born();
            if (elapsed == 0) continue;
            for (int i = 0; i < 3; i++) {
                Location at = GustContact.orbit(w.center(), w.side(), w.up(), elapsed * .6 + i * Math.PI * 2 / 3, elapsed * .12);
                if (GustContact.visible(this, w.center(), at)) GustContact.cloud(at, 1, 0);
            }
        }
        if (ended && wake.isEmpty()) remove();
    }

    private void advance() {
        boolean steering = player.isSneaking();
        if (steering) {
            Vector aim = GeneralMethods.getBendingEye(player).getDirection();
            Vector blend = direction.clone().add(aim);
            direction = blend.lengthSquared() < 1e-8 ? aim : blend.normalize();
        }
        // The original uses the configured push speed while guiding the shot.
        double distance = Math.min(3, steering ? push : speed);
        if (!(distance > 0)) { ended = true; return; }
        int steps = (int) Math.ceil(distance / .25);
        Vector motion = direction.clone().multiply(distance / steps);
        Location start = point;
        Set<Integer> attempted = new HashSet<>();
        for (int i = 0; i < steps; i++) {
            Location next = point.clone().add(motion);
            if (!GustContact.clear(this, point, next, .1) || reactAt(next, motion)) { ended = true; break; }
            Location from = point;
            point = next;
            for (var body : ProjectileContact.between(this, from, next, radius)) {
                if (!(body instanceof LivingEntity living) || living == player || attempted.contains(living.getEntityId())
                        || !ProjectileContact.overlapsSphere(next, radius, living.getBoundingBox())
                        || !GustContact.exposed(this, point, living)) continue;
                attempted.add(living.getEntityId());
                if (DamageHandler.damageEntityConfirmed(living, damage, this) && !isRemoved()
                        && ProjectileContact.overlapsSphere(point, radius, living.getBoundingBox())
                        && GustContact.exposed(this, point, living)) {
                    if (push > 0) GustContact.push(this, living, direction.clone().multiply(Math.min(4, push)), () -> true);
                    if (Reaction.AIR_EXTINGUISHES_FIRE.enabled() && living.getFireTicks() > 0
                            && !isRemoved() && Wilds.hostile(this, living)) living.setFireTicks(0);
                }
                if (isRemoved()) return;
            }
        }
        if (isRemoved() || start == point) return;
        Vector side = GustContact.side(direction);
        Vector up = side.clone().crossProduct(direction).normalize();
        wake.addLast(new Wake(point, side, up, getRunningTicks()));
        if (wake.size() > 24) wake.removeFirst();
        GustContact.cloud(point, 3, .1);
        for (int i = 0; i < 9; i++) {
            Location at = GustContact.orbit(point, side, up, i * Math.PI * 2 / 9 + getRunningTicks() * .6, radius);
            if (GustContact.visible(this, point, at)) GustContact.cloud(at, 1, 0);
        }
    }

    @Override public String getName() { return "GaleGust"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, 1500); }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return isStarted() && !isRemoved() && !ended; }
    @Override public double getCollisionRadius() { return radius; }
    @Override public Location getLocation() { return point; }
    @Override public ElementalPart elementAt(Location at) { return ended ? ElementalPart.NONE : ElementalPart.AIR_SHOT; }
}
