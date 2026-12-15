package com.projectsevenhavens.util;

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
    private static final int LIMIT = 1024;
    private static int inUse;
    private final TetherPath path = new TetherPath();
    private final List<BlockDisplay> links = new ArrayList<>(), leaves = new ArrayList<>(), coils = new ArrayList<>();
    private boolean closed;

    public boolean rope(Location body, Location arrow, long age) {
        return draw(body, arrow, age, false, null);
    }

    public boolean vine(Location root, Location tip, long age, LivingEntity held) {
        return draw(root, tip, age, true, held);
    }

    private boolean draw(Location from, Location to, long age, boolean plant, LivingEntity held) {
        if (closed) return false;
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length < .001 || !Double.isFinite(length)) return hide();
        path.follow(plant ? to.toVector() : from.toVector(), delta);
        double spacing = Math.max(plant ? .6 : .9, length / 24);
        int count = Math.clamp((int) Math.ceil(length / spacing), 1, 24);
        Vector axis = delta.clone().normalize();
        Location start = from;
        int blades = 0;
        for (int i = 0; i < count; i++) {
            double fraction = i + 1 == count ? 1 : (i + 1) * spacing / length;
            // Keep the entire living stem close to the burnable line, even with a fast-moving target.
            Location end = path.point(from, delta, length, fraction, age, 0, plant ? .16 : 1);
            float width = plant ? (float) (.14 - .068 * fraction) : .055f;
            if (!piece(links, i, start, plant ? Material.MOSS_BLOCK : Material.BROWN_WOOL,
                    plant ? "psh_vine" : "psh_rope_arrow", TetherPath.rod(end.toVector().subtract(start.toVector()), width, .025f)))
                return hide();
            if (plant && i % 2 == 0 && i < count - 1
                    && !leaf(blades++, end, axis, age)) return hide();
            start = end;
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
        return piece(leaves, index, knot, index % 3 == 0 ? Material.LIME_TERRACOTTA : Material.GREEN_CONCRETE_POWDER,
                "psh_vine_leaf", shape);
    }

    private boolean wrap(LivingEntity held, Location tip, Vector delta) {
        double radius = Math.clamp(held.getWidth() * .5 + .055, .15, .95);
        double start = Math.atan2(-delta.getZ(), -delta.getX());
        Location base = held.getLocation(), previous = tip;
        for (int i = 0; i < 13; i++) {
            double t = i / 12d, angle = start + t * Math.PI * 2.7;
            Location next = base.clone().add(radius * Math.cos(angle),
                    (tip.getY() - base.getY()) * (1 - .86 * t), radius * Math.sin(angle));
            if (!piece(coils, i, previous, Material.MOSS_BLOCK, "psh_vine_wrap",
                    TetherPath.rod(next.toVector().subtract(previous.toVector()), .085f, .035f))) return false;
            previous = next;
        }
        return true;
    }

    private boolean piece(List<BlockDisplay> pool, int i, Location position, Material material,
                          String tag, Transformation shape) {
        if (closed || !BlockSource.loaded(position)) return false;
        Location at = position.clone();
        at.setYaw(0);
        at.setPitch(0);
        if (i == pool.size()) {
            if (inUse >= LIMIT) return false;
            BlockDisplay display = at.getWorld().spawn(at, BlockDisplay.class, part -> {
                part.setBlock(material.createBlockData());
                part.addScoreboardTag(tag);
                part.setPersistent(false);
                part.setInvulnerable(true);
                part.setGravity(false);
                part.setShadowRadius(0);
                part.setShadowStrength(0);
                part.setTransformation(shape);
                part.setTeleportDuration(1);
                part.setInterpolationDuration(1);
            });
            if (closed || !display.isValid()) {
                display.remove();
                return false;
            }
            pool.add(display);
            inUse++;
        } else {
            BlockDisplay display = pool.get(i);
            if (!display.isValid() || !display.teleport(at) || closed) return false;
            display.setInterpolationDelay(0);
            display.setTransformation(shape);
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
