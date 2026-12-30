package com.projectsevenhavens.waterbending.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;

import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;

/** Prefer the selected source until lost or needed for a new tread. */
public final class ConnectedWater {
    private static final int CAP = BloodTuning.Constant_ConnectedWater_CAP;
    private record Offset(int x, int y, int z) {}
    private static final int[] SEARCH_ENDS = new int[(CAP + 1) * (CAP + 1) + 1];
    private static final List<Offset> NEAREST = offsets();
    private final WaterAbility owner;
    private WaterSourceVolume.Selection selected;

    public ConnectedWater(WaterAbility owner) { this.owner = owner; }
    public Block source() { return selected == null ? null : selected.source(); }

    private static List<Offset> offsets() {
        int size = 2 * CAP + 1;
        int[] rows = new int[size * size * size * 4];
        int n = BloodRules.aqua_neighborhood(rows, SEARCH_ENDS);
        if (n < 1) throw new IllegalStateException("Missing reconnection offsets");
        var offsets = new ArrayList<Offset>(n);
        for (int i = 0; i < n * 4; i += 4) offsets.add(new Offset(rows[i], rows[i+1], rows[i+2]));
        return List.copyOf(offsets);
    }

    private boolean eligible(Block block, Location feet, double range) {
        var decision1448 = BloodGate.ConnectedWater_eligible_decision1.observe(block == null);
        if (decision1448.probe == 2) decision1448 = decision1448.observe(block.getWorld() != feet.getWorld());
        if (decision1448.probe == 3) decision1448 = decision1448.observe(BlockSource.loaded(block.getLocation()));
        if (decision1448.probe == 4) decision1448 = decision1448.observe(BloodRules.liquid_near(block.getX(), block.getY(), block.getZ(), feet.getX(), feet.getY(), feet.getZ(), range));
        if (decision1448.accept()) return false;
        Material type = block.getType();
        if (type != Material.BUBBLE_COLUMN && !WaterSourceVolume.isIceMaterial(type)
                && !(type == Material.WATER && block.getBlockData() instanceof Levelled level && level.getLevel() == 0)) return false;
        var decision1449 = BloodGate.ConnectedWater_eligible_decision2.observe(WaterAbility.isSource(owner.getPlayer(), block));
        if (decision1449.probe == 2) decision1449 = decision1449.observe(WaterSourceVolume.isFinite(owner, block));
        if (decision1449.probe == 3) {
            // A protection hook may cover a lake or turn natural ice into placed ice.
            var before = WaterSourceVolume.Selection.capture(block);
            decision1449 = decision1449.observe(CastChecks.permitted(owner, block.getLocation())
                    && before.matches(block) && (!WaterSourceVolume.isIceMaterial(type) || WaterSourceVolume.reusableIce(block)));
        }
        return decision1449.accept();
    }

    public boolean connected(double range) {
        var decision1450 = BloodGate.ConnectedWater_connected_decision1.observe(selected != null);
        if (decision1450.probe == 2) decision1450 = decision1450.observe(selected.matches(selected.source()));
        if (decision1450.probe == 3) decision1450 = decision1450.observe(eligible(selected.source(), owner.getPlayer().getLocation(), BloodRules.liquid_range(range)));
        return decision1450.accept();
    }

    public boolean connect(double range) {
        range = BloodRules.liquid_range(range);
        if (connected(range)) return true;
        Location feet = owner.getPlayer().getLocation();
        boolean reconnect = selected != null;
        selected = null;
        Block explicit = BlockSource.recentWater(owner.getPlayer(), range, false);
        boolean marked = eligible(explicit, feet, range);
        int route = BloodRules.liquid_connect(marked,
                !marked && DynamicSources.armed(owner.getPlayer(), owner.getName()), reconnect);
        if (route == 0) return false;
        if (route == BloodRules.LIQUID_OP_KEEP) {
            selected = WaterSourceVolume.Selection.capture(explicit);
            return true;
        }
        if (route == BloodRules.LIQUID_OP_SCAN) return nearest(feet, range, cell -> false);
        double reach = range;
        Block next = DynamicSources.next(owner, reach, cell -> eligible(cell, feet, reach));
        if (next == null) return false;
        selected = WaterSourceVolume.Selection.capture(next);
        return true;
    }

