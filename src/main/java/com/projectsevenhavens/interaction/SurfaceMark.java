package com.projectsevenhavens.interaction;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.util.BlockSource;

/** A visible face locked in world space. Keep the effect just outside the supporting shape. */
public record SurfaceMark(Block block, BlockData data, BlockFace face, Location point) {
    public static SurfaceMark aim(CoreAbility cast, double range) {
        return aim(cast, range, false);
    }

    public static SurfaceMark aim(CoreAbility cast, double range, boolean conductors) {
        Player player = cast.getPlayer();
        Block block = BlockSource.aimed(player, range);
        if (block == null || !CastChecks.permitted(cast, block.getLocation())) return null;
        boolean water = conductors && com.projectsevenhavens.ability.ElementalAbility.isWater(block);
        if (!block.getType().isSolid() && !water && !(conductors && block.getType() == org.bukkit.Material.LIGHTNING_ROD)) return null;
        Location eye = GeneralMethods.getBendingEye(player);
        var hit = block.rayTrace(eye, eye.getDirection(), range, water ? FluidCollisionMode.ALWAYS : FluidCollisionMode.NEVER);
        if (hit == null || hit.getHitBlockFace() == null) return null;
        BlockFace face = hit.getHitBlockFace();
        Location point = hit.getHitPosition().toLocation(eye.getWorld()).add(face.getDirection().multiply(.04));
        return clear(cast, eye, point) ? new SurfaceMark(block, block.getBlockData(), face, point) : null;
    }

    public boolean sameFace(SurfaceMark other) {
        return other != null && face == other.face && block.equals(other.block) && data.equals(other.data);
    }

    public boolean anchored(CoreAbility cast) {
        return CastChecks.permitted(cast, block.getLocation()) && CastChecks.permitted(cast, point)
                && block.getBlockData().equals(data);
    }

    public boolean intact(CoreAbility cast) {
        return anchored(cast) && AirMovementRoute.clear(cast, point, face.getDirection().multiply(.005), .005);
    }

    public boolean visible(CoreAbility cast, double range) {
        if (!intact(cast)) return false;
        Location eye = GeneralMethods.getBendingEye(cast.getPlayer());
        return eye.distanceSquared(point) <= range * range && clear(cast, eye, point);
    }

    public static boolean clear(CoreAbility cast, Location from, Location to) {
        if (from.getWorld() != to.getWorld()) return false;
        if (from.distanceSquared(to) < .000001) return CastChecks.permitted(cast, from);
        return SourceExit.clear(cast, from, to, 0);
    }

    public static boolean grounded(Player player) {
        if (!player.isOnGround() || player.isInsideVehicle() || player.isGliding() || player.isFlying()
                || player.isSwimming() || player.isInWater() || player.isClimbing()) return false;
        Location feet = player.getLocation();
        Location below = feet.clone().subtract(0, .05, 0);
        return BlockSource.loaded(below) && below.getBlock().getType().isSolid()
                && Math.abs(GeneralMethods.collisionTop(below.getBlock(), feet) - feet.getY()) < .06;
    }
}
