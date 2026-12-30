package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;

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
                         Set<Cell> cells, double[] coordinates) {
        Location nearest(Location point) {
            // Callbacks can retain or alter a location. Refresh the scratch buffer before each query.
            int cursor = 0;
            for (Location center : centers) {
                coordinates[cursor++] = center.getWorld() == point.getWorld() ? center.getX() : Double.NaN;
                coordinates[cursor++] = center.getY();
                coordinates[cursor++] = center.getZ();
            }
            int selected = BloodRules.contact_nearest(coordinates, point.getX(), point.getY(), point.getZ(), radius);
            return selected < 0 ? null : centers.get(selected);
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
        var decision799 = BloodGate.ContactFields_attach_decision1.observe(CastChecks.active(cast));
        if (decision799.probe == 2) decision799 = decision799.observe(target == null);
        if (decision799.probe == 3) decision799 = decision799.observe(BloodRules.responses_attach(points.size(), radius));
        if (decision799.accept()) return;
        Set<Cell> cells = new HashSet<>();
        List<Location> centers = new ArrayList<>();
        for (Location point : points) {
            if (!BlockSource.loaded(point) || point.getWorld() != cast.getPlayer().getWorld()) continue;
            centers.add(point.clone());
        }
        if (centers.isEmpty()) return;
        double[] coordinates = new double[centers.size() * 3];
        int[] bounds = new int[centers.size() * 4];
        for (int i = 0; i < centers.size(); i++) {
            coordinates[3*i] = centers.get(i).getX();
            coordinates[3*i+2] = centers.get(i).getZ();
        }
        if (!BloodRules.react_cells(radius, coordinates, bounds)) return;
        for (int i = 0; i < centers.size(); i++) {
            UUID world = centers.get(i).getWorld().getUID();
            int j = i * 4;
            for (int x = bounds[j]; x <= bounds[j+1]; x++)
                for (int z = bounds[j+2]; z <= bounds[j+3]; z++) cells.add(new Cell(world, x, z));
        }
        var groups = FIELDS.computeIfAbsent(cast, key -> java.util.Collections.newSetFromMap(new IdentityHashMap<>()));
        if (!BloodTuning.Quota_ContactFields_groups.admit(groups.size())) return;
        Field field = new Field(cast, target, centers, radius, cells, coordinates);
        groups.add(field);
        for (Cell key : cells) INDEX.computeIfAbsent(key, k -> new ArrayList<>()).add(field);
    }

    private static final Receiver WATER_SCREEN = new Receiver() {
        @Override public ElementalPart material(CoreAbility cast, Location point) {
            var gate1553 = BloodGate.ContactFields_material_gate1.observe(BlockSource.loaded(point));
            if (gate1553.probe == 2) gate1553 = gate1553.observe(point.getBlock().getType() != org.bukkit.Material.WATER);
            if (gate1553.accept()) return ElementalPart.NONE;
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
        var gate1554 = BloodGate.ContactFields_waterScreen_gate1.observe(Reaction.WATER_EXTINGUISHES_FIRE.enabled());
        if (gate1554.probe == 2) gate1554 = gate1554.observe(blocks.isEmpty());
        if (gate1554.accept()) return;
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
            var gate1555 = BloodGate.ContactFields_forget_gate1.observe(target != null);
            if (gate1555.probe == 2) gate1555 = gate1555.observe(target != old.target);
            if (gate1555.accept()) continue;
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
        var policy = BloodGate.ContactFields_intercept;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> INDEX.isEmpty();
                case 2 -> intercept(source, point, source.elementAt(point), null);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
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

    // Permission and collision callbacks can cover or replace the hit layer.
    private record SurfaceHit(Field field, TempBlock layer, ElementalPart part) {
        boolean exposed() {
            return layer.surface() == part && layer.getAbility().orElse(null) == field.cast;
        }
    }

    // At a positive block face the ray's coordinate belongs to the adjacent block.
    // Resolve the exact, exposed receiver once. Never retry a vetoed collision.
    static boolean transformSurface(CoreAbility source, Location hit, Block block, ElementalPart part, BooleanSupplier commit) {
        TempBlock layer = block == null ? null : TempBlock.get(block);
        if (layer != null) {
            ElementalPart surface = layer.surface();
            CoreAbility owner = layer.getAbility().orElse(null);
            if (BloodRules.contact_thermal_cell(surface == ElementalPart.WATER_SCREEN,
                    surface == ElementalPart.WATER_SHOT, owner != null)) {
                var fields = FIELDS.get(owner);
                Field selected = null;
                Location contact = null;
                if (fields != null) for (Field field : fields) {
                    for (Location center : field.centers) {
                        if (!center.isWorldLoaded() || center.getWorld() != block.getWorld()
                                || center.getBlockX() != block.getX() || center.getBlockY() != block.getY()
                                || center.getBlockZ() != block.getZ()
                                || field.target.material(owner, center) != surface) continue;
                        if (contact == null || center.distanceSquared(hit) < contact.distanceSquared(hit)) {
                            selected = field;
                            contact = center;
                        }
                    }
                }
                if (selected != null) return interact(source, contact.clone(), part, null, commit, true,
                        new SurfaceHit(selected, layer, surface));
            }
        }
        return transform(source, hit, part, commit);
    }

    /** The caster's held material has priority, then the first compatible contact along an unobstructed ray. */
    public static boolean aim(CoreAbility source, double range, ElementalPart part, BooleanSupplier commit) {
        if (INDEX.isEmpty() || !CastChecks.active(source) || (range = BloodRules.responses_aim(range)) < 0) return false;
        Player player = source.getPlayer();
        Location chest = player.getLocation().add(0, 1, 0);
        if (transform(source, chest, part, commit)) return true;
        Location eye = com.projectsevenhavens.GeneralMethods.getBendingEye(player);
        if (!CastChecks.permitted(source, eye)) return false;
        var unit = eye.getDirection();
        double distance = BlockSource.openReach(eye, unit, range);
        double[] path = new double[129 * 3];
        int count = BloodRules.react_aim(distance, unit.getX(), unit.getY(), unit.getZ(), path);
        for (int i = 0; i < count * 3; i += 3) {
            Location next = eye.clone().add(path[i], path[i+1], path[i+2]);
            if (!CastChecks.permitted(source, next)) break;
            if (transform(source, next, part, commit)) return true;
        }
        return false;
    }

    /** Find a compatible exposed field cell without a world scan. A successful draw retires one cell. */
    public static Location draw(CoreAbility source, Location origin, double reach, ElementalPart request) {
        var gate1556 = BloodGate.ContactFields_draw_gate1.observe(INDEX.isEmpty());
        if (gate1556.probe == 2) gate1556 = gate1556.observe(CastChecks.active(source));
        if (gate1556.probe == 3) gate1556 = gate1556.observe(CastChecks.permitted(source, origin));
        if (gate1556.accept()) return null;
        Set<Field> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        int[] chunks = new int[5];
        double squared = BloodRules.responses_draw(origin.getX(), origin.getZ(), reach, chunks);
        double[] ray = {0, 0, 0, chunks[4]};
        for (int x = chunks[0]; x <= chunks[1]; x++) {
            for (int z = chunks[2]; z <= chunks[3]; z++) {
                var nearby = INDEX.get(new Cell(origin.getWorld().getUID(), x, z));
                if (nearby == null) continue;
                for (Field field : List.copyOf(nearby)) {
                    var gate1557 = BloodGate.ContactFields_draw_gate2.observe(field.cast == source);
                    if (gate1557.probe == 2) gate1557 = gate1557.observe(seen.add(field));
                    if (gate1557.accept()) continue;
                    for (Location point : field.centers) {
                        var gate1558 = BloodGate.ContactFields_draw_gate3.observe(origin.distanceSquared(point) > squared);
                        if (gate1558.probe == 2) gate1558 = gate1558.observe(field.target.material(field.cast, point).reactionTo(request) == null);
                        if (gate1558.accept()) continue;
                        double distance = BloodRules.finalimpactfields_draw(origin.getX(), origin.getY(), origin.getZ(),
                                point.getX(), point.getY(), point.getZ(), ray);
                        if (distance < 0) return null;
                        var gate1559 = BloodGate.ContactFields_draw_gate4.observe(distance != 0);
                        if (gate1559.probe == 2) gate1559 = gate1559.observe(BlockSource.clearAim(origin, new Vector(ray[0], ray[1], ray[2]), distance, null));
                        if (gate1559.accept()) continue;
                        if (transform(source, point, request, () -> true)) return point.clone();
                    }
                }
            }
        }
        return null;
    }

    private static boolean interact(CoreAbility source, Location point, ElementalPart part, Vector travel,
            BooleanSupplier commit, boolean transform) {
        return interact(source, point, part, travel, commit, transform, null);
    }

    private static boolean interact(CoreAbility source, Location point, ElementalPart part, Vector travel,
            BooleanSupplier commit, boolean transform, SurfaceHit surface) {
        var gate1560 = BloodGate.ContactFields_interact_gate1.observe(INDEX.isEmpty());
        if (gate1560.probe == 2) gate1560 = gate1560.observe(point == null);
        if (gate1560.probe == 3) gate1560 = gate1560.observe(point.isWorldLoaded());
        if (gate1560.probe == 4) gate1560 = gate1560.observe(CastChecks.active(source));
        if (gate1560.accept()) return false;
        List<Field> nearby = surface == null ? INDEX.get(new Cell(point.getWorld().getUID(),
                point.getBlockX() >> 4, point.getBlockZ() >> 4)) : List.of(surface.field());
        if (nearby == null) return false;
        Player owner = source.getPlayer();
        contact: for (Field field : List.copyOf(nearby)) {
            var gate1561 = BloodGate.ContactFields_interact_gate2.observe(field.cast == source);
            if (gate1561.probe == 2) gate1561 = gate1561.observe(RESOLVING.contains(field));
            if (gate1561.accept()) continue;
            Location center = field.nearest(point);
            if (center == null) continue;
            Player other = field.cast.getPlayer();
            int impact = field.target.material(field.cast, center).crossing(part, transform, owner == other, travel, center, point);
            Reaction rule = ElementalPart.contactRule(impact & 15);
            var liveBranch517 = BloodGate.ContactFields_interact_branch1.observe(rule == null);
            if (liveBranch517.probe == 2) liveBranch517 = liveBranch517.observe(rule.enabled());
            if (liveBranch517.accept()) continue;
            boolean consumes = (impact & 16) != 0;
            RESOLVING.add(field);
            try {
                if (!valid(field, source, owner, other, point, center, rule)) continue;
                if (surface != null && !surface.exposed()) return false;
                boolean breaks = field.target.breaksOn(rule);
                int[] actions = new int[6];
                int count = BloodRules.responses_interaction(consumes, breaks, transform, actions);
                if (count < 0) throw new IllegalStateException("Invalid field plan");
                Collision result = null;
                for (int i = 0; i < count; i++) {
                    switch (actions[i]) {
                        case BloodRules.RESPONSES_OP_EVENT -> {
                            var event = new AbilityCollisionEvent(new Collision(field.cast, source, breaks, consumes, center.clone(), point.clone()));
                            Bukkit.getPluginManager().callEvent(event);
                            result = event.getCollision();
                            var gate1562 = BloodGate.ContactFields_interact_gate3.observe(event.isCancelled());
                            if (gate1562.probe == 2) gate1562 = gate1562.observe(result == null);
                            if (gate1562.probe == 3) gate1562 = gate1562.observe(result.getAbilityFirst() != field.cast);
                            if (gate1562.probe == 4) gate1562 = gate1562.observe(result.getAbilitySecond() != source);
                            if (gate1562.accept()) continue contact;
                            boolean removesSource = result.isRemovingSecond();
                            if (BloodRules.react_collision(consumes, breaks, removesSource,
                                    removesSource == consumes && breaks && result.isRemovingFirst()) < 0) continue contact;
                        }
                        case BloodRules.RESPONSES_OP_MATERIAL -> {
                            if (field.target.material(field.cast, center).reactionTo(part) != rule) continue contact;
                        }
                        case BloodRules.RESPONSES_OP_VALIDATE -> {
                            if (!valid(field, source, owner, other, point, center, rule)) continue contact;
                        }
                        case BloodRules.RESPONSES_OP_RECEIVE -> {
                            if (!field.target.receive(rule, source, point)) continue contact;
                        }
                        case BloodRules.RESPONSES_OP_RETIRE -> {
                            var effectGate272 = BloodGate.ContactFields_interact_effect1.observe(result.isRemovingFirst());
                            if (effectGate272.probe == 2) effectGate272 = effectGate272.observe(field.cast.isRemoved());
                            if (effectGate272.accept()) field.cast.remove();
                            return true;
                        }
                        case BloodRules.RESPONSES_OP_COMMIT -> {
                            if (surface != null && !surface.exposed()) return false;
                            if (!commit.getAsBoolean()) return false;
                        }
                        case BloodRules.RESPONSES_OP_RECHECK -> {
                            if (!valid(field, source, owner, other, point, center, rule)) return false;
                            if (surface != null && !surface.exposed()) return false;
                        }
                        case BloodRules.RESPONSES_OP_TRANSFORM -> {
                            if (field.target.receive(rule, source, point)) return true;
                        }
                        case BloodRules.RESPONSES_OP_APPLY -> field.target.receive(rule, source, point);
                        default -> throw new IllegalStateException("Unknown field operation");
                    }
                }
            } finally {
                RESOLVING.remove(field);
            }
        }
        return false;
    }

    private static boolean openRay(Location origin, Location target, boolean draw) {
        double[] unit = new double[3];
        double distance = BloodRules.responses_ray(origin.getX(), origin.getY(), origin.getZ(),
                target.getX(), target.getY(), target.getZ(), draw, unit);
        var decision800 = BloodGate.ContactFields_openRay_decision1.observe(distance == 0);
        if (decision800.probe == 2) decision800 = decision800.observe(BlockSource.clearAim(origin, new Vector(unit[0], unit[1], unit[2]), distance, null));
        return decision800.accept();
    }

    private static boolean valid(Field field, CoreAbility source, Player owner, Player other,
                                 Location point, Location center, Reaction rule) {
        for (long plan = BloodRules.surfaces_validate(owner == other, false); plan != 0; plan >>>= 4) {
            boolean ok = switch ((int) (plan & 15)) {
                case BloodRules.SURFACES_OP_ATTACHED -> current(field);
                case BloodRules.SURFACES_OP_DEFENDER -> CastChecks.active(field.cast);
                case BloodRules.SURFACES_OP_SENDER -> CastChecks.active(source);
                case BloodRules.SURFACES_OP_PVP -> owner.getWorld().getPVP();
                case BloodRules.SURFACES_OP_OUTGOING -> !BendingBoardManager.isTeammate(owner, other);
                case BloodRules.SURFACES_OP_INCOMING -> !BendingBoardManager.isTeammate(other, owner);
                case BloodRules.SURFACES_OP_GUARD_AT_HIT -> CastChecks.permitted(field.cast, point);
                case BloodRules.SURFACES_OP_SPELL_AT_HIT -> CastChecks.permitted(source, point);
                case BloodRules.SURFACES_OP_GUARD_AT_CENTER -> CastChecks.permitted(field.cast, center);
                case BloodRules.SURFACES_OP_SPELL_AT_CENTER -> CastChecks.permitted(source, center);
                case BloodRules.SURFACES_OP_RAY -> openRay(point, center, false);
                case BloodRules.SURFACES_OP_ACCEPT -> field.target.accepts(rule, source, point);
                case BloodRules.SURFACES_OP_ENABLED -> rule.enabled();
                case BloodRules.SURFACES_OP_OWNERS -> owner == source.getPlayer() && other == field.cast.getPlayer();
                case BloodRules.SURFACES_OP_LIVE -> !source.isRemoved() && !field.cast.isRemoved();
                default -> throw new IllegalStateException("Unknown contact guard");
            };
            if (!ok) return false;
        }
        return true;
    }
}
