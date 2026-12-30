package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A low, advancing ground front. Quenching one lane leaves its neighbors moving. */
public final class FireWave extends FlameCast implements ComboAbility, ContactFields.Receiver {
    private record Sample(int lane, Location point) {}
    private final List<Sample> front = new ArrayList<>();
    // A null base permanently retires a blocked or quenched lane. The center route still guides the wave.
    private final Location[] bases;
    private final Set<UUID> hit = new HashSet<>();
    private final Map<Block, TempBlock> flames = new HashMap<>();
    private final Vector forward, side;
    private final double range, height, damage;
    private final int width;
    private double distance;
    private final double[] wavePlan = new double[255], span = new double[3];
    private final double[] bounds = new double[2];

    public FireWave(Player player) {
        super(player);
        forward = CastChecks.horizontal(player);
        side = new Vector(-forward.getZ(), 0, forward.getX());
        range = number("range", BloodTuning.Rule_FireWave_number_range_Default, BloodTuning.Rule_FireWave_number_range_Min, BloodTuning.Rule_FireWave_number_range_Max);
        height = number("height", BloodTuning.Rule_FireWave_number_height_Default, BloodTuning.Rule_FireWave_number_height_Min, BloodTuning.Rule_FireWave_number_height_Max);
        width = (int) number("width", BloodTuning.Rule_FireWave_number_width_Default, BloodTuning.Rule_FireWave_number_width_Min, BloodTuning.Rule_FireWave_number_width_Max);
        bases = new Location[2 * width + 1];
        damage = number("damage", BloodTuning.Rule_FireWave_number_damage_Default, BloodTuning.Rule_FireWave_number_damage_Min, BloodTuning.Rule_FireWave_number_damage_Max);
        if (begin(false, this::grounded)) {
            bPlayer.addCooldown(this);
            seedLanes();
        }
    }

    private boolean grounded() {
        Location feet = player.getLocation();
        Location base = surface(feet);
        var liveBranch447 = BloodGate.FireWave_grounded_branch1.observe(base == null);
        if (liveBranch447.probe == 2) liveBranch447 = liveBranch447.observe(clear(feet.clone().add(0, .1, 0), base.clone().add(0, .2, 0)));
        if (liveBranch447.accept()) return false;
        at = base;
        return true;
    }

    /** Establish the initial width along supported ground, stopping at gaps on either side. */
    private void seedLanes() {
        bases[width] = at;
        double[] offsets = new double[width * 30];
        int half = BloodRules.blazejet_seed(width, side.getX(), side.getZ(), offsets);
        for (int flank = 0; flank < 2; flank++) {
            Location previous = at;
            for (int i = flank*half; i < (flank+1)*half && !isRemoved(); i += 3) {
                Location point = at.clone().add(offsets[i], 0, offsets[i+1]);
                previous = follow(previous, point);
                if (previous == null) break;
                if (offsets[i+2] >= 0) bases[(int) offsets[i+2]] = previous;
            }
        }
    }

    private Location follow(Location from, Location point) {
        point.setY(from.getY());
        Location base = surface(point);
        return base != null && crossing(from, base) ? base : null;
    }

    private static final class Descent {
        static final int[] DROPS = new int[5];
        static final int CHECKS = BloodRules.heatwave_descent(DROPS);
    }

    /** Follow a stair or a drop, without climbing a wall or jumping a gap. */
    private Location surface(Location point) {
        probes: for (int dy : Descent.DROPS) {
            Location check = point.clone().add(0, dy, 0);
            if (!BlockSource.loaded(check)) return null;
            Block floor = check.getBlock();
            for (int checks = Descent.CHECKS; checks != 0; checks >>>= 4) {
                switch (checks & 15) {
                    case BloodRules.HEATWAVE_OP_GAP -> { var liveBranch448 = BloodGate.FireWave_surface_branch1.observe(floor.isPassable());
                    if (liveBranch448.probe == 2) liveBranch448 = liveBranch448.observe(wet(floor));
                    if (liveBranch448.accept()) continue probes; }
                    case BloodRules.HEATWAVE_OP_FLOOR -> { if (!dryFloor(floor)) return null; }
                    case BloodRules.HEATWAVE_OP_PERMIT -> { if (!CastChecks.permitted(this, check)) return null; }
                    case BloodRules.HEATWAVE_OP_SEAT -> {
                        Location base = point.clone();
                        base.setY(floor.getY() + 1);
                        return open(base) ? base : null;
                    }
                }
            }
        }
        return null;
    }

