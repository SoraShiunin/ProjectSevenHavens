package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private static final double WIDTH = BloodTuning.Constant_TwinCrescents_WIDTH;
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
    private final double[] curve = new double[10];
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.DAMAGE) private double damage;

    public TwinCrescents(Player player) {
        super(player);
        range = number("range", BloodTuning.Rule_TwinCrescents_number_range_Default, BloodTuning.Rule_TwinCrescents_number_range_Min, BloodTuning.Rule_TwinCrescents_number_range_Max);
        offset = number("offset", BloodTuning.Rule_TwinCrescents_number_offset_Default, BloodTuning.Rule_TwinCrescents_number_offset_Min, BloodTuning.Rule_TwinCrescents_number_offset_Max);
        speed = number("speed", BloodTuning.Rule_TwinCrescents_number_speed_Default, BloodTuning.Rule_TwinCrescents_number_speed_Min, BloodTuning.Rule_TwinCrescents_number_speed_Max);
        damage = number("damage", BloodTuning.Rule_TwinCrescents_number_damage_Default, BloodTuning.Rule_TwinCrescents_number_damage_Min, BloodTuning.Rule_TwinCrescents_number_damage_Max);
        burn = (int) number("burn", BloodTuning.Rule_TwinCrescents_number_burn_Default, BloodTuning.Rule_TwinCrescents_number_burn_Min, BloodTuning.Rule_TwinCrescents_number_burn_Max);
        knockback = number("knockback", BloodTuning.Rule_TwinCrescents_number_knockback_Default, BloodTuning.Rule_TwinCrescents_number_knockback_Min, BloodTuning.Rule_TwinCrescents_number_knockback_Max);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_TwinCrescents_Cooldown);
        if (!begin(true, () -> open(GeneralMethods.getBendingEye(player)))) return;
        Location eye = GeneralMethods.getBendingEye(player);
        forward = eye.getDirection();
        Vector flat = CastChecks.horizontal(player);
        double[] axes = new double[7];
        BloodRules.blazejet_axes(forward.getX(), forward.getY(), forward.getZ(), flat.getX(), flat.getZ(), axes);
        right = new Vector(axes[0], 0, axes[1]);
        up = new Vector(axes[2], axes[3], axes[4]);
        origin = eye.clone().subtract(0, axes[5], 0);
        at = origin.clone();
        var gate1370 = BloodGate.TwinCrescents_TwinCrescents_gate1.observe(open(origin));
        if (gate1370.probe == 2) gate1370 = gate1370.observe(clear(eye, origin));
        if (gate1370.accept()) { remove(); return; }
        // Sample the crosshair once. A moving target can still step out of the attack.
        focus = BlockSource.openReach(eye, forward, range);
        if (focus < axes[6]) { remove(); return; }
        for (Entity candidate : ProjectileContact.between(this, eye, eye.clone().add(forward.clone().multiply(focus)), axes[6])) {
            if (!(candidate instanceof LivingEntity target) || !reachable(eye, target)) continue;
            Vector to = target.getBoundingBox().getCenter().subtract(eye.toVector());
            focus = BloodRules.blazejet_pin(focus, to.getX(), to.getY(), to.getZ(),
                    forward.getX(), forward.getY(), forward.getZ());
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

    @Override public boolean holding() { return com.projectsevenhavens.util.BloodCatalog.TwinCrescents.holding; }

    private final double[] bladeAxes = new double[28];

    private Location blade(int index) {
        int base = index * 3;
        Location point = at.clone();
        point.setX(bladeAxes[base]);
        point.setY(bladeAxes[base+1]);
        point.setZ(bladeAxes[base+2]);
        return point;
    }

    private void flare(Location point, boolean impact) {
        playFirebendingParticles(point, impact ? 18 : 10, .16, .21, .16, .065);
        point.getWorld().spawnParticle(Particle.SMOKE, point, 4, .11, .13, .11, .03);
        if (getConfig().getBoolean("Properties.Fire.PlaySound"))
            point.getWorld().playSound(point, Sound.ITEM_FIRECHARGE_USE, impact ? .85f : .45f, impact ? .75f : 1.2f);
    }

    private void strike(LivingEntity target, Location point) {
        Location before = null;
        for (long steps = BloodRules.heatwave_crescent(burn, knockback); steps != 0; steps >>>= 4) {
            switch ((int) steps & 15) {
                case BloodRules.HEATWAVE_OP_REACH -> { if (!reachable(point, target)) return; }
                case BloodRules.HEATWAVE_OP_CLAIM -> { if (!hit.add(target.getUniqueId())) return; }
                case BloodRules.HEATWAVE_OP_SNAPSHOT -> before = target.getLocation();
                case BloodRules.HEATWAVE_OP_DAMAGE -> { if (!DamageHandler.damageEntityConfirmed(target, damage, this)) return; }
                case BloodRules.HEATWAVE_OP_ALIVE -> { if (isRemoved()) return; }
                case BloodRules.HEATWAVE_OP_FLARE -> flare(point, true);
                case BloodRules.HEATWAVE_OP_GUARD -> {
                    var gate1371 = BloodGate.TwinCrescents_strike_gate1.observe(target.getLocation().equals(before));
                    if (gate1371.probe == 2) gate1371 = gate1371.observe(Wilds.hostile(this, target));
                    if (gate1371.accept()) return;
                }
                case BloodRules.HEATWAVE_OP_BURN -> FireDamageTimer.ignite(this, target, burn);
                case BloodRules.HEATWAVE_OP_PUSH -> CastChecks.move(this, target, new Vector(curve[6], curve[7], curve[8]));
            }
        }
    }

    private boolean advance(Arc arc, double spread, double growth) {
        // Sweep the same seven points that draw the crescent. A clipped tip cannot hit behind a wall.
        BloodRules.blazejet_blade(arc.side, spread, growth, at.getX(), at.getY(), at.getZ(),
                right.getX(), right.getY(), right.getZ(), up.getX(), up.getY(), up.getZ(),
                forward.getX(), forward.getY(), forward.getZ(), bladeAxes);
        Location[] next = new Location[arc.points.length];
        BoundingBox bounds = null;
        for (int i = 0; i < next.length; i++) {
            Location previous = arc.points[i];
            if (previous == null) continue;
            Location point = blade(i);
            Step result = step(previous, point, ElementalPart.FIRE_SHOT);
            var gate1372 = BloodGate.TwinCrescents_advance_gate1.observe(isRemoved());
            if (gate1372.probe == 2) gate1372 = gate1372.observe(result == Step.WET);
            if (gate1372.probe == 3) gate1372 = gate1372.observe(result == Step.DENIED);
            if (gate1372.accept()) return false;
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
            playFirebendingParticles(point, (int) bladeAxes[21+i], .065, .075, .065, .014);
            if (previous.distanceSquared(point) > .12)
                playFirebendingParticles(previous.clone().add(point).multiply(.5), 1, .045, .045, .045, .01);
            for (Entity candidate : nearby) {
                if (!(candidate instanceof LivingEntity target)) continue;
                var liveBranch496 = BloodGate.TwinCrescents_advance_branch1.observe(hit.contains(target.getUniqueId()));
                if (liveBranch496.probe == 2) liveBranch496 = liveBranch496.observe(ProjectileContact.touches(previous, point, WIDTH, target.getBoundingBox()));
                if (liveBranch496.accept()) continue;
                strike(target, point);
                if (isRemoved()) return false;
            }
        }
        return true;
    }

    @Override public void progress() {
        var gate1373 = BloodGate.TwinCrescents_progress_gate1.observe(paid);
        if (gate1373.probe == 2) gate1373 = gate1373.observe(CastChecks.maintain(this, false));
        if (gate1373.probe == 3) gate1373 = gate1373.observe(origin.getWorld() != player.getWorld());
        if (gate1373.accept()) { remove(); return; }
        ContactFields.forget(this);
        boolean approaching = BloodRules.blazejet_crescents(distance, speed, range, focus, offset,
                forward.getX(), forward.getY(), forward.getZ(), knockback, curve);
        distance = curve[0];
        at = origin.clone().add(curve[3], curve[4], curve[5]);
        double growth = curve[1];
        double spread = approaching ? curve[2] * Math.sin(curve[9]) : curve[2];
        for (int i = arcs.size() - 1; i >= 0; i--) {
            Arc arc = arcs.get(i);
            if (!advance(arc, spread, growth)) arcs.remove(arc);
            if (isRemoved()) return;
        }
        int phase = BloodRules.blazejet_crossing(distance, focus, range, arcs.size(), hit.isEmpty());
        if ((phase & 2) != 0) flare(at, false);
        var effectGate241 = BloodGate.TwinCrescents_progress_effect1.observe((phase & 1) != 0);
        if (effectGate241.probe == 2) effectGate241 = effectGate241.observe(arcs.isEmpty());
        if (effectGate241.accept()) remove();
        else ContactFields.publish(this, getLocations(), WIDTH);
    }

    private Arc touching(Location point) {
        for (Arc arc : arcs) for (Location sample : arc.points)
            {
                var liveBranch497 = BloodGate.TwinCrescents_touching_branch1.observe(sample != null);
                if (liveBranch497.probe == 2) liveBranch497 = liveBranch497.observe(point.getWorld() == sample.getWorld());
                if (liveBranch497.probe == 3) liveBranch497 = liveBranch497.observe(point.distanceSquared(sample) <= WIDTH * WIDTH);
                if (liveBranch497.accept()) return arc;
            }
        return null;
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        var policy = BloodGate.TwinCrescents_accepts;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> paid;
                case 2 -> reaction == Reaction.FIRE_ABSORPTION;
                case 3 -> reaction == Reaction.WATER_EXTINGUISHES_FIRE;
                case 4 -> reaction == Reaction.AIR_EXTINGUISHES_FIRE;
                case 5 -> touching(where) != null;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        if (!arcs.remove(touching(where))) return false;
        if (arcs.isEmpty()) remove();
        else ContactFields.publish(this, getLocations(), WIDTH);
        return true;
    }

    @Override public String getName() { return "TwinCrescents"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.TwinCrescents.isIgniteAbility; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.TwinCrescents.consumesSustainedStamina; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.TwinCrescents.isSneakAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.TwinCrescents.isCollidable; }
    @Override public List<Location> getLocations() {
        List<Location> points = new ArrayList<>(14);
        for (Arc arc : arcs) for (Location point : arc.points) if (point != null) points.add(point.clone());
        return points;
    }
    @Override public ElementalPart elementAt(Location loc) { return paid ? ElementalPart.FLAME : ElementalPart.NONE; }
}
