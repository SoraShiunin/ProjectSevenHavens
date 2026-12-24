package com.projectsevenhavens.spirit.ability.api;

import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.interaction.BeamBend;
import com.projectsevenhavens.interaction.BeamRope;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.ExplosionDebris;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.spirit.ability.dark.DarkBeam;
import com.projectsevenhavens.spirit.ability.dark.DarkBeamCharge;
import com.projectsevenhavens.spirit.ability.light.LightBeam;
import com.projectsevenhavens.spirit.ability.light.LightBeamCharge;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.waterbending.SurgeWall;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import com.projectsevenhavens.GeneralMethods;

public final class SpiritBeam {
    private static final int MAX_OWNERS = 256;
    private static final int MAX_RECENT_HITS = 128;
    private static final int REHIT_TICKS = 10;
    private static final double CLASH_DISTANCE = .55;
    private static final List<Class<? extends SpiritAbility>> STAGES =
            List.of(LightBeamCharge.class, DarkBeamCharge.class, LightBeam.class, DarkBeam.class);
    private static final Map<UUID, SpiritAbility> starting = new HashMap<>();
    private static final Set<SpiritBeam> pending = new LinkedHashSet<>();
    private final SpiritAbility ability;
    private final CastOrigin castOrigin;
    private final boolean dark;
    private final SpiritPalette palette;
    private final BeamRope rope;
    private final BeamBend bend = new BeamBend();
    private List<Span> path = List.of();
    private int firstTip;
    private BoundingBox bounds, clashBounds;
    private boolean struckWall;
    private int nextChips;
    private Location previousImpact;
    private final Map<UUID, Integer> hits = new HashMap<>();
    private Location start, end;
    private Vector aim;
    private double damage, width, reach;
    private int age;

    private record Span(Location from, Location to, Vector axis, double length, BoundingBox bounds) {
        Span(Location from, Location to, Vector axis, double length) {
            this(from, to, axis, length, BoundingBox.of(from, to));
        }

        Location point(double distance) {
            return from.clone().add(axis.clone().multiply(distance));
        }

        Location closest(Location target) {
            double along = target.toVector().subtract(from.toVector()).dot(axis);
            return point(Math.clamp(along, 0, length));
        }
    }

    public interface Held {
        CastOrigin beamOrigin();
    }

    /** One original slot and world survive the handoff from charge to beam. */
    public static final class CastOrigin {
        private final World world;
        private final int slot;
        private boolean cancelled;

        public CastOrigin(World world, int slot) {
            this.world = world;
            this.slot = slot;
        }

        public World world() { return world; }
        public int slot() { return slot; }

        public static CastOrigin take(Player player) {
            return player == null ? null : new CastOrigin(player.getWorld(), player.getInventory().getHeldItemSlot() + 1);
        }

        public boolean owns(SpiritAbility cast, String abilityName) {
            final Player owner = cast.getPlayer();
            final var bending = cast.getBendingPlayer();
            if (cancelled || owner == null || bending == null || owner.getWorld() != world) return false;
            Map<Integer, String> saved = MultiAbilityManager.playerAbilities.get(owner);
            return abilityName.equalsIgnoreCase((saved == null ? bending.getAbilities() : saved).get(slot));
        }
    }

    /** Light and dark preparations and their released beams share the same held-input lane. */
    public static boolean hasCast(Player player) {
        return heldBeam(player) != null;
    }

    public static boolean reserves(Player player, String boundName) {
        String held = heldBeam(player);
        return held != null && !held.equalsIgnoreCase(boundName);
    }

    public static void release(Player player) {
        interrupt(player, 0, null);
    }

    /** The binding event precedes the change to the profile's bind map. */
    public static void bindingChanged(Player player, int slot, String replacement) {
        if (slot >= 1 && slot <= 9) interrupt(player, slot, replacement);
    }

