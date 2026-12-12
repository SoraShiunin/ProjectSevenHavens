package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;

/** Short-range Spirit movement. Only inspect already-loaded blocks. */
public final class SpiritRelocation {
    private static final Set<UUID> MOVING = new HashSet<>();
    private SpiritRelocation() {}

    public static boolean allowed(CoreAbility ability, Location point) {
        var world = point.getWorld();
        return world != null && ability.getPlayer() != null && world == ability.getPlayer().getWorld()
                && Double.isFinite(point.getX()) && Double.isFinite(point.getY()) && Double.isFinite(point.getZ())
                && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                && world.getWorldBorder().isInside(point) && !GeneralMethods.isRegionProtectedFromBuild(ability, point);
    }

    private static boolean unmounted(LivingEntity entity) {
        return entity != null && entity.isValid() && !entity.isDead() && !entity.isInsideVehicle()
                && entity.getPassengers().isEmpty() && !entity.hasMetadata("NPC")
                && (!(entity instanceof Player player) || player.isOnline() && (player.getGameMode() == GameMode.SURVIVAL
                    || player.getGameMode() == GameMode.ADVENTURE));
    }

    public static boolean opponent(CoreAbility ability, LivingEntity target) {
        Player player = ability.getPlayer();
        if (!unmounted(target) || target == player || target.getWorld() != player.getWorld()
                || target instanceof ArmorStand || target.isInvulnerable() || target.isInvisible()
                || !player.canSee(target) || target.hasMetadata("BendingImmunity") || target.hasMetadata("BendingMovementImmunity")
                || target instanceof Player other && PrimalConnectionLease.controlsCaster(other)
                || target instanceof Tameable tame && tame.getOwner() != null
                    && player.getUniqueId().equals(tame.getOwner().getUniqueId())) return false;
        return allowed(ability, target.getLocation()) && Methods.canTargetOpponent(player, target, ability);
    }

    public static boolean canOccupy(CoreAbility ability, LivingEntity entity, Location destination) {
        return site(ability, entity, destination, null);
    }

    private static boolean site(CoreAbility ability, LivingEntity entity, Location destination, LivingEntity other) {
        var world = destination.getWorld();
        if (world != entity.getWorld() || !allowed(ability, destination)) return false;
        var bounds = entity.getBoundingBox().shift(destination.toVector().subtract(entity.getLocation().toVector()));
        if (bounds.getMinY() < world.getMinHeight() || bounds.getMaxY() > world.getMaxHeight()
                || bounds.getWidthX() > 16 || bounds.getHeight() > 16 || bounds.getWidthZ() > 16) return false;
        // A fence or wall can extend into the cell above. Test precise local collision shapes.
        int bottom = (int) Math.floor(bounds.getMinY() + .001);
        for (int x = (int) Math.floor(bounds.getMinX()); x < bounds.getMaxX(); x++) {
            for (int z = (int) Math.floor(bounds.getMinZ()); z < bounds.getMaxZ(); z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                for (int y = Math.max(world.getMinHeight(), bottom - 1); y < bounds.getMaxY(); y++) {
                    var block = world.getBlockAt(x, y, z);
                    if (block.getCollisionShape().overlaps(bounds.clone().shift(-x, -y, -z))) return false;
                    if (y < bottom) continue;
                    if (!allowed(ability, new Location(world, x + .5, y + .5, z + .5))) return false;
                    Material type = block.getType();
                    if (type == Material.LAVA || type == Material.FIRE || type == Material.SOUL_FIRE
                            || type == Material.POWDER_SNOW || type == Material.SWEET_BERRY_BUSH) return false;
                }
            }
        }
        if (other == null) return true;
        return world.getNearbyEntities(bounds, candidate -> candidate != entity && candidate != other
                && candidate instanceof LivingEntity && candidate.isValid() && !candidate.isDead()).isEmpty();
    }

    public enum Result { SWAPPED, DENIED, INTERRUPTED }

    private record Endpoint(LivingEntity body, Location from) {
        Endpoint(LivingEntity body) { this(body, body.getLocation()); }

        boolean at(Location position) {
            return unmounted(body) && body.getWorld() == position.getWorld()
                    && body.getLocation().distanceSquared(position) < .0025;
        }

        boolean move(Location destination) {
            Location to = destination.clone();
            to.setYaw(from.getYaw());
            to.setPitch(from.getPitch());
            return body.teleport(to, TeleportCause.PLUGIN) && at(destination);
        }

        boolean restore(CoreAbility ability, Endpoint other) {
            // Never pull back an entity redirected elsewhere by an independent teleport.
            return at(from) || at(other.from) && site(ability, body, from, other.body) && move(from);
        }
    }

    public static Result swap(CoreAbility ability, LivingEntity target) {
        Player owner = ability.getPlayer();
        if (!unmounted(owner) || !opponent(ability, target) || MOVING.contains(owner.getUniqueId())
                || MOVING.contains(target.getUniqueId())) return Result.DENIED;
        Endpoint first = new Endpoint(owner), second = new Endpoint(target);
        if (first.from.distanceSquared(second.from) > 1024) return Result.DENIED;
        MOVING.add(owner.getUniqueId());
        MOVING.add(target.getUniqueId());
        try {
            if (!site(ability, owner, second.from, target) || !site(ability, target, first.from, owner)
                    || !first.at(first.from) || !second.at(second.from) || ability.isRemoved()) return Result.DENIED;
            if (second.move(first.from) && first.at(first.from) && !ability.isRemoved() && opponent(ability, target)
                    && site(ability, owner, second.from, target) && first.move(second.from)
                    && second.at(first.from) && !ability.isRemoved() && opponent(ability, target)
                    && site(ability, owner, second.from, target) && site(ability, target, first.from, owner))
                return Result.SWAPPED;
            boolean firstRestored = first.restore(ability, second);
            boolean secondRestored = second.restore(ability, first);
            return firstRestored && secondRestored ? Result.DENIED : Result.INTERRUPTED;
        } finally {
            MOVING.remove(owner.getUniqueId());
            MOVING.remove(target.getUniqueId());
        }
    }
}
