package com.projectsevenhavens.waterbending.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
        var policy = BloodGate.IceOrigin_ordinary;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> type == Material.ICE;
                case 2 -> type == Material.PACKED_ICE;
                case 3 -> type == Material.BLUE_ICE;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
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
        var gate3062 = BloodGate.IceOrigin_isNatural_gate1.observe(Bukkit.isPrimaryThread());
        if (gate3062.probe == 2) gate3062 = gate3062.observe(TempBlock.loaded(cell));
        if (gate3062.accept()) return false;
        boolean ice = ordinary(cell.getType());
        var decision1451 = BloodGate.IceOrigin_isNatural_decision1.observe(ice);
        if (decision1451.probe == 2) decision1451 = decision1451.observe(TempBlock.isTempBlock(cell));
        boolean covered = decision1451.accept();
        var decision1452 = BloodGate.IceOrigin_isNatural_decision2.observe(ice);
        if (decision1452.probe == 2) decision1452 = decision1452.observe(covered);
        if (decision1452.probe == 3) decision1452 = decision1452.observe(TempBlock.hasRecoveryRecord(cell));
        boolean recovery = decision1452.accept();
        return BloodRules.liquid_natural(ice, covered, recovery,
                ice && !covered && !recovery && data(cell).has(key(cell)));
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
        int change = BloodRules.freeze_origin(true, restoreNatural, false,
                ordinary(edit.before().getMaterial()), ordinary(edit.after().getMaterial()), false);
        if (change != 0) mark(edit.block(), change > 0);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void placed(BlockPlaceEvent event) {
        var gate3063 = BloodGate.IceOrigin_placed_gate1.observe(event.canBuild());
        if (gate3063.probe == 2) gate3063 = gate3063.observe(PermanentTerrain.checking(event));
        if (gate3063.accept()) return;
        if (event instanceof BlockMultiPlaceEvent multi) multi.getReplacedBlockStates().forEach(IceOrigin::placedCell);
        else placedCell(event.getBlockReplacedState());
    }

    private static void placedCell(BlockState before) {
        Block cell = before.getBlock();
        if (!TempBlock.loaded(cell)) return;
        Material previous = before.getType(), current = cell.getType();
        boolean wasIce = ordinary(previous), ice = ordinary(current);
        int change = BloodRules.freeze_origin(false, false, previous == current, wasIce, ice,
                previous != current && !ice && !wasIce && TempBlock.isTempBlock(cell));
        if (change != 0) mark(cell, change > 0);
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
        boolean ice = ordinary(type);
        var decision1453 = BloodGate.IceOrigin_afterRemoval_decision1.observe(ice);
        if (decision1453.probe == 2) decision1453 = decision1453.observe(type.isAir());
        boolean air = decision1453.accept();
        if (!BloodRules.liquid_origin(false, ice, air, false, false,
                (ice || air) && data(cell).has(key(cell)))) return;
        // One task per tick, including explosions affecting many placed blocks.
        var liveBranch809 = BloodGate.IceOrigin_afterRemoval_branch1.observe(removals.add(cell));
        if (liveBranch809.probe == 2) liveBranch809 = liveBranch809.observe(removals.size() != 1);
        if (liveBranch809.accept()) return;
        Bukkit.getScheduler().runTask(ProjectSevenHavens.plugin, () -> {
            for (Block block : removals) {
                if (!TempBlock.loaded(block)) continue;
                boolean remaining = ordinary(block.getType());
                var decision1454 = BloodGate.IceOrigin_afterRemoval_decision2.observe(remaining);
                if (decision1454.probe == 2) decision1454 = decision1454.observe(TempBlock.isTempBlock(block));
                boolean covered = decision1454.accept();
                if (BloodRules.liquid_origin(true, remaining, false, covered,
                        !remaining && !covered && TempBlock.hasRecoveryRecord(block), false)) mark(block, false);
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
        var liveBranch810 = BloodGate.IceOrigin_melted_branch1.observe(TempBlock.loaded(event.getBlock()));
        if (liveBranch810.probe == 2) liveBranch810 = liveBranch810.observe(ordinary(event.getBlock().getType()));
        if (liveBranch810.probe == 3) liveBranch810 = liveBranch810.observe(BloodRules.liquid_origin_change(true, ordinary(event.getNewState().getType()), false) < 0);
        if (liveBranch810.accept()) mark(event.getBlock(), false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void formed(BlockFormEvent event) {
        var liveBranch811 = BloodGate.IceOrigin_formed_branch1.observe(ordinary(event.getNewState().getType()));
        if (liveBranch811.probe == 2) liveBranch811 = liveBranch811.observe(TempBlock.loaded(event.getBlock()));
        if (liveBranch811.probe == 3) liveBranch811 = liveBranch811.observe(BloodRules.liquid_origin_change(ordinary(event.getBlock().getType()), true, false) < 0);
        if (liveBranch811.accept()) mark(event.getBlock(), false);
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
        for (int pass = 0; pass < 2; pass++) {
            int change = BloodRules.liquid_origin_change(pass == 0, pass == 1, true);
            for (Block block : blocks) {
                var gate3064 = BloodGate.IceOrigin_shifted_gate1.observe(TempBlock.loaded(block));
                if (gate3064.probe == 2) gate3064 = gate3064.observe(ordinary(block.getType()));
                if (gate3064.accept()) continue;
                mark(change > 0 ? block.getRelative(direction) : block, change > 0);
            }
        }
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
