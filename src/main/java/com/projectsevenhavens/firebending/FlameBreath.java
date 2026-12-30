package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Each breath extends the visible cone. A body crossing multiple samples receives one pulse. */
public final class FlameBreath extends FlameCast implements ComboAbility {
    private static final int[] RAINBOW = {0xff0900, 0xff7f00, 0xffef00, 0x00f11d, 0x00ffff, 0x0079ff, 0xa800ff};
    private record Sample(Location point, double radius) {}
    private final Map<UUID, Long> nextHit = new HashMap<>();
    private final Map<Block, TempBlock> fire = new HashMap<>();
    private final List<Sample> stream = new ArrayList<>();
    private final double range, speed, damage;
    private final int duration, interval, burn;
    private final boolean ground, rainbow;
    private double reach;
    private final double[] cone = new double[342], path = new double[3 * 161];

    public FlameBreath(Player player) {
        super(player);
        range = number("range", BloodTuning.Rule_FlameBreath_number_range_Default, BloodTuning.Rule_FlameBreath_number_range_Min, BloodTuning.Rule_FlameBreath_number_range_Max);
        speed = number("speed", BloodTuning.Rule_FlameBreath_number_speed_Default, BloodTuning.Rule_FlameBreath_number_speed_Min, BloodTuning.Rule_FlameBreath_number_speed_Max);
        damage = number("damage", BloodTuning.Rule_FlameBreath_number_damage_Default, BloodTuning.Rule_FlameBreath_number_damage_Min, BloodTuning.Rule_FlameBreath_number_damage_Max);
        int[] times = new int[2];
        int ticks = Wilds.ticks(this, "duration", BloodTuning.Wilds_FlameBreath_Duration);
        int delay = Wilds.ticks(this, "hit-interval", BloodTuning.Wilds_FlameBreath_HitInterval);
        boolean ignite = Wilds.flag(this, "burn-entities", BloodTuning.Wilds_FlameBreath_BurnEntities);
        duration = BloodRules.blazejet_pulses(ticks, delay, ignite,
                ignite ? Wilds.ticks(this, "fire-ticks", BloodTuning.Wilds_FlameBreath_FireTicks) : 0, times);
        interval = times[0];
        burn = times[1];
        ground = Wilds.flag(this, "burn-ground", BloodTuning.Wilds_FlameBreath_BurnGround);
        var decision695 = BloodGate.FlameBreath_FlameBreath_decision1.observe(Wilds.flag(this, "rainbow", BloodTuning.Wilds_FlameBreath_Rainbow));
        if (decision695.probe == 2) decision695 = decision695.observe(player.hasPermission("bending.ability.FlameBreath.rainbow"));
        rainbow = decision695.accept();
        begin(false, () -> open(GeneralMethods.getBendingEye(player)));
    }

    @Override public void progress() {
        Location eye = GeneralMethods.getBendingEye(player);
        boolean active = CastChecks.maintain(this, false);
        var decision696 = BloodGate.FlameBreath_progress_decision1.observe(active);
        if (decision696.probe == 2) decision696 = decision696.observe(player.isSneaking());
        boolean held = decision696.accept();
        var decision697 = BloodGate.FlameBreath_progress_decision2.observe(held);
        if (decision697.probe == 2) decision697 = decision697.observe(bPlayer.canCurrentlyBendWithWeapons());
        boolean armed = decision697.accept();
        var liveBranch451 = BloodGate.FlameBreath_progress_branch1.observe(BloodRules.finaljetstream_window(true, active, held, armed,
                armed ? getRunningTicks() : 0, duration));
        if (liveBranch451.probe == 2) liveBranch451 = liveBranch451.observe(open(eye));
        if (liveBranch451.accept()) {
            remove();
            return;
        }
        stream.clear();
        fire.values().removeIf(TempBlock::isReverted);
        at = eye;
        Vector direction = eye.getDirection();
        int points = BloodRules.blazejet_breath(getRunningTicks(), reach, speed, range, ground,
                direction.getX(), direction.getY(), direction.getZ(), cone);
        reach = cone[192];
        Particle.Spell color = rainbow && player.hasPermission("bending.ability.FlameBreath.rainbow")
                ? new Particle.Spell(Color.fromRGB(RAINBOW[(int) cone[337]]), .7f) : null;
        for (int i = 1; i <= points && !isRemoved(); i++) {
            int sampleIndex = (i - 1) * 3;
            int k = 193 + sampleIndex;
            Location sample = eye.clone().add(cone[k], cone[k+1], cone[k+2]);
            if (!advance(sample)) break;
            double radius = cone[sampleIndex + 1];
            stream.add(new Sample(sample, radius));
            int count = (int) cone[144 + i - 1];
            int particles = Math.abs(count);
            double spread = cone[sampleIndex + 2];
            if (color == null) playFirebendingParticles(sample, particles, spread, spread, spread);
            else sample.getWorld().spawnParticle(Particle.INSTANT_EFFECT, sample, particles, spread, spread, spread, 0, color);
            var gate1274 = BloodGate.FlameBreath_progress_gate1.observe(count < 0);
            if (gate1274.probe == 2) gate1274 = gate1274.observe(fire.size() < cone[339]);
            if (gate1274.accept()) {
                Block cell = sample.getBlock();
                var gate1275 = BloodGate.FlameBreath_progress_gate2.observe(cell.getType().isAir());
                if (gate1275.probe == 2) gate1275 = gate1275.observe(fire.containsKey(cell));
                if (gate1275.accept()) {
                    TempBlock lease = light(cell, (int) cone[341]);
                    if (lease != null) fire.put(cell, lease);
                }
            }
        }
        var gate1276 = BloodGate.FlameBreath_progress_gate3.observe(isRemoved());
        if (gate1276.probe == 2) gate1276 = gate1276.observe(stream.isEmpty());
        if (gate1276.accept()) return;
        if (cone[338] != 0) playFirebendingSound(at);
        affect(eye);
    }

