// AirBlade's vertical crescent follows the original JedCore move.
package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private static final int POINTS = BloodTuning.Constant_AirBlade_POINTS;
    private static final double[] ANGLES = new double[POINTS * 2];
    static {
        for (int i = 0; i < POINTS; i++) {
            double theta = -Math.PI / 2 + i * Math.PI / (POINTS - 1);
            ANGLES[i * 2] = Math.cos(theta);
            ANGLES[i * 2 + 1] = Math.sin(theta);
        }
    }
    private final double[] coordinates = new double[POINTS * 3];
    private final int[] cells = new int[POINTS * 4];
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
    private double clearance;
    private final int[] cadence = new int[2];

    public AirBlade(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            center = GeneralMethods.getBendingEye(player);
            forward = center.getDirection();
            Vector side = GustContact.side(forward);
            double rawRange = Wilds.number(this, "range", BloodTuning.Wilds_AirBlade_Range);
            double rawDamage = Wilds.number(this, "damage", BloodTuning.Wilds_AirBlade_Damage);
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_AirBlade_Cooldown);
            double[] params = {rawRange, rawDamage,
                    Wilds.number(this, "collision-radius", BloodTuning.Wilds_AirBlade_CollisionRadius),
                    Wilds.number(this, "ability-radius", BloodTuning.Wilds_AirBlade_AbilityRadius), 0, 0, 0, 0};
            boolean canStart = BloodRules.finalduration_blade(forward.getX(), forward.getY(), forward.getZ(),
                    side.getX(), side.getY(), side.getZ(), params, cadence);
            clearance = params[7];
            range = params[0]; damage = params[1]; reach = params[2]; clashRadius = params[3];
            up = new Vector(params[4], params[5], params[6]);
            var gate122 = BloodGate.AirBlade_AirBlade_gate1.observe(canStart);
            if (gate122.probe == 2) gate122 = gate122.observe(GustContact.clear(this, center, center.clone().add(forward), clearance));
            if (gate122.accept()) return;
            start();
            if (CastChecks.active(this)) bPlayer.addCooldown(this);
        });
    }

    @Override public void progress() {
        int advances = BloodRules.vaporair_steps(getRunningTicks(), cadence[0], cadence[1]);
        var gate123 = BloodGate.AirBlade_progress_gate1.observe(advances < 0);
        if (gate123.probe == 2) gate123 = gate123.observe(CastChecks.maintain(this, false));
        if (gate123.accept()) { remove(); return; }
        // The first of the original two one-block advances owns contact with new cells.
        for (int step = 0; step < advances; step++) {
            double[] position = {center.getX(), center.getY(), center.getZ(), 0};
            int phase = BloodRules.sky_blade(distance, range, step,
                    forward.getX(), forward.getY(), forward.getZ(), position);
            distance = position[3];
            if (phase == 0) { remove(); return; }
            Location next = center.clone();
            next.setX(position[0]);
            next.setY(position[1]);
            next.setZ(position[2]);
            if (!GustContact.clear(this, center, next, clearance)) { remove(); return; }
            Location start = center;
            center = next;
            if (getConfig().getBoolean("Properties.Air.PlaySound")) {
                center.getWorld().playSound(center, Sound.ENTITY_BREEZE_SHOOT, .4f, 1);
            }
            if (!sweep(start, phase == 1)) { remove(); return; }
        }
    }

    private boolean sweep(Location start, boolean contact) {
        double[] basis = {center.getX(), center.getY(), center.getZ(),
                forward.getX(), forward.getY(), forward.getZ(), up.getX(), up.getY(), up.getZ()};
        double bounds = BloodRules.draft_blade(distance, basis, ANGLES, coordinates, cells);
        var targets = contact ? center.getWorld().getNearbyEntities(center, bounds, bounds, bounds,
                entity -> entity instanceof LivingEntity && entity != player) : List.of();
        Set<Integer> attempted = new HashSet<>();
        Location last = center;
        arc.clear();
        for (int i = 0; i < POINTS; i++) {
            Location point = center.clone();
            point.setX(coordinates[i * 3]);
            point.setY(coordinates[i * 3 + 1]);
            point.setZ(coordinates[i * 3 + 2]);
            Location from = previous[i] == null ? start : previous[i];
            previous[i] = null;
            var gate124 = BloodGate.AirBlade_sweep_gate1.observe(GustContact.clear(this, center, point, clearance));
            if (gate124.probe == 2) gate124 = gate124.observe(GustContact.clear(this, from, point, clearance));
            if (gate124.accept()) continue;
            var gate125 = BloodGate.AirBlade_sweep_gate2.observe(reactAlong(from, point.toVector().subtract(from.toVector())));
            if (gate125.probe == 2) gate125 = gate125.observe(isRemoved());
            if (gate125.accept()) return false;
            previous[i] = point;
            arc.add(point);
            if (cells[i*4] == 2) point.getWorld().spawnParticle(Particle.SWEEP_ATTACK, point, 1, 0, 0, 0, 0);
            else if (cells[i*4] == 1) GustContact.cloud(point, 1, 0);

            var gate126 = BloodGate.AirBlade_sweep_gate3.observe(contact);
            if (gate126.probe == 2) gate126 = gate126.observe(last.getBlockX() == cells[i*4+1]);
            if (gate126.probe == 3) gate126 = gate126.observe(last.getBlockY() == cells[i*4+2]);
            if (gate126.probe == 4) gate126 = gate126.observe(last.getBlockZ() == cells[i*4+3]);
            if (gate126.accept()) continue;
            last = point;
            for (var entity : targets) {
                if (!(entity instanceof LivingEntity living)) continue;
                var liveBranch14 = BloodGate.AirBlade_sweep_branch1.observe(attempted.contains(living.getEntityId()));
                if (liveBranch14.probe == 2) liveBranch14 = liveBranch14.observe(ProjectileContact.touches(from, point, reach, living.getBoundingBox()));
                if (liveBranch14.probe == 3) liveBranch14 = liveBranch14.observe(GustContact.exposed(this, point, living));
                if (liveBranch14.accept()) continue;
                attempted.add(living.getEntityId());
                var gate127 = BloodGate.AirBlade_sweep_gate4.observe(DamageHandler.damageEntityConfirmed(living, damage, this));
                if (gate127.probe == 2) gate127 = gate127.observe(isRemoved());
                if (gate127.accept()) return false;
            }
        }
        var decision76 = BloodGate.AirBlade_sweep_decision1.observe(arc.isEmpty());
        if (decision76.probe == 2) decision76 = decision76.observe(isRemoved());
        return decision76.accept();
    }

    @Override public String getName() { return "AirBlade"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, BloodTuning.Wilds_AirBlade_Cooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.AirBlade.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.AirBlade.isHarmlessAbility; }
    @Override public Location getLocation() { return center; }
    @Override public List<Location> getLocations() { return isCollidable() ? List.copyOf(arc) : List.of(); }
    @Override public boolean isCollidable() {
        var policy = BloodGate.AirBlade_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isStarted();
                case 2 -> isRemoved();
                case 3 -> arc.isEmpty();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return clashRadius; }
    @Override public ElementalPart elementAt(Location at) { return ElementalPart.AIR_SHOT; }
}
