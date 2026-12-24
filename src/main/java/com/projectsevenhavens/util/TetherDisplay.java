package com.projectsevenhavens.util;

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
    private static final int LIMIT = 1024;
    private static int inUse;
    private final TetherPath path = new TetherPath();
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
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length < .001 || !Double.isFinite(length)) return hide();
        // Add length only along with the rest of the stem. Show a new grip immediately.
        sample = motion.due() || catching || links.isEmpty() || held != null && coils.isEmpty();
        path.follow(plant ? to.toVector() : from.toVector(), delta);
        double spacing = Math.max(plant ? .6 : .9, length / 24);
        int count = Math.clamp((int) Math.ceil(length / spacing), 1, 24);
        if (!BlockSource.loaded(from)) return hide();
        stem.put(0, from);
        for (int i = 0; i < count; i++) {
            double fraction = i + 1 == count ? 1 : (i + 1) * spacing / length;
            // Keep the entire living stem close to the burnable line, even with a fast-moving target.
            Location end = path.point(from, delta, length, fraction, age, 0, plant ? .16 : 1);
            if (!BlockSource.loaded(end)) return hide();
            stem.put(i + 1, end);
        }
        drawFrame = sample && (stem.draw(count + 1) || links.size() < count);
        Vector axis = delta.clone().normalize();
        int blades = 0;
        for (int i = 0; i < count; i++) {
            Location start = stem.at(i), end = stem.at(i + 1);
            double fraction = i + 1 == count ? 1 : (i + 1) * spacing / length;
            float width = plant ? (float) (.14 - .068 * fraction) : .055f;
            if (!piece(links, i, start, plant ? Material.MOSS_BLOCK : Material.STRIPPED_BAMBOO_BLOCK,
                    plant ? "psh_vine" : "psh_rope_arrow", TetherPath.rod(start, end, width, .025f)))
                return hide();
            if (plant && i % 2 == 0 && i < count - 1
                    && !leaf(blades++, end, axis, age)) return hide();
        }
        trim(links, count);
        trim(leaves, blades);
        if (held == null) trim(coils, 0);
        else if (!wrap(held, to, delta)) return hide();
        return true;
    }

    /** Thin diamonds emerge from alternating nodes, with a slight twist around the stem. */
    private boolean leaf(int index, Location knot, Vector axis, long age) {
        double angle = .62 * Math.sin(index * 2.4 + age * .06);
        Vector outward = path.side().rotateAroundAxis(axis, angle).multiply(index % 2 == 0 ? 1 : -1);
        Vector direction = outward.add(axis.clone().multiply(.44)).normalize();
        var turn = new Quaternionf().rotateTo(new Vector3f(0, 0, 1),
                new Vector3f((float) direction.getX(), (float) direction.getY(), (float) direction.getZ()))
                .rotateZ((float) (angle + .55)).rotateY((float) Math.PI / 4);
        float size = index % 3 == 0 ? .24f : .19f;
        var shape = new Transformation(new Vector3f(-size, -.025f, 0).rotate(turn), turn,
                new Vector3f(size, .05f, size), new Quaternionf());
        return piece(leaves, index, knot, index % 3 == 0 ? Material.FLOWERING_AZALEA_LEAVES : Material.AZALEA_LEAVES,
                "psh_vine_leaf", shape);
    }

    private boolean wrap(LivingEntity held, Location tip, Vector delta) {
        double radius = Math.clamp(held.getWidth() * .5 + .055, .15, .95);
        double start = Math.atan2(-delta.getZ(), -delta.getX());
        Location base = held.getLocation();
        wrap.put(0, tip);
        for (int i = 0; i < 13; i++) {
            double t = i / 12d, angle = start + t * Math.PI * 2.7;
            Location next = base.clone().add(radius * Math.cos(angle),
                    (tip.getY() - base.getY()) * (1 - .86 * t), radius * Math.sin(angle));
            if (!BlockSource.loaded(next)) return false;
            wrap.put(i + 1, next);
        }
        drawFrame = sample && (wrap.draw(14) || coils.isEmpty());
        for (int i = 0; i < 13; i++) {
            if (!piece(coils, i, wrap.at(i), Material.MOSS_BLOCK, "psh_vine_wrap",
                    TetherPath.rod(wrap.at(i), wrap.at(i + 1), .085f, .035f))) return false;
        }
        return true;
    }

    private boolean piece(List<BlockDisplay> pool, int i, Location position, Material material,
                          String tag, Transformation shape) {
        if (closed || !BlockSource.loaded(position)) return false;
        if (!(pool == leaves ? sample : drawFrame))
            return i >= pool.size() || pool.get(i).isValid() && pool.get(i).getWorld() == position.getWorld();
        Location at = position.clone();
        at.setYaw(0);
        at.setPitch(0);
        if (i >= pool.size()) {
            if (inUse >= LIMIT) return false;
            BlockDisplay display = DisplaySpawn.block(at, part -> {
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
            if (closed || !display.isValid()) {
                display.remove();
                return false;
            }
            pool.add(display);
            inUse++;
        } else {
            BlockDisplay display = pool.get(i);
            if (!display.isValid() || display.getWorld() != at.getWorld()) return false;
            if (pool == leaves) {
                var size = shape.getScale();
                if (!motion.pose(i, display, DisplayMotion.center(at, shape), size.x, size.y, size.z, shape.getLeftRotation())) return true;
            } else {
                (pool == links ? stem : wrap).interpolate(display);
            }
            if (!display.teleport(at) || closed) return false;
            DisplayMotion.transform(display, shape);
        }
        return true;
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
