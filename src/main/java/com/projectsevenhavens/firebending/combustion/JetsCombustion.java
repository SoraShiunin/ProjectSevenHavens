package com.projectsevenhavens.firebending.combustion;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CombustionAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.firebending.JetInputs;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** MeteorDash: repeated limb explosions, a forward hot wake and a speed-gated landing. */
public final class JetsCombustion extends CombustionAbility {
    private final Set<UUID> auraHits = new HashSet<>();
    private World world;
    private int slot, boosts, limit, interval, window;
    private long last, cooldown;
    private boolean armed, airborne, boosting;
    private double boost, push, auraDamage, meteorDamage, auraRadius, auraSpeed, meteorSpeed;
    private double peak, minimumHeight, clearance, previousSpeed, extraCost;
    private int bonus;

    public JetsCombustion(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!bPlayer.canCombustionbend() || !JetInputs.available(this) || !bPlayer.canCurrentlyBendWithWeapons()) return;
            world = player.getWorld();
            slot = bPlayer.getCurrentSlot() + 1;
            cooldown = Wilds.cooldown(this, 3500);
            limit = Math.clamp(Wilds.ticks(this, "boost-count", 4), 1, 32);
            interval = Math.clamp(Wilds.ticks(this, "minimum-interval", 10), 1, 200);
            window = Math.clamp(Wilds.ticks(this, "boost-window", 30), 1, 600);
            boost = Math.clamp(Wilds.number(this, "boost", 2.5), 0, 5);
            push = Math.clamp(Wilds.number(this, "push", 1.5), 0, 5);
            clearance = Math.clamp(Wilds.number(this, "close-distance", 2), 0, 16);
            minimumHeight = Math.clamp(Wilds.number(this, "minimum-height", 10), 0, 384);
            auraSpeed = Math.clamp(Wilds.number(this, "aura-threshold", 1), 0, 5);
            meteorSpeed = Math.clamp(Wilds.number(this, "meteor-threshold", 1.75), 0, 5);
            auraRadius = Math.clamp(Wilds.number(this, "radius", 2), 0, 8);
            meteorDamage = Math.clamp(Wilds.number(this, "meteor-damage", 2), 0, 100);
            auraDamage = Math.clamp(Wilds.number(this, "aura-damage", 2), 0, 100);
            extraCost = Math.max(0, Wilds.number(this, "secondary-cost", 10));
            // Both impacts use the original integral bonus derived from meteor damage.
            bonus = (int) (getDayFactor(meteorDamage) - meteorDamage);
            if (bPlayer.hasElement(Element.BLUE_FIRE)) bonus = (int) (bonus + meteorDamage
                    * (CastChecks.number("Properties.Fire.BlueFire.DamageFactor", 1.1, 0, 10) - 1));
            peak = player.getLocation().getY();
            start(false);
            if (CastChecks.active(this) && !valid()) remove();
        });
    }

    private boolean valid() {
        return player.getWorld() == world && !player.isInsideVehicle() && JetInputs.available(this)
                && (boosts == 0 ? getRunningTicks() <= 200 : getRunningTicks() - last <= window)
                && CastChecks.bound(this, slot) && bPlayer.canCombustionbend() && bPlayer.canCurrentlyBendWithWeapons()
                && CastChecks.maintain(this, true);
    }

    public void arm() {
        if (!boosting && boosts < limit && (boosts == 0 || getRunningTicks() - last >= interval) && valid()) armed = true;
    }

    public void boost() {
        if (boosting || !armed || boosts >= limit || !valid()) return;
        armed = false;
        boosting = true;
        try {
            Location eye = GeneralMethods.getBendingEye(player);
            Vector aim = eye.getDirection();
            Location rear = eye.clone().subtract(aim);
            if (!CastChecks.permitted(this, rear)
                    || !AirMovementRoute.clear(this, eye, aim.clone().multiply(clearance), .01)) {
                if (boosts == 0) remove();
                return;
            }
            boolean wet = isWater(rear.getBlock());
            Vector impulse = aim.clone().multiply(boost * (wet ? .5 : 1));
            if (!JetInputs.thrust(this, impulse, () -> valid() && (boosts == 0
                    ? CastChecks.pay(this) : Stamina.spendAmount(this, extraCost)))) {
                if (boosts == 0 || Stamina.exhausted(player)) remove();
                return;
            }
            boosts++;
            last = getRunningTicks();
            peak = Math.max(peak, player.getLocation().getY());
            previousSpeed = player.getVelocity().length();
            auraHits.clear();
            explosion(player.getLocation(), false);
            if (AirMovementRoute.clear(this, eye, aim.multiply(-1), .05)) {
                impact(rear, 4, meteorDamage + bonus, push * (wet ? .5 : 1), false);
            }
        } finally {
            boosting = false;
        }
    }

    /** Only the live, paid high-speed phase supports the caster when a fall event arrives. */
    public boolean powered() {
        return boosts > 0 && valid() && player.getVelocity().lengthSquared() > auraSpeed * auraSpeed;
    }

    @Override public void progress() {
        if (!valid() || boosts == 0 && !player.isSneaking()) { remove(); return; }
        if (player.isSneaking()) arm();
        else armed = false;
        Location feet = player.getLocation();
        Vector motion = player.getVelocity();
        double speed = motion.length();
        peak = Math.max(peak, feet.getY());
        limbs(feet, speed);
        if (boosts == 0 || isRemoved()) return;
        if (!player.isOnGround()) airborne = true;
        else if (airborne) {
            if (peak - feet.getY() > minimumHeight && previousSpeed > meteorSpeed) {
                Location landing = feet.clone().add(0, .1, 0);
                if (CastChecks.permitted(this, landing)) {
                    explosion(landing, true);
                    impact(landing, 5, meteorDamage, push, false);
                }
                remove();
                return;
            }
            airborne = false;
            peak = feet.getY();
        }
        if (speed > auraSpeed && speed > .001) {
            Location chest = feet.clone().add(0, .9, 0);
            Vector front = motion.normalize().multiply(2);
            if (AirMovementRoute.clear(this, chest, front, .05)) {
                Location center = chest.add(front);
                if (!reactAt(center, ElementalPart.FLAME, front)) {
                    playFirebendingParticles(center, 5, auraRadius * .4, auraRadius * .4, auraRadius * .4);
                    impact(center, auraRadius, auraDamage + bonus, push, true);
                }
            }
        }
        previousSpeed = speed;
    }

    private void impact(Location center, double radius, double damage, double strength, boolean aura) {
        if (radius <= 0 || damage <= 0 || !CastChecks.permitted(this, center)) return;
        int budget = 128;
        for (var entity : world.getNearbyEntities(center, radius, radius, radius, LivingEntity.class::isInstance)) {
            if (isRemoved() || --budget < 0 || aura && auraHits.size() >= 128) return;
            if (!(entity instanceof LivingEntity target) || aura && auraHits.contains(target.getUniqueId())
                    || !ProjectileContact.overlapsSphere(center, radius, target.getBoundingBox())
                    || !Wilds.hostile(this, target) || !canAffectTarget(this, target)) continue;
            Location body = target.getBoundingBox().getCenter().toLocation(world);
            Location origin = aura ? player.getEyeLocation() : center;
            Vector away = body.toVector().subtract(origin.toVector());
            if (!AirMovementRoute.clear(this, origin, away, .05) || AirShield.blocksAttack(this, origin, body)
                    || reactAt(body, aura ? ElementalPart.FLAME : ElementalPart.COMBUSTION, away)
                    || !DamageHandler.damageEntityConfirmed(target, Math.clamp(damage, 0, 100), this)) continue;
            if (aura) auraHits.add(target.getUniqueId());
            if (isRemoved() || !Wilds.hostile(this, target)
                    || target.getBoundingBox().getCenter().distanceSquared(body.toVector()) > .000001) continue;
            if (aura) {
                FireDamageTimer.ignite(this, target, 19);
                sound(body, 1.8f);
            }
            if (away.lengthSquared() < .000001) away.setY(1);
            if (strength > 0) CastChecks.move(this, target, away.normalize().multiply(strength));
        }
    }

    private void explosion(Location at, boolean landing) {
        if (!CastChecks.permitted(this, at) || reactAt(at)) return;
        world.spawnParticle(Particle.EXPLOSION, at, landing ? 2 : 1, .2, .2, .2, 0);
        playFirebendingParticles(at, landing ? 24 : 12, .25, .25, .25);
        if (landing) world.spawnParticle(Particle.CRIT, at, 6, 1, 1, 1, 0);
        sound(at, 1.2f);
        ExplosionDebris.burst(this, at, landing ? Material.MAGMA_BLOCK : Material.OCHRE_FROGLIGHT);
    }

    private void sound(Location at, float pitch) {
        if (getConfig().getBoolean("Properties.Fire.PlaySound")) world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, .75f, pitch);
    }

    private void limbs(Location feet, double speed) {
        Vector forward = CastChecks.horizontal(player);
        Vector side = forward.clone().crossProduct(new Vector(0, 1, 0)).multiply(.6);
        Location base = feet.clone().add(0, .1, 0).subtract(forward.multiply(.3));
        for (Location hand : new Location[]{base.clone().add(side), base.clone().subtract(side)}) {
            if (!CastChecks.permitted(this, hand)) continue;
            if (boosts > 0 && speed > .5) {
                if (isWater(hand.getBlock())) world.spawnParticle(Particle.BUBBLE_POP, hand, 5, .07, .07, .07, 0);
                else {
                    playFirebendingParticles(hand, Math.min(12, 2 + (int) (speed * 4)), .07, .07, .07);
                    if (speed > 1.75) world.spawnParticle(Particle.SMOKE, hand, 2, .04, .04, .04, 0);
                }
            } else if (armed && getRunningTicks() % 4 == 0) world.spawnParticle(Particle.CRIT, hand, 1, .025, .025, .025, 0);
        }
        if (boosts > 0 && speed > .5 && getRunningTicks() % 8 == 0) playFirebendingSound(feet);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (boosts > 0) bPlayer.addCooldown(this);
        auraHits.clear();
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public String getName() { return "JetsCombustion"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public ElementalPart elementAt(Location point) { return boosts > 0 ? ElementalPart.COMBUSTION : ElementalPart.NONE; }
}
