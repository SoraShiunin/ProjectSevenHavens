package com.projectsevenhavens.airbending;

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
            if (Wilds.flag(active, "toggle", true)) active.remove();
            return;
        }
        CastChecks.open(this, () -> {
            world = player.getWorld();
            duration = Wilds.ticks(this, "duration", 0);
            interval = Math.max(1, Wilds.ticks(this, "interval", 20));
            range = Wilds.number(this, "range", 4);
            push = Wilds.number(this, "push", .9);
            lift = Wilds.number(this, "lift", .2);
            cooldown = Wilds.cooldown(this, 2000);
            start(false);
            if (!CastChecks.active(this)) return;
            if (player.getWorld() != world || !bPlayer.enterStance(old, this)) {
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
        return selected && bPlayer.getStance() == this && world == player.getWorld()
                && (duration <= 0 || getRunningTicks() < duration) && CastChecks.maintain(this, false);
    }

    private boolean inReach(LivingEntity attacker) {
        double reach = Math.clamp(range, 0, 16);
        return world == attacker.getWorld() && world == player.getWorld()
                && attacker.getLocation().distanceSquared(player.getLocation()) <= reach * reach;
    }

    void hit(EntityDamageByEntityEvent hit, LivingEntity attacker) {
        if (countering || getCurrentTick() < next || !(hit.getFinalDamage() > 0) || !Double.isFinite(hit.getFinalDamage())
                || !ready() || !inReach(attacker)) return;
        countering = true;
        try {
            Vector flat = attacker.getLocation().subtract(player.getLocation()).toVector().setY(0);
            Vector direction = flat.lengthSquared() < .001 ? CastChecks.horizontal(player) : flat.normalize();
            Vector motion = direction.clone().multiply(Math.clamp(push, 0, 3)).setY(Math.clamp(lift, 0, 1));
            if (!WindImpulse.push(this, attacker, motion,
                    () -> !hit.isCancelled() && hit.getFinalDamage() > 0 && ready() && inReach(attacker),
                    () -> Stamina.spendForAction(this, "Counter"))) return;
            next = getCurrentTick() + interval;
            Location from = player.getLocation().add(0, 1, 0);
            for (int i = 1; i <= 5; i++) {
                Location at = from.clone().add(direction.clone().multiply(i * .35));
                if (!AirMovementRoute.clearGust(this, from, at.toVector().subtract(from.toVector()), .04)
                        || reactAt(at, ElementalPart.WIND, direction)) break;
                world.spawnParticle(Particle.CLOUD, at, 2, .12, .12, .12, .015);
            }
            if (!isRemoved() && getConfig().getBoolean("Properties.Air.PlaySound")) {
                world.playSound(from, Sound.ENTITY_BREEZE_SHOOT, .4f, 1.2f);
            }
        } finally {
            countering = false;
        }
    }

    @Override public void progress() {
        if (!ready()) { remove(); return; }
        if (getRunningTicks() % 20 == 0) {
            double angle = getRunningTicks() * .05;
            world.spawnParticle(Particle.CLOUD, player.getLocation().add(Math.cos(angle) * .5, .2,
                    Math.sin(angle) * .5), 1, 0, 0, 0, 0);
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
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, 2000); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
