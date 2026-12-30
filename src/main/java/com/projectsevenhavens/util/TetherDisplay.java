package com.projectsevenhavens.util;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Reusable, non-persistent line segments. Failing to draw a line never changes its gameplay. */
public final class TetherDisplay implements AutoCloseable {
    private final DisplayMotion motion = new DisplayMotion();
    private static final int LIMIT = BloodTuning.Constant_TetherDisplay_LIMIT;
    private static int inUse;
    private final double[] layout = new double[179];
    private final double[] points = new double[72 + 7 * 24];
    private final double[] coil = new double[39 + 7 * 13];
    private final TetherPath path = new TetherPath();
    private final Location observed = new Location(null, 0, 0, 0);
    private final DisplayMotion.Path stem = new DisplayMotion.Path(25);
    private final DisplayMotion.Path wrap = new DisplayMotion.Path(14);
    private final List<BlockDisplay> links = new ArrayList<>(), leaves = new ArrayList<>(), coils = new ArrayList<>();
    private boolean closed, sample, drawFrame;

    public boolean rope(Location body, Location arrow, long age) {
        return draw(body, arrow, age, false, null);
    }

    public boolean vine(Location root, Location tip, long age, LivingEntity held) {
        return draw(root, tip, age, true, held);
    }

    /** Publish the final segment on the actual catch, even between motion samples. */
    public boolean catchVine(Location root, Location hand, long age) {
        return draw(root, hand, age, true, null, true);
    }

    private boolean draw(Location from, Location to, long age, boolean plant, LivingEntity held) {
        return draw(from, to, age, plant, held, false);
    }

    private boolean draw(Location from, Location to, long age, boolean plant, LivingEntity held, boolean catching) {
        if (closed) return false;
        if (!from.isWorldLoaded() || !to.isWorldLoaded() || from.getWorld() != to.getWorld()) return hide();
        Vector delta = to.toVector().subtract(from.toVector());
        int count = BloodRules.visual_tether(delta.getX(), delta.getY(), delta.getZ(), plant, age, catching,
                links.size(), held != null, coils.size(), Math.PI, layout);
        if (count == 0) return hide();
        double length = layout[123];
        var decision1150 = BloodGate.TetherDisplay_draw_decision1.observe(motion.due());
        if (decision1150.probe == 2) decision1150 = decision1150.observe(layout[120] != 0);
        sample = decision1150.accept();
        path.follow(plant ? to.toVector() : from.toVector(), delta);
        if (!BlockSource.loaded(from)) return hide();
        stem.put(0, from);
        path.knots(from, delta, length, count, layout, points);
        for (int i = 0; i < count; i++) {
            Location end = from.clone();
            end.setX(points[3*i]);
            end.setY(points[3*i+1]);
            end.setZ(points[3*i+2]);
            if (!BlockSource.loaded(end)) return hide();
            stem.put(i + 1, end);
        }
        var decision1151 = BloodGate.TetherDisplay_draw_decision2.observe(sample);
        if (decision1151.probe == 2) decision1151 = decision1151.observe(stem.draw(count + 1, catching));
        if (decision1151.probe == 3) decision1151 = decision1151.observe(layout[122] != 0);
        drawFrame = decision1151.accept();
        Vector axis = new Vector(layout[124], layout[125], layout[126]);
        int blades = 0;
        for (int i = 0; i < count; i++) {
            Location start = stem.at(i), end = stem.at(i + 1);
            if (!piece(links, i, start, plant ? Material.MOSS_BLOCK : Material.STRIPPED_BAMBOO_BLOCK,
                    plant ? "psh_vine" : "psh_rope_arrow", TetherPath.rod(points, 72 + 7*i)))
                return hide();
            var liveBranch686 = BloodGate.TetherDisplay_draw_branch1.observe(layout[72+i] != 0);
            if (liveBranch686.probe == 2) liveBranch686 = liveBranch686.observe(leaf(blades++, end, axis, age));
            if (liveBranch686.accept()) return hide();
        }
        trim(links, count);
        trim(leaves, blades);
        if (held == null) trim(coils, 0);
        else if (!wrap(held, to, delta)) return hide();
        return true;
    }

    /** Thin diamonds emerge from alternating nodes, with a slight twist around the stem. */
    private boolean leaf(int index, Location knot, Vector axis, long age) {
        double angle = layout[140+index];
        Vector outward = path.side().rotateAroundAxis(axis, angle).multiply(layout[72 + 2*index]);
        Vector direction = outward.add(axis.clone().multiply(layout[176])).normalize();
        var turn = new Quaternionf().rotateTo(new Vector3f(0, 0, 1),
                new Vector3f((float) direction.getX(), (float) direction.getY(), (float) direction.getZ()))
                .rotateZ((float)layout[152+index]).rotateY((float)layout[177]);
        float size = (float)layout[108+index], depth = (float)layout[178];
        var shape = new Transformation(new Vector3f(-size, -depth / 2, 0).rotate(turn), turn,
                new Vector3f(size, depth, size), new Quaternionf());
        return piece(leaves, index, knot, layout[164+index] != 0 ? Material.FLOWERING_AZALEA_LEAVES : Material.AZALEA_LEAVES,
                "psh_vine_leaf", shape);
    }

