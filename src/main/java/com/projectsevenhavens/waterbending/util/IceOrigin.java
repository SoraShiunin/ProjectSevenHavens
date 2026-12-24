package com.projectsevenhavens.waterbending.util;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.util.TempBlock;

/** Unmarked world ice is reusable. Keep player edits in the chunk, independent of temporary covers. */
public final class IceOrigin implements Listener {
    private final Set<Block> removals = new HashSet<>();

    private static boolean ordinary(Material type) {
        return type == Material.ICE || type == Material.PACKED_ICE || type == Material.BLUE_ICE;
    }

    private static NamespacedKey key(Block cell) {
        return new NamespacedKey(ProjectSevenHavens.plugin,
                "placed_ice_" + (cell.getX() & 15) + "_" + cell.getY() + "_" + (cell.getZ() & 15));
    }

    // Call only for loaded cells. Block.getChunk() can request a full chunk load.
    private static PersistentDataContainer data(Block cell) {
        return cell.getWorld().getChunkAt(cell.getX() >> 4, cell.getZ() >> 4, false).getPersistentDataContainer();
    }

    public static boolean isNatural(Block cell) {
        return Bukkit.isPrimaryThread() && TempBlock.loaded(cell) && ordinary(cell.getType()) && !TempBlock.isTempBlock(cell)
                && !TempBlock.hasRecoveryRecord(cell) && !data(cell).has(key(cell));
    }

    private static void mark(Block cell, boolean placed) {
        if (!TempBlock.loaded(cell)) return;
        var data = data(cell);
        var key = key(cell);
        if (placed) data.set(key, PersistentDataType.BYTE, (byte) 1);
        else if (data.has(key)) data.remove(key);
    }

    /** Overlapping shifts can move ice onto ice without changing its BlockData. */
    public static void shaped(PermanentTerrain.Cell edit, boolean restoreNatural) {
        boolean ice = ordinary(edit.after().getMaterial());
        if (ice || ordinary(edit.before().getMaterial())) mark(edit.block(), ice && !restoreNatural);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void placed(BlockPlaceEvent event) {
        if (!event.canBuild() || PermanentTerrain.checking(event)) return;
        if (event instanceof BlockMultiPlaceEvent multi) multi.getReplacedBlockStates().forEach(IceOrigin::placedCell);
        else placedCell(event.getBlockReplacedState());
    }

    private static void placedCell(BlockState before) {
        Block cell = before.getBlock();
        if (!TempBlock.loaded(cell) || before.getType() == cell.getType()) return;
        if (ordinary(cell.getType())) mark(cell, true);
        else if (ordinary(before.getType()) || TempBlock.isTempBlock(cell)) mark(cell, false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void emptied(PlayerBucketEmptyEvent event) {
        // The accepted bucket placement displaces the original along with the temporary cover.
        if (TempBlock.isTempBlock(event.getBlock())) mark(event.getBlock(), false);
    }

    // Several abilities probe permission with a break event before installing a temporary crater.
    // Retire a marker only after an actual removal, never while the old ice is covered.
    private void afterRemoval(Block cell) {
        if (!TempBlock.loaded(cell)) return;
        Material type = cell.getType();
        if ((!ordinary(type) && !type.isAir()) || !data(cell).has(key(cell))) return;
        // One task per tick, including explosions affecting many placed blocks.
        if (!removals.add(cell) || removals.size() != 1) return;
        Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, () -> {
            for (Block block : removals) {
                if (TempBlock.loaded(block) && !ordinary(block.getType()) && !TempBlock.isTempBlock(block)
                        && !TempBlock.hasRecoveryRecord(block)) mark(block, false);
            }
            removals.clear();
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent event) {
        if (!PermanentTerrain.checking(event)) afterRemoval(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void changed(EntityChangeBlockEvent event) {
        if (!PermanentTerrain.checking(event)) afterRemoval(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void melted(BlockFadeEvent event) {
        if (TempBlock.loaded(event.getBlock()) && ordinary(event.getBlock().getType())
                && !ordinary(event.getNewState().getType())) mark(event.getBlock(), false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void formed(BlockFormEvent event) {
        if (ordinary(event.getNewState().getType()) && TempBlock.loaded(event.getBlock())
                && !ordinary(event.getBlock().getType())) mark(event.getBlock(), false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void exploded(EntityExplodeEvent event) {
        event.blockList().forEach(this::afterRemoval);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void exploded(BlockExplodeEvent event) {
        event.blockList().forEach(this::afterRemoval);
    }

    private static void shifted(List<Block> blocks, BlockFace direction) {
        // Clear all sources first so a later source cannot erase its neighbor's destination.
        for (Block block : blocks) if (TempBlock.loaded(block) && ordinary(block.getType())) mark(block, false);
        for (Block block : blocks) if (TempBlock.loaded(block) && ordinary(block.getType())) mark(block.getRelative(direction), true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void extended(BlockPistonExtendEvent event) {
        shifted(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void retracted(BlockPistonRetractEvent event) {
        shifted(event.getBlocks(), event.getDirection());
    }
}