    @Override public void progress() {
        var decision692 = BloodGate.FireWave_progress_decision1.observe(CastChecks.maintain(this, false));
        if (decision692.probe == 2) decision692 = decision692.observe(player.isSneaking());
        if (decision692.probe == 3) decision692 = decision692.observe(bPlayer.canCurrentlyBendWithWeapons());
        if (decision692.probe == 4) decision692 = decision692.observe(BloodRules.blazejet_wave(getRunningTicks(), distance, range, height, width, forward.getX(), forward.getY(), forward.getZ(), side.getX(), side.getZ(), wavePlan));
        if (decision692.probe == 5) decision692 = decision692.observe(permitted(at));
        if (decision692.accept()) {
            remove();
            return;
        }
        Location next = follow(at, at.clone().add(wavePlan[241], wavePlan[242], wavePlan[243]));
        if (next == null) {
            remove();
            return;
        }
        at = next;
        distance = wavePlan[244];
        front.clear();
        ContactFields.forget(this);
        int levels = (int) wavePlan[1];
        for (int lane = -width; lane <= width && !isRemoved(); lane++) {
            int index = width + lane;
            if (bases[index] == null) continue;
            int row = 3 + index * 14;
            Location foot = lane == 0 ? at : follow(bases[index], at.clone().add(wavePlan[row], 0, wavePlan[row + 1]));
            bases[index] = foot;
            if (foot == null) continue;
            Location low = foot.clone().add(0, wavePlan[254], 0);
            for (int level = 0; level < levels; level++) {
                Location point = low.clone().add(0, level, 0);
                var gate1271 = BloodGate.FireWave_progress_gate1.observe(open(point));
                if (gate1271.probe == 2) gate1271 = gate1271.observe(level > 0);
                if (gate1271.probe == 3) gate1271 = gate1271.observe(clear(point.clone().subtract(0, 1, 0), point));
                if (gate1271.probe == 4) gate1271 = gate1271.observe(reactAt(point, ElementalPart.FIRE_SHOT, forward));
                if (gate1271.accept()) {
                    if (level == 0) bases[index] = null;
                    break;
                }
                front.add(new Sample(lane, point));
                if (wavePlan[row + 2 + level] > 0) {
                    playFirebendingParticles(point, 2, .15, .16, .15);
                    if (wavePlan[row + 2 + level] == 2)
                        point.getWorld().spawnParticle(Particle.SMOKE, point, 1, .12, .12, .12, .01);
                }
                var gate1272 = BloodGate.FireWave_progress_gate2.observe(level == 0);
                if (gate1272.probe == 2) gate1272 = gate1272.observe(flames.size() < wavePlan[251]);
                if (gate1272.probe == 3) gate1272 = gate1272.observe(flames.containsKey(foot.getBlock()));
                if (gate1272.accept()) {
                    TempBlock lease = light(foot.getBlock(), (int) wavePlan[252]);
                    if (lease != null) flames.put(foot.getBlock(), lease);
                }
            }
        }
        if (isRemoved()) return;
        if (front.isEmpty()) {
            remove();
            return;
        }
        if (wavePlan[2] != 0) playFirebendingSound(at);
        ContactFields.publish(this, getLocations(), wavePlan[253]);
        affect();
    }

    private boolean crossing(Location from, Location to) {
        BloodRules.blazejet_bridge(from.getY(), to.getY(), span);
        Location start = from.clone(), high = from.clone(), across = to.clone(), end = to.clone();
        start.setY(span[0]);
        high.setY(span[1]);
        across.setY(span[1]);
        end.setY(span[2]);
        var decision693 = BloodGate.FireWave_crossing_decision1.observe(clear(start, high));
        if (decision693.probe == 2) decision693 = decision693.observe(clear(high, across));
        if (decision693.probe == 3) decision693 = decision693.observe(clear(across, end));
        return decision693.accept();
    }

