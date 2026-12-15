package com.projectsevenhavens.interaction;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;

/** Synchronous, bounded edits of natural terrain. Unchanged cells protect a swept path. */
public final class PermanentTerrain {
    public static final int MAX_CELLS = 128;
    private static final Set<Block> editing = new HashSet<>();
    private static Event permissionCheck;

    private PermanentTerrain() {}

    public record Cell(Block block, BlockData before, BlockData after) {
        public Cell {
            before = before.clone();
            after = after.clone();
        }

        public boolean changed() { return !before.equals(after); }
        public Cell reversed() { return new Cell(block, after, before); }
    }

    /** Permission queries do not retire a PSH lease as an actual player placement or break would. */
    public static boolean checking(Event event) {
        return event == permissionCheck;
    }

    private static <T extends Event & Cancellable> boolean accepted(T event) {
        Event previous = permissionCheck;
        permissionCheck = event;
        try {
            Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled();
        } finally {
            permissionCheck = previous;
        }
    }

    private static boolean unclaimed(Block cell) {
        if (!TempBlock.loaded(cell) || TempBlock.isTempBlock(cell) || TempBlock.hasRecoveryRecord(cell)
                || EarthAbility.getPreventEarthbendingBlocks().contains(cell)
                || EarthAbility.getPreventPhysicsBlocks().contains(cell)
                || EarthAbility.getMovedEarth().containsKey(cell) || PlantRegrowth.awaitingRegrowth(cell)
                || EarthBlast.getBlastFromSource(cell) != null) return false;
        // The hole left by a displaced block is also owned until its original is retired.
        for (var shift : EarthAbility.getMovedEarth().values())
            if (shift.getState() != null && cell.equals(shift.getState().getBlock())) return false;
        for (var vacancy : EarthAbility.getTempAirLocations().values())
            if (vacancy.getState() != null && cell.equals(vacancy.getState().getBlock())) return false;
        if (cell.getType().isAir()) return true;
        var state = cell.getState();
        return !(state instanceof TileState || state instanceof Container) && cell.getType().getHardness() >= 0;
    }

    /** Includes natural air and water for selection. The transaction itself only changes dry cells. */
    public static boolean available(CoreAbility cast, Block cell) {
        return TempBlock.loaded(cell) && CastChecks.permitted(cast, cell.getLocation().add(.5, .5, .5))
                && unclaimed(cell);
    }

    private static boolean clear(Cell edit) {
        Block block = edit.block();
        if (!unclaimed(block) || !edit.before().equals(block.getBlockData()) || block.isLiquid()
                || edit.before() instanceof Waterlogged wet && wet.isWaterlogged()) return false;
        // A plant can be pruned at a player's feet. Moving a block through a body is never allowed.
        if (edit.changed() && block.isPassable() && !block.getType().isSolid()
                && block.getType() != Material.POWDER_SNOW && block.getType() != Material.SNOW
                && edit.after().getMaterial().isAir()) return true;
        return block.getWorld().getNearbyEntities(BoundingBox.of(block).expand(-1e-7),
                entity -> entity instanceof LivingEntity && entity.isValid() && !entity.isDead()).isEmpty();
    }

    private static boolean permitted(CoreAbility cast, Cell edit) {
        Block block = edit.block();
        if (!edit.before().getMaterial().isAir()) {
            var broken = new BlockBreakEvent(block, cast.getPlayer());
            broken.setDropItems(false);
            broken.setExpToDrop(0);
            if (!accepted(broken) || !CastChecks.active(cast) || !clear(edit)) return false;
        }
        var change = new EntityChangeBlockEvent(cast.getPlayer(), block, edit.after().clone());
        if (!accepted(change) || !edit.after().equals(change.getBlockData())
                || !CastChecks.active(cast) || !clear(edit)) return false;
        Material next = edit.after().getMaterial();
        if (next.isAir()) return true;
        var place = new BlockPlaceEvent(block, block.getState(), block, new ItemStack(next.isItem() ? next : Material.AIR),
                cast.getPlayer(), true, EquipmentSlot.HAND);
        return accepted(place) && place.canBuild();
    }

