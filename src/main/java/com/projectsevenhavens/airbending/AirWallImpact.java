package com.projectsevenhavens.airbending;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.Wilds;

/** Observes the native movement and wall contact following an air impulse. */
public final class AirWallImpact extends BukkitRunnable {
    private static final Map<UUID, AirWallImpact> ACTIVE = new HashMap<>();
    private record Observation(AirWallImpact impact, Vector velocity) {}
    private static final Map<PlayerVelocityEvent, Observation> OBSERVATIONS = new java.util.IdentityHashMap<>();

    /** A later impulse replaces the attribution of the previous push, even if it causes no wall damage. */
    public static void overwritten(org.bukkit.entity.Entity target) {
        AirWallImpact previous = ACTIVE.get(target.getUniqueId());
        if (previous != null) previous.finish();
    }

    public static void velocityBefore(PlayerVelocityEvent event) {
        AirWallImpact impact = ACTIVE.get(event.getPlayer().getUniqueId());
        if (impact == null) return;
        if (OBSERVATIONS.size() >= 128) {
            impact.finish();
            return;
        }
        OBSERVATIONS.put(event, new Observation(impact, event.getVelocity().clone()));
    }

    public static void velocityAfter(PlayerVelocityEvent event) {
        Observation before = OBSERVATIONS.remove(event);
        AirWallImpact impact = ACTIVE.get(event.getPlayer().getUniqueId());
        if (impact == null) return;
        if (event.isCancelled() || before == null || before.impact() != impact
                || !Double.isFinite(event.getVelocity().lengthSquared())
                || before.velocity().distanceSquared(event.getVelocity()) > .000001) impact.finish();
    }

    public static void clear() {
        for (var impact : java.util.List.copyOf(ACTIVE.values())) impact.finish();
        OBSERVATIONS.clear();
    }

    private final CoreAbility ability;
    private final LivingEntity target;
    private final Vector direction;
    private final int delay;
    private final boolean scheduled;
    private final int duration;
    private final boolean barriers;
    private final double minimum;
    private final double cap;
    private final double rate;
    private Location previous;
    private Vector previousVelocity;
    private double distance;
    private final long started = CoreAbility.getCurrentTick();
    private long observed = started;

    private AirWallImpact(CoreAbility ability, LivingEntity target, Vector velocity, int delay, String config, boolean scheduled) {
        this.ability = ability;
        this.target = target;
        this.direction = horizontal(velocity).normalize();
        this.delay = delay;
        this.scheduled = scheduled;
        var settings = ConfigManager.getConfig();
        boolean longFlight = ability.getName().equals("AirSweep") || returnedGust(ability);
        this.duration = Math.clamp(settings.getInt(config + "WallImpactTicks", longFlight ? 600 : 40), delay + 1, 600);
        this.barriers = settings.getBoolean(config + "WallDamageBarriers", !longFlight);
        this.minimum = Math.clamp(returnedGust(ability) ? Wilds.number(ability, "wall-minimum-distance", 5)
                : settings.getDouble(config + "WallDamageMinimumDistance", 5), 0, 128);
        this.cap = Math.clamp(Wilds.number(ability, "wall-damage-cap", longFlight ? 5 : 90), 0, 90);
        this.rate = Math.clamp(Wilds.number(ability, "wall-damage-per-block", 1), 0, 20);
        this.previous = target.getLocation();
        this.previousVelocity = velocity.clone();
    }

    private static boolean returnedGust(CoreAbility ability) {
        return "SwiftStream".equals(ability.getName()) || "AirSlam".equals(ability.getName());
    }

    public static boolean allowed(CoreAbility ability, LivingEntity target) {
        Player caster = ability.getPlayer();
        if (caster == null || !caster.isOnline() || caster.isDead()
                || !target.isValid() || target.isDead() || target.getWorld() != caster.getWorld()
                || target != caster && (target.hasMetadata("BendingImmunity")
                || target instanceof org.bukkit.entity.ArmorStand stand && stand.isMarker())
                || GeneralMethods.isRegionProtectedFromBuild(ability, target.getLocation())) return false;
        if (!(target instanceof Player player) || player == caster) return true;
        return player.isOnline() && caster.canSee(player) && player.getGameMode() != org.bukkit.GameMode.CREATIVE
                && player.getGameMode() != org.bukkit.GameMode.SPECTATOR
                && caster.getWorld().getPVP() && !BendingBoardManager.isTeammate(caster, player)
                && !Commands.invincible.contains(player.getName());
    }

    public static boolean opposingProjectile(CoreAbility ability, org.bukkit.entity.Projectile projectile) {
        return projectile.isValid() && !projectile.isDead() && !projectile.hasMetadata("BendingImmunity")
                && projectile.getShooter() != ability.getPlayer()
                && (!(projectile.getShooter() instanceof Player shooter) || allowed(ability, shooter));
    }

    public static void track(CoreAbility ability, LivingEntity target, Vector velocity, int delay) {
        AirWallImpact impact = register(ability, target, velocity, delay, true);
        if (impact != null) impact.runTaskTimer(ProjectSevenHavens.plugin, 1, 1);
    }

