package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.StanceAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.wilds.Wilds;

/** Returns a gust to a nearby melee attacker without reducing or redirecting the hit. */
public final class DeflectStance extends AirAbility implements StanceAbility {
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute("Push") private double push;
    @Attribute("Lift") private double lift;
    private World world;
    private long next;
    private int duration, interval;
    private boolean selected, countering;

    public DeflectStance(Player player) {
        super(player);
        if (bPlayer == null) return;
        StanceAbility old = bPlayer.getStance();
        if (old instanceof DeflectStance active) {
            if (Wilds.flag(active, "toggle", BloodTuning.Wilds_DeflectStance_Toggle)) active.remove();
            return;
        }
        CastChecks.open(this, () -> {
            world = player.getWorld();
            duration = Wilds.ticks(this, "duration", BloodTuning.Wilds_DeflectStance_Duration);
            interval = Wilds.ticks(this, "interval", BloodTuning.Wilds_DeflectStance_Interval);
            range = Wilds.number(this, "range", BloodTuning.Wilds_DeflectStance_Range);
            push = Wilds.number(this, "push", BloodTuning.Wilds_DeflectStance_Push);
            lift = Wilds.number(this, "lift", BloodTuning.Wilds_DeflectStance_Lift);
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_DeflectStance_Cooldown);
            start(false);
            if (!CastChecks.active(this)) return;
            var gate259 = BloodGate.DeflectStance_DeflectStance_gate1.observe(player.getWorld() != world);
            if (gate259.probe == 2) gate259 = gate259.observe(bPlayer.enterStance(old, this));
            if (gate259.accept()) {
                remove();
                return;
            }
            selected = true;
            if (old instanceof CoreAbility previous) previous.remove();
            if (!ready()) { remove(); return; }
            world.spawnParticle(Particle.CLOUD, player.getLocation().add(0, .3, 0), 8, .4, .1, .4, .01);
        });
    }

    private boolean ready() {
        return BloodRules.pressure_stance(selected, selected && bPlayer.getStance() == this, world == player.getWorld(),
                duration > 0 ? getRunningTicks() : 0, duration) && CastChecks.maintain(this, false);
    }

    private boolean inReach(LivingEntity attacker) {
        var decision156 = BloodGate.DeflectStance_inReach_decision1.observe(world == attacker.getWorld());
        if (decision156.probe == 2) decision156 = decision156.observe(world == player.getWorld());
        if (decision156.probe == 3) decision156 = decision156.observe(BloodRules.pressure_reach(range, attacker.getLocation().distanceSquared(player.getLocation())));
        return decision156.accept();
    }

    void hit(EntityDamageByEntityEvent hit, LivingEntity attacker) {
        var decision157 = BloodGate.DeflectStance_hit_decision1.observe(BloodRules.gusts_stance(countering, getCurrentTick(), next, hit.getFinalDamage()));
        if (decision157.probe == 2) decision157 = decision157.observe(ready());
        if (decision157.probe == 3) decision157 = decision157.observe(inReach(attacker));
        if (decision157.accept()) return;
        countering = true;
        try {
            Vector flat = attacker.getLocation().subtract(player.getLocation()).toVector().setY(0);
            double[] counter = new double[21];
            if (!BloodRules.finaltalent_deflect(push, lift, flat.getX(), flat.getZ(), counter)) {
                Vector fallback = CastChecks.horizontal(player);
                counter[3] = fallback.getX();
                counter[4] = fallback.getY();
                counter[5] = fallback.getZ();
                BloodRules.gusts_counter(push, lift, counter);
            }
            Vector direction = new Vector(counter[3], counter[4], counter[5]);
            Vector motion = new Vector(counter[0], counter[1], counter[2]);
            if (!WindImpulse.push(this, attacker, motion,
                    () -> !hit.isCancelled() && hit.getFinalDamage() > 0 && ready() && inReach(attacker),
                    () -> Stamina.spendForAction(this, "Counter"))) return;
            next = BloodRules.pressure_counter_ready(getCurrentTick(), interval);
            Location from = player.getLocation().add(0, 1, 0);
            for (int i = 6; i < counter.length; i += 3) {
                Location at = from.clone().add(counter[i], counter[i+1], counter[i+2]);
                var gate260 = BloodGate.DeflectStance_hit_gate1.observe(AirMovementRoute.clearGust(this, from, at.toVector().subtract(from.toVector()), .04));
                if (gate260.probe == 2) gate260 = gate260.observe(reactAt(at, ElementalPart.WIND, direction));
                if (gate260.accept()) break;
                world.spawnParticle(Particle.CLOUD, at, 2, .12, .12, .12, .015);
            }
            var gate261 = BloodGate.DeflectStance_hit_gate2.observe(isRemoved());
            if (gate261.probe == 2) gate261 = gate261.observe(getConfig().getBoolean("Properties.Air.PlaySound"));
            if (gate261.accept()) {
                world.playSound(from, Sound.ENTITY_BREEZE_SHOOT, .4f, 1.2f);
            }
        } finally {
            countering = false;
        }
    }

    @Override public void progress() {
        boolean live = ready();
        double[] spot = new double[3];
        int phase = BloodRules.pressure_stance_tick(live, live ? getRunningTicks() : 0, spot);
        if (phase < 0) { remove(); return; }
        if (phase > 0) {
            world.spawnParticle(Particle.CLOUD, player.getLocation().add(Math.cos(spot[0]) * spot[1], spot[2],
                    Math.sin(spot[0]) * spot[1]), 1, 0, 0, 0, 0);
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (selected) {
            bPlayer.endStance(this);
            bPlayer.addCooldown(this);
        }
    }

    @Override public String getName() { return "DeflectStance"; }
    @Override public String getStanceName() { return getName(); }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, BloodTuning.Wilds_DeflectStance_Cooldown); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.DeflectStance.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.DeflectStance.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.DeflectStance.isHarmlessAbility; }
}
