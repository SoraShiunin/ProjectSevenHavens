package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.MainHand;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** Steerable, penetrating gust. Its widening three-strand wake is cosmetic only. */
public final class GaleGust extends AirAbility {
    private static final int[] GATES = new int[30];
    private static final double CLEARANCE = BloodRules.finalcentering_contact(false, GATES);
    private record Wake(Location center, Vector side, Vector up, long born) {}
    private final ArrayDeque<Wake> wake = new ArrayDeque<>();
    private Location point;
    private Vector direction;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute("Push") private double push;
    @Attribute(Attribute.DAMAGE) private double damage;
    private boolean ended;

    public GaleGust(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            Location eye = GeneralMethods.getBendingEye(player);
            direction = eye.getDirection();
            Location feet = GeneralMethods.getBendingPosition(player);
            point = GeneralMethods.getRightSide(feet, player.getMainHand() == MainHand.RIGHT ? .55 : -.55)
                    .add(0, 1.2, 0);
            range = Wilds.number(this, "range", BloodTuning.Wilds_GaleGust_Range);
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_GaleGust_Cooldown);
            radius = Wilds.number(this, "radius", BloodTuning.Wilds_GaleGust_Radius);
            speed = Wilds.number(this, "speed", BloodTuning.Wilds_GaleGust_Speed);
            push = Wilds.number(this, "push", BloodTuning.Wilds_GaleGust_Push);
            damage = Wilds.number(this, "damage", BloodTuning.Wilds_GaleGust_Damage);
            double[] settings = {range, radius, speed, push, damage};
            boolean valid = BloodRules.pressure_gale_open(point.distanceSquared(feet), settings);
            range = settings[0];
            radius = settings[1];
            speed = settings[2];
            push = settings[3];
            damage = settings[4];
            var gate264 = BloodGate.GaleGust_GaleGust_gate1.observe(valid);
            if (gate264.probe == 2) gate264 = gate264.observe(GustContact.clear(this, eye, point, CLEARANCE));
            if (gate264.accept()) return;
            start();
            if (!CastChecks.active(this)) return;
            settings[1] = radius;
            BloodRules.pressure_gale_limits(0, settings);
            radius = settings[1];
            bPlayer.addCooldown(this);
        });
    }

    @Override public void progress() {
        double[] settings = {range, radius};
        boolean live = BloodRules.pressure_gale_limits(getRunningTicks(), settings);
        range = settings[0];
        radius = settings[1];
        var decision158 = BloodGate.GaleGust_progress_decision1.observe(live);
        if (decision158.probe == 2) decision158 = decision158.observe(CastChecks.maintain(this, false));
        live = decision158.accept() && point.isWorldLoaded() && player.getWorld() == point.getWorld();
        int phase = BloodRules.pressure_gale_tick(live, live ? point.distanceSquared(player.getLocation()) : 0, range, ended);
        if (phase < 0) { remove(); return; }
        if (phase == 1) advance();
        if (isRemoved()) return;
        long age = getRunningTicks();
        if (!wake.isEmpty()) {
            long[] born = new long[wake.size()];
            int index = 0;
            for (Wake w : wake) born[index++] = w.born();
            double[] frame = new double[4 * born.length];
            int retained = BloodRules.gusts_wake(age, radius, born, frame);
            if (retained < born.length) {
                var iterator = wake.iterator();
                for (int j = 0; iterator.hasNext(); j += 4) {
                    iterator.next();
                    if (frame[j] == -1) iterator.remove();
                }
            }
            int j = 0;
            for (Wake w : wake) {
                while (frame[j] == -1) j += 4;
                if (frame[j] != 0) {
                    double[] path = GustContact.orbits(w.side(), w.up(), frame, j+1, 3, frame[j]);
                    for (int i = 0; i < 3; i++) {
                        Location at = GustContact.sample(w.center(), path, i);
                        if (GustContact.visible(this, w.center(), at)) GustContact.cloud(at, 1, 0);
                    }
                }
                j += 4;
            }
        }
        var effectGate31 = BloodGate.GaleGust_progress_effect1.observe(ended);
        if (effectGate31.probe == 2) effectGate31 = effectGate31.observe(wake.isEmpty());
        if (effectGate31.accept()) remove();
    }

    private void advance() {
        boolean steering = player.isSneaking();
        Vector aim = steering ? GeneralMethods.getBendingEye(player).getDirection() : direction;
        double[] shot = {direction.getX(), direction.getY(), direction.getZ(), 0, 0, 0};
        int steps = BloodRules.wind_gale(steering, speed, push, aim.getX(), aim.getY(), aim.getZ(), shot);
        if (steering) direction = new Vector(shot[0], shot[1], shot[2]);
        if (steps == 0) { ended = true; return; }
        Vector motion = new Vector(shot[3], shot[4], shot[5]);
        Location start = point;
        Set<Integer> attempted = new HashSet<>();
        for (int i = 0; i < steps; i++) {
            Location next = point.clone().add(motion);
            var gate265 = BloodGate.GaleGust_advance_gate1.observe(GustContact.clear(this, point, next, CLEARANCE));
            if (gate265.probe == 2) gate265 = gate265.observe(reactAt(next, motion));
            if (gate265.accept()) { ended = true; break; }
            Location from = point;
            point = next;
            for (var body : ProjectileContact.between(this, from, next, radius)) {
                LivingEntity living = body instanceof LivingEntity target ? target : null;
                int op = 1;
                while (op > 0) {
                    boolean result = switch (op) {
                        case 1 -> living != null;
                        case 2 -> living == player;
                        case 3 -> attempted.contains(living.getEntityId());
                        case 4 -> ProjectileContact.overlapsSphere(next, radius, living.getBoundingBox());
                        case 5 -> GustContact.exposed(this, point, living);
                        case 6 -> attempted.add(living.getEntityId());
                        case 7 -> DamageHandler.damageEntityConfirmed(living, damage, this);
                        case 8 -> isRemoved();
                        case 9 -> ProjectileContact.overlapsSphere(point, radius, living.getBoundingBox());
                        case 10 -> GustContact.exposed(this, point, living);
                        default -> throw new IllegalStateException("Unknown air contact check");
                    };
                    op = GATES[op * 2 + (result ? 1 : 0)];
                }
                if (op == 0) continue;
                if (op == -2) {
                    double[] impulse = {direction.getX(), direction.getY(), direction.getZ()};
                    if (BloodRules.pressure_gale_push(push, impulse))
                        GustContact.push(this, living, new Vector(impulse[0], impulse[1], impulse[2]), () -> true);
                    op = 11;
                    while (op > 0) {
                        boolean result = switch (op) {
                            case 11 -> Reaction.AIR_EXTINGUISHES_FIRE.enabled();
                            case 12 -> living.getFireTicks() > 0;
                            case 13 -> isRemoved();
                            case 14 -> Wilds.hostile(this, living);
                            default -> throw new IllegalStateException("Unknown air contact check");
                        };
                        op = GATES[op * 2 + (result ? 1 : 0)];
                    }
                    if (op == -1) living.setFireTicks(0);
                }
                if (isRemoved()) return;
            }
        }
        var gate266 = BloodGate.GaleGust_advance_gate2.observe(isRemoved());
        if (gate266.probe == 2) gate266 = gate266.observe(start == point);
        if (gate266.accept()) return;
        Vector[] axes = GustContact.basis(direction);
        wake.addLast(new Wake(point, axes[0], axes[1], getRunningTicks()));
        double[] angles = new double[9];
        if (BloodRules.pressure_wake(getRunningTicks(), wake.size(), angles)) wake.removeFirst();
        GustContact.cloud(point, 3, .1);
        double[] path = GustContact.orbits(axes[0], axes[1], angles, 0, angles.length, radius);
        for (int i = 0; i < angles.length; i++) {
            Location at = GustContact.sample(point, path, i);
            if (GustContact.visible(this, point, at)) GustContact.cloud(at, 1, 0);
        }
    }

    @Override public String getName() { return "GaleGust"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, BloodTuning.Wilds_GaleGust_Cooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.GaleGust.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.GaleGust.isHarmlessAbility; }
    @Override public boolean isCollidable() {
        var policy = BloodGate.GaleGust_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isStarted();
                case 2 -> isRemoved();
                case 3 -> ended;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return radius; }
    @Override public Location getLocation() { return point; }
    @Override public ElementalPart elementAt(Location at) { return ended ? ElementalPart.NONE : ElementalPart.AIR_SHOT; }
}
