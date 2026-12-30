package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.MetalAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** A paid flight consists of independent heads. A clash or shield spends only the head it meets. */
abstract class MetalVolley extends MetalAbility {
    static final long MAX_TICKS;
    static final double MOTION_TOLERANCE_SQ;
    static final double GLOVE_MIN_REACH, GLOVE_MAX_REACH, GLOVE_TETHER_SQ;
    static final double GLOVE_MAX_DAMAGE, GLOVE_SPEED, GLOVE_AIM_RADIUS;
    static {
        double[] limits = new double[7];
        MAX_TICKS = BloodRules.finalgauntlet_limits(limits);
        MOTION_TOLERANCE_SQ = limits[0];
        GLOVE_MIN_REACH = limits[1];
        GLOVE_MAX_REACH = limits[2];
        GLOVE_TETHER_SQ = limits[3];
        GLOVE_MAX_DAMAGE = limits[4];
        GLOVE_SPEED = limits[5];
        GLOVE_AIM_RADIUS = limits[6];
    }

    final List<Head> shots = new ArrayList<>();
    private boolean firing;
    boolean paid;

    MetalVolley(Player player) { super(player); }

    final void firstShot(BooleanSupplier open) {
        CastChecks.open(this, () -> {
            if (!MetalSupply.ready(player)) return;
            start(false);
            var effectGate141 = BloodGate.MetalVolley_firstShot_effect1.observe(CastChecks.active(this));
            if (effectGate141.probe == 2) effectGate141 = effectGate141.observe(input(open));
            if (effectGate141.accept()) remove();
        });
    }

    final boolean input(BooleanSupplier attempt) {
        var gate826 = BloodGate.MetalVolley_input_gate1.observe(firing);
        if (gate826.probe == 2) gate826 = gate826.observe(CastChecks.active(this));
        if (gate826.accept()) return false;
        firing = true;
        try {
            var decision496 = BloodGate.MetalVolley_input_decision1.observe(bPlayer.canBend(this));
            if (decision496.probe == 2) decision496 = decision496.observe(MetalSupply.ready(player));
            if (decision496.probe == 3) decision496 = decision496.observe(CastChecks.active(this));
            if (decision496.probe == 4) decision496 = decision496.observe(attempt.getAsBoolean());
            return decision496.accept();
        } finally {
            firing = false;
        }
    }

    final boolean launch(List<Head> volley, MetalSupply supply, boolean activation, double extraCost) {
        var gate827 = BloodGate.MetalVolley_launch_gate1.observe(supply == null);
        if (gate827.probe == 2) gate827 = gate827.observe(volley.isEmpty());
        if (gate827.probe == 3) gate827 = gate827.observe(CastChecks.active(this));
        if (gate827.accept()) return false;
        Location before = player.getLocation();
        boolean accepted = false;
        try {
            for (Head head : volley) {
                if (!head.clearStart()) return false;
                head.draw(DisplayOrigin.body(player));
                head.model.launched();
            }
            var gate828 = BloodGate.MetalVolley_launch_gate2.observe(CastChecks.active(this));
            if (gate828.probe == 2) gate828 = gate828.observe(bPlayer.canBend(this));
            if (gate828.probe == 3) gate828 = gate828.observe(before.equals(player.getLocation()));
            if (gate828.accept()) return false;
            for (Head head : volley) if (!head.clearStart()) return false;
            if (!supply.commit(this, activation, extraCost)) return false;
            paid = true;
            shots.addAll(volley);
            accepted = true;
            return true;
        } finally {
            if (!accepted) for (Head head : volley) head.model.close();
        }
    }

    abstract class Head {
        Location at;
        Vector direction;
        final double range;
        final double speed;
        final Material material;
        final MetalModel model;
        double traveled;
        // Even the fastest nugget at .055 radius needs only 35 substeps.
        private final double[] stride = new double[9 + 3 * 40];
        private final boolean clearHeading;

        Head(Location origin, Vector heading, double range, double legacySpeed, Material material, int pieces) {
            this.at = origin.clone();
            clearHeading = BloodRules.finalgauntlet_head(MetalVolley.this instanceof MetalStrips,
                    heading.getX(), heading.getY(), heading.getZ(), legacySpeed, stride);
            this.direction = new Vector(stride[0], stride[1], stride[2]);
            this.range = range;
            this.speed = stride[3];
            this.material = material;
            this.model = new MetalModel(MetalVolley.this, pieces);
        }