    private static void interrupt(Player player, int slot, String replacement) {
        SpiritAbility active = heldStage(player);
        if (active == null) return;
        CastOrigin origin = active instanceof Held held ? held.beamOrigin() : null;
        if (slot != 0 && (origin == null || origin.slot() != slot || parentName(active).equalsIgnoreCase(replacement))) return;
        if (origin != null) origin.cancelled = true;
        if (active.isStarted() && !active.isRemoved()) active.remove();
    }

    private static String heldBeam(Player player) {
        var stage = heldStage(player);
        return stage == null ? null : parentName(stage);
    }

    private static String parentName(SpiritAbility cast) {
        return cast instanceof DarkBeam || cast instanceof DarkBeamCharge ? "DarkBeam" : "LightBeam";
    }

    private static SpiritAbility heldStage(Player player) {
        if (player == null) return null;
        var opening = starting.get(player.getUniqueId());
        if (opening != null) return opening;
        for (var type : STAGES) {
            var stage = CoreAbility.getAbility(player, type);
            if (stage != null && !stage.isRemoved()) return stage;
        }
        return null;
    }

    /** Reserve capacity across synchronous start events, before CoreAbility registers the instance. */
    public static void startIfAvailable(SpiritAbility cast, Runnable start) {
        Player player = cast.getPlayer();
        if (player == null || hasCast(player)) return;
        Set<UUID> owners = new HashSet<>(starting.keySet());
        for (var type : STAGES) {
            for (var stage : CoreAbility.getAbilities(type)) {
                if (!stage.isRemoved()) owners.add(stage.getPlayer().getUniqueId());
            }
        }
        if (owners.size() >= MAX_OWNERS) return;
        UUID owner = player.getUniqueId();
        starting.put(owner, cast);
        try {
            start.run();
            CastOrigin origin = cast instanceof Held held ? held.beamOrigin() : null;
            if (cast.isStarted() && !cast.isRemoved() && origin != null && !origin.owns(cast, parentName(cast))) cast.remove();
        } finally {
            starting.remove(owner);
        }
    }

    /** The normal window includes tick 200. Allow one second to punch even with a long custom charge. */
    public static boolean preparationExpired(long age, long chargeTicks) {
        return age > Math.max(200L, chargeTicks + 20L);
    }

    public SpiritBeam(SpiritAbility ability, boolean dark) {
        this(ability, dark, null);
    }

    public SpiritBeam(SpiritAbility ability, boolean dark, CastOrigin castOrigin) {
        this.ability = ability;
        this.dark = dark;
        this.castOrigin = castOrigin;
        this.palette = dark ? SpiritPalette.DARK : SpiritPalette.LIGHT;
        this.rope = new BeamRope(ability, 64, palette.brightness);
    }

    public boolean retainsOrigin() {
        return castOrigin == null || castOrigin.owns(ability, ability.getName());
    }

    public CastOrigin origin() { return castOrigin; }

    public void advance(double range, double damage, double width) {
        var player = ability.getPlayer();
        Location eye = GeneralMethods.getBendingEye(player);
        this.aim = eye.getDirection();
        start = eye.clone().add(aim.clone().multiply(.45));
        end = start.clone();
        ++age;
        this.reach = Double.isFinite(range) ? Math.clamp(range, 0, 64) * Math.min(1, age / 4.0) : 0;
        this.damage = Double.isFinite(damage) ? Math.max(0, damage) : 0;
        this.width = Double.isFinite(width) ? Math.clamp(width, .15, 3) : .65;
        pending.add(this);
    }

