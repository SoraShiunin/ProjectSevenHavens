package com.projectsevenhavens.waterbending.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import org.bukkit.Material;
import org.bukkit.block.Block;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume.Selection;

/** One finite ice cell pays for one unit. Never use a player's build to make up a shortfall in bent ice. */
final class IceDraw {
    // Synchronous payment can fire another cast before the original layers have been released.
    private static final Set<Block> DRAWING = new HashSet<>();

    private IceDraw() {}

    static List<Selection> plan(CoreAbility ability, Block source, int units) {
        Selection first = Selection.capture(source);
        if (!eligible(ability, first)) return List.of();
        int checks = BloodRules.icefloor_draw(units, false);
        if (checks == 0) return List.of(first);
        var cells = new ArrayList<Selection>(units);
        cells.add(first);
        var world = source.getWorld();
        int[] rows = WaterSourceVolume.drawCells(source);
        // The selected cell has already passed the live permission check.
        candidates:
        for (int i = 4; i < rows.length; i += 4) {
            if (!world.isChunkLoaded(rows[i] >> 4, rows[i+2] >> 4)) continue;
            Block cell = world.getBlockAt(rows[i], rows[i+1], rows[i+2]);
            if (!WaterSourceVolume.isIceMaterial(cell.getType())) continue;
            Selection next = Selection.capture(cell);
            for (int route = checks; route != 0; route >>>= 4) {
                boolean valid = switch (route & 15) {
                    case BloodRules.ICEFLOOR_OP_ORIGIN -> intact(first, next);
                    case BloodRules.ICEFLOOR_OP_ACCESS -> WaterSourceVolume.usable(ability, next.source());
                    case BloodRules.ICEFLOOR_OP_INTACT -> intact(next);
                    default -> throw new IllegalStateException("Unknown ice source check");
                };
                if (!valid) continue candidates;
            }
            cells.add(next);
            if (cells.size() == units) break;
        }
        return cells;
    }

    private static boolean intact(Selection cell) {
        return intact(cell, cell);
    }

    private static boolean intact(Selection first, Selection cell) {
        if (!cell.matchesIce(cell.source())) return false;
        boolean layered = cell.layer() != null;
        return BloodRules.freeze_supply(first.layer() != null, first.data().getMaterial() == Material.FROSTED_ICE,
                layered, cell.data().getMaterial() == Material.FROSTED_ICE,
                !layered && WaterSourceVolume.reusableIce(cell.source()),
                layered && cell.layer().surface() == ElementalPart.ICE);
    }

    private static boolean eligible(CoreAbility ability, Selection cell) {
        var policy = BloodGate.IceDraw_eligible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> intact(cell);
                case 2 -> WaterSourceVolume.usable(ability, cell.source());
                case 3 -> intact(cell);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean valid(CoreAbility ability, List<Selection> cells) {
        var gate3060 = BloodGate.IceDraw_valid_gate1.observe(ability.isRemoved());
        if (gate3060.probe == 2) gate3060 = gate3060.observe(WaterSourceVolume.allowed(ability, ability.getPlayer()));
        if (gate3060.accept()) return false;
        for (Selection cell : cells) if (!eligible(ability, cell)) return false;
        // A later region callback may have replaced an earlier cell.
        return !ability.isRemoved() && cells.stream().allMatch(IceDraw::intact);
    }

    static boolean consume(CoreAbility ability, List<Selection> cells, BooleanSupplier payment) {
        boolean busy = cells.stream().anyMatch(cell -> DRAWING.contains(cell.source()));
        if (BloodRules.liquid_ice(cells.size(), busy, true, false, false) == 0) return false;
        for (Selection cell : cells) DRAWING.add(cell.source());
        try {
            var gate3061 = BloodGate.IceDraw_consume_gate1.observe(valid(ability, cells));
            if (gate3061.probe == 2) gate3061 = gate3061.observe(payment.getAsBoolean());
            if (gate3061.accept()) return false;
            int action = BloodRules.liquid_ice(cells.size(), false, valid(ability, cells), true,
                    cells.getFirst().layer() != null);
            if (action == 0) return false;
            if (action == BloodRules.LIQUID_OP_TERRAIN) return extractTerrain(ability, cells);
            for (Selection cell : cells) {
                // Let the owning cast remove its own entry and expose whatever was underneath.
                var liveBranch808 = BloodGate.IceDraw_consume_branch1.observe(intact(cell));
                if (liveBranch808.probe == 2) liveBranch808 = liveBranch808.observe(cell.layer().releaseSurface(ElementalPart.ICE));
                if (liveBranch808.accept()) return false;
            }
            return true;
        } finally {
            for (Selection cell : cells) DRAWING.remove(cell.source());
        }
    }

    private static boolean extractTerrain(CoreAbility ability, List<Selection> cells) {
        var taken = new ArrayList<TempBlock>(cells.size());
        boolean complete = false;
        try {
            int checks = BloodRules.icefloor_draw(cells.size(), true);
            for (Selection cell : cells) {
                for (int route = checks; route != 0; route >>>= 4) {
                    switch (route & 15) {
                        case BloodRules.ICEFLOOR_OP_INTACT -> { if (!intact(cell)) return false; }
                        case BloodRules.ICEFLOOR_OP_TAKE -> taken.add(new TempBlock(cell.source(),
                                Material.AIR.createBlockData(), TempBlock.terrainRecoveryTime(), ability));
                        case BloodRules.ICEFLOOR_OP_EXPOSED -> { if (!taken.getLast().isExposed()) return false; }
                        default -> throw new IllegalStateException("Unknown ice extraction step");
                    }
                }
            }
            complete = true;
            return true;
        } finally {
            if (!complete) taken.forEach(WaterSourceVolume::releaseLayer);
        }
    }
}