    /** Keep a reusable source beside the tread instead of leaving a hole in a lake.
     * If there isn't another source we keep the original water intact. */
    public boolean clearTread(double range, int x, int z, int dx, int dz, int minY, int maxY) {
        Block block = source();
        var gate3057 = BloodGate.ConnectedWater_clearTread_gate1.observe(block == null);
        if (gate3057.probe == 2) gate3057 = gate3057.observe(block.getType() != Material.WATER);
        if (gate3057.accept()) return false;
        // Never bounce the supply between the two rows of the same step.
        int[] columns = new int[10];
        if (!BloodRules.aqua_tread(x, z, dx, dz, minY, maxY, block.getX(), block.getY(), block.getZ(), columns))
            return false;
        columns[8] = minY;
        columns[9] = maxY;
        return DynamicSources.armed(owner.getPlayer(), owner.getName()) && connected(range)
                && nearest(owner.getPlayer().getLocation(), BloodRules.liquid_range(range), cell -> false, columns);
    }

    private boolean nearest(Location feet, double range, Predicate<Block> excluded) {
        return nearest(feet, range, excluded, new int[1]);
    }

    private boolean nearest(Location feet, double range, Predicate<Block> excluded, int[] columns) {
        var world = feet.getWorld();
        int[] plan = new int[1];
        int end = SEARCH_ENDS[BloodRules.aqua_nearest(range, plan)];
        int remaining = plan[0];
        int[] rows = new int[128 * 4];
        int cursor = 0, count = 0;
        for (int i = 0; (cursor < count || i < end) && !owner.isRemoved();) {
            if (cursor == count) {
                int size = 0;
                while (i < end && size < rows.length) {
                    Offset offset = NEAREST.get(i++);
                    rows[size++] = offset.x;
                    rows[size++] = offset.y;
                    rows[size++] = offset.z;
                    size++;
                }
                count = BloodRules.liquid_cells(feet.getBlockX(), feet.getBlockY(), feet.getBlockZ(),
                        world.getMinHeight(), world.getMaxHeight(), columns, rows, size);
                cursor = 0;
                if (count == 0) continue;
            }
            int x = rows[cursor++], y = rows[cursor++], z = rows[cursor++];
            boolean tread = rows[cursor++] != 0;
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block cell = world.getBlockAt(x, y, z);
            Material m = cell.getType();
            var gate3058 = BloodGate.ConnectedWater_nearest_gate1.observe(m != Material.WATER);
            if (gate3058.probe == 2) gate3058 = gate3058.observe(m != Material.BUBBLE_COLUMN);
            if (gate3058.probe == 3) gate3058 = gate3058.observe(WaterSourceVolume.isIceMaterial(m));
            if (gate3058.accept()) continue;
            if (m == Material.WATER && cell.getBlockData() instanceof Levelled level && level.getLevel() != 0) continue;
            var gate3059 = BloodGate.ConnectedWater_nearest_gate2.observe(tread);
            if (gate3059.probe == 2) gate3059 = gate3059.observe(excluded.test(cell));
            if (gate3059.probe == 3) gate3059 = gate3059.observe(eligible(cell, feet, range));
            if (gate3059.probe == 4) gate3059 = gate3059.observe(DynamicSources.visible(owner.getPlayer().getEyeLocation(), cell, range));
            if (gate3059.accept()) {
                selected = WaterSourceVolume.Selection.capture(cell);
                return true;
            }
            if (--remaining <= 0) break;
        }
        return false;
    }
}
