package com.projectsevenhavens.airbending;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wolf;
import org.bukkit.event.entity.EntityTameEvent;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.SpiritualAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.wilds.Wilds;

/** A permanent native tame or a short truce that breaks on the first accepted injury. */
public final class Taming extends SpiritualAbility {
    private static final Map<UUID, Taming> CALM = new HashMap<>();
    private final SpiritualCharge wisps = new SpiritualCharge();
    private Mob animal;
    private double range;
    private int charge, duration;
    private long calmedAt = -1;
    private LivingEntity previous;
    private boolean angry;

    public Taming(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            range = Math.clamp(Wilds.number(this, "range", 8), 0, 24);
            charge = Math.clamp(Wilds.ticks(this, "charge", 40), 1, 200);
            duration = Math.clamp(Wilds.ticks(this, "calm", 160), 1, 1200);
            animal = aim();
            if (animal != null && eligible()) {
                start(false);
                if (CastChecks.active(this)) ChatUtil.castStarted(this);
            }
        });
    }

    static boolean ordinary(CoreAbility cast, Mob mob) {
        Player owner = cast.getPlayer();
        return mob.isValid() && !mob.isDead() && mob.hasAI() && mob.isAware() && !mob.isInvulnerable()
                && mob.getWorld() == owner.getWorld() && !mob.isInsideVehicle() && mob.getPassengers().isEmpty()
                && !(mob instanceof Boss || mob instanceof Warden) && !SpiritSummons.marked(mob)
                && !mob.hasMetadata("NPC") && !mob.hasMetadata("BendingImmunity")
                && !mob.hasMetadata("BendingMovementImmunity") && !MovementHandler.isStopped(mob)
                && !mob.getScoreboardTags().contains("wilds:uncontrollable") && !mob.getScoreboardTags().contains("wilds:boss")
                && mob.getPersistentDataContainer().getKeys().stream().noneMatch(key ->
                    key.toString().equals("wildsmobs:mob_type") || key.toString().equals("wildsnpcs:npc-id"))
                && (!mob.isLeashed() || mob.getLeashHolder() == owner)
                && owner.canSee(mob) && CastChecks.permitted(cast, mob.getLocation())
                && CastChecks.permitted(cast, mob.getBoundingBox().getCenter().toLocation(mob.getWorld()));
    }

    static boolean owned(Player player, Tameable pet) {
        return pet.isTamed() && pet.getOwner() != null && player.getUniqueId().equals(pet.getOwner().getUniqueId());
    }

    private Mob aim() {
        Location eye = GeneralMethods.getBendingEye(player);
        double nearest = range * range;
        Mob found = null;
        for (Entity entity : player.getNearbyEntities(range + 1, range + 1, range + 1)) {
            if (!(entity instanceof LivingEntity living) || !entity.isValid() || entity.isDead()
                    || living.isInvisible() || !player.canSee(entity)) continue;
            var center = entity.getBoundingBox().getCenter().subtract(eye.toVector());
            double distance = center.lengthSquared();
            if (distance > nearest) continue;
            double radius = Math.max(.8, entity.getWidth() * .5);
            var view = eye.getDirection();
            if (center.distanceSquared(view.clone().multiply(Math.clamp(center.dot(view), 0, range))) > radius * radius
                    || !AirMovementRoute.clear(this, eye, center, .05)) continue;
            // Do not select through a nearer, ineligible creature or somebody else's pet.
            nearest = distance;
            found = entity instanceof Mob mob ? mob : null;
        }
        return found;
    }

    private boolean tameable() {
        return !player.hasMetadata("NPC") && animal instanceof Tameable pet && !pet.isTamed() && pet.getOwner() == null;
    }

    private boolean eligible() {
        if (!ordinary(this, animal) || animal.isInvisible() || calm(animal) != null || WhistleCall.called(animal)
                || animal.getLocation().distanceSquared(player.getLocation()) > range * range) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        if (!AirMovementRoute.clear(this, eye, animal.getBoundingBox().getCenter().subtract(eye.toVector()), .05))
            return false;
        if (animal instanceof Tameable pet)
            return tameable() || owned(player, pet) && (animal.getTarget() != null || animal instanceof Wolf wolf && wolf.isAngry());
        return animal instanceof Enemy || animal.getTarget() != null;
    }

    static Taming calm(Entity entity) {
        return entity == null ? null : CALM.get(entity.getUniqueId());
    }

    boolean charging() { return calmedAt < 0; }

    @Override public void progress() {
        if (!CastChecks.maintain(this, true)) { remove(); return; }
        if (!charging()) {
            if (getRunningTicks() - calmedAt >= duration || !ordinary(this, animal)
                    || animal instanceof Tameable pet && !owned(player, pet)) { remove(); return; }
            if ((getRunningTicks() - calmedAt) % 4 == 0) quiet();
            return;
        }
        if (!player.isSneaking() || !eligible()) { remove(); return; }
        long age = getRunningTicks();
        if (age < charge) {
            double fraction = age / (double) charge;
            Location center = animal.getBoundingBox().getCenter().toLocation(animal.getWorld());
            wisps.show(this, center, center.clone().add(0, (fraction - .5) * animal.getHeight() * .65, 0),
                    Math.clamp(animal.getWidth() * .5 + .18, .4, 1.4), fraction);
            if (age % 4 == 0) {
                double angle = age * .2;
                var point = animal.getLocation().add(Math.cos(angle) * .5, .8, Math.sin(angle) * .5);
                animal.getWorld().spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
                Location eye = player.getEyeLocation();
                eye.add(animal.getBoundingBox().getCenter().subtract(eye.toVector()).multiply(age / (double) charge));
                animal.getWorld().spawnParticle(Particle.CLOUD, eye, 1, .04, .04, .04, 0);
            }
            return;
        }
        wisps.clear();
        boolean tame = tameable();
        if (tame) {
            var event = new EntityTameEvent(animal, player);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !CastChecks.active(this) || !tameable() || !eligible()) { remove(); return; }
        }
        if (!CastChecks.pay(this) || !eligible() || tame != tameable() || isRemoved()) { remove(); return; }
        if (tame) {
            ((Tameable) animal).setOwner(player);
            if (animal instanceof Wolf wolf) wolf.setAngry(false);
            animal.setTarget(null);
        } else {
            previous = animal.getTarget();
            angry = animal instanceof Wolf wolf && wolf.isAngry();
            calmedAt = age;
            CALM.put(animal.getUniqueId(), this);
            if (angry) ((Wolf) animal).setAngry(false);
            quiet();
            var path = CompanionPath.of(animal);
            if (path != null && !isRemoved()) path.stop();
        }
        bPlayer.addCooldown(this);
        if (isRemoved()) return;
        animal.getWorld().spawnParticle(Particle.END_ROD, animal.getLocation().add(0, 1, 0), 8, .4, .4, .4, 0);
        if (tame) remove();
    }

    private void quiet() {
        if (animal instanceof Creeper creeper && creeper.getFuseTicks() > 0) creeper.setFuseTicks(0);
        if (animal.getTarget() != null) animal.setTarget(null);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        boolean release = animal != null && CALM.remove(animal.getUniqueId(), this);
        super.remove();
        wisps.clear();
        if (!release || !animal.isValid() || animal.isDead() || calm(animal) != null
                || animal instanceof Tameable pet && !owned(player, pet)) return;
        if (angry && animal instanceof Wolf wolf) wolf.setAngry(true);
        if (animal.getTarget() == null && previous != null && previous.isValid() && !previous.isDead()
                && animal.getWorld() == previous.getWorld()) animal.setTarget(previous);
    }

    @Override public String getName() { return "Taming"; }
    @Override public Location getLocation() { return animal == null ? null : animal.getLocation(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, 6000); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean consumesSustainedStamina() { return !charging(); }
}
