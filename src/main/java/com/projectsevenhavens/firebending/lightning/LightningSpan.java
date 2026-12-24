package com.projectsevenhavens.firebending.lightning;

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
            range = Math.clamp(Wilds.number(this, "range", 12), 2, 20);
            length = Math.clamp(Wilds.number(this, "length", 10), 2, 12);
            radius = Math.clamp(Wilds.number(this, "radius", .35), .05, 1);
            damage = Math.clamp(Wilds.number(this, "damage", 4), 0, 100);
            timeout = Math.clamp(Wilds.ticks(this, "timeout", 80), 1, 200);
            warning = Math.clamp(Wilds.ticks(this, "warning", 8), 1, 100);
            cooldown = Wilds.cooldown(this, 5000);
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
        return bPlayer.canLightningbend() && bPlayer.canCurrentlyBendWithWeapons()
                && (getConfig().getBoolean("Abilities.Fire.Lightning.AllowOnFireJet") || !hasAbility(player, FireJet.class));
    }

    @Override public boolean holding() { return second == null; }

    @Override public void release() {} // A mark survives Sneak-up until the second punch or a slot change.

    private void mark() {
        player.spawnParticle(Particle.ELECTRIC_SPARK, first.point(), 4, .04, .04, .04, .01);
    }

    @Override public void punch() {
        if (!holding() || !CastChecks.maintain(this, true) || !eligible()
                || getRunningTicks() >= timeout || !first.visible(this, range)) { remove(); return; }
        SurfaceMark candidate = SurfaceMark.aim(this, range, true);
        if (candidate == null || !candidate.intact(this)) return;
        double span = first.point().distanceSquared(candidate.point());
        if (span < 1 || span > length * length || !SurfaceMark.clear(this, first.point(), candidate.point())) return;
        second = candidate;
        if (!CastChecks.pay(this)) { remove(); return; }
        BlockSource.reserveMiningClick(player, second.block());
        lead = new EffectTravel.Flight(GeneralMethods.getBendingEye(player), 2.5);
        armed = -1;
        bPlayer.addCooldown(this);
    }

    private void warnLine(long age) {
        Location from = first.point();
        Vector delta = second.point().toVector().subtract(from.toVector());
        int count = (int) Math.ceil(delta.length() / .48);
        for (int i = 0; i <= count; i++)
            playLightningbendingParticle(from.clone().add(delta.clone().multiply(i / (double) count)), 0, 0, 0);
        if (age % 6 == 0 && getConfig().getBoolean("Properties.Fire.PlaySound"))
            from.getWorld().playSound(from.clone().add(delta.multiply(.5)), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE,
                    .28f, .8f + age / (float) warning);
    }

    @Override public void progress() {
        if (firing) { super.progress(); return; }
        if (!CastChecks.maintain(this, holding()) || !first.intact(this)) { remove(); return; }
        if (holding()) {
            if (!eligible() || getRunningTicks() >= timeout) remove();
            else if (getRunningTicks() % 4 == 0) mark();
            return;
        }
        if (!second.intact(this) || !SurfaceMark.clear(this, first.point(), second.point())) { remove(); return; }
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
        if (age >= warning) {
            firing = true;
            setDamage(damage);
            setRange(range);
            strikeBetween(first, second);
            super.progress();
        } else if (age > 0 && age % 3 == 0) warnLine(age);
    }

    @Override boolean intercepted(Location from, Location at) {
        return FireShield.isWithinShield(at, player)
                || reactAt(at, ElementalPart.ELECTRIC, at.toVector().subtract(from.toVector()));
    }

    @Override boolean opponent(LivingEntity target) {
        return super.opponent(target) && Wilds.hostile(this, target);
    }

    @Override double arcRadius() { return radius; }
    @Override public double getCollisionRadius() { return radius; }
    @Override public String getName() { return "LightningSpan"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return lead != null ? lead.head() : first == null ? null : first.point().clone(); }
    @Override public ElementalPart elementAt(Location at) { return firing ? ElementalPart.ELECTRIC : ElementalPart.NONE; }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
