package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** Two punches fix the ends of a lightning bolt. Lightning owns the discharge and every branch. */
public final class LightningSpan extends Lightning implements HeldTechnique {
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.DAMAGE) private double damage;
    private double range, length, radius;
    private int timeout, warning;
    private SurfaceMark first, second;
    private long armed;
    private EffectTravel.Flight lead;
    private boolean firing;

    public LightningSpan(Player player) {
        super(player, false);
        CastChecks.open(this, () -> {
            double[] config = {
                Wilds.number(this, "range", BloodTuning.Wilds_LightningSpan_Range),
                Wilds.number(this, "length", BloodTuning.Wilds_LightningSpan_Length),
                Wilds.number(this, "radius", BloodTuning.Wilds_LightningSpan_Radius),
                Wilds.number(this, "damage", BloodTuning.Wilds_LightningSpan_Damage),
                Wilds.ticks(this, "timeout", BloodTuning.Wilds_LightningSpan_Timeout),
                Wilds.ticks(this, "warning", BloodTuning.Wilds_LightningSpan_Warning)
            };
            BloodRules.charge_span_settings(config);
            range = config[0];
            length = config[1];
            radius = config[2];
            damage = config[3];
            timeout = (int) config[4];
            warning = (int) config[5];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_LightningSpan_Cooldown);
            if (!eligible()) return;
            first = SurfaceMark.aim(this, range, true);
            if (first == null) return;
            start(false);
            if (CastChecks.active(this)) {
                BlockSource.reserveMiningClick(player, first.block());
                mark();
            }
        });
    }

    private boolean eligible() {
        var policy = BloodGate.LightningSpan_eligible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> bPlayer.canLightningbend();
                case 2 -> bPlayer.canCurrentlyBendWithWeapons();
                case 3 -> getConfig().getBoolean("Abilities.Fire.Lightning.AllowOnFireJet");
                case 4 -> hasAbility(player, FireJet.class);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public boolean holding() { return second == null; }

    @Override public void release() {} // A mark survives Sneak-up until the second punch or a slot change.

    private void mark() {
        player.spawnParticle(Particle.ELECTRIC_SPARK, first.point(), 4, .04, .04, .04, .01);
    }

    @Override public void punch() {
        var decision787 = BloodGate.LightningSpan_punch_decision1.observe(holding());
        if (decision787.probe == 2) decision787 = decision787.observe(CastChecks.maintain(this, true));
        if (decision787.probe == 3) decision787 = decision787.observe(eligible());
        if (decision787.probe == 4) decision787 = decision787.observe(BloodRules.volt_span(getRunningTicks(), true, timeout, warning) < 0);
        if (decision787.probe == 5) decision787 = decision787.observe(first.visible(this, range));
        if (decision787.accept()) { remove(); return; }
        SurfaceMark candidate = SurfaceMark.aim(this, range, true);
        var liveBranch480 = BloodGate.LightningSpan_punch_branch1.observe(candidate == null);
        if (liveBranch480.probe == 2) liveBranch480 = liveBranch480.observe(candidate.intact(this));
        if (liveBranch480.accept()) return;
        double span = first.point().distanceSquared(candidate.point());
        double speed = BloodRules.finalthunderhead_span(span, length);
        var gate1509 = BloodGate.LightningSpan_punch_gate1.observe(speed < 0);
        if (gate1509.probe == 2) gate1509 = gate1509.observe(SurfaceMark.clear(this, first.point(), candidate.point()));
        if (gate1509.accept()) return;
        second = candidate;
        if (!CastChecks.pay(this)) { remove(); return; }
        BlockSource.reserveMiningClick(player, second.block());
        lead = new EffectTravel.Flight(GeneralMethods.getBendingEye(player), speed);
        armed = -1;
        bPlayer.addCooldown(this);
    }

    private void warnLine(long age) {
        Location from = first.point();
        Vector delta = second.point().toVector().subtract(from.toVector());
        double[] samples = new double[88];
        int count = BloodRules.charge_warning(age, warning, delta.getX(), delta.getY(), delta.getZ(), samples);
        if (count < 0) throw new IllegalStateException("Lightning warning span");
        for (int i = 0; i <= count; i++)
            playLightningbendingParticle(from.clone().add(samples[3 * i], samples[3 * i + 1], samples[3 * i + 2]), 0, 0, 0);
        var effectGate260 = BloodGate.LightningSpan_warnLine_effect1.observe(samples[87] >= 0);
        if (effectGate260.probe == 2) effectGate260 = effectGate260.observe(getConfig().getBoolean("Properties.Fire.PlaySound"));
        if (effectGate260.accept())
            from.getWorld().playSound(from.clone().add(samples[84], samples[85], samples[86]), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE,
                    .28f, (float) samples[87]);
    }

    @Override public void progress() {
        if (firing) { super.progress(); return; }
        var gate1510 = BloodGate.LightningSpan_progress_gate1.observe(CastChecks.maintain(this, holding()));
        if (gate1510.probe == 2) gate1510 = gate1510.observe(first.intact(this));
        if (gate1510.accept()) { remove(); return; }
        if (holding()) {
            if (!eligible()) { remove(); return; }
            int action = BloodRules.volt_span(getRunningTicks(), true, timeout, warning);
            if (action < 0) remove();
            else if (action == 1) mark();
            return;
        }
        var gate1511 = BloodGate.LightningSpan_progress_gate2.observe(second.intact(this));
        if (gate1511.probe == 2) gate1511 = gate1511.observe(SurfaceMark.clear(this, first.point(), second.point()));
        if (gate1511.accept()) { remove(); return; }
        if (lead != null) {
            if (!lead.advance(this, first.point())) { remove(); return; }
            playLightningbendingParticle(lead.head(), 0, 0, 0);
            if (!lead.arrived()) return;
            lead = null;
            armed = getRunningTicks();
            warnLine(0);
            return;
        }
        long age = getRunningTicks() - armed;
        int action = BloodRules.volt_span(age, false, timeout, warning);
        if (action == 3) {
            firing = true;
            setDamage(damage);
            setRange(range);
            strikeBetween(first, second);
            super.progress();
        } else if (action == 2) warnLine(age);
    }

    @Override boolean intercepted(Location from, Location at) {
        var policy = BloodGate.LightningSpan_intercepted;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> FireShield.isWithinShield(at, player);
                case 2 -> reactAt(at, ElementalPart.ELECTRIC, at.toVector().subtract(from.toVector()));
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override boolean opponent(LivingEntity target) {
        var policy = BloodGate.LightningSpan_opponent;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> super.opponent(target);
                case 2 -> Wilds.hostile(this, target);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override double arcRadius() { return radius; }
    @Override public double getCollisionRadius() { return radius; }
    @Override public String getName() { return "LightningSpan"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return lead != null ? lead.head() : first == null ? null : first.point().clone(); }
    @Override public ElementalPart elementAt(Location at) { return firing ? ElementalPart.ELECTRIC : ElementalPart.NONE; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.LightningSpan.consumesSustainedStamina; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.LightningSpan.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.LightningSpan.isHarmlessAbility; }
}
