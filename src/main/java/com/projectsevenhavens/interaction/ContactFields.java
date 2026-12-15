package com.projectsevenhavens.interaction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.util.BlockSource;

/**
 * Small, local receivers for swept projectiles and material changes. Register only real
 * contact volumes. Projectiles sample these along their existing, obstruction-checked paths.
 */
public final class ContactFields {
    private ContactFields() {}

    public interface Receiver {
        /** Separate parts of a single cast can expose different materials and contact radii. */
        default ElementalPart material(CoreAbility cast, Location point) { return cast.elementAt(point); }
        /** Called before and after the cancellable event. Must not spend or remove anything. */
        boolean accepts(Reaction reaction, CoreAbility source, Location contact);
        /** Fragile contacts can be interrupted even when the incoming effect is a held cast. */
        default boolean breaksOn(Reaction reaction) { return false; }
        /** Return true only if the receiver actually used the contact. */
        boolean receive(Reaction reaction, CoreAbility source, Location contact);
    }

    private record Cell(UUID world, int x, int z) {}
    private record Field(CoreAbility cast, Receiver target, List<Location> centers, double radius,
                         Set<Cell> cells) {
        Location nearest(Location point) {
            Location best = null;
            double distance = radius * radius;
            for (Location center : centers) {
                if (center.getWorld() != point.getWorld()) continue;
                double d = center.distanceSquared(point);
                if (d <= distance) { best = center; distance = d; }
            }
            return best;
        }
    }

    private static final Map<Cell, List<Field>> INDEX = new HashMap<>();
    private static final Map<CoreAbility, Set<Field>> FIELDS = new IdentityHashMap<>();
    private static final Set<Field> RESOLVING = java.util.Collections.newSetFromMap(new IdentityHashMap<>());

    public static <T extends CoreAbility & Receiver> void publish(T cast, Collection<Location> points, double radius) {
        forget(cast);
        attach(cast, cast, points, radius);
    }

    /** Add one moving contact group to the owner's entry. All groups retire together on removal. */
    public static void attach(CoreAbility cast, Receiver target, Collection<Location> points, double radius) {
        if (!CastChecks.active(cast) || target == null || points.isEmpty() || points.size() > 576
                || !Double.isFinite(radius) || radius <= 0 || radius > 16) return;
        Set<Cell> cells = new HashSet<>();
        List<Location> centers = new ArrayList<>();
        for (Location point : points) {
            if (!BlockSource.loaded(point) || point.getWorld() != cast.getPlayer().getWorld()) continue;
            centers.add(point.clone());
            for (int x = Location.locToBlock(point.getX() - radius) >> 4; x <= Location.locToBlock(point.getX() + radius) >> 4; x++)
                for (int z = Location.locToBlock(point.getZ() - radius) >> 4; z <= Location.locToBlock(point.getZ() + radius) >> 4; z++)
                    cells.add(new Cell(point.getWorld().getUID(), x, z));
        }
        if (centers.isEmpty()) return;
        var groups = FIELDS.computeIfAbsent(cast, key -> java.util.Collections.newSetFromMap(new IdentityHashMap<>()));
        if (groups.size() >= 16) return;
        Field field = new Field(cast, target, centers, radius, cells);
        groups.add(field);
        for (Cell key : cells) INDEX.computeIfAbsent(key, k -> new ArrayList<>()).add(field);
    }

    private static final Receiver WATER_SCREEN = new Receiver() {
        @Override public ElementalPart material(CoreAbility cast, Location point) {
            if (!BlockSource.loaded(point) || point.getBlock().getType() != org.bukkit.Material.WATER) return ElementalPart.NONE;
            var layer = com.projectsevenhavens.util.TempBlock.get(point.getBlock());
            return layer == null || layer.getAbility().orElse(null) == cast && layer.isExposed()
                    ? ElementalPart.WATER_SCREEN : ElementalPart.NONE;
        }
        @Override public boolean accepts(Reaction rule, CoreAbility source, Location where) {
            return rule == Reaction.WATER_EXTINGUISHES_FIRE;
        }
        @Override public boolean receive(Reaction rule, CoreAbility source, Location where) {
            where.getWorld().spawnParticle(org.bukkit.Particle.CLOUD, where, 6, .18, .18, .18, .035);
            return true;
        }
    };