    /** Wait for moving barriers to progress before sampling this tick's beam. */
    private void trace() {
        struckWall = false;
        Location eye = GeneralMethods.getBendingEye(ability.getPlayer());
        aim = eye.getDirection();
        bend.sample(aim);
        start = eye.clone().add(aim.clone().multiply(.45));
        end = start.clone();
        if (!AirMovementRoute.permitted(ability, eye, new Vector())) {
            ability.remove();
            return;
        }
        int quarters = (int) (reach * 4);
        int count = (quarters + 3) / 4;
        List<Span> spans = new ArrayList<>(Math.max(1, count));
        if (!visible(eye, start, .08)) {
            struckWall = hitTerrain(eye, start);
            start = eye;
            end = eye.clone();
        } else if (!blocked(eye, start, true)) {
            // Sample against the full range before clipping. A wall cuts off the tip
            // without compressing the turn into the remaining visible length.
            for (int i = 0; i < count; i++) {
                Location from = end;
                Vector axis = bend.direction(i / (double) Math.max(1, count - 1));
                int steps = Math.min(4, quarters - 4 * i);
                int passed = 0;
                for (int q = 1; q <= steps; q++) {
                    if (!ready()) return;
                    Location next = from.clone().add(axis.clone().multiply(q * .25));
                    if (!visible(end, next, .08)) {
                        struckWall = hitTerrain(end, next);
                        break;
                    }
                    if (blocked(end, next, true)) break;
                    end = next;
                    passed = q;
                }
                if (passed > 0) spans.add(new Span(from, end, axis, passed * .25));
                if (passed < steps) break;
            }
        }
        if (!ready()) return;
        // A stopped origin can clash but cannot render or hit.
        if (spans.isEmpty()) spans.add(new Span(start, end, aim, 0));
        // The tip can advance several blocks in a tick. Skip the rope behind its old reach,
        // but always offer the new clipped end when the beam turns or shortens.
        int covered = path.size();
        if (covered > 0 && path.getLast().length < 1) covered--;
        firstTip = Math.min(covered, spans.size() - 1);
        path = spans;
        bounds = BoundingBox.of(start, end);
        for (Span span : spans) bounds.union(span.bounds);
        clashBounds = bounds.clone().expand(CLASH_DISTANCE + 1e-8);
    }

    private boolean hitTerrain(Location from, Location to) {
        return AirMovementRoute.permitted(ability, from, to.toVector().subtract(from.toVector()))
                && !GeneralMethods.projectileClear(to.getWorld(), to.toVector(), .08);
    }

    /** Resolve all current opposing volumes before any beam renders or damages a target. */
    public static void resolvePending() {
        if (pending.isEmpty()) return;
        final var frame = List.copyOf(pending);
        pending.clear();
        for (SpiritBeam beam : frame) {
            try {
                if (beam.readyToResolve()) beam.trace();
            } catch (RuntimeException failure) {
                beam.fail(failure);
            }
        }
        // Publish dark tips first so simultaneous releases can meet in either tick order.
        // Unconverted beams still participate in the ordinary opposing-beam clash.
        sampleTips(frame, DarkBeam.class);
        sampleTips(frame, LightBeam.class);
        for (int i = 0; i < frame.size(); i++) {
            final SpiritBeam first = frame.get(i);
            try {
                if (!first.readyToResolve()) continue;
                for (int j = i + 1; j < frame.size(); j++) {
                    final SpiritBeam second = frame.get(j);
                    if (second.ready() && first.clash(second)) break;
                }
            } catch (RuntimeException failure) {
                first.fail(failure);
            }
        }
        for (SpiritBeam beam : frame) {
            try {
                if (beam.readyToResolve()) beam.displayAndHit();
            } catch (RuntimeException failure) {
                beam.fail(failure);
            }
        }
    }

    private static void sampleTips(List<SpiritBeam> frame, Class<? extends SpiritAbility> type) {
        for (SpiritBeam beam : frame) {
            if (!type.isInstance(beam.ability) || beam.damage <= 0 || beam.path.isEmpty()
                    || beam.path.getFirst().length == 0) continue;
            try {
                if (!beam.readyToResolve()) continue;
                for (int i = beam.firstTip; i < beam.path.size(); i++) {
                    if (TeamContact.sample(beam.ability, beam.path.get(i).to)) {
                        if (!beam.ability.isRemoved()) beam.ability.remove();
                        break;
                    }
                    if (!beam.ready() || !beam.retainsOrigin()) break;
                }
            } catch (RuntimeException failure) {
                beam.fail(failure);
            }
        }
    }

