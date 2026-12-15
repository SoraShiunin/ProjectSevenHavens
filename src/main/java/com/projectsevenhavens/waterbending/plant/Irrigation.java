package com.projectsevenhavens.waterbending.plant;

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
    private final double reach, speed;
    private final int search, samples, headLevel, tail;
    private final boolean animate, flow;
    private final ArrayDeque<Block> path = new ArrayDeque<>();
    private final List<TempBlock> layers = new ArrayList<>();
    private WaterSourceVolume.Selection source;
    private boolean bloom;
    private double distance;

    Irrigation(Reshape cast) {
        this.cast = cast;
        search = Math.clamp(Wilds.ticks(cast, "water-search", 4), 1, 6);
        reach = Math.clamp(Wilds.number(cast, "water-reach", 12), 1, 24);
        speed = Math.clamp(Wilds.number(cast, "water-speed", .7), .1, 3);
        samples = Math.clamp(Wilds.ticks(cast, "trail-points", 6), 3, 10);
        animate = Wilds.flag(cast, "water-animation", true);
        flow = Wilds.flag(cast, "source-flow", true);
        int units = Math.clamp(Wilds.ticks(cast, "source-units", 2), 1, 64);
        tail = Math.min(units / 2, Math.clamp(Wilds.ticks(cast, "maximum-tail", 8), 0, 12));
        headLevel = Math.clamp(7 - (units + 1) / 2, 0, 6);
    }

    boolean select(Block center, boolean bloom) {
        this.bloom = bloom;
        source = null;
        double best = reach * reach + .001;
        for (int x = -search; x <= search; x++) for (int y = -search; y <= search; y++) {
            for (int z = -search; z <= search; z++) {
                int d = x * x + y * y + z * z;
                if (d >= best) continue;
                Location at = center.getLocation().add(x, y, z);
                if (!BlockSource.loaded(at)) continue;
                Block block = at.getBlock();
                if (block.getType() != Material.WATER || !(block.getBlockData() instanceof Levelled water)
                        || water.getLevel() != 0 || !PermanentTerrain.available(cast, block)
                        || !WaterSourceVolume.canDraw(cast, block, 1)
                        || !arc(block, center).clear(cast)) continue;
                source = WaterSourceVolume.Selection.capture(block);
                best = d;
            }
        }
        return source != null;
    }

    boolean supplies(Block site) {
        if (source == null || site.getWorld() != source.source().getWorld()) return false;
        Block cell = source.source();
        return site.getLocation().distanceSquared(cell.getLocation()) <= reach * reach
                && source.matches(cell) && PermanentTerrain.available(cast, cell)
                && WaterSourceVolume.canDraw(cast, cell, 1);
    }

    boolean canReach(Block site) {
        return supplies(site) && arc(source.source(), site).clear(cast);
    }

    private record Arc(Location from, Location to, double length, double height) {
        Location point(double travelled) {
            double t = Math.clamp(travelled / length, 0, 1);
            return from.clone().add(to.toVector().subtract(from.toVector()).multiply(t))
                    .add(0, Math.sin(Math.PI * t) * height, 0);
        }

        boolean clear(Reshape cast) {
            Location before = from;
            int steps = (int) Math.ceil(length * 3);
            for (int i = 1; i <= steps; i++) {
                Location at = point(length * i / steps);
                if (!CastChecks.permitted(cast, at)
                        || !AirMovementRoute.clear(cast, before, at.toVector().subtract(before.toVector()), .03)) return false;
                before = at;
            }
            return !cast.isRemoved();
        }
    }

    private Arc arc(Block water, Block site) {
        Location from = water.getLocation().add(.5, bloom ? 1.15 : 1.05, .5);
        Location to = site.getLocation().add(.5, 1.15, .5);
        double length = Math.max(.001, from.distance(to));
        double height = bloom ? Math.min(1.5, .75 + length * .04) : Math.min(1, .35 + length * .035);
        return new Arc(from, to, length, height);
    }

    Result advance(Block site) {
        if (!canReach(site)) return Result.BLOCKED;
        if (!animate) return Result.ARRIVED;
        Arc arc = arc(source.source(), site);
        double step = WaterPace.UTILITY.scale(bloom ? Math.min(speed, arc.length / 12) : speed);
        distance = Math.min(arc.length, distance + step);
        for (int i = 0; i < samples && distance >= i * .16; i++) {
            Location at = arc.point(distance - i * .16);
            if (!CastChecks.permitted(cast, at)) return Result.BLOCKED;
            if (i == 0 && flow && distance < arc.length) move(at.getBlock());
            at.getWorld().spawnParticle(Particle.FALLING_WATER, at, bloom ? 2 : 1, .04, .03, .04, 0);
            if (i == 0) at.getWorld().spawnParticle(Particle.SPLASH, at, 3, .04, .03, .04, 0);
        }
        return distance >= arc.length ? Result.ARRIVED : Result.MOVING;
    }

    private void move(Block head) {
        if (!head.equals(path.peekFirst())) path.addFirst(head);
        while (path.size() > tail + 1) path.removeLast();
        int index = 0;
        for (Block block : List.copyOf(path)) {
            int level = headLevel + (int) Math.ceil((7 - headLevel) * index++ / (double) Math.max(1, tail));
            if (!PermanentTerrain.available(cast, block) || !block.getType().isAir()) continue;
            Levelled water = (Levelled) Material.WATER.createBlockData();
            water.setLevel(level);
            var layer = new TempBlock(block, water, cast).surface(ElementalPart.WATER, null);
            if (layer.isExposed() && !cast.isRemoved()) layers.add(layer);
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
