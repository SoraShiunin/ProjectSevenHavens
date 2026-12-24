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
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.TerrainReactions;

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

    public FireSki(Player player) {
        super(player);
        if (bPlayer == null || !player.hasPermission("bending.ability.FireSki")
                || player.isOnGround() || !player.isSneaking() || hasAbility(player, FireSki.class)
                || bPlayer.isOnCooldown(this)) return;
        var jetAbility = getAbility(FireJet.class);
        if (jetAbility == null || !bPlayer.canBend(jetAbility)) return;
        FireJet activeJet = getAbility(player, FireJet.class);
        if (activeJet != null ? !activeJet.canYieldToSki()
				: getAbilities(FireJet.class).size() + getAbilities(FireSki.class).size() >= 256) return;

        cooldown = getConfig().getLong(CONFIG + "Cooldown");
        duration = getConfig().getLong(CONFIG + "Duration");
        speed = getConfig().getDouble(CONFIG + "Speed");
        fireTicks = getConfig().getInt(CONFIG + "FireTicks");
        ignite = getConfig().getBoolean(CONFIG + "IgniteEntities");
        double clearance = Math.clamp(getConfig().getDouble(CONFIG + "RequiredHeight"), 0, 8);
        recalculateAttributes();

        Location feet = GeneralMethods.getBendingPosition(player);
        flightWorld = feet.getWorld();
        hoverHeight = feet.getY();
        if (getFloorHit(feet, clearance) || !FireJet.canTravel(this, player, velocity(feet))) return;

        start(false);
        if (!isStarted() || isRemoved()) return;
        // The regular activation cost deliberately skips hidden children.
        if (!GeneralMethods.tryDirectMotion(this, player, velocity(feet), (affected, applied) ->
				affected == player && !isRemoved() && player.getWorld() == flightWorld && player.isOnline()
				&& !player.isDead() && !player.isOnGround() && player.isSneaking() && player.getLocation().distanceSquared(feet) < .000001
				&& player.hasPermission("bending.ability.FireSki") && bPlayer.canBend(jetAbility)
				&& !bPlayer.isOnCooldown(this) && activeJet == getAbility(player, FireJet.class)
				&& (activeJet == null || activeJet.canYieldToSki()) && !getFloorHit(player.getLocation(), clearance)
				&& FireJet.canTravel(this, player, applied) && Stamina.spendCombo(player, getName()))) {
            remove();
            return;
        }

        AirSpout spout = getAbility(player, AirSpout.class);
        if (spout != null) spout.remove();
        if (activeJet != null) activeJet.remove();
        if (isRemoved() || !player.isOnline() || player.isDead() || player.getWorld() != flightWorld) {
            remove();
            return;
        }
        flightHandler.createInstance(player, getName());
        flying = true;
        player.setAllowFlight(true);
        player.setFlying(false);
        player.setFallDistance(0);
        bPlayer.addCooldown(this);
    }

    public boolean isFlying() {
        return flying && !isRemoved() && player.getWorld() == flightWorld;
    }

    private boolean applyMotion(Vector motion) {
        final Location start = player.getLocation();
        return GeneralMethods.tryDirectMotion(this, player, motion, (affected, applied) ->
                affected == player && flying && !isRemoved() && player.getWorld() == flightWorld
                        && player.isOnline() && !player.isDead() && !player.isOnGround()
                        && player.getLocation().distanceSquared(start) < .000001
                        && player.hasPermission("bending.ability.FireSki") && validJet()
                        && FireJet.canTravel(this, player, applied));
    }

    private boolean validJet() {
        var jet = getAbility(FireJet.class);
        return jet != null && bPlayer.canBendIgnoreBindsCooldowns(jet);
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
        return ski.isStarted() || ski.isRemoved();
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
                || player.isOnGround() || jetAbility == null || !bPlayer.canBendIgnoreBindsCooldowns(jetAbility)
                || !player.hasPermission("bending.ability.FireSki")
                || getRunningTicks() > CastTiming.ticksFromMillis(duration)) {
            remove();
            return;
        }

        Location feet = GeneralMethods.getBendingPosition(player);
        Vector motion = velocity(feet);
        if (!FireJet.canTravel(this, player, motion) || !applyMotion(motion)) {
            remove();
            return;
        }

        player.setAllowFlight(true);
        player.setFlying(false);
        player.setFallDistance(0);
        if (getConfig().getBoolean("Properties.Fire.PlaySound"))
            flightWorld.playSound(feet, org.bukkit.Sound.BLOCK_FIRE_AMBIENT, .35F, 1F);
        handJets();
        if (reactAt(feet)) return;
        if (ignite && fireTicks > 0) igniteBelow(feet);
    }

    private void handJets() {
        Location eye = GeneralMethods.getBendingEye(player);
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
                if (!FireBlast.hasLoadedPath(eye, at) || GeneralMethods.isRegionProtectedFromBuild(this, at)) break;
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
        if (FireBlast.hasLoadedPath(feet, center)) {
            if (TerrainReactions.snow(feet.getBlock().getType())) TerrainReactions.thaw(this, feet.getBlock());
            TerrainReactions.thaw(this, center.getBlock());
        }
        for (var entity : flightWorld.getNearbyEntities(center, 2, 2, 2)) {
            if (!isFlying()) return;
            if (!(entity instanceof LivingEntity target) || !canAffectTarget(this, target)
                    || !target.isValid() || target.isDead()
                    || target.getLocation().distanceSquared(center) > 4
                    || !player.hasLineOfSight(target)
                    || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) continue;
            FireDamageTimer.ignite(this, target, fireTicks);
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

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FLAME;
    }
}
