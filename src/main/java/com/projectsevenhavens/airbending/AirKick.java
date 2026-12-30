package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.wilds.Wilds;

/** Push away from the caster's forward axis, preserving an airborne opponent's vertical speed. */
public final class AirKick extends AirAbility {
    private Location origin, eye;
    private Vector right;
    private final java.util.Set<java.util.UUID> hit = new java.util.HashSet<>();
    private double previous;
    private boolean paid;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double radius;
    @Attribute("Push") private double power;

    public AirKick(Player player) {
        super(player);
        CastChecks.open(this, this::kick);
    }

    private void kick() {
        origin = player.getLocation();
        eye = GeneralMethods.getBendingEye(player);
        Vector forward = CastChecks.horizontal(player);
        right = new Vector(-forward.getZ(), 0, forward.getX());
        radius = Wilds.number(this, "range", BloodTuning.Wilds_AirKick_Range);
        power = Wilds.number(this, "push", BloodTuning.Wilds_AirKick_Push);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_AirKick_Cooldown);
        double[] limits = new double[2];
        var decision109 = BloodGate.AirKick_kick_decision1.observe(BloodRules.glide_kick_open(radius, power, limits));
        if (decision109.probe == 2) decision109 = decision109.observe(CastChecks.permitted(this, eye));
        if (decision109.accept()) return;
        start(false);
        if (!CastChecks.active(this)) return;
        if (!BloodRules.glide_kick_open(radius, power, limits)) { remove(); return; }
        radius = limits[0];
        power = limits[1];
    }

    private boolean payForHit() {
        if ((BloodRules.glide_kick_state(paid, hit.size(), previous, radius) & 1) != 0) paid = CastChecks.pay(this);
        return paid;
    }

    private static final double[] RING_TRIG = new double[24];
    static {
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            RING_TRIG[2*i] = Math.sin(angle);
            RING_TRIG[2*i+1] = Math.cos(angle);
        }
    }

    @Override public void progress() {
        var decision110 = BloodGate.AirKick_progress_decision1.observe(CastChecks.maintain(this, !paid));
        if (decision110.probe == 2) decision110 = decision110.observe(CastChecks.permitted(this, origin));
        boolean active = decision110.accept();
        double[] ring = new double[33];
        int points = BloodRules.glide_kick_wave(active, active ? getRunningTicks() : 0, radius, previous, RING_TRIG, ring);
        if (points < 0) { remove(); return; }
        if (points == 0) return;
        double front = ring[26];
        Location waist = origin.clone().add(0, ring[27], 0);
        for (int i = 0; i < points; i++) {
            Location point = waist.clone().add(ring[2+2*i], 0, ring[3+2*i]);
            if (GustContact.visible(this, waist, point)) GustContact.cloud(point, 1, ring[28]);
        }
        for (var entity : origin.getWorld().getNearbyEntities(origin, front, front, front)) {
            var gate165 = BloodGate.AirKick_progress_gate1.observe(isRemoved());
            if (gate165.probe == 2) gate165 = gate165.observe(hit.size() >= ring[32]);
            if (gate165.accept()) break;
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch28 = BloodGate.AirKick_progress_branch1.observe(target == player);
            if (liveBranch28.probe == 2) liveBranch28 = liveBranch28.observe(hit.contains(target.getUniqueId()));
            if (liveBranch28.accept()) continue;
            if (target.getWorld() != origin.getWorld()) continue;
            double d2 = target.getLocation().distanceSquared(origin);
            var decision111 = BloodGate.AirKick_progress_decision2.observe(BloodRules.glide_kick_contact(d2, ring[0], ring[1]));
            if (decision111.probe == 2) decision111 = decision111.observe(GustContact.movable(this, target));
            if (decision111.probe == 3) decision111 = decision111.observe(GustContact.clear(this, eye, GustContact.center(target), ring[29]));
            if (decision111.accept()) continue;
            Vector offset = target.getLocation().toVector().subtract(origin.toVector());
            double[] impulse = {right.getX(), right.getY(), right.getZ()};
            BloodRules.glide_kick_push(offset.getX(), offset.getY(), offset.getZ(), power,
                    target.isOnGround(), target.getVelocity().getY(), impulse);
            Vector push = new Vector(impulse[0], impulse[1], impulse[2]);
            if (!WindImpulse.push(this, target, push, () -> CastChecks.maintain(this, !paid), this::payForHit)) continue;
            hit.add(target.getUniqueId());
            if ((BloodRules.glide_kick_state(paid, hit.size(), front, radius) & 2) != 0) bPlayer.addCooldown(this);
            if (isRemoved()) break;
            Location at = target.getLocation().add(0, ring[30], 0);
            var effectGate20 = BloodGate.AirKick_progress_effect1.observe(CastChecks.permitted(this, at));
            if (effectGate20.probe == 2) effectGate20 = effectGate20.observe(reactAt(at, push));
            if (effectGate20.accept()) GustContact.cloud(at, 5, ring[31]);
        }
        previous = front;
        if ((BloodRules.glide_kick_state(paid, hit.size(), front, radius) & 4) != 0) remove();
    }

    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.AirKick.consumesSustainedStamina; }
    @Override public String getName() { return "AirKick"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, BloodTuning.Wilds_AirKick_Cooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.AirKick.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.AirKick.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.AirKick.isCollidable; }
    @Override public Location getLocation() { return origin; }
    @Override public ElementalPart elementAt(Location at) { return ElementalPart.WIND; }
}
