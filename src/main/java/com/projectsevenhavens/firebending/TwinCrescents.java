package com.projectsevenhavens.firebending;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.util.BoundingBox;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** Two independently quenchable flame blades cross on the initial sight line. */
public final class TwinCrescents extends FlameCast implements HeldTechnique, ContactFields.Receiver {
    private static final double WIDTH = .24;
    private static final int MIDDLE = 3;
    private static final class Arc {
        final int side;
        final Location[] points = new Location[MIDDLE * 2 + 1];

        Arc(int side, Location start) {
            this.side = side;
            java.util.Arrays.fill(points, start);
        }
    }

    private final List<Arc> arcs = new ArrayList<>(2);
    private final Set<UUID> hit = new HashSet<>();
    private Location origin;
    private Vector forward, right, up;
    private double distance, focus, range, offset, speed, knockback;
    private int burn;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.DAMAGE) private double damage;

    public TwinCrescents(Player player) {
        super(player);
        range = number("range", 10, 2, 16);
        offset = number("offset", 1.35, .3, 3);
        speed = number("speed", .8, .1, 1.5);
        damage = number("damage", 6, 0, 100);
        burn = (int) number("burn", 40, 0, 200);
        knockback = number("knockback", .55, 0, 2);
        cooldown = Wilds.cooldown(this, 5000);
        if (!begin(true, () -> open(GeneralMethods.getBendingEye(player)))) return;
        Location eye = GeneralMethods.getBendingEye(player);
        forward = eye.getDirection();
        Vector flat = CastChecks.horizontal(player);
        right = new Vector(-flat.getZ(), 0, flat.getX());
        up = right.clone().crossProduct(forward).normalize();
        origin = eye.clone().subtract(0, .28, 0);
        at = origin.clone();
        if (!open(origin) || !clear(eye, origin)) { remove(); return; }
        // Sample the crosshair once. A moving target can still step out of the attack.
        focus = BlockSource.openReach(eye, forward, range);
        if (focus < .05) { remove(); return; }
        for (Entity candidate : ProjectileContact.between(this, eye, eye.clone().add(forward.clone().multiply(focus)), .05)) {
            if (!(candidate instanceof LivingEntity target) || !reachable(eye, target)) continue;
            Vector to = target.getBoundingBox().getCenter().subtract(eye.toVector());
            focus = Math.min(focus, Math.max(.1, to.dot(forward)));
            break;
        }
        if (!pay()) { remove(); return; }
        arcs.add(new Arc(-1, origin));
        arcs.add(new Arc(1, origin));
        bPlayer.addCooldown(this);
        if (!isRemoved()) {
            playFirebendingSound(origin);
            if (getConfig().getBoolean("Properties.Fire.PlaySound"))
                origin.getWorld().playSound(origin, Sound.ENTITY_BLAZE_SHOOT, .85f, .8f);
        }
    }

    @Override public boolean holding() { return false; }

    private Location blade(int side, int index, double spread, double growth) {
        double tip = (index - MIDDLE) / (double) MIDDLE;
        double curve = tip * tip * growth;
        return at.clone().add(right.clone().multiply(side * (spread - curve * .36)))
                .add(up.clone().multiply(tip * .88 * growth))
                .subtract(forward.clone().multiply(curve * .48));
    }

    private void flare(Location point, boolean impact) {
        playFirebendingParticles(point, impact ? 18 : 10, .16, .21, .16, .065);
        point.getWorld().spawnParticle(Particle.SMOKE, point, 4, .11, .13, .11, .03);
        if (getConfig().getBoolean("Properties.Fire.PlaySound"))
            point.getWorld().playSound(point, Sound.ITEM_FIRECHARGE_USE, impact ? .85f : .45f, impact ? .75f : 1.2f);
    }

    private void strike(LivingEntity target, Location point) {
        if (!reachable(point, target) || !hit.add(target.getUniqueId())) return;
        Location before = target.getLocation();
        if (!DamageHandler.damageEntityConfirmed(target, damage, this) || isRemoved()) return;
        flare(point, true);
        if (!target.getLocation().equals(before) || !Wilds.hostile(this, target)) return;
        if (burn > 0) FireDamageTimer.ignite(this, target, burn);
        if (knockback > 0 && !isRemoved() && target.getLocation().equals(before) && Wilds.hostile(this, target))
            CastChecks.move(this, target, forward.clone().multiply(knockback).setY(Math.min(.35, knockback * .4)));
    }

    private boolean advance(Arc arc, double spread, double growth) {
        // Sweep the same seven points that draw the crescent. A clipped tip cannot hit behind a wall.
        Location[] next = new Location[arc.points.length];
        BoundingBox bounds = null;
        for (int i = 0; i < next.length; i++) {
            Location previous = arc.points[i];
            if (previous == null) continue;
            Location point = blade(arc.side, i, spread, growth);
            Step result = step(previous, point, ElementalPart.FIRE_SHOT);
            if (isRemoved() || result == Step.WET || result == Step.DENIED) return false;
            if (result == Step.SOLID) {
                if (i == MIDDLE) { flare(previous, false); return false; }
                continue;
            }
            next[i] = point;
            if (bounds == null) bounds = BoundingBox.of(previous, point);
            else bounds.union(previous).union(point);
        }
        if (bounds == null) return false;
        var nearby = at.getWorld().getNearbyEntities(bounds.expand(WIDTH), GeneralMethods.getContactFilter(this));
        for (int i = 0; i < next.length; i++) {
            Location previous = arc.points[i], point = next[i];
            arc.points[i] = point;
            if (point == null) continue;
            playFirebendingParticles(point, i == MIDDLE ? 4 : 2, .065, .075, .065, .014);
            if (previous.distanceSquared(point) > .12)
                playFirebendingParticles(previous.clone().add(point).multiply(.5), 1, .045, .045, .045, .01);
            for (Entity candidate : nearby) {
                if (!(candidate instanceof LivingEntity target) || hit.contains(target.getUniqueId())
                        || !ProjectileContact.touches(previous, point, WIDTH, target.getBoundingBox())) continue;
                strike(target, point);
                if (isRemoved()) return false;
            }
        }
        return true;
    }

    @Override public void progress() {
        if (!paid || !CastChecks.maintain(this, false) || origin.getWorld() != player.getWorld()) { remove(); return; }
        ContactFields.forget(this);
        double previous = distance;
        distance = Math.min(range, distance + speed);
        // Keep a sample at the crossing even if it falls between two ordinary ticks.
        if (previous < focus && distance > focus) distance = focus;
        at = origin.clone().add(forward.clone().multiply(distance));
        double growth = Math.min(1, distance / 1.45);
        double spread = distance <= focus ? Math.min(offset, focus * .22) * Math.sin(Math.PI * distance / focus)
                : -Math.min(offset, (distance - focus) * .3);
        for (int i = arcs.size() - 1; i >= 0; i--) {
            Arc arc = arcs.get(i);
            if (!advance(arc, spread, growth)) arcs.remove(arc);
            if (isRemoved()) return;
        }
        if (distance == focus && arcs.size() == 2 && hit.isEmpty()) flare(at, false);
        if (arcs.isEmpty() || distance >= range) remove();
        else ContactFields.publish(this, getLocations(), WIDTH);
    }

    private Arc touching(Location point) {
        for (Arc arc : arcs) for (Location sample : arc.points)
            if (sample != null && point.getWorld() == sample.getWorld() && point.distanceSquared(sample) <= WIDTH * WIDTH) return arc;
        return null;
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        return paid && (reaction == Reaction.FIRE_ABSORPTION || reaction == Reaction.WATER_EXTINGUISHES_FIRE
                || reaction == Reaction.AIR_EXTINGUISHES_FIRE) && touching(where) != null;
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        if (!arcs.remove(touching(where))) return false;
        if (arcs.isEmpty()) remove();
        else ContactFields.publish(this, getLocations(), WIDTH);
        return true;
    }

    @Override public String getName() { return "TwinCrescents"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public List<Location> getLocations() {
        List<Location> points = new ArrayList<>(14);
        for (Arc arc : arcs) for (Location point : arc.points) if (point != null) points.add(point.clone());
        return points;
    }
    @Override public ElementalPart elementAt(Location loc) { return paid ? ElementalPart.FLAME : ElementalPart.NONE; }
}
