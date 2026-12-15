package com.projectsevenhavens.interaction;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirWallImpact;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.MovementHandler;

/** Main-thread guards shared by the new multi-stage casts. */
public final class CastChecks {
    private CastChecks() {}

    private record Opening(UUID player, Class<?> type) {}
    private static final Set<Opening> OPENING = new HashSet<>();

    /** Start events may call the same ability recursively before it is in the instance registry. */
    public static void open(CoreAbility cast, Runnable attempt) {
        Player player = cast.getPlayer();
        if (player == null || cast.getBendingPlayer() == null || CoreAbility.hasAbility(player, cast.getClass())
                || CoreAbility.getAbilities(cast.getClass()).size() >= 128) return;
        Opening key = new Opening(player.getUniqueId(), cast.getClass());
        if (!OPENING.add(key)) return;
        try {
            if (cast.getBendingPlayer().canBend(cast) && !cast.isRemoved()) attempt.run();
        } catch (RuntimeException failure) {
            if (cast.isStarted()) cast.remove();
            throw failure;
        } finally {
            OPENING.remove(key);
        }
    }

    /** Pay only once the real source or target has been validated after AbilityStartEvent. */
    public static boolean pay(CoreAbility cast) {
        if (!active(cast) || !cast.getBendingPlayer().canBend(cast) || !active(cast)
                || !Stamina.spend(cast, false) || !active(cast)) return false;
        ChatUtil.castStarted(cast);
        return true;
    }

    public static boolean active(CoreAbility cast) {
        Player player = cast.getPlayer();
        return cast.isStarted() && !cast.isRemoved() && player != null && player.isOnline() && !player.isDead()
                && BendingPlayer.getBendingPlayer(player) == cast.getBendingPlayer();
    }

    /** Saved binds keep their ownership across temporary hotbar overlays. Slots are one-based here. */
    public static boolean bound(CoreAbility cast, int slot) {
        if (!active(cast)) return false;
        var saved = com.projectsevenhavens.ability.util.MultiAbilityManager.playerAbilities.get(cast.getPlayer());
        return cast.getName().equalsIgnoreCase((saved != null ? saved : cast.getBendingPlayer().getAbilities()).get(slot));
    }

    public static boolean maintain(CoreAbility cast, boolean requireBind) {
        return active(cast) && (requireBind ? cast.getBendingPlayer().canBendIgnoreCooldowns(cast)
                : cast.getBendingPlayer().canBendIgnoreBindsCooldowns(cast)) && active(cast);
    }

    public static int ticks(String key, int fallbackMillis, int cap) {
        return (int) ((Math.clamp(CoreAbility.getConfig().getLong(key, fallbackMillis), 1, cap * 50L) + 49) / 50);
    }

    public static double number(String key, double fallback, double min, double max) {
        double value = CoreAbility.getConfig().getDouble(key, fallback);
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }

    public static boolean permitted(CoreAbility cast, Location at) {
        return !cast.isRemoved() && cast.getPlayer() != null && at != null && at.isWorldLoaded()
                && Double.isFinite(at.getX()) && Double.isFinite(at.getY()) && Double.isFinite(at.getZ())
                && at.getWorld() == cast.getPlayer().getWorld() && BlockSource.loaded(at)
                && !RegionProtection.isRegionProtected(cast, at) && !cast.isRemoved()
                && cast.getPlayer().getWorld() == at.getWorld() && BlockSource.loaded(at);
    }

    public static boolean enemy(CoreAbility cast, LivingEntity target) {
        return !cast.isRemoved() && GeneralMethods.canContact(cast, target) && target != cast.getPlayer() && !target.isInvulnerable()
                && AirWallImpact.allowed(cast, target) && !BendingBoardManager.isTeammate(cast.getPlayer(), target);
    }

    public static Vector horizontal(Player player) {
        Location eye = GeneralMethods.getBendingEye(player);
        eye.setPitch(0);
        return eye.getDirection().normalize();
    }

    /** Check every chunk corner and affected player's build rights before applying a movement event. */
    public static boolean canMove(CoreAbility cast, Entity target, Vector velocity) {
        if (cast.isRemoved() || !target.isValid() || target.isDead() || target.isInsideVehicle()
                || target.hasMetadata("BendingMovementImmunity") || MovementHandler.isStopped(target)
                || !Double.isFinite(velocity.lengthSquared()) || velocity.lengthSquared() > 25
                || !AirMovementRoute.permitsImpulse(cast, target, velocity)) return false;
        var box = target.getBoundingBox();
        if (box.getWidthX() > 4 || box.getWidthZ() > 4 || box.getHeight() > 6) return false;
        int samples = Math.max(1, (int) Math.ceil(velocity.length() / .2));
        for (int step = 1; step <= samples; step++) {
            BoundingBox next = box.clone().shift(velocity.clone().multiply(step / (double) samples)).expand(-.0001);
            if (!clearBody(cast, target, next, null)) return false;
        }
        return !cast.isRemoved() && target.getWorld() == cast.getPlayer().getWorld();
    }

    public static boolean clearBody(CoreAbility cast, Entity target, BoundingBox box, Predicate<Block> ignore) {
        var world = target.getWorld();
        for (int x = Location.locToBlock(box.getMinX()); x <= Location.locToBlock(box.getMaxX()); x++) {
            for (int z = Location.locToBlock(box.getMinZ()); z <= Location.locToBlock(box.getMaxZ()); z++) {
                // Walls and fences can extend above the cell they occupy.
                int floor = Location.locToBlock(box.getMinY());
                for (int y = Math.max(world.getMinHeight(), floor - 1); y <= Location.locToBlock(box.getMaxY()); y++) {
                    Location at = new Location(world, x + .5, y + .5, z + .5);
                    if (!BlockSource.loaded(at)) return false;
                    if (y >= floor && (!permitted(cast, at) || target instanceof Player other && other != cast.getPlayer()
                            && RegionProtection.isRegionProtected(other, at, cast))) return false;
                    Block block = at.getBlock();
                    if (block.isPassable() || ignore != null && ignore.test(block)) continue;
                    for (BoundingBox part : block.getCollisionShape().getBoundingBoxes())
                        if (part.clone().shift(x, y, z).overlaps(box)) return false;
                }
            }
        }
        return true;
    }

    public static boolean move(CoreAbility cast, Entity target, Vector velocity) {
        return GeneralMethods.canContact(cast, target) && directedMove(cast, target, velocity);
    }

    public static boolean moveSelf(CoreAbility cast, Vector velocity) {
        return directedMove(cast, cast.getPlayer(), velocity);
    }

    private static boolean directedMove(CoreAbility cast, Entity target, Vector velocity) {
        Location before = target.getLocation();
        return canMove(cast, target, velocity) && GeneralMethods.tryDirectMotion(cast, target, velocity,
                (actual, adjusted) -> actual == target && active(cast) && before.getWorld() == target.getWorld()
                        && target.getLocation().distanceSquared(before) < .000001 && canMove(cast, target, adjusted));
    }
}