    /** Publish a wet barrier once per frame. Only incoming fire in a nearby chunk queries it. */
    public static void waterScreen(CoreAbility cast, Collection<org.bukkit.block.Block> blocks) {
        forget(cast);
        if (!Reaction.WATER_EXTINGUISHES_FIRE.enabled() || blocks.isEmpty()) return;
        var centers = blocks.stream().filter(b -> b.getType() == org.bukkit.Material.WATER)
                .map(b -> b.getLocation().add(.5, .5, .5)).toList();
        attach(cast, WATER_SCREEN, centers, 2);
    }

    public static void forget(CoreAbility cast) {
        forget(cast, null);
    }

    /** Retire one moving surface without removing a different phase's contact points. */
    public static void forget(CoreAbility cast, Receiver target) {
        Set<Field> groups = FIELDS.get(cast);
        if (groups == null) return;
        for (var it = groups.iterator(); it.hasNext();) {
            Field old = it.next();
            if (target != null && target != old.target) continue;
            it.remove();
            for (Cell key : old.cells) {
                List<Field> entries = INDEX.get(key);
                entries.remove(old);
                if (entries.isEmpty()) INDEX.remove(key);
            }
        }
        if (groups.isEmpty()) FIELDS.remove(cast);
    }

    private static boolean current(Field field) {
        var groups = FIELDS.get(field.cast);
        return groups != null && groups.contains(field);
    }

    /** True means the incoming component was consumed. Non-blocking changes may also occur. */
    public static boolean intercept(CoreAbility source, Location point) {
        return !INDEX.isEmpty() && intercept(source, point, source.elementAt(point), null);
    }

    public static boolean intercept(CoreAbility source, Location point, ElementalPart part) {
        return intercept(source, point, part, null);
    }

    public static boolean intercept(CoreAbility source, Location point, ElementalPart part, Vector travel) {
        return !INDEX.isEmpty() && interact(source, point, part, travel, () -> true, false);
    }

    /** Invoke a deliberate thermal effect. Commit the actor's cost only for a valid receiver. */
    public static boolean transform(CoreAbility source, Location point, ElementalPart part, BooleanSupplier commit) {
        return interact(source, point, part, null, commit, true);
    }

    /** The caster's held material has priority, then the first compatible contact along an unobstructed ray. */
    public static boolean aim(CoreAbility source, double range, ElementalPart part, BooleanSupplier commit) {
        if (INDEX.isEmpty() || !CastChecks.active(source) || !Double.isFinite(range) || range < 0) return false;
        Player player = source.getPlayer();
        Location chest = player.getLocation().add(0, 1, 0);
        if (transform(source, chest, part, commit)) return true;
        Location eye = com.projectsevenhavens.GeneralMethods.getBendingEye(player);
        if (!CastChecks.permitted(source, eye)) return false;
        var unit = eye.getDirection();
        double distance = BlockSource.openReach(eye, unit, Math.min(32, range));
        for (double d = 0; d <= distance; d += .25) {
            Location next = eye.clone().add(unit.clone().multiply(d));
            if (!CastChecks.permitted(source, next)) break;
            if (transform(source, next, part, commit)) return true;
        }
        return false;
    }

    /** Find a compatible exposed field cell without a world scan. A successful draw retires one cell. */
    public static Location draw(CoreAbility source, Location origin, double reach, ElementalPart request) {
        if (INDEX.isEmpty() || !CastChecks.active(source) || !CastChecks.permitted(source, origin)) return null;
        Set<Field> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        int budget = 32;
        for (int x = Location.locToBlock(origin.getX() - reach) >> 4; x <= Location.locToBlock(origin.getX() + reach) >> 4; x++) {
            for (int z = Location.locToBlock(origin.getZ() - reach) >> 4; z <= Location.locToBlock(origin.getZ() + reach) >> 4; z++) {
                var nearby = INDEX.get(new Cell(origin.getWorld().getUID(), x, z));
                if (nearby == null) continue;
                for (Field field : List.copyOf(nearby)) {
                    if (field.cast == source || !seen.add(field)) continue;
                    for (Location point : field.centers) {
                        if (origin.distanceSquared(point) > reach * reach || field.target.material(field.cast, point).reactionTo(request) == null) continue;
                        if (--budget < 0) return null;
                        var ray = point.toVector().subtract(origin.toVector());
                        if ((ray.lengthSquared() < .001 || BlockSource.clearAim(origin, ray.clone().normalize(), ray.length(), null))
                                && transform(source, point, request, () -> true)) return point.clone();
                    }
                }
            }
        }
        return null;
    }

