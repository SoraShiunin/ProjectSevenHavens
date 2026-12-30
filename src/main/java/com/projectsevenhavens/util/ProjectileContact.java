package com.projectsevenhavens.util;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.Ability;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.util.BoundingBox;

/** Body contact with visible shots and bursts, independent of aim assist and ability clashes. */
public final class ProjectileContact {
    private ProjectileContact() {}

    /** Keep smaller configured hitboxes, but never let a search radius add invisible reach. */
    public static double radius(double configured, double visual) {
        return BloodRules.damage_radius(configured, visual);
    }

    /** Unscoped geometry for callers without an ability. */
    public static List<Entity> inBlock(Block block, double configured) {
        return inBlock(null, block, configured);
    }

    /** Real block projectiles are drawn in grid cells, regardless of the fractional aiming point. */
    public static List<Entity> inBlock(Ability cast, Block block, double configured) {
        Location center = block.getLocation().add(.5, .5, .5);
        return sweep(cast, center, center, configured, true);
    }

    /** A round effect reaches the nearest point of the body, excluding the corners of its search box. */
    public static boolean overlapsSphere(Location center, double radius, BoundingBox body) {
        return BloodRules.moving_sphere(center.getX(), center.getY(), center.getZ(), radius,
                body.getMinX(), body.getMinY(), body.getMinZ(), body.getMaxX(), body.getMaxY(), body.getMaxZ());
    }

    /** Unscoped geometry for callers without an ability. */
    public static List<Entity> between(Location from, Location to, double halfExtent) {
        return between(null, from, to, halfExtent);
    }

    /** Filter before the sweep so a muzzle inside the caster never consumes the first hit. */
    public static List<Entity> between(Ability cast, Location from, Location to, double halfExtent) {
        return sweep(cast, from, to, halfExtent, false);
    }

    private static List<Entity> sweep(Ability cast, Location from, Location to, double configured, boolean grid) {
        boolean sameWorld = from.getWorld() == to.getWorld();
        double[] query = {from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()};
        double halfExtent = BloodRules.flying_bounds(sameWorld, grid, configured, query);
        if (halfExtent < 0) return List.of();
        var bounds = new BoundingBox(query[0], query[1], query[2], query[3], query[4], query[5]);
        var nearby = from.getWorld().getNearbyEntities(bounds, GeneralMethods.getContactFilter(cast));
        if (nearby.isEmpty()) return List.of();

        Entity[] candidates = nearby.toArray(Entity[]::new);
        double[] rows = new double[Math.multiplyExact(7, candidates.length)];
        for (int i = 0, j = 0; i < candidates.length; i++) {
            var box = candidates[i].getBoundingBox();
            rows[j++] = box.getMinX();
            rows[j++] = box.getMinY();
            rows[j++] = box.getMinZ();
            rows[j++] = box.getMaxX();
            rows[j++] = box.getMaxY();
            rows[j++] = box.getMaxZ();
            rows[j++] = candidates[i].getEntityId();
        }
        int[] order = new int[candidates.length * 2];
        int hits = BloodRules.damage_sweep(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(),
                halfExtent, Double.POSITIVE_INFINITY, rows, order);
        if (hits < 0) throw new IllegalStateException("Invalid body contact batch");
        if (hits == 0) return List.of();
        var result = new ArrayList<Entity>(hits);
        for (int i = 0; i < hits; i++) result.add(candidates[order[i]]);
        return List.copyOf(result);
    }

    public static boolean touches(Location from, Location to, double halfExtent, BoundingBox target) {
        return Double.isFinite(entryDistanceSquared(from, to, halfExtent, target));
    }

    /** For shots that reuse a candidate list. A miss returns positive infinity. */
    public static double entryDistanceSquared(Location from, Location to, double halfExtent, BoundingBox target) {
        var effectGate449 = BloodGate.ProjectileContact_entryDistanceSquared_effect1.observe(from.getWorld() != to.getWorld());
        if (effectGate449.probe == 2) effectGate449 = effectGate449.observe(Double.isFinite(halfExtent));
        if (effectGate449.probe == 3) effectGate449 = effectGate449.observe(halfExtent < 0);
        if (effectGate449.accept())
            return Double.POSITIVE_INFINITY;
        return BloodRules.damage_entry(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(),
                halfExtent, target.getMinX(), target.getMinY(), target.getMinZ(),
                target.getMaxX(), target.getMaxY(), target.getMaxZ(), Double.POSITIVE_INFINITY);
    }
}