        boolean clearStart() {
            var policy = BloodGate.MetalVolley_clearStart;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> clearHeading;
                    case 2 -> SourceExit.clear(MetalVolley.this, at, at.clone().add(stride[4], stride[5], stride[6]), getCollisionRadius());
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        boolean eligible(Entity entity) {
            return entity instanceof LivingEntity living && !(living instanceof ArmorStand)
                    && Wilds.hostile(MetalVolley.this, living);
        }

        abstract void draw(Location anchor);
        abstract boolean hit(Entity entity);
        void blocked(Location point) {}
        boolean limit() { return false; }

        // One body query per frame, even for the full spread. Near a missing chunk use only
        // samples whose terrain has already been checked, preserving hits before the boundary.
        private List<Entity> candidates(Location end) {
            BoundingBox area = BoundingBox.of(at, end).expand(getCollisionRadius());
            for (int x = Location.locToBlock(area.getMinX()) >> 4; x <= Location.locToBlock(area.getMaxX()) >> 4; x++)
                for (int z = Location.locToBlock(area.getMinZ()) >> 4; z <= Location.locToBlock(area.getMaxZ()) >> 4; z++)
                    if (!at.getWorld().isChunkLoaded(x, z)) return null;
            return ProjectileContact.between(MetalVolley.this, at, end, getCollisionRadius());
        }

        boolean step() {
            int steps = BloodRules.ore_flight(speed, range, traveled, getCollisionRadius(),
                    direction.getX(), direction.getY(), direction.getZ(), at.getX(), at.getY(), at.getZ(), stride);
            if (steps < 1) return false;
            Vector delta = new Vector(stride[0], stride[1], stride[2]);
            Location end = at.clone();
            end.setX(stride[5]); end.setY(stride[6]); end.setZ(stride[7]);
            List<Entity> nearby = candidates(end);
            for (int i = 9; i < 9 + steps * 3; i += 3) {
                Location next = at.clone();
                next.setX(stride[i]); next.setY(stride[i+1]); next.setZ(stride[i+2]);
                var gate829 = BloodGate.MetalVolley_step_gate1.observe(CastChecks.permitted(MetalVolley.this, next));
                if (gate829.probe == 2) gate829 = gate829.observe(AirShield.blocksAttack(MetalVolley.this, at, next));
                if (gate829.accept()) return false;
                if (!AirMovementRoute.clear(MetalVolley.this, at, delta, getCollisionRadius())) {
                    if (live()) blocked(next);
                    return false;
                }
                var gate830 = BloodGate.MetalVolley_step_gate2.observe(reactAt(next, ElementalPart.METAL_SHOT, delta));
                if (gate830.probe == 2) gate830 = gate830.observe(live());
                if (gate830.accept()) return false;
                for (Entity target : nearby == null ? ProjectileContact.between(MetalVolley.this, at, next, getCollisionRadius()) : nearby) {
                    var gate831 = BloodGate.MetalVolley_step_gate3.observe(target == player);
                    if (gate831.probe == 2) gate831 = gate831.observe(target instanceof Display);
                    if (gate831.probe == 3) gate831 = gate831.observe(target.getWorld() != at.getWorld());
                    if (gate831.accept()) continue;
                    double contact = ProjectileContact.entryDistanceSquared(at, next, getCollisionRadius(), target.getBoundingBox());
                    var gate832 = BloodGate.MetalVolley_step_gate4.observe(Double.isFinite(contact));
                    if (gate832.probe == 2) gate832 = gate832.observe(eligible(target));
                    if (gate832.probe == 3) gate832 = gate832.observe(live());
                    if (gate832.accept()) continue;
                    if (target.getWorld() != at.getWorld()) continue;
                    double radius = getCollisionRadius();
                    BoundingBox box = target.getBoundingBox();
                    var decision497 = BloodGate.MetalVolley_step_decision1.observe(at.getWorld() != next.getWorld());
                    if (decision497.probe == 2) decision497 = decision497.observe(BloodRules.finalgauntlet_impact(at.getX(), at.getY(), at.getZ(), next.getX(), next.getY(), next.getZ(), radius, box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ(), Double.POSITIVE_INFINITY, contact, direction.getX(), direction.getY(), direction.getZ(), stride));
                    if (decision497.accept()) continue;
                    at.setX(stride[0]); at.setY(stride[1]); at.setZ(stride[2]);
                    return hit(target);
                }
                at = next;
            }
            traveled = stride[4];
            if (stride[8] != 0) return limit();
            if (!live()) return false;
            draw(at);
            return live();
        }

        final boolean live() {
            var policy = BloodGate.MetalVolley_live;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> isRemoved();
                    case 2 -> shots.contains(this);
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        final void chips(int count) {
            if (BlockSource.loaded(at)) at.getWorld().spawnParticle(Particle.BLOCK, at, count,
                    .08, .08, .08, 0, material.createBlockData());
        }

        final void close() {
            if (shots.remove(this)) model.close();
        }
    }

    /** The counter must still affect the exact cast and component authorized by the event. */
    final boolean mayBreak(CoreAbility other, Location at) {
        var gate833 = BloodGate.MetalVolley_mayBreak_gate1.observe(CastChecks.permitted(this, at));
        if (gate833.probe == 2) gate833 = gate833.observe(CastChecks.permitted(other, at));
        if (gate833.accept()) return false;
        Player defender = other.getPlayer();
        var clash = new Collision(this, other, false, true, at.clone(), at.clone());
        var event = new AbilityCollisionEvent(clash);
        Bukkit.getPluginManager().callEvent(event);
        Collision result = event.getCollision();
        var decision498 = BloodGate.MetalVolley_mayBreak_decision1.observe(result == null);
        if (decision498.probe == 2) decision498 = decision498.observe(!BloodRules.ore_break(event.isCancelled(), result.getAbilityFirst() == this, result.getAbilitySecond() == other, result.isRemovingSecond(), result.isRemovingFirst(), other.getPlayer() == defender));
        if (decision498.accept()) return false;
        var decision499 = BloodGate.MetalVolley_mayBreak_decision2.observe(CastChecks.active(this));
        if (decision499.probe == 2) decision499 = decision499.observe(CastChecks.active(other));
        if (decision499.probe == 3) decision499 = decision499.observe(CastChecks.permitted(this, at));
        if (decision499.probe == 4) decision499 = decision499.observe(CastChecks.permitted(other, at));
        return decision499.accept();
    }

    @Override public final void progress() {
        long checks = BloodRules.hardstone_volley(getRunningTicks(), MAX_TICKS);
        var gate834 = BloodGate.MetalVolley_progress_gate1.observe(checks == 0);
        if (gate834.probe == 2) gate834 = gate834.observe(CastChecks.maintain(this, false));
        if (gate834.accept()) { remove(); return; }
        heads: for (Head head : List.copyOf(shots)) {
            if (!head.live()) continue;
            for (long plan = checks; plan != 0; plan >>>= 4) {
                boolean proceed = switch ((int) (plan & 15)) {
                    case BloodRules.HARDSTONE_OP_REGION -> CastChecks.permitted(this, head.at);
                    case BloodRules.HARDSTONE_OP_CLEAR -> GeneralMethods.projectileClear(
                            head.at.getWorld(), head.at.toVector(), getCollisionRadius());
                    case BloodRules.HARDSTONE_OP_STEP -> head.step();
                    default -> false;
                };
                if (!proceed) { head.close(); continue heads; }
            }
        }
        var effectGate142 = BloodGate.MetalVolley_progress_effect1.observe(isRemoved());
        if (effectGate142.probe == 2) effectGate142 = effectGate142.observe(advance());
        if (effectGate142.accept()) remove();
    }

    boolean advance() { return !shots.isEmpty(); }
    void finish() {}

    @Override public final void remove() {
        if (isRemoved()) return;
        try {
            super.remove();
        } finally {
            for (Head head : List.copyOf(shots)) head.close();
            finish();
        }
    }

    @Override public final boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.MetalVolley.isHarmlessAbility; }
    @Override public final boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.MetalVolley.isSneakAbility; }
    @Override public final boolean isCollidable() {
        var policy = BloodGate.MetalVolley_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> shots != null;
                case 2 -> shots.isEmpty();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public final Location getLocation() { return isCollidable() ? shots.getFirst().at.clone() : null; }
    @Override public final List<Location> getLocations() {
        return !isCollidable() ? List.of() : shots.stream().map(head -> head.at.clone()).toList();
    }
    @Override public final ElementalPart elementAt(Location at) {
        if (isCollidable()) for (Head head : shots) if (head.at.equals(at)) return ElementalPart.METAL_SHOT;
        return ElementalPart.NONE;
    }
    @Override public final void handleCollision(Collision collision) {
        var gate835 = BloodGate.MetalVolley_handleCollision_gate1.observe(collision.isRemovingFirst());
        if (gate835.probe == 2) gate835 = gate835.observe(isRemoved());
        if (gate835.accept()) return;
        for (Head head : shots) {
            if (!head.at.equals(collision.getLocationFirst())) continue;
            head.close();
            break;
        }
    }
}
