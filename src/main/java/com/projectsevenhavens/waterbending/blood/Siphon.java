package com.projectsevenhavens.waterbending.blood;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.BloodAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.Wilds;

/** A confirmed hit sends one stream back. Healing starts only when it reaches the caster. */
public final class Siphon extends BloodAbility implements ComboAbility {
    private static final Set<UUID> OPENING = new HashSet<>();
    private LivingEntity target;
    private World world;
    private int duration;
    private record Trail(double height, int splash, double spread, double drip, double chance, double minimum) {}
    private Trail trail;
    private double range, damage, returnSpeed;
    private BloodTargets.Pulse outbound;
    private EffectTravel.Flight returning;
    private Location source;
    private long drainedAt;

    public Siphon(Player player) { this(player, null); }

    public Siphon(Player player, Entity contact) {
        super(player);
        var gate2702 = BloodGate.Siphon_Siphon_gate1.observe(bPlayer == null);
        if (gate2702.probe == 2) gate2702 = gate2702.observe(hasAbility(player, Siphon.class));
        if (gate2702.probe == 3) gate2702 = gate2702.observe(OPENING.add(player.getUniqueId()));
        if (gate2702.accept()) return;
        try {
            if (!bPlayer.canBendIgnoreBinds(this)) return;
            world = player.getWorld();
            double[] plan = new double[10];
            if (!BloodRules.plant_siphon(Wilds.number(this, "range", BloodTuning.Wilds_Siphon_Range), Wilds.ticks(this, "duration", BloodTuning.Wilds_Siphon_Duration),
                    Wilds.number(this, "damage", BloodTuning.Wilds_Siphon_Damage), plan)) throw new IllegalStateException("Incomplete Siphon plan");
            range = plan[0];
            duration = (int) plan[1];
            damage = plan[2];
            returnSpeed = plan[3];
            target = contact == null ? BloodTargets.focus(this, range)
                    : contact instanceof LivingEntity living ? living : null;
            int steps = BloodRules.currentshift_siphon(contact != null, damage, plan);
            var gate2703 = BloodGate.Siphon_Siphon_gate2.observe(steps == 0);
            if (gate2703.probe == 2) gate2703 = gate2703.observe(target == null);
            if (gate2703.probe == 3) gate2703 = gate2703.observe(validTarget());
            if (gate2703.accept()) return;
            trail = new Trail(plan[4], (int) plan[5], plan[6], plan[7], plan[8], plan[9]);
            for (; steps != 0; steps >>>= 4) {
                switch (steps & 15) {
                    case BloodRules.CURRENTSHIFT_OP_START -> {
                        start(false);
                        var gate2704 = BloodGate.Siphon_Siphon_gate3.observe(CastChecks.active(this));
                        if (gate2704.probe == 2) gate2704 = gate2704.observe(bPlayer.canBendIgnoreBinds(this));
                        if (gate2704.probe == 3) gate2704 = gate2704.observe(validTarget());
                        if (gate2704.accept()) { remove(); return; }
                    }
                    case BloodRules.CURRENTSHIFT_OP_REFOCUS -> {
                        if (BloodTargets.focus(this, range) != target) { remove(); return; }
                    }
                    case BloodRules.CURRENTSHIFT_OP_DEBIT -> {
                        var gate2705 = BloodGate.Siphon_Siphon_gate4.observe(CastChecks.active(this));
                        if (gate2705.probe == 2) gate2705 = gate2705.observe(Stamina.spend(this, false));
                        if (gate2705.accept()) { remove(); return; }
                        ChatUtil.castStarted(this);
                    }
                    case BloodRules.CURRENTSHIFT_OP_COOLDOWN -> bPlayer.addCooldown(this);
                    case BloodRules.CURRENTSHIFT_OP_PULSE -> outbound = new BloodTargets.Pulse(this);
                    case BloodRules.CURRENTSHIFT_OP_DRAIN -> drain();
                    default -> throw new IllegalStateException("Unknown Siphon start step");
                }
            }
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    private void drain() {
        int contact = BloodRules.plasma_flight(true, true, false, false);
        complete(contact);
    }

    private void complete(int action) {
        for (int steps = BloodRules.currentshift_arrival(action); steps != 0; steps >>>= 4) {
            switch (steps & 15) {
                case BloodRules.CURRENTSHIFT_OP_REMOVE -> remove();
                case BloodRules.CURRENTSHIFT_OP_MARK -> {
                    outbound = null;
                    source = BloodTargets.center(target);
                }
                case BloodRules.CURRENTSHIFT_OP_CONSUME -> returning = null;
                case BloodRules.CURRENTSHIFT_OP_DAMAGE -> {
                    var gate2706 = BloodGate.Siphon_complete_gate1.observe(CastChecks.maintain(this, false));
                    if (gate2706.probe == 2) gate2706 = gate2706.observe(validTarget());
                    if (gate2706.probe == 3) gate2706 = gate2706.observe(DamageHandler.damageEntityConfirmed(target, damage, this));
                    if (gate2706.probe == 4) gate2706 = gate2706.observe(CastChecks.active(this));
                    if (gate2706.probe == 5) gate2706 = gate2706.observe(player.getWorld() != world);
                    if (gate2706.accept()) { remove(); return; }
                }
                case BloodRules.CURRENTSHIFT_OP_RETURN -> {
                    drainedAt = getRunningTicks();
                    returning = new EffectTravel.Flight(source, returnSpeed);
                }
                case BloodRules.CURRENTSHIFT_OP_REGEN -> {
                    int[] effect = new int[2];
                    BloodRules.plasma_regen(Wilds.ticks(this, "regeneration", BloodTuning.Wilds_Siphon_Regeneration),
                            Wilds.ticks(this, "regeneration-level", BloodTuning.Wilds_Siphon_RegenerationLevel), effect);
                    player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, effect[0], effect[1]));
                }
                default -> throw new IllegalStateException("Unknown Siphon arrival step");
            }
        }
    }

