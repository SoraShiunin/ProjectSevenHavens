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
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** Four orbits gather at the eyes. A second sneak sends them along the caster's live aim. */
public final class FlameRush extends FlameCast implements ComboAbility {
    private final Set<UUID> hit = new HashSet<>();
    private final Set<Block> flames = new HashSet<>();
    private final Location origin;
    private final int formation;
    private final double range, speed, damage;
    private final boolean createFlames;
    private boolean requested, launched;
    private double radius;
    private int flight;
    private final double[] state = new double[10], stride = new double[5], impact = new double[3];
    private final double[] trig = new double[40], ring = new double[143];

    public FlameRush(Player player) {
        super(player);
        origin = GeneralMethods.getBendingEye(player);
        at = origin.clone();
        formation = BloodRules.airjet_rush_open(Wilds.ticks(this, "formation", BloodTuning.Wilds_FlameRush_Formation), state);
        radius = state[5];
        range = number("range", BloodTuning.Rule_FlameRush_number_range_Default, BloodTuning.Rule_FlameRush_number_range_Min, BloodTuning.Rule_FlameRush_number_range_Max);
        speed = number("speed", BloodTuning.Rule_FlameRush_number_speed_Default, BloodTuning.Rule_FlameRush_number_speed_Min, BloodTuning.Rule_FlameRush_number_speed_Max);
        damage = number("damage", BloodTuning.Rule_FlameRush_number_damage_Default, BloodTuning.Rule_FlameRush_number_damage_Min, BloodTuning.Rule_FlameRush_number_damage_Max);
        createFlames = Wilds.flag(this, "create-flames", BloodTuning.Wilds_FlameRush_CreateFlames);
        if (begin(true, () -> open(origin))) {
            // The final FireBlast release belongs to the combo, not a second charged projectile.
            var charge = FireBlastCharged.reserveForKick(player);
            if (charge != null) charge.completeKickReservation(true);
        }
    }

    boolean preparing() {
        var policy = BloodGate.FlameRush_preparing;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> launched;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    void requestLaunch() {
        if (preparing()) requested = true;
    }

    private boolean commit() {
        for (int plan = BloodRules.airjet_commit(paid); plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case 1 -> { return CastChecks.active(this); }
                case 2 -> { if (!pay()) { remove(); return false; } }
                case 3 -> bPlayer.addCooldown(this);
                default -> throw new IllegalStateException("Unknown FlameRush action");
            }
        }
        return false;
    }