    /** AirSlam and SwiftStream own their observations until impact, interruption or timeout. */
    public static AirWallImpact observe(CoreAbility ability, LivingEntity target, Vector velocity, int delay) {
        return register(ability, target, velocity, delay, false);
    }

    private static AirWallImpact register(CoreAbility ability, LivingEntity target, Vector velocity, int delay, boolean scheduled) {
        overwritten(target);
        String config = "Abilities.Air." + ability.getName() + ".";
        var settings = ConfigManager.getConfig();
        if (!settings.getBoolean("Properties.HorizontalCollisionPhysics.Enabled")
                || !Wilds.flag(ability, "wall-damage", true)
                || ability.getPlayer() == target || ACTIVE.size() >= 512
                || delay < 0 || delay > 40 || !Double.isFinite(velocity.lengthSquared())
                || target.isInsideVehicle() || target instanceof Player player && voluntarilyMoving(player)
                || !AirMovementRoute.loaded(target.getLocation())
                || horizontal(velocity).lengthSquared() < .0025
                || target.getVelocity().distanceSquared(velocity) > .000001
                || !allowed(ability, target) || !scheduled && !GustContact.movable(ability, target)
                || !scheduled && ability.isRemoved()) return null;
        var impact = new AirWallImpact(ability, target, velocity, delay, config, scheduled);
        ACTIVE.put(target.getUniqueId(), impact);
        return impact;
    }

    /** Advance from the owning ability's progress loop, without a separate Bukkit task. */
    public boolean advance() {
        if (ACTIVE.get(target.getUniqueId()) != this) return false;
        if (ability.isRemoved() || !GustContact.movable(ability, target)) {
            finish();
            return false;
        }
        run();
        return ACTIVE.get(target.getUniqueId()) == this;
    }

    @Override
    public void run() {
        long tick = CoreAbility.getCurrentTick();
        if (tick == observed) return;
        long age = tick - started;
        if (tick < observed || tick - observed > 2 || age > duration || ACTIVE.get(target.getUniqueId()) != this
                || !ability.getPlayer().isOnline() || ability.getPlayer().isDead() || !target.isValid() || target.isInsideVehicle()
                || target.getWorld() != previous.getWorld() || !AirMovementRoute.loaded(target.getLocation())
                || !allowed(ability, target)) {
            finish();
            return;
        }
        if (target instanceof Player player && voluntarilyMoving(player)) {
            finish();
            return;
        }
        Location current = target.getLocation();
        Vector delta = current.toVector().subtract(previous.toVector());
        Vector velocity = horizontal(target.getVelocity());
        Vector moved = horizontal(delta);
        double along = moved.dot(direction);
        double speed = horizontal(previousVelocity).length();
        if (delta.length() > Math.max(.75, previousVelocity.length() * 1.35 + .2)
                || along < -.03 || moved.clone().subtract(direction.clone().multiply(along)).lengthSquared() > .0324
                || velocity.length() > speed + .12 || velocity.dot(direction) < -.03
                || velocity.clone().subtract(direction.clone().multiply(velocity.dot(direction))).lengthSquared() > .0324) {
            finish();
            return;
        }
        distance += Math.max(0, along);
        observed = tick;
        if (age < delay) {
            previous = current;
            return;
        }
        boolean slowed = velocity.length() < speed * .5 || moved.length() < speed * .4;
        if (distance >= minimum && slowed && touchingWall()) {
            double damage = Math.min(cap, Math.max(0, distance - minimum) * rate);
            finish();
            if (damage > 0 && allowed(ability, target)) DamageHandler.damageEntity(target, damage, ability);
            return;
        }
        previous = current;
        previousVelocity = target.getVelocity();
        if (speed < .04 || distance > 128) finish();
    }

    private static boolean voluntarilyMoving(Player player) {
        if (player.isFlying() || player.isGliding() || player.isSwimming()) return true;
        try {
            var input = player.getCurrentInput();
            return input == null || input.isForward() || input.isBackward() || input.isLeft() || input.isRight() || input.isJump();
        } catch (LinkageError unavailable) {
            return false;
        }
    }

    private boolean touchingWall() {
        var box = target.getBoundingBox();
        if (box.getWidthX() > 8 || box.getWidthZ() > 8 || box.getHeight() > 12) return false;
        box.shift(direction.clone().multiply(.12));
        var world = target.getWorld();
        for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
            for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                for (int y = (int) Math.floor(box.getMinY() + .02); y <= Math.floor(box.getMaxY() - .02); y++) {
                    if (y < world.getMinHeight() || y >= world.getMaxHeight()) return false;
                    var block = world.getBlockAt(x, y, z);
                    if (!barriers && block.getType() == Material.BARRIER) continue;
                    if (!block.isPassable() && !block.isLiquid()
                            && block.getCollisionShape().overlaps(box.clone().shift(-x, -y, -z))) return true;
                }
            }
        }
        return false;
    }

    private static Vector horizontal(Vector value) {
        return value.clone().setY(0);
    }

    public void finish() {
        if (ACTIVE.remove(target.getUniqueId(), this) && scheduled) cancel();
    }
}