    private boolean ready() {
        var player = ability.getPlayer();
        return aim != null && start != null && end != null && ability.isStarted() && !ability.isRemoved()
                && player != null && player.isOnline() && !player.isDead() && player.isSneaking()
                && player.getWorld().equals(start.getWorld());
    }

    private boolean readyToResolve() {
        var bending = ability.getBendingPlayer();
        // A permission hook may itself interrupt the cast or change its slot.
        if (ready() && retainsOrigin() && bending != null && (dark ? bending.canBendIgnoreBinds(ability)
                : bending.canBendIgnoreBindsCooldowns(ability)) && ready() && retainsOrigin()) return true;
        if (ability.isStarted() && !ability.isRemoved()) ability.remove();
        return false;
    }

    /** Compare only the current, already clipped spans, never the chord across a bend. */
    private Location contact(SpiritBeam other) {
        List<Span> incoming = other.path;
        for (Span a : path) {
            if (!other.clashBounds.overlaps(a.bounds)) continue;
            double limit = a.length + 1 + CLASH_DISTANCE + 1e-7;
            for (int i = 0; i < incoming.size(); i++) {
                Span b = incoming.get(i);
                double gapSquared = a.from.distanceSquared(b.from);
                if (gapSquared > limit * limit) {
                    // Each subsequent span can close the gap by at most one block.
                    i += (int) (Math.sqrt(gapSquared) - limit);
                    continue;
                }
                Vector offset = b.from.toVector().subtract(a.from.toVector());
                double along = offset.dot(a.axis);
                double across = offset.dot(b.axis);
                double cosine = a.axis.dot(b.axis);
                double denominator = 1 - cosine * cosine;
                double first = denominator < 1e-9 || a.length == 0 || b.length == 0
                        ? 0 : Math.clamp((along - cosine * across) / denominator, 0, a.length);
                double second = Math.clamp(cosine * first - across, 0, b.length);
                first = Math.clamp(along + cosine * second, 0, a.length);
                Location left = a.point(first), right = b.point(second);
                if (left.distanceSquared(right) > CLASH_DISTANCE * CLASH_DISTANCE) continue;
                Location impact = left.toVector().midpoint(right.toVector()).toLocation(left.getWorld());
                if (connected(left, impact) && other.connected(right, impact)) return impact;
                if (!ready() || !other.ready()) return null;
            }
        }
        return null;
    }

    private boolean clash(SpiritBeam other) {
        if (dark == other.dark || !start.getWorld().equals(other.start.getWorld())
                || path.isEmpty() || other.path.isEmpty() || !clashBounds.overlaps(other.bounds)) return false;
        Location impact = contact(other);
        if (impact == null || !other.readyToResolve()) return false;
        if (!AirMovementRoute.permitted(ability, impact, new Vector())
                || !AirMovementRoute.permitted(other.ability, impact, new Vector())
                || !ready() || !other.ready()) return false;
        impact.getWorld().spawnParticle(Particle.FLASH, impact, 1, org.bukkit.Color.WHITE);
        impact.getWorld().spawnParticle(Particle.END_ROD, impact, 20, .5, .5, .5, 0);
        ExplosionDebris.burst(ability, impact, palette.accent);
        // Retire both frames before invoking either ability's normal cleanup/cooldown.
        this.aim = null;
        other.aim = null;
        try {
            ability.remove();
        } finally {
            other.ability.remove();
        }
        return true;
    }

    private void fail(RuntimeException failure) {
        org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Unable to resolve " + ability.getName(), failure);
        try {
            ability.remove();
        } catch (RuntimeException cleanup) {
            org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Unable to remove " + ability.getName(), cleanup);
        } finally {
            close();
        }
    }