    private static boolean interact(CoreAbility source, Location point, ElementalPart part, Vector travel,
            BooleanSupplier commit, boolean transform) {
        if (INDEX.isEmpty() || point == null || !point.isWorldLoaded() || !CastChecks.active(source)) return false;
        List<Field> nearby = INDEX.get(new Cell(point.getWorld().getUID(), point.getBlockX() >> 4, point.getBlockZ() >> 4));
        if (nearby == null) return false;
        Player owner = source.getPlayer();
        for (Field field : List.copyOf(nearby)) {
            if (field.cast == source || RESOLVING.contains(field)) continue;
            Location center = field.nearest(point);
            if (center == null) continue;
            Player other = field.cast.getPlayer();
            Reaction rule = field.target.material(field.cast, center).reactionTo(part);
            if (rule == null || !rule.enabled()) continue;
            boolean consumes = rule == Reaction.FIRE_ABSORPTION && part.launched()
                    || rule == Reaction.EARTH_FRACTURE || rule == Reaction.WATER_INTERCEPTION
                    || rule == Reaction.WATER_EXTINGUISHES_FIRE && part.launched() && part.matter() == ElementalPart.Matter.FIRE;
            if (transform && consumes || consumes && owner == other) continue;
            // A directional guard acts on approach. A wet barrier still blocks fire from either side.
            if (consumes && travel != null && rule != Reaction.WATER_EXTINGUISHES_FIRE) {
                Vector toward = center.toVector().subtract(point.toVector());
                if (toward.lengthSquared() > .0001 && travel.dot(toward) <= 0) continue;
            }
            RESOLVING.add(field);
            try {
                if (!valid(field, source, owner, other, point, center, rule)) continue;
                boolean breaks = field.target.breaksOn(rule);
                if (consumes || breaks) {
                    var event = new AbilityCollisionEvent(new Collision(field.cast, source, breaks, consumes, center.clone(), point.clone()));
                    Bukkit.getPluginManager().callEvent(event);
                    var result = event.getCollision();
                    if (event.isCancelled() || result == null || result.getAbilityFirst() != field.cast
                            || result.getAbilitySecond() != source || result.isRemovingSecond() != consumes
                            || breaks && !result.isRemovingFirst()
                            || field.target.material(field.cast, center).reactionTo(part) != rule
                            || !valid(field, source, owner, other, point, center, rule)) continue;
                    if (consumes) {
                        if (!field.target.receive(rule, source, point)) continue;
                        if (result.isRemovingFirst() && !field.cast.isRemoved()) field.cast.remove();
                        return true;
                    }
                }
                if (!commit.getAsBoolean() || !valid(field, source, owner, other, point, center, rule)) return false;
                if (field.target.receive(rule, source, point) && transform) return true;
            } finally {
                RESOLVING.remove(field);
            }
        }
        return false;
    }

    private static boolean valid(Field field, CoreAbility source, Player owner, Player other,
                                 Location point, Location center, Reaction rule) {
        if (!current(field) || !CastChecks.active(field.cast) || !CastChecks.active(source)
                || owner != other && (!owner.getWorld().getPVP() || BendingBoardManager.isTeammate(owner, other)
                || BendingBoardManager.isTeammate(other, owner))
                || !CastChecks.permitted(field.cast, point) || !CastChecks.permitted(source, point)
                || !CastChecks.permitted(field.cast, center) || !CastChecks.permitted(source, center)) return false;
        var ray = center.toVector().subtract(point.toVector());
        if (ray.lengthSquared() > .001 && !BlockSource.clearAim(point, ray.clone().normalize(), ray.length(), null)) return false;
        return field.target.accepts(rule, source, point) && current(field) && rule.enabled()
                && owner == source.getPlayer() && other == field.cast.getPlayer()
                && !source.isRemoved() && !field.cast.isRemoved();
    }
}
