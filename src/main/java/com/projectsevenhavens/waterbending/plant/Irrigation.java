package com.projectsevenhavens.waterbending.plant;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;

/** Reusable, natural water feeding one growth site at a time. Never use our own arc as supply. */
final class Irrigation {
    enum Result { BLOCKED, MOVING, ARRIVED }
    private final Reshape cast;
    private final double reach, speed, reachSquared, waterHeight, siteHeight;
    private final int search, samples, tail;
    private final int[] levels = new int[13];
    private final boolean animate, flow;
    private final ArrayDeque<Block> path = new ArrayDeque<>();
    private final List<TempBlock> layers = new ArrayList<>();
    private WaterSourceVolume.Selection source;
    private boolean bloom;
    private double distance;

    Irrigation(Reshape cast) {
        this.cast = cast;
        int searchRadius = Wilds.ticks(cast, "water-search", BloodTuning.Wilds_Irrigation_WaterSearch);
        double[] options = {Wilds.number(cast, "water-reach", BloodTuning.Wilds_Irrigation_WaterReach), Wilds.number(cast, "water-speed", BloodTuning.Wilds_Irrigation_WaterSpeed), 0, 0, 0};
        int points = Wilds.ticks(cast, "trail-points", BloodTuning.Wilds_Irrigation_TrailPoints);
        animate = Wilds.flag(cast, "water-animation", BloodTuning.Wilds_Irrigation_WaterAnimation);
        flow = Wilds.flag(cast, "source-flow", BloodTuning.Wilds_Irrigation_SourceFlow);
        int[] bounds = {searchRadius, points, Wilds.ticks(cast, "source-units", BloodTuning.Wilds_Irrigation_SourceUnits),
                Wilds.ticks(cast, "maximum-tail", BloodTuning.Wilds_Irrigation_MaximumTail)};
        tail = BloodRules.finalpetals_irrigation(bounds, options, levels);
        search = bounds[0];
        samples = bounds[1];
        reach = options[0];
        speed = options[1];
        reachSquared = options[2];
        waterHeight = options[3];
        siteHeight = options[4];
        if (tail < 0) throw new IllegalStateException("Incomplete irrigation trail");
    }

    boolean select(Block center, boolean bloom) {
        this.bloom = bloom;
        source = null;
        int width = 2 * search + 1;
        int[] cells = new int[4 * width * width * width];
        int used = BloodRules.seed_search(search, reach, cells);
        if (used < 0) throw new IllegalStateException("Incomplete irrigation search");
        int best = Integer.MAX_VALUE;
        for (int i = 0; i < used; i += 4) {
            if (cells[i+3] >= best) continue;
            Location at = center.getLocation().add(cells[i], cells[i+1], cells[i+2]);
            if (!BlockSource.loaded(at)) continue;
            Block block = at.getBlock();
            if (block.getType() != Material.WATER || !(block.getBlockData() instanceof Levelled water)
                    || water.getLevel() != 0 || !PermanentTerrain.available(cast, block)
                    || !WaterSourceVolume.canDraw(cast, block, 1)
                    || !arc(block, center).clear(cast)) continue;
            source = WaterSourceVolume.Selection.capture(block);
            best = cells[i+3];
        }
        return source != null;
    }

    boolean supplies(Block site) {
        if (source == null || site.getWorld() != source.source().getWorld()) return false;
        Block cell = source.source();
        var decision1420 = BloodGate.Irrigation_supplies_decision1.observe(site.getLocation().distanceSquared(cell.getLocation()) <= reachSquared);
        if (decision1420.probe == 2) decision1420 = decision1420.observe(source.matches(cell));
        if (decision1420.probe == 3) decision1420 = decision1420.observe(PermanentTerrain.available(cast, cell));
        if (decision1420.probe == 4) decision1420 = decision1420.observe(WaterSourceVolume.canDraw(cast, cell, 1));
        return decision1420.accept();
    }

