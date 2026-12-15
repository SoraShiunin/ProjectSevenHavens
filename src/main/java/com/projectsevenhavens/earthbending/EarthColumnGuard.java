package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.board.BendingBoardManager;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempBlock;

/** Preflights a native earth mass shift before it edits any cell. */
final class EarthColumnGuard {
    private EarthColumnGuard() {}

    /** A placement ray owns its target. Only an empty ray can request a fresh column. */
    static Block target(EarthAbility owner, double range, int height, boolean up) {
        Block target = EarthAim.resolve(owner, range, 96, cell -> {
            if (up) return canShift(owner, cell, BlockFace.UP, risingDepth(owner, cell, height));
            return canCollapse(owner, cell, collapseDepth(owner, cell, Math.clamp(height, 0, 16)));
        });
        return target != null && !target.isLiquid() && canCaptureDrySource(owner, target) ? target : null;
    }

    static boolean canReadRisingCell(EarthAbility ability, Block cell) {
        return canReadDryCell(ability, cell) && unclaimed(cell);
    }

    static boolean canCaptureRisingSource(EarthAbility ability, Block cell) {
        return canCaptureDrySource(ability, cell);
    }

    static int risingDepth(EarthAbility ability, Block source, int maximum) {
        int depth = 0;
        for (Block cell = source; depth < Math.min(maximum, 16) && canCaptureRisingSource(ability, cell);
                cell = cell.getRelative(BlockFace.DOWN)) depth++;
        return depth;
    }

    static boolean canCaptureDrySource(EarthAbility ability, Block cell) {
        return canReadDryCell(ability, cell)
                && (unclaimed(cell) || EarthAbility.isEarthRevertOn() && EarthLayers.settledSource(cell))
                && ability.isEarthbendable(cell);
    }

    static boolean unclaimed(Block cell) {
        return !TempBlock.isTempBlock(cell) && !TempBlock.owns(cell) && !TempBlock.hasRecoveryRecord(cell)
                && (!EarthAbility.isEarthRevertOn() || !EarthAbility.getMovedEarth().containsKey(cell));
    }

    static boolean canReadDryCell(EarthAbility ability, Block cell) {
        return !ability.isRemoved() && cell.getWorld() == ability.getPlayer().getWorld() && canEdit(ability, cell)
                && !EarthAbility.isWater(cell.getBlockData());
    }

    static int collapseDepth(EarthAbility ability, Block source, int maximum) {
        int depth = 0;
        for (Block cell = source; depth < maximum && canCaptureDrySource(ability, cell);
                cell = cell.getRelative(BlockFace.UP)) depth++;
        return depth;
    }

    static boolean canCollapse(EarthAbility ability, Block source, int depth) {
        return canShift(ability, source, BlockFace.DOWN, depth)
                && occupants(source.getRelative(BlockFace.DOWN)).isEmpty();
    }

    static boolean canShift(EarthAbility ability, Block leadingSource, BlockFace direction, int depth) {
        if (depth <= 0 || depth > 16) return false;
        Block destination = leadingSource.getRelative(direction);
        final boolean rising = direction == BlockFace.UP;
        if (!canReadDryCell(ability, destination)
                || !(rising ? EarthLayers.openSurface(ability, destination) : destination.isPassable()) || !unclaimed(destination)) return false;
        // Only the permanent legacy path also manipulates the adjacent plant.
        if (!EarthAbility.isEarthRevertOn() && rising && !destination.getType().isAir() && destination.getType() != Material.SNOW
                && !canReadRisingCell(ability, destination.getRelative(BlockFace.UP))) return false;
        Block cell = leadingSource;
        for (int i = 0; i < depth; i++, cell = cell.getRelative(direction.getOppositeFace())) {
            if (!canCaptureDrySource(ability, cell)) return false;
        }
        // A descending column must own its top cover before removing the supporting turf.
        if (!rising && cell.getY() < cell.getWorld().getMaxHeight()
                && (!TempBlock.loaded(cell) || cell.getType() == Material.SNOW && !canReadRisingCell(ability, cell))) return false;
        // Native downward movement may shift one plant attached to the top of the original column.
        return EarthAbility.isEarthRevertOn() || direction != BlockFace.DOWN || canReadRisingCell(ability, cell);
    }

    static java.util.Collection<Entity> occupants(Block block) {
        return block.getWorld().getNearbyEntities(BoundingBox.of(block).expand(-1e-7),
                entity -> entity instanceof LivingEntity && entity.isValid() && !entity.isDead());
    }

    static boolean canLift(EarthAbility ability, Entity entity) {
        return canMove(ability, entity, true);
    }

    static boolean canMove(EarthAbility ability, Entity entity, boolean up) {
        var caster = ability.getPlayer();
        // The caster still occupies the cell. Skip a blocked attack column rather than
        // pushing its owner out of the way or placing solid terrain through them.
        if (!GeneralMethods.canContact(ability, entity) || ability.isRemoved()
                || !(entity instanceof LivingEntity) || entity.getWorld() != caster.getWorld()
                || !entity.isValid() || entity.isDead() || entity.hasMetadata("BendingImmunity")
                || entity.hasMetadata("BendingMovementImmunity") || entity.isInsideVehicle() || MovementHandler.isStopped(entity)
                || entity != caster && (entity.isInvulnerable() || BendingBoardManager.isTeammate(caster, entity))) return false;
        if (entity instanceof org.bukkit.entity.Player other && !entity.equals(caster)) {
            if (!caster.getWorld().getPVP() || !caster.canSee(other) || other.getGameMode() == org.bukkit.GameMode.CREATIVE
                    || other.getGameMode() == org.bukkit.GameMode.SPECTATOR
                    || com.projectsevenhavens.command.Commands.invincible.contains(other.getName())) return false;
        }
        // Sweep the rider's entire footprint, including corners straddling a chunk boundary.
        var box = entity.getBoundingBox();
        if (box.getWidthX() > 8 || box.getWidthZ() > 8 || box.getHeight() > 16) return false;
        var world = entity.getWorld();
        int low = (int) Math.floor(box.getMinY() + (up ? 0 : -.75) + 1e-7);
        int high = (int) Math.floor(box.getMaxY() + (up ? 1.1 : 0) - 1e-7);
        if (low < world.getMinHeight() || high >= world.getMaxHeight()) return false;
        for (int x = (int) Math.floor(box.getMinX() + 1e-7); x <= Math.floor(box.getMaxX() - 1e-7); x++) {
            for (int z = (int) Math.floor(box.getMinZ() + 1e-7); z <= Math.floor(box.getMaxZ() - 1e-7); z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                for (int y = low; y <= high; y++) {
                    Block room = world.getBlockAt(x, y, z);
                    if (!(up ? EarthLayers.clearAtFeet(ability, room, box.getMinY()) : room.isPassable()) || !world.getWorldBorder().isInside(room.getLocation().add(.5, .5, .5))
                            || GeneralMethods.isRegionProtectedFromBuild(ability, room.getLocation())) return false;
                }
            }
        }
        return !ability.isRemoved() && entity.getWorld() == world && caster.getWorld() == world;
    }

    private static boolean canEdit(EarthAbility ability, Block block) {
        return TempBlock.loaded(block) && !EarthAbility.getPreventEarthbendingBlocks().contains(block)
                && block.getWorld().getWorldBorder().isInside(block.getLocation().add(.5, .5, .5))
                && !block.isLiquid() && !(block.getState() instanceof TileState)
                && !GeneralMethods.isRegionProtectedFromBuild(ability, block.getLocation())
                && TempBlock.loaded(block);
    }
}
