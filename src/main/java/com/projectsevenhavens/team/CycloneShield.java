package com.projectsevenhavens.team;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirWallImpact;
import com.projectsevenhavens.region.RegionProtection;

/** The original guard's eye stays fixed when its casters move. Friendly fire can leave the shell. */
public final class CycloneShield extends TeamWind {
    private static final double RADIUS = 6;

    public CycloneShield(Player player) { super(player); }

    @Override protected boolean prepare() {
        center = player.getEyeLocation();
        // The guard's equator is sampled at foot level. Keep the route just above the floor.
        return open(center) && reachable(contact().add(0, .1, 0));
    }

    /** Test the closest point of the whole step, including shots crossing the entire sphere in a tick. */
    public static boolean blocksAttack(CoreAbility attack, Location from, Location to) {
        var shields = getAbilities(CycloneShield.class);
        if (shields.isEmpty() || from.getWorld() != to.getWorld() || attack.getPlayer() == null) return false;
        Vector step = to.toVector().subtract(from.toVector());
        double length = step.lengthSquared();
        for (CycloneShield shield : shields) {
            if (shield.center == null || shield.center.getWorld() != from.getWorld() || shield == attack
                    || shield.isRemoved() || !shield.holdingChannel()) continue;
            Vector offset = shield.center.toVector().subtract(from.toVector());
            double t = length < 1e-8 ? 0 : Math.clamp(offset.dot(step) / length, 0, 1);
            Location hit = from.clone().add(step.clone().multiply(t));
            if (hit.distanceSquared(shield.center) <= RADIUS * RADIUS && !shield.allied(attack.getPlayer())
                    && shield.open(hit) && !RegionProtection.isRegionProtected(attack, hit)
                    && shield.reachable(hit)) return true;
        }
        return false;
    }

    @Override protected boolean eligibleTarget(Entity target) {
        if (!(target instanceof Projectile shot)) return super.eligibleTarget(target);
        return !shot.isOnGround() && AirWallImpact.opposingProjectile(this, shot)
                && !(shot.getShooter() instanceof Entity shooter && allied(shooter));
    }

    @Override protected void advance(int tick) {
        if (!open(center)) { remove(); return; }
        int considered = 0;
        for (Entity target : center.getWorld().getNearbyEntities(center, RADIUS, RADIUS, RADIUS)) {
            if (isRemoved()) break;
            if (!eligibleTarget(target)) continue;
            Location at = target.getBoundingBox().getCenter().toLocation(center.getWorld());
            if (center.distanceSquared(at) > RADIUS * RADIUS) continue;
            Vector outward = at.toVector().subtract(center.toVector());
            if (target instanceof Projectile) {
                Vector flight = target.getVelocity();
                if (flight.dot(outward) > 0 || flight.lengthSquared() < .0001) continue;
                if (outward.lengthSquared() < .0001) outward = flight.clone().multiply(-1);
                outward.normalize().multiply(Math.clamp(flight.length(), 1, 3));
            } else {
                outward.setY(0);
                if (outward.lengthSquared() < .0001) outward.setX(1);
                outward.normalize().rotateAroundY(.38).multiply(.95).setY(.16);
            }
            if (++considered > 128) break;
            if (open(at) && reachable(at) && push(target, outward)) target.setFallDistance(0);
        }
        spiral(tick, RADIUS, RADIUS * 2, false);
    }
}
