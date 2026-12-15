package com.projectsevenhavens.util;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.Ability;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Body contact with visible shots and bursts, independent of aim assist and ability clashes. */
public final class ProjectileContact {
    private static final double EPSILON = 1e-7;

    private ProjectileContact() {}

    /** Keep smaller configured hitboxes, but never let a search radius add invisible reach. */
    public static double radius(double configured, double visual) {
        return Double.isFinite(configured) ? Math.clamp(configured, 0, visual) : visual;
    }

    /** Unscoped geometry for callers without an ability. */
    public static List<Entity> inBlock(Block block, double configured) {
        return inBlock(null, block, configured);
    }

    /** Real block projectiles are drawn in grid cells, regardless of the fractional aiming point. */
    public static List<Entity> inBlock(Ability cast, Block block, double configured) {
        Location center = block.getLocation().add(.5, .5, .5);
        return between(cast, center, center, radius(configured, .5));
    }

    /** A round effect reaches the nearest point of the body, excluding the corners of its search box. */
    public static boolean overlapsSphere(Location center, double radius, BoundingBox body) {
        double x = center.getX() - Math.clamp(center.getX(), body.getMinX(), body.getMaxX());
        double y = center.getY() - Math.clamp(center.getY(), body.getMinY(), body.getMaxY());
        double z = center.getZ() - Math.clamp(center.getZ(), body.getMinZ(), body.getMaxZ());
        return Double.isFinite(radius) && radius >= 0 && x * x + y * y + z * z <= radius * radius;
    }

    private record Hit(Entity entity, double distanceSquared) {}

    /** Unscoped geometry for callers without an ability. */
    public static List<Entity> between(Location from, Location to, double halfExtent) {
        return between(null, from, to, halfExtent);
    }

    /** Filter before the sweep so a muzzle inside the caster never consumes the first hit. */
    public static List<Entity> between(Ability cast, Location from, Location to, double halfExtent) {
        if (from.getWorld() != to.getWorld() || !Double.isFinite(halfExtent) || halfExtent < 0) return List.of();
        var bounds = BoundingBox.of(from, to).expand(Math.max(EPSILON, halfExtent));
        var nearby = from.getWorld().getNearbyEntities(bounds, GeneralMethods.getContactFilter(cast));
        if (nearby.isEmpty()) return List.of();

        Vector start = from.toVector();
        Vector delta = to.toVector().subtract(start);
        double length = delta.length();
        List<Hit> contacts = new ArrayList<>();
        for (Entity entity : nearby) {
            double distance = contact(start, delta, length, halfExtent, entity.getBoundingBox());
            if (Double.isFinite(distance)) contacts.add(new Hit(entity, distance));
        }
        if (contacts.isEmpty()) return List.of();
        contacts.sort(Comparator.comparingDouble(Hit::distanceSquared).thenComparingInt(hit -> hit.entity().getEntityId()));
        return contacts.stream().map(Hit::entity).toList();
    }

    public static boolean touches(Location from, Location to, double halfExtent, BoundingBox target) {
        return Double.isFinite(entryDistanceSquared(from, to, halfExtent, target));
    }

    /** For shots that reuse a candidate list. A miss returns positive infinity. */
    public static double entryDistanceSquared(Location from, Location to, double halfExtent, BoundingBox target) {
        if (from.getWorld() != to.getWorld() || !Double.isFinite(halfExtent) || halfExtent < 0)
            return Double.POSITIVE_INFINITY;
        Vector start = from.toVector();
        Vector delta = to.toVector().subtract(start);
        return contact(start, delta, delta.length(), halfExtent, target);
    }

    private static double contact(Vector start, Vector delta, double length, double halfExtent, BoundingBox target) {
        // Expanding the target by the cube's half width turns the sweep into one finite ray.
        // Two faces resting against each other (e.g. a player standing on the block) do not overlap.
        BoundingBox box = target.clone().expand(Math.max(0, halfExtent - EPSILON));
        if (box.contains(start)) return 0;
        if (length <= EPSILON) return Double.POSITIVE_INFINITY;
        var hit = box.rayTrace(start, delta, length);
        return hit == null ? Double.POSITIVE_INFINITY : start.distanceSquared(hit.getHitPosition());
    }
}
