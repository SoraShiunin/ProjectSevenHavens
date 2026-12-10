package com.projectsevenhavens.firebending;

import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.firebending.util.FireDamageTimer;

/** Hidden FireJet child adapted from the owner-maintained Avatar Wilds FireSki. */
public final class FireSki extends FireAbility {
    private static final String CONFIG = "Abilities.Fire.FireSki.";
    @Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
    private long cooldown;
    @Attribute(Attribute.DURATION) @DayNightFactor
    private long duration;
    @Attribute(Attribute.SPEED) @DayNightFactor
    private double speed;
    @Attribute(Attribute.FIRE_TICK)
    private int fireTicks;
    private World flightWorld;
    private double hoverHeight;
    private boolean flying;
    private boolean ignite;
    private int age;

    public FireSki(Player player) {
        super(player);
        if (bPlayer == null || !player.hasPermission("bending.ability.FireSki")
                || player.isOnGround() || !player.isSneaking() || hasAbility(player, FireSki.class)
                || bPlayer.isOnCooldown(this)) return;
        var jetAbility = getAbility(FireJet.class);
        if (jetAbility == null || !bPlayer.canBend(jetAbility)) return;
        FireJet activeJet = getAbility(player, FireJet.class);
        if (activeJet != null && !activeJet.canYieldToSki()) return;

        cooldown = getConfig().getLong(CONFIG + "Cooldown");
        duration = getConfig().getLong(CONFIG + "Duration");
        speed = getConfig().getDouble(CONFIG + "Speed");
        fireTicks = getConfig().getInt(CONFIG + "FireTicks");
        ignite = getConfig().getBoolean(CONFIG + "IgniteEntities");
        double clearance = Math.clamp(getConfig().getDouble(CONFIG + "RequiredHeight"), 0, 8);
        recalculateAttributes();

        Location feet = player.getLocation();
        flightWorld = feet.getWorld();
        hoverHeight = feet.getY();
        if (getFloorHit(feet, clearance) || !FireJet.canTravel(this, player, velocity(feet))) return;

        start(false);
        if (!isStarted() || isRemoved()) return;
        // The regular activation cost deliberately skips hidden children.
        if (!Stamina.spendCombo(player, getName())) {
            remove();
            return;
        }

        AirSpout spout = getAbility(player, AirSpout.class);
        if (spout != null) spout.remove();
        if (activeJet != null) activeJet.remove();
        flightHandler.createInstance(player, getName());
        flying = true;
        player.setAllowFlight(true);
        player.setFlying(false);
        bPlayer.addCooldown(this);
        GeneralMethods.setVelocity(this, player, velocity(feet));
    }

    /** Returns true when the click canceled or started the ski; false falls back to FireJet. */
    public static boolean handleSwing(Player player) {
        FireSki active = getAbility(player, FireSki.class);
        if (active != null) {
            active.remove();
            return true;
        }
        if (!player.isSneaking() || player.isOnGround()) return false;
        FireSki ski = new FireSki(player);
        return ski.isStarted() && !ski.isRemoved() && ski.flying;
    }

    private static boolean getFloorHit(Location feet, double clearance) {
        return clearance > 0 && feet.getWorld().rayTraceBlocks(feet.clone().add(0, .01, 0),
                new Vector(0, -1, 0), clearance + .01, FluidCollisionMode.NEVER, true) != null;
    }

    private static Vector heading(float yaw) {
        double angle = Math.toRadians(yaw);
        return new Vector(-Math.sin(angle), 0, Math.cos(angle));
    }

    private Vector velocity(Location feet) {
        double horizontal = Double.isFinite(speed) ? Math.clamp(speed, 0, 4) : 1;
        double vertical = Math.clamp(.08 + (hoverHeight - feet.getY()) * .35, -.12, .2);
        return heading(feet.getYaw()).multiply(horizontal).setY(vertical);
    }

    @Override public void progress() {
        var jetAbility = getAbility(FireJet.class);
        if (!flying || player.isDead() || !player.isOnline() || player.getWorld() != flightWorld
                || player.isOnGround() || jetAbility == null || !bPlayer.canBendIgnoreCooldowns(jetAbility)
                || !player.hasPermission("bending.ability.FireSki")
                || System.currentTimeMillis() - getStartTime() >= Math.max(50, duration)) {
            remove();
            return;
        }

        Location feet = player.getLocation();
        Vector motion = velocity(feet);
        if (!FireJet.canTravel(this, player, motion)) {
            remove();
            return;
        }

        player.setAllowFlight(true);
        player.setFlying(false);
        GeneralMethods.setVelocity(this, player, motion);
        player.setFallDistance(0);
        if (age++ % 8 == 0) playFirebendingSound(feet);
        handJets();
        if (ignite && fireTicks > 0) igniteBelow(feet);
    }

    private void handJets() {
        Location eye = player.getEyeLocation();
        Vector forward = heading(eye.getYaw());
        Vector side = new Vector(-forward.getZ(), 0, forward.getX());
        var random = ThreadLocalRandom.current();
        for (int sign : new int[]{-1, 1}) {
            Location start = eye.clone().add(0, -.5, 0).add(side.clone().multiply(sign * .2));
            Location end = eye.clone().add(side.clone().multiply(sign * 1.75))
                    .subtract(forward.clone().multiply(Math.cos(Math.toRadians(15)) * 4))
                    .add(0, -Math.sin(Math.toRadians(15)) * 4 - 1.5, 0);
            Vector span = end.toVector().subtract(start.toVector());
            for (int i = 0; i < 6; i++) {
                Location at = start.clone().add(span.clone().multiply(i / 5.0));
                double size = (i + 1) * .05;
                double x = .01 + random.nextDouble() * size;
                double y = .01 + random.nextDouble() * size;
                double z = .01 + random.nextDouble() * size;
                playFirebendingParticles(at, 4, x, y, z);
                at.getWorld().spawnParticle(Particle.SMOKE, at, 1, x, y, z, .08);
            }
        }
        emitFirebendingLight(eye);
    }

    private void igniteBelow(Location feet) {
        Location center = feet.clone().add(0, -1, 0);
        for (var entity : flightWorld.getNearbyEntities(center, 2, 2, 2)) {
            if (!(entity instanceof LivingEntity target) || target.equals(player)
                    || !target.isValid() || target.isDead()
                    || target.getLocation().distanceSquared(center) > 4
                    || !player.hasLineOfSight(target)
                    || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) continue;
            if (target instanceof Player other) {
                if (!flightWorld.getPVP() || Commands.invincible.contains(other.getName())) continue;
                var team = player.getScoreboard().getEntryTeam(player.getName());
                if (team != null && team.hasEntry(other.getName())) continue;
            }
            int ticks = Math.clamp(fireTicks, 0, 1200);
            if (target.getFireTicks() >= ticks) continue;
            target.setFireTicks(ticks);
            new FireDamageTimer(target, player, this);
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (flying) {
            flying = false;
            flightHandler.removeInstance(player, getName());
            player.setFallDistance(0);
        }
    }

    @Override public String getName() { return "FireSki"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isHiddenAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return false; }
}