    private static boolean ready(CoreAbility cast, List<Cell> plan, BooleanSupplier current) {
        if (!CastChecks.active(cast)) return false;
        for (Cell cell : plan) {
            if (!available(cast, cell.block())) return false;
        }
        // Check snapshots together after permission callbacks, including callbacks on the last cell.
        return current.getAsBoolean() && CastChecks.active(cast) && plan.stream().allMatch(PermanentTerrain::clear);
    }

    /** All callbacks precede the first write. Nested permission listeners cannot spend the same cells. */
    public static boolean commit(CoreAbility cast, List<Cell> edits, BooleanSupplier current, BooleanSupplier pay) {
        if (edits.isEmpty() || edits.size() > MAX_CELLS) return false;
        var plan = List.copyOf(edits);
        return authorize(cast, plan, current, () -> pay.getAsBoolean() && CastChecks.active(cast)
                && plan.stream().allMatch(PermanentTerrain::clear) && write(plan));
    }

    /** A falling block can start moving immediately. Authorize and place it independently of its neighbors. */
    public static boolean erode(CoreAbility cast, Cell edit, BooleanSupplier current, BooleanSupplier pay) {
        if (!edit.after().getMaterial().hasGravity()) return false;
        return authorize(cast, List.of(edit), current, () -> {
            if (!pay.getAsBoolean() || !CastChecks.active(cast) || !clear(edit)) return false;
            edit.block().setBlockData(edit.after().clone(), true);
            // Physics may already have scheduled a falling entity. Never recreate the consumed source.
            return !edit.before().equals(edit.block().getBlockData());
        });
    }

    /** The extraction journal owns the actual ore debit, reward and recovery as a single operation. */
    public static boolean authorizeOre(CoreAbility cast, Cell edit, BooleanSupplier current, BooleanSupplier debit) {
        return authorize(cast, List.of(edit), current, debit);
    }

    private static boolean authorize(CoreAbility cast, List<Cell> plan, BooleanSupplier current, BooleanSupplier apply) {
        if (!Bukkit.isPrimaryThread() || !CastChecks.active(cast)) return false;
        var cells = new HashSet<Block>();
        boolean changed = false;
        for (Cell cell : plan) {
            if (!cells.add(cell.block()) || editing.contains(cell.block())) return false;
            if (!cell.changed()) continue;
            if (cell.after().getMaterial() == Material.WATER || cell.after().getMaterial() == Material.LAVA
                    || cell.after().createBlockState() instanceof TileState
                    || cell.after() instanceof Waterlogged wet && wet.isWaterlogged()) return false;
            changed = true;
        }
        if (!changed) return false;
        editing.addAll(cells);
        try {
            RegionProtection.invalidate(cast.getPlayer());
            if (!ready(cast, plan, current)) return false;
            for (Cell cell : plan) {
                if (cell.changed() && (!CastChecks.active(cast) || !clear(cell) || !permitted(cast, cell))) return false;
            }
            RegionProtection.invalidate(cast.getPlayer());
            return ready(cast, plan, current) && apply.getAsBoolean();
        } finally {
            editing.removeAll(cells);
        }
    }

    private static boolean write(List<Cell> plan) {
        List<Cell> written = new ArrayList<>();
        boolean success = false;
        try {
            for (Cell edit : plan) {
                if (!edit.changed()) continue;
                if (!clear(edit)) return false;
                written.add(edit);
                edit.block().setBlockData(edit.after().clone(), false);
                if (!edit.after().equals(edit.block().getBlockData())) return false;
            }
            success = plan.stream().allMatch(edit -> TempBlock.loaded(edit.block())
                    && edit.after().equals(edit.block().getBlockData()));
            return success;
        } finally {
            if (!success) {
                // A veto or failed write must never roll back an unrelated replacement.
                for (Cell edit : written.reversed()) {
                    if (TempBlock.loaded(edit.block()) && edit.after().equals(edit.block().getBlockData()))
                        edit.block().setBlockData(edit.before().clone(), false);
                }
            }
        }
    }
}