    private void displayAndHit() {
        var player = ability.getPlayer();
        if (struckWall && (age >= nextChips || previousImpact == null || previousImpact.distanceSquared(end) >= 1)) {
            previousImpact = end.clone();
            nextChips = age + 6;
            ExplosionDebris.burst(ability, end, palette.accent);
        }
        if (path.isEmpty() || path.getFirst().length == 0) {
            rope.clear();
            return;
        }
        render();
        if (!readyToResolve() || damage <= 0) return;
        hits.values().removeIf(hit -> hit <= age);
        if (hits.size() >= MAX_RECENT_HITS) return;
        // The rotating filaments reach just under half the rendered width.
        double halfWidth = width * .5;
        for (Contact contact : contacts(halfWidth)) {
            if (!ready() || hits.size() >= MAX_RECENT_HITS) return;
            LivingEntity living = contact.target;
            if (hits.containsKey(living.getUniqueId()) || !opponent(player, living)) continue;
            BoundingBox body = living.getBoundingBox();
            Location center = body.getCenter().toLocation(living.getWorld());
            if (!connectedToBody(contact.index, halfWidth, body, center)) continue;
            if (!readyToResolve()) return;
            if (!stillAtContact(player, living, center)) continue;
            double healthBefore = living.getHealth() + living.getAbsorptionAmount();
            DamageHandler.damageEntity(living, damage, ability);
            if (!readyToResolve()) return;
            if (living.getHealth() + living.getAbsorptionAmount() >= healthBefore) continue;
            hits.put(living.getUniqueId(), age + REHIT_TICKS);
            ExplosionDebris.burst(ability, center, palette.accent);
            if (dark) {
                for (var effect : List.copyOf(living.getActivePotionEffects())) {
                    if (!readyToResolve() || !stillAtContact(player, living, center)) break;
                    // Potion listeners may replace a different effect while an earlier one is being removed.
                    if (!effect.equals(living.getPotionEffect(effect.getType()))) continue;
                    living.removePotionEffect(effect.getType());
                }
            }
        }
    }

    private record Contact(LivingEntity target, int index, double distanceSquared) {}

    /** One world query and one candidate per body, ordered by first contact along the rope. */
    private List<Contact> contacts(double halfWidth) {
        var nearby = start.getWorld().getNearbyEntities(bounds.clone().expand(halfWidth), GeneralMethods.getLivingEntityFilter());
        List<Contact> contacts = new ArrayList<>();
        for (var entity : nearby) {
            if (!(entity instanceof LivingEntity target) || target == ability.getPlayer()
                    || hits.containsKey(target.getUniqueId())) continue;
            BoundingBox body = target.getBoundingBox();
            BoundingBox search = body.clone().expand(halfWidth);
            for (int i = 0; i < path.size(); i++) {
                Span span = path.get(i);
                if (!span.bounds.overlaps(search)) continue;
                double distance = ProjectileContact.entryDistanceSquared(span.from, span.to, halfWidth, body);
                if (!Double.isFinite(distance)) continue;
                contacts.add(new Contact(target, i, distance));
                break;
            }
        }
        contacts.sort(Comparator.comparingInt(Contact::index).thenComparingDouble(Contact::distanceSquared)
                .thenComparingInt(contact -> contact.target.getEntityId()));
        return contacts;
    }

    private boolean connectedToBody(int index, double halfWidth, BoundingBox body, Location center) {
        for (int i = index; i < path.size(); i++) {
            Span span = path.get(i);
            if (ProjectileContact.touches(span.from, span.to, halfWidth, body)
                    && connected(span.closest(center), center)) return true;
        }
        return false;
    }

    private boolean stillAtContact(Player player, LivingEntity target, Location center) {
        return opponent(player, target) && AirMovementRoute.permitted(ability, target.getLocation(), new Vector())
                && ready() && retainsOrigin() && target.getWorld() == center.getWorld()
                && target.getBoundingBox().getCenter().distanceSquared(center.toVector()) <= .01;
    }

    private boolean opponent(Player player, LivingEntity target) {
        return Methods.canHarm(ability, target)
                && !GeneralMethods.isRegionProtectedFromBuild(ability, player.getLocation());
    }

    private boolean visible(Location from, Location to, double width) {
        return from.getWorld().equals(to.getWorld())
                && !GeneralMethods.isRegionProtectedFromBuild(ability, to)
                && AirMovementRoute.clear(ability, from, to.toVector().subtract(from.toVector()), width);
    }

