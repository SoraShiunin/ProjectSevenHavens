package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        var gate1582 = BloodGate.PermanentTerrain_unclaimed_gate1.observe(TempBlock.loaded(cell));
        if (gate1582.probe == 2) gate1582 = gate1582.observe(TempBlock.isTempBlock(cell));
        if (gate1582.probe == 3) gate1582 = gate1582.observe(TempBlock.hasRecoveryRecord(cell));
        if (gate1582.probe == 4) gate1582 = gate1582.observe(EarthAbility.getPreventEarthbendingBlocks().contains(cell));
        if (gate1582.probe == 5) gate1582 = gate1582.observe(EarthAbility.getPreventPhysicsBlocks().contains(cell));
        if (gate1582.probe == 6) gate1582 = gate1582.observe(EarthAbility.getMovedEarth().containsKey(cell));
        if (gate1582.probe == 7) gate1582 = gate1582.observe(PlantRegrowth.awaitingRegrowth(cell));
        if (gate1582.probe == 8) gate1582 = gate1582.observe(EarthBlast.getBlastFromSource(cell) != null);
        if (gate1582.accept()) return false;
        // The hole left by a displaced block is also owned until its original is retired.
        for (var shift : EarthAbility.getMovedEarth().values())
            {
                var liveBranch522 = BloodGate.PermanentTerrain_unclaimed_branch1.observe(shift.getState() != null);
                if (liveBranch522.probe == 2) liveBranch522 = liveBranch522.observe(cell.equals(shift.getState().getBlock()));
                if (liveBranch522.accept()) return false;
            }
        for (var vacancy : EarthAbility.getTempAirLocations().values())
            {
                var liveBranch523 = BloodGate.PermanentTerrain_unclaimed_branch2.observe(vacancy.getState() != null);
                if (liveBranch523.probe == 2) liveBranch523 = liveBranch523.observe(cell.equals(vacancy.getState().getBlock()));
                if (liveBranch523.accept()) return false;
            }
        boolean air = cell.getType().isAir();
        var state = air ? null : cell.getState();
        return BloodRules.bedrock_natural(air, state instanceof TileState, state instanceof Container,
                air || state instanceof TileState || state instanceof Container ? 0f : cell.getType().getHardness());
    }

    /** Includes natural air and water for selection. The transaction itself only changes dry cells. */
    public static boolean available(CoreAbility cast, Block cell) {
        var policy = BloodGate.PermanentTerrain_available;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> TempBlock.loaded(cell);
                case 2 -> CastChecks.permitted(cast, cell.getLocation().add(.5, .5, .5));
                case 3 -> unclaimed(cell);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean clear(Cell edit) {
        Block block = edit.block();
        boolean claimed = !unclaimed(block);
        var decision808 = BloodGate.PermanentTerrain_clear_decision1.observe(claimed);
        if (decision808.probe == 2) decision808 = decision808.observe(edit.before().equals(block.getBlockData()));
        boolean stale = decision808.accept();
        var decision809 = BloodGate.PermanentTerrain_clear_decision2.observe(claimed);
        if (decision809.probe == 2) decision809 = decision809.observe(stale);
        if (decision809.probe == 3) decision809 = decision809.observe(block.isLiquid());
        boolean liquid = decision809.accept();
        boolean waterlogged = edit.before() instanceof Waterlogged wet && wet.isWaterlogged();
        var decision810 = BloodGate.PermanentTerrain_clear_decision3.observe(claimed);
        if (decision810.probe == 2) decision810 = decision810.observe(stale);
        if (decision810.probe == 3) decision810 = decision810.observe(liquid);
        if (decision810.probe == 4) decision810 = decision810.observe(waterlogged);
        if (decision810.probe == 5) decision810 = decision810.observe(edit.changed());
        boolean candidate = decision810.accept();
        var decision811 = BloodGate.PermanentTerrain_clear_decision4.observe(candidate);
        if (decision811.probe == 2) decision811 = decision811.observe(block.isPassable());
        boolean passable = decision811.accept();
        Material type = passable ? block.getType() : null;
        int decision = BloodRules.impact_cell(claimed, stale, liquid, waterlogged, candidate, passable,
                passable && type.isSolid(), type == Material.POWDER_SNOW, type == Material.SNOW,
                passable && edit.after().getMaterial().isAir());
        if (decision != 1) return decision == 2;
        return block.getWorld().getNearbyEntities(BoundingBox.of(block).expand(-1e-7),
                entity -> entity instanceof LivingEntity && entity.isValid() && !entity.isDead()).isEmpty();
    }

    private static boolean permitted(CoreAbility cast, Cell edit) {
        Block block = edit.block();
        int events = BloodRules.bedrock_permissions(edit.before().getMaterial().isAir());
        for (; events != 0; events >>>= 4) {
            switch (events & 15) {
                case BloodRules.BEDROCK_OP_BREAK -> {
                    var broken = new BlockBreakEvent(block, cast.getPlayer());
                    broken.setDropItems(false);
                    broken.setExpToDrop(0);
                    if (!accepted(broken)) return false;
                }
                case BloodRules.BEDROCK_OP_CHANGE -> {
                    var change = new EntityChangeBlockEvent(cast.getPlayer(), block, edit.after().clone());
                    var gate1583 = BloodGate.PermanentTerrain_permitted_gate1.observe(accepted(change));
                    if (gate1583.probe == 2) gate1583 = gate1583.observe(edit.after().equals(change.getBlockData()));
                    if (gate1583.accept()) return false;
                }
                case BloodRules.BEDROCK_OP_RECHECK -> {
                    var gate1584 = BloodGate.PermanentTerrain_permitted_gate2.observe(CastChecks.active(cast));
                    if (gate1584.probe == 2) gate1584 = gate1584.observe(clear(edit));
                    if (gate1584.accept()) return false;
                }
                case BloodRules.BEDROCK_OP_PLACE -> {
                    Material next = edit.after().getMaterial();
                    if (next.isAir()) return true;
                    var place = new BlockPlaceEvent(block, block.getState(), block, new ItemStack(next.isItem() ? next : Material.AIR),
                            cast.getPlayer(), true, EquipmentSlot.HAND);
                    var gate1585 = BloodGate.PermanentTerrain_permitted_gate3.observe(accepted(place));
                    if (gate1585.probe == 2) gate1585 = gate1585.observe(place.canBuild());
                    if (gate1585.accept()) return false;
                }
                default -> throw new IllegalStateException("Unknown terrain permission event");
            }
        }
        return true;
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
        var gate1586 = BloodGate.PermanentTerrain_commit_gate1.observe(edits.isEmpty());
        if (gate1586.probe == 2) gate1586 = gate1586.observe(edits.size() > MAX_CELLS);
        if (gate1586.accept()) return false;
        var plan = List.copyOf(edits);
        return authorize(cast, plan, current, () -> pay.getAsBoolean() && CastChecks.active(cast)
                && plan.stream().allMatch(PermanentTerrain::clear) && write(plan));
    }

    /** A falling block can start moving immediately. Authorize and place it independently of its neighbors. */
    public static boolean erode(CoreAbility cast, Cell edit, BooleanSupplier current, BooleanSupplier pay) {
        if (!edit.after().getMaterial().hasGravity()) return false;
        return authorize(cast, List.of(edit), current, () -> {
            var gate1587 = BloodGate.PermanentTerrain_authorize_gate1.observe(pay.getAsBoolean());
            if (gate1587.probe == 2) gate1587 = gate1587.observe(CastChecks.active(cast));
            if (gate1587.probe == 3) gate1587 = gate1587.observe(clear(edit));
            if (gate1587.accept()) return false;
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
        var gate1588 = BloodGate.PermanentTerrain_authorize_gate2.observe(Bukkit.isPrimaryThread());
        if (gate1588.probe == 2) gate1588 = gate1588.observe(CastChecks.active(cast));
        if (gate1588.accept()) return false;
        var cells = new HashSet<Block>();
        int[] replacements = new int[plan.size() * 5];
        for (int i = 0; i < plan.size(); i++) {
            Cell cell = plan.get(i);
            var gate1589 = BloodGate.PermanentTerrain_authorize_gate3.observe(cells.add(cell.block()));
            if (gate1589.probe == 2) gate1589 = gate1589.observe(editing.contains(cell.block()));
            if (gate1589.accept()) return false;
            if (!cell.changed()) continue;
            Material next = cell.after().getMaterial();
            int row = i * 5;
            replacements[row] = 1;
            replacements[row+1] = next == Material.WATER ? 1 : 0;
            replacements[row+2] = next == Material.LAVA ? 1 : 0;
            var gate1590 = BloodGate.PermanentTerrain_authorize_gate4.observe(next != Material.WATER);
            if (gate1590.probe == 2) gate1590 = gate1590.observe(next != Material.LAVA);
            if (gate1590.accept()) {
                replacements[row+3] = cell.after().createBlockState() instanceof TileState ? 1 : 0;
                replacements[row+4] = cell.after() instanceof Waterlogged wet && wet.isWaterlogged() ? 1 : 0;
            }
        }
        int actions = BloodRules.bedrock_transaction(replacements, MAX_CELLS);
        if (actions == 0) return false;
        editing.addAll(cells);
        try {
            for (; actions != 0; actions >>>= 4) {
                switch (actions & 15) {
                    case BloodRules.BEDROCK_OP_REFRESH -> RegionProtection.invalidate(cast.getPlayer());
                    case BloodRules.BEDROCK_OP_READY -> {
                        if (!ready(cast, plan, current)) return false;
                    }
                    case BloodRules.BEDROCK_OP_PERMIT -> {
                        for (Cell cell : plan) {
                            var gate1591 = BloodGate.PermanentTerrain_authorize_gate5.observe(cell.changed());
                            if (gate1591.probe == 2) gate1591 = gate1591.observe(CastChecks.active(cast));
                            if (gate1591.probe == 3) gate1591 = gate1591.observe(clear(cell));
                            if (gate1591.probe == 4) gate1591 = gate1591.observe(permitted(cast, cell));
                            if (gate1591.accept()) return false;
                        }
                    }
                    case BloodRules.BEDROCK_OP_APPLY -> { return apply.getAsBoolean(); }
                    default -> throw new IllegalStateException("Unknown terrain transaction operation");
                }
            }
            return false;
        } finally {
            editing.removeAll(cells);
        }
    }

    private static boolean write(List<Cell> plan) {
        int[] journal = new int[3];
        if (!BloodRules.debrisfall_write(journal)) return false;
        List<Cell> written = new ArrayList<>();
        boolean success = false;
        try {
            for (Cell edit : plan) {
                if (!applyCell(journal[0], edit, written)) return false;
            }
            for (Cell edit : plan) {
                if (!applyCell(journal[1], edit, written)) return false;
            }
            success = true;
            return true;
        } finally {
            if (!success) {
                // A stale or unloaded cell skips its own restore only.
                for (Cell edit : written.reversed()) applyCell(journal[2], edit, written);
            }
        }
    }

    private static boolean applyCell(int actions, Cell edit, List<Cell> written) {
        for (; actions != 0; actions >>>= 4) {
            switch (actions & 15) {
                case BloodRules.DEBRISFALL_OP_CHANGED -> { if (!edit.changed()) return true; }
                case BloodRules.DEBRISFALL_OP_CLEAR -> { if (!clear(edit)) return false; }
                case BloodRules.DEBRISFALL_OP_RECORD -> written.add(edit);
                case BloodRules.DEBRISFALL_OP_SET -> edit.block().setBlockData(edit.after().clone(), false);
                case BloodRules.DEBRISFALL_OP_LOADED -> { if (!TempBlock.loaded(edit.block())) return false; }
                case BloodRules.DEBRISFALL_OP_MATCH -> {
                    if (!edit.after().equals(edit.block().getBlockData())) return false;
                }
                case BloodRules.DEBRISFALL_OP_RESTORE -> edit.block().setBlockData(edit.before().clone(), false);
                default -> throw new IllegalStateException("Unknown permanent terrain action");
            }
        }
        return true;
    }
}
