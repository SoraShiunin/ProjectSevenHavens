package com.projectsevenhavens.airbending;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.DamageHandler;

/** Observes the native movement and wall contact following an air impulse. */
public final class AirWallImpact extends BukkitRunnable {
    private static final Map<UUID, AirWallImpact> ACTIVE = new HashMap<>();

    private final CoreAbility ability;
    private final LivingEntity target;
    private final Vector direction;
    private final int delay;
    private final int duration;
    private final boolean barriers;
    private final double minimum;
    private final double cap;
    private final double rate;
    private Location previous;
    private Vector previousVelocity;
    private double distance;
    private int age;

    private AirWallImpact(CoreAbility ability, LivingEntity target, Vector velocity, int delay, String config) {
        this.ability = ability;
        this.target = target;
        this.direction = horizontal(velocity).normalize();
        this.delay = delay;
        var settings = ConfigManager.getConfig();
        this.duration = Math.clamp(settings.getInt(config + "WallImpactTicks", ability.getName().equals("AirSweep") ? 600 : 40), delay + 1, 600);
        this.barriers = settings.getBoolean(config + "WallDamageBarriers", !ability.getName().equals("AirSweep"));
        this.minimum = Math.clamp(settings.getDouble(config + "WallDamageMinimumDistance", 5), 0, 128);
        this.cap = Math.clamp(settings.getDouble(config + "WallDamageCap", ability.getName().equals("AirSweep") ? 5 : 90), 0, 90);
        this.rate = Math.clamp(settings.getDouble(config + "WallDamagePerBlock", 1), 0, 20);
        this.previous = target.getLocation();
        this.previousVelocity = velocity.clone();
    }

    public static boolean allowed(CoreAbility ability, LivingEntity target) {
        Player caster = ability.getPlayer();
        if (target.isDead() || target.getWorld() != caster.getWorld()
                || GeneralMethods.isRegionProtectedFromBuild(ability, target.getLocation())) return false;
        if (!(target instanceof Player player) || player == caster) return true;
        var team = caster.getServer().getScoreboardManager().getMainScoreboard().getEntryTeam(caster.getName());
        return caster.getWorld().getPVP() && (team == null || !team.hasEntry(player.getName()))
                && !Commands.invincible.contains(player.getName());
    }

    public static void track(CoreAbility ability, LivingEntity target, Vector velocity, int delay) {
        var old = ACTIVE.remove(target.getUniqueId());
        if (old != null) old.cancel();
        String config = "Abilities.Air." + ability.getName() + ".";
        var settings = ConfigManager.getConfig();
        if (!settings.getBoolean("Properties.HorizontalCollisionPhysics.Enabled")
                || !settings.getBoolean(config + "WallDamage", true)
                || ability.getPlayer() == target || ACTIVE.size() >= 512
                || horizontal(velocity).lengthSquared() < .0025
                || target.getVelocity().distanceSquared(velocity) > .000001
                || !allowed(ability, target)) return;
        var impact = new AirWallImpact(ability, target, velocity, delay, config);
        ACTIVE.put(target.getUniqueId(), impact);
        impact.runTaskTimer(ProjectSevenHavens.plugin, 1, 1);
    }

    @Override
    public void run() {
        age++;
        if (age > duration || !ability.getPlayer().isOnline() || !target.isValid() || target.isInsideVehicle()
                || target.getWorld() != previous.getWorld() || !allowed(ability, target)) {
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
        boolean slowed = velocity.length() < speed * .5 || moved.length() < speed * .4;
        if (age >= delay && distance >= minimum && slowed && touchingWall()) {
            double damage = Math.min(cap, Math.max(0, distance - minimum) * rate);
            finish();
            if (damage > 0) DamageHandler.damageEntity(target, damage, ability);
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
            return input.isForward() || input.isBackward() || input.isLeft() || input.isRight() || input.isJump();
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
                    if (!block.isPassable() && !block.isLiquid() && block.getBoundingBox().overlaps(box)) return true;
                }
            }
        }
        return false;
    }

    private static Vector horizontal(Vector value) {
        return value.clone().setY(0);
    }

    private void finish() {
        ACTIVE.remove(target.getUniqueId(), this);
        cancel();
    }
}