    /** Only the short link off the traced curve must be clear, including local barriers. */
    private boolean connected(Location from, Location to) {
        if (!visible(from, to, .05)) return false;
        int steps = Math.max(1, (int) Math.ceil(from.distance(to) * 4));
        Vector step = to.toVector().subtract(from.toVector()).multiply(1.0 / steps);
        Location previous = from;
        for (int i = 1; i <= steps; i++) {
            Location next = i == steps ? to : previous.clone().add(step);
            if (blocked(previous, next, false)) return false;
            previous = next;
        }
        return true;
    }

    private boolean blocked(Location from, Location point, boolean impact) {
        if (GeneralMethods.crossesClosedCorner(from, point) || AirShield.blocksAttack(ability, from, point)
                || Shelter.blocksAttack(ability, point, impact)) return true;
        for (SurgeWall wall : CoreAbility.getAbilities(SurgeWall.class)) {
            Player defender = wall.getPlayer();
            if (defender == ability.getPlayer() || defender.getWorld() != point.getWorld()
                    || !defender.isOnline() || defender.isDead() || !defender.isSneaking()
                    || wall.isRemoved() || !wall.isProgressing() || !wall.isForming() || wall.isFrozen()) continue;
            Location center = wall.getLocation();
            if (center == null || center.getWorld() != point.getWorld()) continue;
            Vector offset = point.toVector().subtract(center.toVector());
            double depth = offset.dot(GeneralMethods.getBendingEye(defender).getDirection());
            if (Math.abs(depth) >= 1 || offset.lengthSquared() - depth * depth > wall.getRadius() * wall.getRadius()
                    || GeneralMethods.isRegionProtectedFromBuild(wall, defender.getLocation())
                    || GeneralMethods.isRegionProtectedFromBuild(wall, point)) continue;
            if (nearWater(wall, point)) return true;
        }
        return false;
    }

    /** A formed Surge disc only intercepts near its own water. Frozen cells use the ordinary terrain check. */
    private static boolean nearWater(SurgeWall wall, Location point) {
        World world = point.getWorld();
        var cells = SurgeWall.getWallBlocks();
        if (cells.isEmpty()) return false;
        for (int x = point.getBlockX() - 2; x <= point.getBlockX() + 2; x++) {
            double dx = point.getX() - (x + .5);
            for (int z = point.getBlockZ() - 2; z <= point.getBlockZ() + 2; z++) {
                double dz = point.getZ() - (z + .5);
                double horizontal = dx * dx + dz * dz;
                if (horizontal > 1.6 * 1.6 || !world.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = point.getBlockY() - 2; y <= point.getBlockY() + 2; y++) {
                    if (y < world.getMinHeight() || y >= world.getMaxHeight()) continue;
                    double dy = point.getY() - (y + .5);
                    if (horizontal + dy * dy > 1.6 * 1.6) continue;
                    var block = world.getBlockAt(x, y, z);
                    if (cells.get(block) == wall.getPlayer() && block.getType() == Material.WATER) return true;
                }
            }
        }
        return false;
    }

    private void render() {
        Location root = DisplayOrigin.body(ability.getPlayer());
        rope.begin(path.size(), i -> i == 0 ? root : path.get(i - 1).to, i -> width * .5);
        try {
            for (int i = 0; i < path.size() && ready(); i++) {
                Span span = path.get(i);
                if (!rope.segment(i == 0 ? root : span.from, span.to, palette.core, palette.body, palette.accent, width * .5)
                        && ready() && (age + i) % 2 == 0) {
                    span.to.getWorld().spawnParticle(palette.particle, span.to, 2, .06, .06, .06, 0);
                }
            }
        } finally {
            rope.end();
        }
    }

    public Location getLocation() {
        return end != null ? end.clone() : ability.getPlayer() == null ? null : ability.getPlayer().getLocation();
    }

    public void close() {
        pending.remove(this);
        aim = null;
        bend.clear();
        path = List.of();
        bounds = clashBounds = null;
        hits.clear();
        rope.close();
    }
}
