package com.projectsevenhavens.airbending;

import com.projectsevenhavens.interaction.EffectTravel;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.util.ChatUtil;

/** A stationary current. It owns no terrain and does not participate in gust or ability collisions. */
public final class Crosswind extends AirAbility {
    private static final String CONFIG = "Abilities.Air.Crosswind.";
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double reach;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute("Length") private double maximum;
    @Attribute("Strength") private double strength;
    private double length, activeLength;
    private int duration, slot;
    private Location start, end;
    private Vector axis;
    private long placedAt;
    private boolean placing;

    public static void punch(Player player) {
        Crosswind current = getAbility(player, Crosswind.class);
        if (current == null) new Crosswind(player);
        else if (current.selecting()) current.place();
    }

    public static void cancelSelection(Player player) {
        Crosswind current = getAbility(player, Crosswind.class);
        if (current != null && current.selecting()) current.remove();
    }

    public Crosswind(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 4500));
            duration = CastChecks.ticks(CONFIG + "Duration", 6000, 600);
            reach = CastChecks.number(CONFIG + "SelectRange", 12, 1, 24);
            maximum = CastChecks.number(CONFIG + "Length", 12, 1, 24);
            radius = CastChecks.number(CONFIG + "Radius", 1.5, .25, 3);
            strength = CastChecks.number(CONFIG + "Strength", .32, .03, 1.4);
            slot = bPlayer.getCurrentSlot() + 1;
            start = AirMovementRoute.aimGust(player, getName(), reach);
            if (!CastChecks.permitted(this, start) || start.distanceSquared(GeneralMethods.getBendingEye(player)) < .16) return;
            start(false);
            if (CastChecks.active(this)) {
                ChatUtil.castStarted(this);
                playAirbendingParticles(start, 8, .14, .14, .14);
            }
        });
    }

    public boolean selecting() { return end == null && !isRemoved(); }

    private boolean selectionValid() {
        return bPlayer.getCurrentSlot() + 1 == slot && CastChecks.maintain(this, true)
                && CastChecks.permitted(this, start) && getRunningTicks() < 120
                && player.getLocation().distanceSquared(start) < (reach + 3) * (reach + 3);
    }

    private void place() {
        if (placing || !selecting()) return;
        placing = true;
        try {
            if (!selectionValid()) { remove(); return; }
            Location chosen = AirMovementRoute.aimGust(player, getName(), reach);
            Vector span = chosen.toVector().subtract(start.toVector());
            if (!Double.isFinite(span.lengthSquared()) || span.lengthSquared() < .64) return;
            double size = Math.min(span.length(), Math.clamp(maximum, 1, 24));
            span.normalize().multiply(size);
            if (!AirMovementRoute.clearGust(this, start, span, .015) || !selectionValid()) {
                ChatUtil.castProtected(player, this);
                return;
            }
            if (!CastChecks.pay(this)) { remove(); return; }
            length = size;
            end = start.clone().add(span);
            axis = span.normalize();
            placedAt = getRunningTicks();
            bPlayer.addCooldown(this);
            playAirbendingSound(start);
        } finally {
            placing = false;
        }
    }

    private boolean eligible(Entity object) {
        if (!PhysicalObjects.loose(object) || object.getWorld() != start.getWorld()) return false;
        Object owner = object instanceof org.bukkit.entity.Projectile missile ? missile.getShooter()
                : object instanceof org.bukkit.entity.TNTPrimed primed ? primed.getSource() : null;
        return !(owner instanceof Player actor) || actor == player || AirWallImpact.allowed(this, actor);
    }

    private boolean inside(Entity object) {
        if (!eligible(object)) return false;
        double length = activeLength;
        Vector center = object.getBoundingBox().getCenter();
        Vector delta = center.clone().subtract(start.toVector());
        double t = delta.dot(axis);
        Vector lateral = delta.clone().subtract(axis.clone().multiply(t));
        if (!(t >= 0 && t <= length && lateral.lengthSquared() <= radius * radius)) {
            // A fast projectile may pass entirely through the current between successive samples.
            if (!(object instanceof org.bukkit.entity.Projectile)) return false;
            Vector v = object.getVelocity();
            if (!Double.isFinite(v.lengthSquared()) || v.lengthSquared() > 25) return false;
            double drift = v.dot(axis);
            Vector side = v.clone().subtract(axis.clone().multiply(drift));
            double first = 0, last = 1;
            if (Math.abs(drift) > 1e-8) {
                double a = -t / drift, b = (length - t) / drift;
                first = Math.max(0, Math.min(a,b));
                last = Math.min(1, Math.max(a,b));
                if (first > last) return false;
            } else if (t < 0 || t > length) return false;
            double when = side.lengthSquared() < 1e-8 ? first
                    : Math.clamp(-lateral.dot(side) / side.lengthSquared(), first, last);
            lateral.add(side.multiply(when));
            if (lateral.lengthSquared() > radius * radius
                    || !AirMovementRoute.clearGust(this, center.toLocation(start.getWorld()), v.multiply(when), .01)) return false;
            t += drift * when;
        }
        Location near = start.clone().add(axis.clone().multiply(t));
        return CastChecks.permitted(this, object.getLocation()) && AirMovementRoute.clearGust(this, near, lateral, .01);
    }

    private void carry(Entity object) {
        if (!inside(object)) return;
        Vector current = object.getVelocity();
        double gain = Math.min(Math.clamp(strength, .03, 1.4), 1.6 - current.dot(axis));
        if (gain <= 0) return;
        Vector push = current.add(axis.clone().multiply(gain));
        if (push.lengthSquared() > 25) push.normalize().multiply(5);
        // Item origins often sit on the floor. Trace the center, leaving collisions and drag to the game.
        Location before = object.getLocation();
        GeneralMethods.trySetVelocity(this, object, push, (affected, actual) ->
                affected == object && CastChecks.active(this) && actual.lengthSquared() <= 25
                        && inside(object) && object.getLocation().distanceSquared(before) < .000001
                        && AirMovementRoute.permitsImpulse(this, object, actual)
                        && AirMovementRoute.clearGust(this, object.getBoundingBox().getCenter().toLocation(start.getWorld()),
                                actual, .01) && !isRemoved() && PhysicalObjects.loose(object));
    }

    @Override public void progress() {
        if (selecting()) {
            if (!selectionValid()) remove();
            else if (getRunningTicks() % 3 == 0) playAirbendingParticles(start, 3, .11, .11, .11);
            return;
        }
        long tick = getRunningTicks() - placedAt;
        if (tick >= duration || !CastChecks.maintain(this, false) || !CastChecks.permitted(this, start)
                || !AirMovementRoute.clearGust(this, start, axis.clone().multiply(length), .015)) { remove(); return; }
        radius = Math.clamp(radius, .25, 3);
        activeLength = EffectTravel.reach(tick, 1.3, length);
        if (activeLength == 0) return;
        Location tip = start.clone().add(axis.clone().multiply(activeLength));
        if (activeLength < length) playAirbendingParticles(tip, 2, .08, .08, .08);
        BoundingBox bounds = BoundingBox.of(start, tip).expand(radius);
        BoundingBox sweep = bounds.clone().expand(5);
        int budget = 96;
        for (Entity entity : start.getWorld().getNearbyEntities(sweep, object ->
                (object instanceof org.bukkit.entity.Projectile || bounds.overlaps(object.getBoundingBox()))
                        && PhysicalObjects.loose(object))) {
            if (isRemoved() || --budget < 0) break;
            carry(entity);
        }
        if (isRemoved()) return;
        for (double d = (tick % 6) * .28; d <= activeLength; d += 1.68) {
            Location pulse = start.clone().add(axis.clone().multiply(d));
            playAirbendingParticles(pulse, 2, radius * .28, radius * .28, radius * .28);
        }
        if (tick % 16 == 0) playAirbendingSound(tip);
    }

    public Location getEnd() { return end == null ? null : end.clone(); }
    @Override public String getName() { return "Crosswind"; }
    @Override public Location getLocation() { return start == null ? null : start.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