    private boolean validTarget() {
        var decision1295 = BloodGate.Siphon_validTarget_decision1.observe(player.getWorld() == world);
        if (decision1295.probe == 2) decision1295 = decision1295.observe(BloodTargets.eligible(this, target));
        if (decision1295.probe == 3) decision1295 = decision1295.observe(BloodTargets.reachable(this, target, range));
        return decision1295.accept();
    }

    @Override public void progress() {
        var gate2707 = BloodGate.Siphon_progress_gate1.observe(player.getWorld() != world);
        if (gate2707.probe == 2) gate2707 = gate2707.observe(CastChecks.maintain(this, false));
        if (gate2707.accept()) { remove(); return; }
        if (outbound != null) {
            var decision1296 = BloodGate.Siphon_progress_decision1.observe(validTarget());
            if (decision1296.probe == 2) decision1296 = decision1296.observe(outbound.advance(this, target, range));
            boolean advanced = decision1296.accept();
            int action = BloodRules.plasma_flight(advanced, advanced && outbound.arrived(), false, false);
            complete(action);
            return;
        }
        Location to = player.getLocation().add(0, trail.height(), 0);
        var decision1297 = BloodGate.Siphon_progress_decision2.observe(returning == null);
        if (decision1297.probe == 2) decision1297 = decision1297.observe(BloodRules.plasma_return(getRunningTicks(), drainedAt, duration, range, source.distanceSquared(to)));
        if (decision1297.probe == 3) decision1297 = decision1297.observe(returning.advance(this, to));
        if (decision1297.accept()) { remove(); return; }
        Location head = returning.head();
        world.spawnParticle(Particle.SPLASH, head, trail.splash(), trail.spread(), trail.spread(), trail.spread(), 0);
        Vector direction = head.toVector().subtract(source.toVector());
        double length = direction.length();
        var decision1298 = BloodGate.Siphon_progress_decision3.observe(length > trail.minimum());
        if (decision1298.probe == 2) decision1298 = decision1298.observe(BloodTargets.clear(this, source, head));
        if (decision1298.accept()) {
            double[] marks = new double[33 * 3];
            int count = BloodRules.plasma_trail(direction.getX(), direction.getY(), direction.getZ(), length, marks);
            count = BloodRules.currentshift_trail(source.getX(), source.getY(), source.getZ(), count, marks);
            if (count < 0) throw new IllegalStateException("Incomplete Siphon trail");
            for (int i = 0; i < count; i++) {
                if (ThreadLocalRandom.current().nextDouble() < trail.chance()) {
                    Location point = source.clone();
                    point.setX(marks[3*i]);
                    point.setY(marks[3*i+1]);
                    point.setZ(marks[3*i+2]);
                    world.spawnParticle(Particle.FALLING_WATER, point, 1, trail.drip(), trail.drip(), trail.drip(), 0);
                }
            }
        }
        complete(BloodRules.plasma_flight(true, returning.arrived(), true, false));
    }

    @Override public Siphon createNewComboInstance(Player player) { return new Siphon(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "Siphon"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, BloodTuning.Wilds_Siphon_Cooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Siphon.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Siphon.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Siphon.isCollidable; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Siphon.consumesSustainedStamina; }
}