    private boolean advance(Location sample) {
        Location start = at;
        int end = BloodRules.blazejet_segment(sample.getX()-at.getX(), sample.getY()-at.getY(),
                sample.getZ()-at.getZ(), path);
        if (end == 0) return false;
        for (int i = 0; i < end; i += 3) {
            Location next = start.clone().add(path[i], path[i+1], path[i+2]);
            if (step(at, next, ElementalPart.FIRE_SHOT) != Step.OPEN) return false;
            at = next;
        }
        return true;
    }

    private void affect(Location eye) {
        var bounds = BoundingBox.of(eye, at).expand(stream.getLast().radius);
        long age = getRunningTicks();
        long[] deadlines = new long[nextHit.size() + 1];
        int cursor = 1;
        for (long deadline : nextHit.values()) deadlines[cursor++] = deadline;
        long nextPulse = BloodRules.finaljetstream_pulses(age, interval, burn, deadlines);
        var entries = nextHit.values().iterator();
        for (int i = 1; i < deadlines.length; i++) {
            entries.next();
            if (deadlines[i] != 0) entries.remove();
        }
        int seen = 0;
        for (var entity : eye.getWorld().getNearbyEntities(bounds)) {
            var liveBranch452 = BloodGate.FlameBreath_affect_branch1.observe(++seen > cone[339]);
            if (liveBranch452.probe == 2) liveBranch452 = liveBranch452.observe(isRemoved());
            if (liveBranch452.probe == 3) liveBranch452 = liveBranch452.observe(nextHit.size() >= cone[340]);
            if (liveBranch452.accept()) break;
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch453 = BloodGate.FlameBreath_affect_branch2.observe(target == player);
            if (liveBranch453.probe == 2) liveBranch453 = liveBranch453.observe(nextHit.containsKey(target.getUniqueId()));
            if (liveBranch453.accept()) continue;
            var body = target.getBoundingBox();
            if (stream.stream().noneMatch(p -> ProjectileContact.overlapsSphere(p.point, p.radius, body)
                    && reachable(p.point, target))) continue;
            Location before = target.getLocation();
            if (!DamageHandler.damageEntityConfirmed(target, damage, this)) continue;
            nextHit.put(target.getUniqueId(), nextPulse);
            var effectGate223 = BloodGate.FlameBreath_affect_effect1.observe(deadlines[0] != 0);
            if (effectGate223.probe == 2) effectGate223 = effectGate223.observe(CastChecks.active(this));
            if (effectGate223.probe == 3) effectGate223 = effectGate223.observe(before.equals(target.getLocation()));
            if (effectGate223.probe == 4) effectGate223 = effectGate223.observe(Wilds.hostile(this, target));
            if (effectGate223.accept())
                FireDamageTimer.ignite(this, target, (int) deadlines[0]);
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        stream.clear();
        fire.clear(); // The individual ground flames retain their 60-tick leases.
        super.remove();
        if (paid) bPlayer.addCooldown(this);
    }

    @Override public String getName() { return "FlameBreath"; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.FlameBreath.isSneakAbility; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.FlameBreath.getCooldown); }
    @Override public List<Location> getLocations() { return stream.stream().map(p -> p.point.clone()).toList(); }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.FIRE_SHOT; }
    @Override public Object createNewComboInstance(Player player) { return new FlameBreath(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
}
