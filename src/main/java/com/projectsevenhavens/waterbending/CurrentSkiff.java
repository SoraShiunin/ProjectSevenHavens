package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private final double[] bow = new double[12];
    private final double[] navigation = new double[10];
    private int passengerLimit;
    private double draft, inset, positionTolerance2, velocityTolerance2;
    private double speed, wakeHeight;
    private int duration, interval, count;
    private boolean driving;

    public CurrentSkiff(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            Boat vessel = player.getVehicle() instanceof Boat b ? b : null;
            int steps = BloodRules.skiff_launch(vessel != null, vessel != null && player.isSneaking());
            for (; steps != 0; steps >>>= 4) {
                switch (steps & 15) {
                    case BloodRules.SKIFF_OP_SETUP -> configureBoat(vessel);
                    case BloodRules.SKIFF_OP_CHECK -> {
                        var gate2395 = BloodGate.CurrentSkiff_CurrentSkiff_gate1.observe(driver());
                        if (gate2395.probe == 2) gate2395 = gate2395.observe(route(heading()));
                        if (gate2395.accept()) return;
                    }
                    case BloodRules.SKIFF_OP_START -> start(false);
                    case BloodRules.SKIFF_OP_ACTIVE -> { if (!CastChecks.active(this)) return; }
                    case BloodRules.SKIFF_OP_PUSH -> { if (!steer(true)) { remove(); return; } }
                    case BloodRules.SKIFF_OP_DRIVE -> driving = true;
                    case BloodRules.SKIFF_OP_MANAGE -> PhysicalObjects.manage(boat);
                    default -> throw new IllegalStateException("Unknown skiff opening action");
                }
            }
        });
    }

    private void configureBoat(Boat vessel) {
        boat = vessel;
        BloodRules.finalsailing_skiff(Wilds.number(this, "speed", BloodTuning.Wilds_CurrentSkiff_Speed), Wilds.ticks(this, "duration", BloodTuning.Wilds_CurrentSkiff_Duration),
                Wilds.ticks(this, "particle-interval", BloodTuning.Wilds_CurrentSkiff_ParticleInterval), Wilds.ticks(this, "particle-count", BloodTuning.Wilds_CurrentSkiff_ParticleCount),
                Wilds.number(this, "wake-height", BloodTuning.Wilds_CurrentSkiff_WakeHeight), navigation);
        speed = navigation[0];
        duration = (int) navigation[1];
        interval = (int) navigation[2];
        count = (int) navigation[3];
        wakeHeight = navigation[4];
        passengerLimit = (int) navigation[5];
        draft = navigation[6];
        inset = navigation[7];
        positionTolerance2 = navigation[8];
        velocityTolerance2 = navigation[9];
    }

    private static final int RIDER_CHECKS = BloodRules.skiff_seats(false);
    private static final int BRAKE_CHECKS = BloodRules.skiff_seats(true);

    private boolean driver() {
        var gate2396 = BloodGate.CurrentSkiff_driver_gate1.observe(isRemoved());
        if (gate2396.probe == 2) gate2396 = gate2396.observe(player.getVehicle() != boat);
        if (gate2396.probe == 3) gate2396 = gate2396.observe(boat.isValid());
        if (gate2396.probe == 4) gate2396 = gate2396.observe(boat.isDead());
        if (gate2396.probe == 5) gate2396 = gate2396.observe(player.getWorld() != boat.getWorld());
        if (gate2396.probe == 6) gate2396 = gate2396.observe(boat.isInWater());
        if (gate2396.probe == 7) gate2396 = gate2396.observe(boat.isInsideVehicle());
        if (gate2396.probe == 8) gate2396 = gate2396.observe(boat.hasMetadata("BendingImmunity"));
        if (gate2396.probe == 9) gate2396 = gate2396.observe(boat.hasMetadata("BendingMovementImmunity"));
        if (gate2396.probe == 10) gate2396 = gate2396.observe(MovementHandler.isStopped(boat));
        if (gate2396.accept()) return false;
        List<Entity> riders = boat.getPassengers();
        for (int steps = RIDER_CHECKS; steps != 0; steps >>>= 4) {
            boolean valid = switch (steps & 15) {
                case BloodRules.SKIFF_OP_OCCUPIED -> !riders.isEmpty();
                case BloodRules.SKIFF_OP_CAPACITY -> riders.size() <= passengerLimit;
                case BloodRules.SKIFF_OP_FIRST -> riders.getFirst() == player;
                case BloodRules.SKIFF_OP_EXCLUSIVE -> getAbilities(CurrentSkiff.class).stream()
                        .noneMatch(other -> other != this && other.boat == boat);
                default -> throw new IllegalStateException("Unknown skiff driver check");
            };
            if (!valid) return false;
        }
        return true;
    }

    private Vector heading() {
        Vector eye = GeneralMethods.getBendingEye(player).getDirection();
        Vector hull = boat.getLocation().getDirection();
        BloodRules.tidepool_heading(eye.getX(), eye.getZ(), hull.getX(), hull.getZ(), speed, navigation);
        return new Vector(navigation[0], 0, navigation[1]);
    }

    /** Test both sides of the bow and sweep each passenger with their own build permissions. */
    private boolean route(Vector direction) {
        Location origin = boat.getLocation();
        double distance = BloodRules.wave_bow(origin.getX(), origin.getZ(), direction.getX(), direction.getZ(), speed, bow);
        for (int i = 0; i < bow.length; i += 2) {
            Location at = origin.clone();
            at.setX(bow[i]);
            at.setZ(bow[i + 1]);
            Location under = at.clone().subtract(0, draft, 0);
            var gate2397 = BloodGate.CurrentSkiff_route_gate1.observe(CastChecks.permitted(this, at));
            if (gate2397.probe == 2) gate2397 = gate2397.observe(CastChecks.permitted(this, under));
            if (gate2397.probe == 3) gate2397 = gate2397.observe(at.getBlock().getType() != Material.WATER);
            if (gate2397.probe == 4) gate2397 = gate2397.observe(under.getBlock().getType() != Material.WATER);
            if (gate2397.accept()) return false;
        }
        List<Entity> riders = boat.getPassengers();
        if (!clear(boat, origin, direction, distance)) return false;
        for (Entity rider : riders) {
            var gate2398 = BloodGate.CurrentSkiff_route_gate2.observe(rider.isValid());
            if (gate2398.probe == 2) gate2398 = gate2398.observe(rider.isDead());
            if (gate2398.probe == 3) gate2398 = gate2398.observe(rider.getVehicle() != boat);
            if (gate2398.probe == 4) gate2398 = gate2398.observe(rider.hasMetadata("BendingMovementImmunity"));
            if (gate2398.probe == 5) gate2398 = gate2398.observe(MovementHandler.isStopped(rider));
            if (gate2398.probe == 6) gate2398 = gate2398.observe(clear(rider, origin, direction, distance));
            if (gate2398.accept()) return false;
        }
        var decision1154 = BloodGate.CurrentSkiff_route_decision1.observe(driver());
        if (decision1154.probe == 2) decision1154 = decision1154.observe(riders.equals(boat.getPassengers()));
        if (decision1154.probe == 3) decision1154 = decision1154.observe(boat.getLocation().distanceSquared(origin) < positionTolerance2);
        return decision1154.accept();
    }

    private boolean clear(Entity entity, Location origin, Vector direction, double distance) {
        var box = entity.getBoundingBox();
        double[] sweep = new double[30];
        int length = BloodRules.tidepool_clear(box.getVolume(), box.getWidthX(), box.getWidthZ(), box.getHeight(),
                box.getCenter().distanceSquared(origin.toVector()), distance, direction.getX(), direction.getZ(), sweep);
        if (length < 0) return false;
        for (int step = 0; step < length; step++) {
            var moved = box.clone().shift(sweep[2 * step], 0, sweep[2 * step + 1]).expand(inset);
            if (!CastChecks.clearBody(this, entity, moved, null)) return false;
        }
        return true;
    }

    private boolean steer(boolean opening) {
        var gate2399 = BloodGate.CurrentSkiff_steer_gate1.observe(driver());
        if (gate2399.probe == 2) gate2399 = gate2399.observe(CastChecks.maintain(this, true));
        if (gate2399.accept()) return false;
        Vector direction = heading();
        double dx = navigation[2], dz = navigation[3];
        if (!route(direction)) return false;
        Vector intended = new Vector(dx, boat.getVelocity().getY(), dz);
        Location before = boat.getLocation();
        return GeneralMethods.trySetVelocity(this, boat, intended.clone(), (affected, actual) -> {
            boolean same = affected == boat;
            int checks = BloodRules.skiff_steer(opening, same, same ? actual.distanceSquared(intended) : 0, velocityTolerance2);
            if (checks == 0) return false;
            for (; checks != 0; checks >>>= 4) {
                boolean valid = switch (checks & 15) {
                    case BloodRules.SKIFF_OP_DRIVER -> driver();
                    case BloodRules.SKIFF_OP_WORLD -> before.getWorld() == boat.getWorld();
                    case BloodRules.SKIFF_OP_POSITION -> boat.getLocation().distanceSquared(before) < positionTolerance2;
                    case BloodRules.SKIFF_OP_ROUTE -> route(direction);
                    case BloodRules.SKIFF_OP_PAY -> CastChecks.pay(this);
                    default -> throw new IllegalStateException("Unknown skiff steering check");
                };
                if (!valid) return false;
            }
            return true;
        });
    }

    @Override public void progress() {
        int action = BloodRules.tide_drive(driving, driving && player.isSneaking(), getRunningTicks(), duration, interval);
        var gate2400 = BloodGate.CurrentSkiff_progress_gate1.observe(action < 0);
        if (gate2400.probe == 2) gate2400 = gate2400.observe(steer(false));
        if (gate2400.accept()) {
            remove();
            return;
        }
        if (action == 0) return;
        Vector direction = heading();
        Location origin = boat.getLocation();
        double[] wakes = new double[6];
        BloodRules.tide_wake(origin.getX(), origin.getY(), origin.getZ(), direction.getX(), direction.getZ(),
                wakeHeight, wakes);
        for (int i = 0; i < 6; i += 3) {
            Location wake = origin.clone();
            wake.setX(wakes[i]);
            wake.setY(wakes[i + 1]);
            wake.setZ(wakes[i + 2]);
            var gate2401 = BloodGate.CurrentSkiff_progress_gate2.observe(CastChecks.permitted(this, wake));
            if (gate2401.probe == 2) gate2401 = gate2401.observe(wake.getBlock().isPassable());
            if (gate2401.accept()) continue;
            wake.getWorld().spawnParticle(Particle.SPLASH, wake, count, .12, .08, .12, .04);
            wake.getWorld().spawnParticle(Particle.END_ROD, wake.add(0, .05, 0), 2, .12, .04, .12, 0);
        }
    }

    @Override public void remove() {
        var gate2402 = BloodGate.CurrentSkiff_remove_gate1.observe(driving);
        if (gate2402.probe == 2) gate2402 = gate2402.observe(isRemoved());
        for (int steps = BloodRules.skiff_close(gate2402.accept()); steps != 0; steps >>>= 4) {
            switch (steps & 15) {
                case BloodRules.SKIFF_OP_EXIT -> driving = false;
                case BloodRules.SKIFF_OP_RELEASE -> PhysicalObjects.release(boat);
                case BloodRules.SKIFF_OP_BRAKE -> brakeBoat();
                case BloodRules.SKIFF_OP_COOLDOWN -> { if (getCooldown() > 0) bPlayer.addCooldown(this); }
                case BloodRules.SKIFF_OP_REMOVE -> super.remove();
                default -> throw new IllegalStateException("Unknown skiff removal action");
            }
        }
    }

    private void brakeBoat() {
        var gate2403 = BloodGate.CurrentSkiff_remove_gate2.observe(boat.isValid());
        if (gate2403.probe == 2) gate2403 = gate2403.observe(boat.getWorld() == player.getWorld());
        if (gate2403.probe == 3) gate2403 = gate2403.observe(CastChecks.permitted(this, boat.getLocation()));
        if (gate2403.probe == 4) gate2403 = gate2403.observe(boat.isEmpty());
        if (gate2403.probe == 5) gate2403 = gate2403.observe(boat.getPassengers().getFirst() == player);
        if (gate2403.accept()) {
            Vector stop = boat.getVelocity().setX(0).setZ(0);
            GeneralMethods.trySetVelocity(this, boat, stop.clone(), (entity, actual) -> {
                for (int checks = BRAKE_CHECKS; checks != 0; checks >>>= 4) {
                    switch (checks & 15) {
                        case BloodRules.SKIFF_OP_BOAT -> { if (entity != boat) return false; }
                        case BloodRules.SKIFF_OP_LIVE -> { if (isRemoved()) return false; }
                        case BloodRules.SKIFF_OP_VALID -> { if (!boat.isValid()) return false; }
                        case BloodRules.SKIFF_OP_EXACT -> { if (!actual.equals(stop)) return false; }
                        case BloodRules.SKIFF_OP_EMPTY -> { if (boat.isEmpty()) return true; }
                        case BloodRules.SKIFF_OP_FIRST -> { if (boat.getPassengers().getFirst() != player) return false; }
                        default -> throw new IllegalStateException("Unknown skiff braking check");
                    }
                }
                return true;
            });
        }
    }

    @Override public String getName() { return "CurrentSkiff"; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.CurrentSkiff.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.CurrentSkiff.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.CurrentSkiff.isSneakAbility; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.CurrentSkiff.getCooldown); }
    @Override public Location getLocation() { return boat == null ? null : boat.getLocation(); }
}