    @Override public void progress() {
        boolean active = CastChecks.maintain(this, false);
        var liveBranch455 = BloodGate.FlameRush_progress_branch1.observe(BloodRules.finaljetstream_window(false, active, false, false,
                active ? getRunningTicks() : 0, (long) state[6]));
        if (liveBranch455.probe == 2) liveBranch455 = liveBranch455.observe(permitted(at));
        if (liveBranch455.accept()) {
            remove();
            return;
        }
        Location eye = GeneralMethods.getBendingEye(player);
        Vector direction = eye.getDirection();
        if (BloodRules.airjet_rush_eye(launched, direction.getX(), direction.getY(), direction.getZ(), impact)) {
            at = eye.clone().add(impact[0], impact[1], impact[2]);
            var gate1288 = BloodGate.FlameRush_progress_gate1.observe(bPlayer.canCurrentlyBendWithWeapons());
            if (gate1288.probe == 2) gate1288 = gate1288.observe(open(at));
            if (gate1288.accept()) { remove(); return; }
            int phase = BloodRules.airjet_rush_phase(getRunningTicks(), range, origin.distanceSquared(at), requested, state);
            if (phase < 0) { remove(); return; }
            var gate1289 = BloodGate.FlameRush_progress_gate2.observe(phase == 0);
            if (gate1289.probe == 2) gate1289 = gate1289.observe(player.isSneaking());
            if (gate1289.accept()) {
                gather();
                damage(at, at);
                return;
            }
            if (!commit()) return;
            launched = true;
        }

        int count = BloodRules.blazejet_sweep(speed, speed, direction.getX(), direction.getY(), direction.getZ(), stride);
        Location previous = at;
        int index = 0;
        while (index < count) {
            double dx = stride[2], dy = stride[3], dz = stride[4], square = state[0];
            int end = index + BloodRules.finaljetstream_limit(count - index, square,
                    origin.getX(), origin.getY(), origin.getZ(), at.getX(), at.getY(), at.getZ(), dx, dy, dz);
            do {
                Location next = at.clone().add(dx, dy, dz);
                if (origin.getWorld() == null || origin.getWorld() != next.getWorld()) origin.distanceSquared(next); // Preserve Bukkit's world guard.
                if (index >= end) { remove(); return; }
                double x = next.getX(), y = next.getY(), z = next.getZ();
                if (step(at, next, ElementalPart.FIRE_SHOT) != Step.OPEN) { remove(); return; }
                at = next;
                index++;
                var gate1290 = BloodGate.FlameRush_progress_gate3.observe(at.getX() != x);
                if (gate1290.probe == 2) gate1290 = gate1290.observe(at.getY() != y);
                if (gate1290.probe == 3) gate1290 = gate1290.observe(at.getZ() != z);
                if (gate1290.probe == 4) gate1290 = gate1290.observe(dx != stride[2]);
                if (gate1290.probe == 5) gate1290 = gate1290.observe(dy != stride[3]);
                if (gate1290.probe == 6) gate1290 = gate1290.observe(dz != stride[4]);
                if (gate1290.probe == 7) gate1290 = gate1290.observe(square != state[0]);
                if (gate1290.accept()) break;
            } while (index < count);
        }
        long age = getRunningTicks();
        double oldRadius = radius;
        double distance = at.distanceSquared(player.getLocation());
        flight = BloodRules.airjet_flight(age, formation, oldRadius, distance, flight, trig);
        radius = trig[20];
        swirl(direction);
        damage(previous, at);
        if (BloodRules.airjet_trail(createFlames, isRemoved(), flames.size(), state[2])) trail();
    }

    private void gather() {
        double angle = state[9];
        radius = BloodRules.blazejet_gather(getRunningTicks(), formation, radius, Math.cos(angle), Math.sin(angle), ring);
        Location[] orbits = new Location[(int) state[7]];
        for (int i = 0; i < orbits.length; i++) orbits[i] = at.clone().add(ring[3*i], ring[3*i+1], ring[3*i+2]);
        for (int i = 0; i < orbits.length; i++) {
            var gate1291 = BloodGate.FlameRush_gather_gate1.observe(open(orbits[i]));
            if (gate1291.probe == 2) gate1291 = gate1291.observe(clear(at, orbits[i]));
            if (gate1291.accept()) continue;
            playFirebendingParticles(orbits[i], 4, 0, 0, 0, .005);
            if (i < state[8]) orbits[i].getWorld().spawnParticle(Particle.LARGE_SMOKE, orbits[i], 1, 0, 0, 0, .002);
        }
        if (ring[12] != 0) playFirebendingSound(at);
    }

    private void swirl(Vector direction) {
        // Expand the angles in reverse so a pair cannot overwrite an unread angle.
        for (int n = trig.length / 2 - 1; n >= 0; n--) {
            double theta = trig[n];
            trig[n*2] = Math.cos(theta);
            trig[n*2+1] = Math.sin(theta);
        }
        int count = BloodRules.blazejet_swirl(direction.getX(), direction.getY(), direction.getZ(),
                getCollisionRadius(), flight, radius, trig, ring);
        for (int n = 0; n < 140; n += 7) {
            Location spark = at.clone().add(ring[n], ring[n+1], ring[n+2])
                    .add(ring[n+3], ring[n+4], ring[n+5]);
            var gate1292 = BloodGate.FlameRush_swirl_gate1.observe(open(spark));
            if (gate1292.probe == 2) gate1292 = gate1292.observe(clear(at, spark));
            if (gate1292.accept()) continue;
            playFirebendingParticles(spark, 1, .05, .05, .05, .02);
            if (ring[n+6] != 0) spark.getWorld().spawnParticle(Particle.LARGE_SMOKE, spark, 1, 0, 0, 0, .02);
        }
        playFirebendingParticles(at, count, ring[140], ring[140], ring[140], ring[141]);
        if (ring[142] != 0) playFirebendingSound(at);
    }