    boolean canReach(Block site) {
        var policy = BloodGate.Irrigation_canReach;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> supplies(site);
                case 2 -> arc(source.source(), site).clear(cast);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private record Arc(Location from, Location to, double length, double height) {
        private int trace(boolean check, double[] trail, int count, double[] offsets) {
            var line = to.toVector().subtract(from.toVector());
            int samples = BloodRules.grove_arc(line.getX(), line.getY(), line.getZ(), length, Math.PI, check, trail, count, offsets);
            if (samples < 0) throw new IllegalStateException("Missing irrigation route");
            return samples;
        }

        private Location point(double[] offsets, int i) {
            return from.clone().add(offsets[i], offsets[i+1], offsets[i+2]).add(0, Math.sin(offsets[i+3]) * height, 0);
        }

        boolean clear(Reshape cast) {
            Location before = from;
            // Maximum supply reach is 24 with at most a tenth-block endpoint offset.
            double[] offsets = new double[4 * 75];
            int steps = trace(true, new double[1], 0, offsets);
            for (int i = 0; i < steps; i++) {
                Location at = point(offsets, i * 4);
                var gate2973 = BloodGate.Irrigation_clear_gate1.observe(CastChecks.permitted(cast, at));
                if (gate2973.probe == 2) gate2973 = gate2973.observe(AirMovementRoute.clear(cast, before, at.toVector().subtract(before.toVector()), .03));
                if (gate2973.accept()) return false;
                before = at;
            }
            return !cast.isRemoved();
        }
    }

    private Arc arc(Block water, Block site) {
        Location from = water.getLocation().add(.5, bloom ? siteHeight : waterHeight, .5);
        Location to = site.getLocation().add(.5, siteHeight, .5);
        double[] shape = new double[2];
        if (!BloodRules.seed_arc(from.distance(to), bloom, shape)) throw new IllegalStateException("Missing irrigation arc");
        return new Arc(from, to, shape[0], shape[1]);
    }

    Result advance(Block site) {
        if (!canReach(site)) return Result.BLOCKED;
        if (!animate) return Result.ARRIVED;
        Arc arc = arc(source.source(), site);
        double[] trail = new double[samples + 1];
        int count = BloodRules.seed_irrigate(bloom, speed, arc.length, distance, trail);
        if (count < 0) throw new IllegalStateException("Missing irrigation samples");
        distance = trail[0];
        double[] offsets = new double[4 * count];
        arc.trace(false, trail, count, offsets);
        for (int i = 0; i < count; i++) {
            Location at = arc.point(offsets, i * 4);
            if (!CastChecks.permitted(cast, at)) return Result.BLOCKED;
            var effectGate568 = BloodGate.Irrigation_advance_effect1.observe(i == 0);
            if (effectGate568.probe == 2) effectGate568 = effectGate568.observe(flow);
            if (effectGate568.probe == 3) effectGate568 = effectGate568.observe(distance < arc.length);
            if (effectGate568.accept()) move(at.getBlock());
            at.getWorld().spawnParticle(Particle.FALLING_WATER, at, bloom ? 2 : 1, .04, .03, .04, 0);
            if (i == 0) at.getWorld().spawnParticle(Particle.SPLASH, at, 3, .04, .03, .04, 0);
        }
        return distance >= arc.length ? Result.ARRIVED : Result.MOVING;
    }

    private void move(Block head) {
        int change = BloodRules.grove_flow(head.equals(path.peekFirst()), path.size(), tail);
        if (change != 0) path.addFirst(head);
        if (change == 2) path.removeLast();
        int index = 0;
        for (Block block : List.copyOf(path)) {
            int level = levels[index++];
            var gate2974 = BloodGate.Irrigation_move_gate1.observe(PermanentTerrain.available(cast, block));
            if (gate2974.probe == 2) gate2974 = gate2974.observe(block.getType().isAir());
            if (gate2974.accept()) continue;
            Levelled water = (Levelled) Material.WATER.createBlockData();
            water.setLevel(level);
            var layer = new TempBlock(block, water, cast).surface(ElementalPart.WATER, null);
            var effectGate569 = BloodGate.Irrigation_move_effect1.observe(layer.isExposed());
            if (effectGate569.probe == 2) effectGate569 = effectGate569.observe(cast.isRemoved());
            if (effectGate569.accept()) layers.add(layer);
            else WaterSourceVolume.releaseLayer(layer);
        }
    }

    void clearFrame() {
        for (TempBlock layer : layers) WaterSourceVolume.releaseLayer(layer);
        layers.clear();
    }

    void reset() {
        clearFrame();
        path.clear();
        distance = 0;
    }
}
