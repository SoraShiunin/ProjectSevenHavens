package com.projectsevenhavens.spirit.ability.spirit;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Swap extends SpiritAbility {

    private Location location, origin;
    private Vector direction;

    @Attribute(Attribute.RADIUS)
    private double radius;
    private int currPoint;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    public Swap(Player player) {
        super(player);

        if (!bPlayer.canBend(this)) {
            return;
        }

        setFields();
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, 1, .5F);
        start();
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Swap.Cooldown");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Swap.Range");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Swap.Radius");
        this.origin = player.getEyeLocation();
        this.location = origin.clone();
        this.direction = origin.getDirection();
    }

    @Override
    public void progress() {

        bind();
    }

    private void bind() {
        Location playerLoc = player.getLocation();
        if (!player.isOnline() || player.isDead() || playerLoc.getWorld() != origin.getWorld() || getRunningTicks() > 100) {
            remove();
            return;
        }
        Location previous = location;
        double step = Math.min(1, Math.clamp(range, 0, 32) - origin.distance(previous));
        if (step <= 1e-8) {
            remove();
            return;
        }
        Vector motion = direction.clone().multiply(step);
        Location blast = previous.clone().add(motion);
        if (!AirMovementRoute.clear(this, previous, motion, .2)
                || AirShield.blocksAttack(this, previous, blast)
                || FireShield.isWithinShield(blast, player)) {
            remove();
            return;
        }
        location = blast;
        blastSpiral(playerLoc);
        blastSpiral(blast);

        double reach = Math.clamp(radius, .05, 4);
        var bounds = BoundingBox.of(previous, blast).expand(reach);
        LivingEntity living = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var entity : blast.getWorld().getNearbyEntities(bounds)) {
            if (!(entity instanceof LivingEntity candidate) || !Methods.canTargetOpponent(player, candidate, this)) continue;
            var box = candidate.getBoundingBox().expand(reach);
            var hit = box.rayTrace(previous.toVector(), direction, step);
            double distance = box.contains(previous.toVector()) ? 0
                    : hit == null ? Double.POSITIVE_INFINITY : hit.getHitPosition().distanceSquared(previous.toVector());
            if (distance >= nearest) continue;
            Vector toCenter = candidate.getBoundingBox().getCenter().subtract(blast.toVector());
            if (!AirMovementRoute.clear(this, blast, toCenter, .05)) continue;
            living = candidate;
            nearest = distance;
        }
        if (living == null) return;

        if (Methods.canTargetOpponent(player, living, this)
                && living.getLocation().distanceSquared(playerLoc) <= 1024
                && !living.hasMetadata("BendingImmunity") && !player.isInsideVehicle() && !living.isInsideVehicle()
                && player.getPassengers().isEmpty() && living.getPassengers().isEmpty()) {
            Location oldTarget = living.getLocation();
            Location firstDestination = oldTarget.clone();
            firstDestination.setYaw(playerLoc.getYaw());
            firstDestination.setPitch(playerLoc.getPitch());
            Location secondDestination = playerLoc.clone();
            secondDestination.setYaw(oldTarget.getYaw());
            secondDestination.setPitch(oldTarget.getPitch());
            if (com.projectsevenhavens.spirit.utilities.SpiritRelocation.canOccupy(this, player, oldTarget)
                    && com.projectsevenhavens.spirit.utilities.SpiritRelocation.canOccupy(this, living, playerLoc)
                    && player.teleport(firstDestination)) {
                if (player.getWorld() == firstDestination.getWorld() && player.getLocation().distanceSquared(firstDestination) < .0025
                        && living.teleport(secondDestination)) {
                    oldTarget.getWorld().spawnParticle(Particle.ENCHANTED_HIT, oldTarget, 5, 0, 0, 0, .08);
                    oldTarget.getWorld().playSound(oldTarget, Sound.ENTITY_ENDER_DRAGON_FLAP, 1F, 2F);
                    holdSpiral(oldTarget);
                    holdSpiral(playerLoc);
                } else if (!player.teleport(playerLoc)) {
                    player.sendMessage("The swap was interrupted; one participant could not return.");
                }
            }
        }
        remove();
    }
    private void blastSpiral(Location location) {
        for (int i = 0; i < 6; i++) {
            currPoint += 360 / 200;
            if (currPoint > 360) {
                currPoint = 0;
            }
            double angle = currPoint * Math.PI / 180 * Math.cos(Math.PI);
            double x = 0.04 * (Math.PI * 4 - angle) * Math.cos(angle + i);
            double z = 0.04 * (Math.PI * 4 - angle) * Math.sin(angle + i);
            location.add(x, 0.1F, z);
            player.getWorld().spawnParticle(Particle.ENCHANTED_HIT , location, 1, 0, 0, 0, 0);
            location.subtract(x, 0.1F, z);
        }
    }
    private void holdSpiral(Location location) {
        for (int t = 0; t < 2; t++) {
            currPoint += 360 / 30;
            if (currPoint > 360) {
                currPoint = 0;
            }
            double angle2 = currPoint * Math.PI / 180 * Math.cos(Math.PI);
            double x2 = 0.04 * (Math.PI * 5 - angle2) * Math.cos(angle2 + t);
            double z2 = 0.04 * (Math.PI * 5 - angle2) * Math.sin(angle2 + t);
            location.add(x2, 0.1F, z2);
            player.getWorld().spawnParticle(Particle.ENCHANTED_HIT, location, 1, 0, 0, 0, 0);
            location.subtract(x2, 0.1F, z2);
        }
    }

    @Override
    public void remove() {
        bPlayer.addCooldown(this);
        super.remove();
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return location;
    }

    @Override
    public double getCollisionRadius() {
        return radius;
    }

    @Override
    public String getName() {
        return "Swap";
    }

    @Override
    public boolean isExplosiveAbility() {
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public boolean isIgniteAbility() {
        return false;
    }

    @Override
    public boolean isSneakAbility() {
        return false;
    }
}