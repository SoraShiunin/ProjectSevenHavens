package com.projectsevenhavens.waterbending;

import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.wilds.Wilds;

/** A current under the driver's existing hull. The boat, cargo and riders stay attached. */
public final class CurrentSkiff extends WaterAbility {
    private Boat boat;
    private double speed, wakeHeight;
    private int duration, interval, count;
    private boolean driving;

    public CurrentSkiff(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!(player.getVehicle() instanceof Boat vessel) || player.isSneaking()) return;
            boat = vessel;
            speed = WaterPace.UTILITY.scale(Math.clamp(Wilds.number(this, "speed", .65), .1, 1));
            duration = Math.clamp(Wilds.ticks(this, "duration", 200), 1, 2400);
            interval = Math.clamp(Wilds.ticks(this, "particle-interval", 2), 1, 20);
            count = Math.clamp(Wilds.ticks(this, "particle-count", 4), 1, 12);
            wakeHeight = Math.clamp(Wilds.number(this, "wake-height", .8), .4, 2);
            if (!driver() || !route(heading())) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!steer(true)) {
                remove();
                return;
            }
            driving = true;
            PhysicalObjects.manage(boat);
        });
    }

    private boolean driver() {
        if (isRemoved() || player.getVehicle() != boat || !boat.isValid() || boat.isDead()
                || player.getWorld() != boat.getWorld() || !boat.isInWater() || boat.isInsideVehicle()
                || boat.hasMetadata("BendingImmunity") || boat.hasMetadata("BendingMovementImmunity")
                || MovementHandler.isStopped(boat)) return false;
        List<Entity> riders = boat.getPassengers();
        return !riders.isEmpty() && riders.size() <= 8 && riders.getFirst() == player
                && getAbilities(CurrentSkiff.class).stream().noneMatch(other -> other != this && other.boat == boat);
    }

    private Vector heading() {
        Vector direction = GeneralMethods.getBendingEye(player).getDirection().setY(0);
        if (direction.lengthSquared() < .0001) direction = boat.getLocation().getDirection().setY(0);
        return direction.lengthSquared() < .0001 ? new Vector(0, 0, 1) : direction.normalize();
    }

    /** Test both sides of the bow and sweep each passenger with their own build permissions. */
    private boolean route(Vector direction) {
        Location origin = boat.getLocation();
        Vector side = new Vector(-direction.getZ(), 0, direction.getX());
        double distance = Math.max(1.2, speed * 2);
        for (double width : new double[]{-.65, 0, .65}) {
            for (double forward : new double[]{.6, distance}) {
                Location at = origin.clone().add(direction.clone().multiply(forward)).add(side.clone().multiply(width));
                Location under = at.clone().subtract(0, .5, 0);
                if (!CastChecks.permitted(this, at) || !CastChecks.permitted(this, under)
                        || at.getBlock().getType() != Material.WATER && under.getBlock().getType() != Material.WATER) return false;
            }
        }
        List<Entity> riders = boat.getPassengers();
        if (!clear(boat, origin, direction, distance)) return false;
        for (Entity rider : riders) {
            if (!rider.isValid() || rider.isDead() || rider.getVehicle() != boat
                    || rider.hasMetadata("BendingMovementImmunity") || MovementHandler.isStopped(rider)
                    || !clear(rider, origin, direction, distance)) return false;
        }
        return driver() && riders.equals(boat.getPassengers()) && boat.getLocation().distanceSquared(origin) < 1E-6;
    }

    private boolean clear(Entity entity, Location origin, Vector direction, double distance) {
        var box = entity.getBoundingBox();
        if (!Double.isFinite(box.getVolume()) || box.getWidthX() > 8 || box.getWidthZ() > 8
                || box.getHeight() > 12 || box.getCenter().distanceSquared(origin.toVector()) > 64) return false;
        int steps = (int) Math.ceil(distance / .2);
        for (int step = 0; step <= steps; step++) {
            var moved = box.clone().shift(direction.clone().multiply(distance * step / steps)).expand(-1E-5);
            if (!CastChecks.clearBody(this, entity, moved, null)) return false;
        }
        return true;
    }

    private boolean steer(boolean opening) {
        if (!driver() || !CastChecks.maintain(this, true)) return false;
        Vector direction = heading();
        if (!route(direction)) return false;
        Vector intended = direction.clone().multiply(speed).setY(boat.getVelocity().getY());
        Location before = boat.getLocation();
        return GeneralMethods.trySetVelocity(this, boat, intended.clone(), (affected, actual) ->
                affected == boat && actual.distanceSquared(intended) < 1E-8 && driver()
                        && before.getWorld() == boat.getWorld() && boat.getLocation().distanceSquared(before) < 1E-6
                        && route(direction) && (!opening || CastChecks.pay(this)));
    }

    @Override public void progress() {
        if (!driving || player.isSneaking() || getRunningTicks() >= duration || !steer(false)) {
            remove();
            return;
        }
        if (getRunningTicks() % interval != 0) return;
        Vector direction = heading();
        Location stern = boat.getLocation().add(0, wakeHeight, 0).subtract(direction.clone().multiply(.9));
        Vector side = new Vector(-direction.getZ(), 0, direction.getX()).multiply(.65);
        for (int sign : new int[]{-1, 1}) {
            Location wake = stern.clone().add(side.clone().multiply(sign));
            if (!CastChecks.permitted(this, wake) || !wake.getBlock().isPassable()) continue;
            wake.getWorld().spawnParticle(Particle.SPLASH, wake, count, .12, .08, .12, .04);
            wake.getWorld().spawnParticle(Particle.END_ROD, wake.add(0, .05, 0), 2, .12, .04, .12, 0);
        }
    }

    @Override public void remove() {
        if (driving && !isRemoved()) {
            driving = false;
            PhysicalObjects.release(boat);
            if (boat.isValid() && boat.getWorld() == player.getWorld() && CastChecks.permitted(this, boat.getLocation())
                    && (boat.isEmpty() || boat.getPassengers().getFirst() == player)) {
                Vector stop = boat.getVelocity().setX(0).setZ(0);
                GeneralMethods.trySetVelocity(this, boat, stop.clone(), (entity, actual) ->
                        entity == boat && !isRemoved() && boat.isValid() && actual.equals(stop)
                                && (boat.isEmpty() || boat.getPassengers().getFirst() == player));
            }
            if (getCooldown() > 0) bPlayer.addCooldown(this);
        }
        super.remove();
    }

    @Override public String getName() { return "CurrentSkiff"; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 3000); }
    @Override public Location getLocation() { return boat == null ? null : boat.getLocation(); }
}
