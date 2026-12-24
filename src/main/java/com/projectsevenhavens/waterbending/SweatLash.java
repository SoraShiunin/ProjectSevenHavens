package com.projectsevenhavens.waterbending;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** Gather a single film of sweat. It has no terrain, bottle or reusable source representation. */
public final class SweatLash extends WaterAbility implements HeldTechnique {
    private static final double WIDTH = .11;
    private static final int STROKE_TICKS = 6;

    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private int charge, readyDuration, foodCost, minimumFood, slot;
    private double range, speed, push;
    private World world;
    private Location origin, head;
    private Vector direction;
    private long launched = -1;
    private boolean paying;

    public SweatLash(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            world = player.getWorld();
            slot = bPlayer.getCurrentSlot() + 1;
            charge = Math.clamp(Wilds.ticks(this, "charge", 30), 1, 200);
            readyDuration = Math.clamp(Wilds.ticks(this, "ready-duration", 40), 1, 200);
            foodCost = Math.clamp(Wilds.ticks(this, "food-cost", 4), 1, 19);
            minimumFood = Math.clamp(Wilds.ticks(this, "minimum-food", 12), foodCost + 1, 20);
            range = Math.clamp(Wilds.number(this, "range", 3.5), 1, 6);
            speed = Math.clamp(Wilds.number(this, "speed", .65), range / STROKE_TICKS, 1);
            push = Math.clamp(Wilds.number(this, "push", .65), .05, 1);
            cooldown = Wilds.cooldown(this, 20000);
            if (supplied() && CastChecks.permitted(this, player.getEyeLocation())) start(false);
        });
    }

    private boolean supplied() {
        return player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR
                && player.getFoodLevel() >= minimumFood && Stamina.canAffordActivation(player, this);
    }

    private boolean gathering() {
        return holding() && CastChecks.active(this) && player.getWorld() == world && player.isSneaking()
                && getRunningTicks() < charge + readyDuration && slot == bPlayer.getCurrentSlot() + 1
                && CastChecks.bound(this, slot) && bPlayer.canBend(this) && supplied()
                && CastChecks.permitted(this, player.getEyeLocation());
    }

    @Override public boolean holding() { return launched < 0; }

    public void interrupt() {
        if (holding() && !isRemoved()) remove();
    }

    @Override public void punch() {
        if (paying || !holding()) return;
        if (!gathering()) { remove(); return; }
        if (getRunningTicks() < charge) return;

        Location eye = GeneralMethods.getBendingEye(player);
        int before = player.getFoodLevel();
        int after = before - foodCost;
        paying = true;
        try {
            // Let hunger handlers veto the cost before spending stamina. Never debit a stale food level.
            FoodLevelChangeEvent hunger = new FoodLevelChangeEvent(player, after);
            player.getServer().getPluginManager().callEvent(hunger);
            if (hunger.isCancelled() || hunger.getFoodLevel() != after || !gathering()
                    || player.getFoodLevel() != before || player.getEyeLocation().distanceSquared(eye) > .000001
                    || !Stamina.spend(this, false)) { remove(); return; }
            launched = getCurrentTick();
            origin = eye;
            direction = eye.getDirection();
            head = eye.clone();
            player.setFoodLevel(after);
            player.setSaturation(Math.min(player.getSaturation(), after));
            bPlayer.addCooldown(this);
            if (!isRemoved()) {
                ChatUtil.castStarted(this);
                playWaterbendingSound(eye);
            }
        } finally {
            paying = false;
        }
    }

    private void gather() {
        if (!gathering()) { remove(); return; }
        long age = getRunningTicks();
        if (age % 2 != 0 && age != charge) return;
        Location eye = GeneralMethods.getBendingEye(player);
        Location hand = GeneralMethods.getMainHandLocation(player);
        Location arm = eye.clone().add(hand.toVector().subtract(eye.toVector()).multiply(.55));
        if (!SurfaceMark.clear(this, eye, arm)) return;
        double spread = .18 - .14 * Math.min(1, age / (double) charge);
        world.spawnParticle(Particle.SPLASH, arm, age < charge ? 2 : 4, spread, spread, spread, .003);
        if (age >= charge) world.spawnParticle(Particle.DRIPPING_WATER, arm, 1, .04, .04, .04, 0);
        if (age == charge) playWaterbendingSound(arm);
    }

    @Override public void progress() {
        if (paying) return;
        if (holding()) { gather(); return; }
        long age = getCurrentTick() - launched;
        if (age <= 0) return;
        if (age > STROKE_TICKS || player.getWorld() != world || !CastChecks.maintain(this, false)
                || !CastChecks.permitted(this, origin)) { remove(); return; }

        double reach = EffectTravel.reach(age, speed, range);
        double clear = BlockSource.openReach(origin, direction, reach);
        double prior = head.distance(origin);
        if (clear <= prior) { remove(); return; }
        // Sweep only fresh water, in order, and stop at the very first interception or contact.
        int steps = (int) Math.ceil((clear - prior) / .2);
        for (int i = 1; i <= steps; i++) {
            Location next = origin.clone().add(direction.clone().multiply(prior + (clear - prior) * i / steps));
            if (!SurfaceMark.clear(this, head, next) || AirShield.blocksAttack(this, head, next)
                    || ContactFields.intercept(this, next, ElementalPart.WATER_SHOT, direction) || isRemoved()) {
                remove(); return;
            }
            Location previous = head;
            head = next;
            world.spawnParticle(Particle.FALLING_WATER, head, 1, .02, .02, .02, 0);
            for (var candidate : ProjectileContact.between(this, previous, head, WIDTH)) {
                if (!(candidate instanceof LivingEntity target) || !eligible(target)) continue;
                repel(target);
                remove();
                return;
            }
        }
        world.spawnParticle(Particle.SPLASH, head, 3, .05, .05, .05, .005);
        if (clear < reach || reach >= range || age >= STROKE_TICKS) remove();
    }

    private boolean eligible(LivingEntity target) {
        return CastChecks.enemy(this, target) && !target.hasMetadata("BendingMovementImmunity")
                && ProjectileContact.overlapsSphere(origin, range, target.getBoundingBox())
                && player.hasLineOfSight(target) && !isRemoved();
    }

    private void repel(LivingEntity target) {
        Location before = target.getLocation();
        Vector away = before.toVector().subtract(player.getLocation().toVector()).setY(0);
        if (away.lengthSquared() < .000001) away = direction.clone().setY(0);
        if (away.lengthSquared() < .000001) return;
        Vector impulse = away.normalize().multiply(push);
        if (!CastChecks.canMove(this, target, impulse)) return;
        GeneralMethods.trySetVelocity(this, target, impulse.clone(), (actor, actual) ->
                actor == target && actual.getY() == 0 && actual.dot(impulse) > 0
                        && actual.lengthSquared() <= push * push + .000001 && target.getWorld() == world && eligible(target)
                        && before.distanceSquared(target.getLocation()) < .000001 && CastChecks.canMove(this, target, actual));
    }

    @Override public String getName() { return "SweatLash"; }
    @Override public Location getLocation() { return head != null ? head.clone() : player == null ? null : player.getEyeLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
}