    private void affect() {
        double[] contact = new double[1];
        long sequence = BloodRules.heatwave_wave(front.size(), isRemoved(), contact);
        if (sequence == 0) return;
        scanFront(at);
        Location middle = at.clone();
        middle.setY(bounds[0]);
        int seen = 0;
        candidates: for (var entity : at.getWorld().getNearbyEntities(middle, wavePlan[248], bounds[1], wavePlan[248])) {
            var liveBranch449 = BloodGate.FireWave_affect_branch1.observe(isRemoved());
            if (liveBranch449.probe == 2) liveBranch449 = liveBranch449.observe(++seen > wavePlan[249]);
            if (liveBranch449.accept()) break;
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch450 = BloodGate.FireWave_affect_branch2.observe(target == player);
            if (liveBranch450.probe == 2) liveBranch450 = liveBranch450.observe(hit.contains(target.getUniqueId()));
            if (liveBranch450.accept()) continue;
            Location before = null;
            for (long steps = sequence; steps != 0; steps >>>= 4) {
                switch ((int) steps & 15) {
                    case BloodRules.HEATWAVE_OP_SNAPSHOT -> before = target.getLocation();
                    case BloodRules.HEATWAVE_OP_REACH -> {
                        if (front.stream().noneMatch(p -> ProjectileContact.touches(p.point, p.point, contact[0],
                                target.getBoundingBox()) && reachable(p.point, target))) continue candidates;
                    }
                    case BloodRules.HEATWAVE_OP_DAMAGE -> {
                        if (!DamageHandler.damageEntityConfirmed(target, damage, this)) continue candidates;
                    }
                    case BloodRules.HEATWAVE_OP_CLAIM -> hit.add(target.getUniqueId());
                    case BloodRules.HEATWAVE_OP_ACTIVE -> { if (!CastChecks.active(this)) continue candidates; }
                    case BloodRules.HEATWAVE_OP_GUARD -> {
                        var gate1273 = BloodGate.FireWave_affect_gate1.observe(Wilds.hostile(this, target));
                        if (gate1273.probe == 2) gate1273 = gate1273.observe(target.getLocation().equals(before));
                        if (gate1273.accept()) continue candidates;
                    }
                    case BloodRules.HEATWAVE_OP_BURN -> FireDamageTimer.ignite(this, target, (int) wavePlan[250]);
                    case BloodRules.HEATWAVE_OP_PUSH -> CastChecks.move(this, target,
                            new Vector(wavePlan[245], wavePlan[246], wavePlan[247]));
                }
            }
        }
    }

    private Sample nearest(Location point) {
        int index = scanFront(point);
        return index < 0 ? null : front.get(index);
    }

    private int scanFront(Location point) {
        double[] xyz = new double[front.size() * 3];
        int i = 0;
        for (Sample sample : front) {
            if (sample.point.getWorld() != point.getWorld()) throw new IllegalArgumentException("Cross-world FireWave contact");
            xyz[i++] = sample.point.getX();
            xyz[i++] = sample.point.getY();
            xyz[i++] = sample.point.getZ();
        }
        return BloodRules.embers_front(point.getX(), point.getY(), point.getZ(), xyz, bounds);
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        Sample sample = nearest(where);
        var decision694 = BloodGate.FireWave_accepts_decision1.observe(reaction == Reaction.FIRE_ABSORPTION);
        if (decision694.probe == 2) decision694 = decision694.observe(reaction == Reaction.WATER_EXTINGUISHES_FIRE);
        if (decision694.probe == 3) decision694 = decision694.observe(reaction == Reaction.AIR_EXTINGUISHES_FIRE);
        if (decision694.probe == 4) decision694 = decision694.observe(sample != null);
        if (decision694.probe == 5) decision694 = decision694.observe(open(sample.point));
        return decision694.accept();
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        Sample sample = nearest(where);
        if (sample == null || bases[width + sample.lane] == null) return false;
        bases[width + sample.lane] = null;
        front.removeIf(p -> p.lane == sample.lane);
        if (reaction == Reaction.WATER_EXTINGUISHES_FIRE)
            where.getWorld().spawnParticle(Particle.CLOUD, where, 6, .2, .2, .2, .02);
        if (front.isEmpty()) remove();
        else ContactFields.publish(this, getLocations(), wavePlan[253]);
        return true;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        for (TempBlock lease : flames.values())
            if (!lease.isReverted()) lease.setRevertTime(1500);
        flames.clear();
        java.util.Arrays.fill(bases, null);
        front.clear();
        super.remove();
    }

    @Override public String getName() { return "FireWave"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.FireWave.getCooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.FireWave.isSneakAbility; }
    @Override public List<Location> getLocations() { return front.stream().map(p -> p.point.clone()).toList(); }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.FLAME; }
    @Override public Object createNewComboInstance(Player player) { return new FireWave(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
}
