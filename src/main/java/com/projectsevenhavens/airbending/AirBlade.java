// AirBlade's vertical crescent follows the original JedCore move.
package com.projectsevenhavens.airbending;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** A forward-facing vertical crescent. Occluded points never supply a hit or a clash. */
public final class AirBlade extends AirAbility {
    private static final int POINTS = 23;
    private final Location[] previous = new Location[POINTS];
    private final List<Location> arc = new ArrayList<>(POINTS);
    private Location center;
    private Vector forward;
    private Vector up;
    private double distance;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.DAMAGE) private double damage;
    private double reach;
    private double clashRadius;

    public AirBlade(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            center = GeneralMethods.getBendingEye(player);
            forward = center.getDirection();
            up = GustContact.side(forward).crossProduct(forward).normalize();
            range = Math.clamp(Wilds.number(this, "range", 6), 0, 128);
            damage = Math.clamp(Wilds.number(this, "damage", 3), 0, 1000);
            cooldown = Wilds.cooldown(this, 700);
            reach = ProjectileContact.radius(Wilds.number(this, "collision-radius", 1), .5);
            clashRadius = Math.clamp(Wilds.number(this, "ability-radius", 1), .1, 3);
            if (range <= 1 || !GustContact.clear(this, center, center.clone().add(forward), .05)) return;
            start();
            if (CastChecks.active(this)) bPlayer.addCooldown(this);
        });
    }

    @Override public void progress() {
        if (getRunningTicks() > 65 || !CastChecks.maintain(this, false)) { remove(); return; }
        // The first of the original two one-block advances owns contact with new cells.
        for (int step = 0; step < 2; step++) {
            if (++distance >= Math.min(128, range)) { remove(); return; }
            Location next = center.clone().add(forward);
            if (!GustContact.clear(this, center, next, .05)) { remove(); return; }
            Location start = center;
            center = next;
            if (getConfig().getBoolean("Properties.Air.PlaySound")) {
                center.getWorld().playSound(center, Sound.ENTITY_BREEZE_SHOOT, .4f, 1);
            }
            if (!sweep(start, step == 0)) { remove(); return; }
        }
    }

    private boolean sweep(Location start, boolean contact) {
        double growth = Math.min(6, 1 + .125 * distance);
        double bounds = growth + 2;
        var targets = contact ? center.getWorld().getNearbyEntities(center, bounds, bounds, bounds,
                entity -> entity instanceof LivingEntity && entity != player) : List.of();
        Set<Integer> attempted = new HashSet<>();
        Location last = center;
        arc.clear();
        for (int i = 0; i < POINTS; i++) {
            double angle = -Math.PI / 2 + i * Math.PI / (POINTS - 1);
            Location point = GustContact.orbit(center, forward, up, angle, growth);
            Location from = previous[i] == null ? start : previous[i];
            previous[i] = null;
            if (!GustContact.clear(this, center, point, .05) || !GustContact.clear(this, from, point, .05)) continue;
            if (reactAlong(from, point.toVector().subtract(from.toVector())) || isRemoved()) return false;
            previous[i] = point;
            arc.add(point);
            if (i % 4 == 0) point.getWorld().spawnParticle(Particle.SWEEP_ATTACK, point, 1, 0, 0, 0, 0);
            else if (i % 2 == 0) GustContact.cloud(point, 1, 0);

            if (!contact || last.getBlockX() == point.getBlockX() && last.getBlockY() == point.getBlockY()
                    && last.getBlockZ() == point.getBlockZ()) continue;
            last = point;
            for (var entity : targets) {
                if (!(entity instanceof LivingEntity living) || attempted.contains(living.getEntityId())
                        || !ProjectileContact.touches(from, point, reach, living.getBoundingBox())
                        || !GustContact.exposed(this, point, living)) continue;
                attempted.add(living.getEntityId());
                if (DamageHandler.damageEntityConfirmed(living, damage, this) || isRemoved()) return false;
            }
        }
        return !arc.isEmpty() && !isRemoved();
    }

    @Override public String getName() { return "AirBlade"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, 700); }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public Location getLocation() { return center; }
    @Override public List<Location> getLocations() { return isCollidable() ? List.copyOf(arc) : List.of(); }
    @Override public boolean isCollidable() { return isStarted() && !isRemoved() && !arc.isEmpty(); }
    @Override public double getCollisionRadius() { return clashRadius; }
    @Override public ElementalPart elementAt(Location at) { return ElementalPart.AIR_SHOT; }
}
