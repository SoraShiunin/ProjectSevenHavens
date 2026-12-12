package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.board.BendingBoardManager;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.util.TempBlock;

/** Preflights a native earth mass shift before it edits any cell. */
final class EarthColumnGuard {
    private EarthColumnGuard() {}

    static boolean canReadRisingCell(EarthAbility ability, Block cell) {
        return canReadDryCell(ability, cell);
    }

    static boolean canCaptureRisingSource(EarthAbility ability, Block cell) {
        return canCaptureDrySource(ability, cell);
    }

    static int risingDepth(EarthAbility ability, Block source, int maximum) {
        int depth = 0;
        for (Block cell = source; depth < maximum && canCaptureRisingSource(ability, cell);
                cell = cell.getRelative(BlockFace.DOWN)) depth++;
        return depth;
    }

    static boolean canCaptureDrySource(EarthAbility ability, Block cell) {
        return canReadDryCell(ability, cell) && ability.isEarthbendable(cell)
                && (!TempBlock.isTempBlock(cell) || EarthAbility.isBendableEarthTempBlock(cell));
    }

    private static boolean canReadDryCell(EarthAbility ability, Block cell) {
        return cell.getWorld().equals(ability.getPlayer().getWorld()) && canEdit(ability, cell)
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
        if (depth <= 0) return false;
        Block destination = leadingSource.getRelative(direction);
        final boolean rising = direction == BlockFace.UP;
        if (!canReadDryCell(ability, destination)
                || !destination.isPassable() || TempBlock.isTempBlock(destination)) return false;
        if (rising && !destination.getType().isAir()
                && !canEdit(ability, destination.getRelative(BlockFace.UP))) return false;
        Block cell = leadingSource;
        for (int i = 0; i < depth; i++, cell = cell.getRelative(direction.getOppositeFace())) {
            if (!canCaptureDrySource(ability, cell)) return false;
        }
        // Native downward movement may shift one plant attached to the top of the original column.
        return direction != BlockFace.DOWN || canEdit(ability, cell);
    }

    static java.util.Collection<org.bukkit.entity.Entity> occupants(Block block) {
        return block.getWorld().getNearbyEntities(org.bukkit.util.BoundingBox.of(block),
                entity -> entity instanceof org.bukkit.entity.LivingEntity && entity.isValid() && !entity.isDead());
    }

    static boolean canLift(EarthAbility ability, org.bukkit.entity.Entity entity) {
        var caster = ability.getPlayer();
        if (ability.isRemoved() || entity.getWorld() != caster.getWorld() || !entity.isValid() || entity.isDead()) return false;
        if (entity instanceof org.bukkit.entity.Player other && !entity.equals(caster)) {
            if (!caster.getWorld().getPVP() || !caster.canSee(other) || other.getGameMode() == org.bukkit.GameMode.CREATIVE
                    || other.getGameMode() == org.bukkit.GameMode.SPECTATOR || BendingBoardManager.isTeammate(caster, other)
                    || com.projectsevenhavens.command.Commands.invincible.contains(other.getName())) return false;
        }
        var room = entity.getLocation().add(0, entity.getHeight() + .6, 0);
        return EarthAim.loaded(room) && room.getBlock().isPassable() && !entity.hasMetadata("BendingImmunity")
                && !GeneralMethods.isRegionProtectedFromBuild(ability, entity.getLocation())
                && !GeneralMethods.isRegionProtectedFromBuild(ability, room);
    }

    private static boolean canEdit(EarthAbility ability, Block block) {
        return block.getY() >= block.getWorld().getMinHeight() && block.getY() < block.getWorld().getMaxHeight()
                && block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                && !block.isLiquid() && !(block.getState() instanceof TileState)
                && !GeneralMethods.isRegionProtectedFromBuild(ability, block.getLocation());
    }
}