    private void damage(Location from, Location to) {
        double reach = BloodRules.airjet_rush_area(launched, radius);
        int checked = 0;
        for (var entity : ProjectileContact.between(this, from, to, reach)) {
            var liveBranch456 = BloodGate.FlameRush_damage_branch1.observe(++checked > state[4]);
            if (liveBranch456.probe == 2) liveBranch456 = liveBranch456.observe(isRemoved());
            if (liveBranch456.probe == 3) liveBranch456 = liveBranch456.observe(hit.size() >= state[2]);
            if (liveBranch456.accept()) break;
            if (!(entity instanceof LivingEntity target) || hit.contains(target.getUniqueId())) continue;
            Location contact = from.clone();
            if (from != to) {
                Vector center = target.getBoundingBox().getCenter();
                BloodRules.blazejet_nearest(to.getX()-from.getX(), to.getY()-from.getY(), to.getZ()-from.getZ(),
                        center.getX()-from.getX(), center.getY()-from.getY(), center.getZ()-from.getZ(), impact);
                contact.add(impact[0], impact[1], impact[2]);
            }
            var gate1293 = BloodGate.FlameRush_damage_gate1.observe(ProjectileContact.overlapsSphere(contact, reach, target.getBoundingBox()));
            if (gate1293.probe == 2) gate1293 = gate1293.observe(reachable(contact, target));
            if (gate1293.accept()) continue;
            if (!commit()) return;
            var effectGate225 = BloodGate.FlameRush_damage_effect1.observe(reachable(contact, target));
            if (effectGate225.probe == 2) effectGate225 = effectGate225.observe(DamageHandler.damageEntityConfirmed(target, damage, this));
            if (effectGate225.accept()) hit.add(target.getUniqueId());
        }
    }

    private final int[] trailCells = new int[1 + 128 * 3];

    private void trail() {
        Location cell = at.getBlock().getLocation().add(.5, .5, .5);
        trailCells[0] = 0;
        do {
            int end = BloodRules.airjet_cells(state[1], radius, cell.getX(), cell.getY(), cell.getZ(),
                    at.getX(), at.getY(), at.getZ(), trailCells);
            for (int i = 1; i < end; i += 3) {
                var gate1294 = BloodGate.FlameRush_trail_gate1.observe(flames.size() >= state[2]);
                if (gate1294.probe == 2) gate1294 = gate1294.observe(isRemoved());
                if (gate1294.accept()) return;
                Location center = cell.clone().add(trailCells[i], trailCells[i + 1], trailCells[i + 2]);
                if (!BlockSource.loaded(center)) continue;
                Block floor = center.getBlock();
                if (!dryFloor(floor)) continue;
                Location air = center.add(0, 1, 0);
                var gate1295 = BloodGate.FlameRush_trail_gate2.observe(open(air));
                if (gate1295.probe == 2) gate1295 = gate1295.observe(flames.contains(air.getBlock()));
                if (gate1295.probe == 3) gate1295 = gate1295.observe(clear(at, air));
                if (gate1295.accept()) continue;
                if (light(air.getBlock(), (int) state[3]) != null) flames.add(air.getBlock());
            }
        } while (trailCells[0] >= 0);
    }

    @Override public String getName() { return "FlameRush"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.FlameRush.getCooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.FlameRush.isSneakAbility; }
    @Override public boolean isCollidable() { return launched; }
    @Override public double getCollisionRadius() { return BloodRules.airjet_rush_area(true, radius); }
    @Override public List<Location> getLocations() { return launched ? List.of(at.clone()) : List.of(); }
    @Override public ElementalPart elementAt(Location point) { return launched ? ElementalPart.FIRE_SHOT : ElementalPart.NONE; }
    @Override public Object createNewComboInstance(Player player) { return new FlameRush(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
}