    private boolean wrap(LivingEntity held, Location tip, Vector delta) {
        double width = held.getWidth();
        double start = Math.atan2(-delta.getZ(), -delta.getX());
        Location base = held.getLocation();
        if (!base.isWorldLoaded() || !tip.isWorldLoaded() || base.getWorld() != tip.getWorld()) return false;
        wrap.put(0, tip);
        // Use the server's trig samples at chunk boundaries.
        for (int i = 0; i < 13; i++) {
            double angle = start + layout[127+i];
            coil[3*i] = Math.cos(angle);
            coil[3*i+2] = Math.sin(angle);
        }
        BloodRules.visual_wrap(width, base.getX(), base.getY(), base.getZ(),
                tip.getX(), tip.getY(), tip.getZ(), coil);
        for (int i = 0; i < 13; i++) {
            Location next = base.clone().add(coil[3*i], coil[3*i+1], coil[3*i+2]);
            if (!BlockSource.loaded(next)) return false;
            wrap.put(i + 1, next);
        }
        var decision1152 = BloodGate.TetherDisplay_wrap_decision1.observe(sample);
        if (decision1152.probe == 2) decision1152 = decision1152.observe(wrap.draw(14));
        if (decision1152.probe == 3) decision1152 = decision1152.observe(coils.isEmpty());
        drawFrame = decision1152.accept();
        for (int i = 0; i < 13; i++) {
            if (!piece(coils, i, wrap.at(i), Material.MOSS_BLOCK, "psh_vine_wrap",
                    TetherPath.rod(coil, 39 + 7*i))) return false;
        }
        return true;
    }

    private boolean piece(List<BlockDisplay> pool, int i, Location position, Material material,
                          String tag, Transformation shape) {
        var gate2386 = BloodGate.TetherDisplay_piece_gate1.observe(closed);
        if (gate2386.probe == 2) gate2386 = gate2386.observe(BlockSource.loaded(position));
        if (gate2386.accept()) return false;
        int action = BloodRules.visual_piece(pool == leaves, sample, drawFrame, i, pool.size(), inUse, LIMIT);
        if (action < 0) return false;
        if (action == 4) return true;
        if (action == 0)
            return pool.get(i).isValid() && pool.get(i).getWorld() == position.getWorld();
        Location at = position.clone();
        at.setYaw(0);
        at.setPitch(0);
        if (action == 1) {
            BlockDisplay display;
            try {
                display = DisplaySpawn.block(at, part -> {
                    part.setBlock(material.createBlockData());
                    part.addScoreboardTag(tag);
                    part.setPersistent(false);
                    part.setInvulnerable(true);
                    part.setGravity(false);
                    part.setShadowRadius(0);
                    part.setShadowStrength(0);
                    part.setTransformation(shape);
                    DisplayMotion.smooth(part);
                });
            } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
                return false;
            }
            var gate2387 = BloodGate.TetherDisplay_piece_gate2.observe(closed);
            if (gate2387.probe == 2) gate2387 = gate2387.observe(display.isValid());
            // Spawn callbacks can fill the last global slot or redirect the new piece.
            if (gate2387.accept() || inUse >= LIMIT || pool.size() != i || !atAnchor(display, position)) {
                display.remove();
                return false;
            }
            pool.add(display);
            inUse++;
        } else {
            BlockDisplay display = pool.get(i);
            var gate2388 = BloodGate.TetherDisplay_piece_gate3.observe(display.isValid());
            if (gate2388.probe == 2) gate2388 = gate2388.observe(display.getWorld() != at.getWorld());
            if (gate2388.accept()) return false;
            if (action == 2) {
                var size = shape.getScale();
                if (!motion.pose(i, display, DisplayMotion.center(at, shape), size.x, size.y, size.z, shape.getLeftRotation())) return true;
            } else {
                (pool == links ? stem : wrap).interpolate(display);
            }
            boolean moved;
            try {
                moved = display.teleport(at);
            } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
                return false;
            }
            var gate2389 = BloodGate.TetherDisplay_piece_gate4.observe(moved);
            if (gate2389.probe == 2) gate2389 = gate2389.observe(closed);
            if (gate2389.accept() || i >= pool.size() || pool.get(i) != display
                    || !display.isValid() || !atAnchor(display, position)) return false;
            DisplayMotion.transform(display, shape);
        }
        return true;
    }

    private boolean atAnchor(BlockDisplay display, Location expected) {
        return expected.isWorldLoaded() && display.getWorld() == expected.getWorld()
                && display.getLocation(observed).distanceSquared(expected) <= .001;
    }

    private static void trim(List<BlockDisplay> pool, int size) {
        while (pool.size() > size) {
            inUse--;
            pool.removeLast().remove();
        }
    }

    private boolean hide() {
        trim(links, 0);
        trim(leaves, 0);
        trim(coils, 0);
        return false;
    }

    @Override public void close() {
        closed = true;
        hide();
    }
}
