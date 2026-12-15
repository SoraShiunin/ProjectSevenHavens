package com.projectsevenhavens.interaction;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.ability.CoreAbility;

/** A swept centerline with two strands. Adjacent spans share the very same end offsets. */
public final class BeamRope implements AutoCloseable {
    private static final Display.Brightness LIT = new Display.Brightness(15, 15);
    private static final int LIMIT = 1152;
    private static int used;
    private final CoreAbility owner;
    private final BlockDisplay[] parts;
    private final Display.Brightness brightness;
    private int cursor, size;
    private Vector right, previousOffset, frameRight;
    private double angle;
    private boolean closed;

    public BeamRope(CoreAbility owner, int segments) {
        this(owner, segments, LIT);
    }

    public BeamRope(CoreAbility owner, int segments, Display.Brightness brightness) {
        this.owner = owner;
        this.parts = new BlockDisplay[Math.clamp(segments, 1, 96) * 3];
        this.brightness = brightness;
    }

    public void begin() {
        cursor = 0;
        previousOffset = null;
        right = frameRight;
        angle = -owner.getRunningTicks() * .32;
    }

    /** Supply consecutive, already traced spans in order from the base to the tip. */
    public boolean segment(Location from, Location to, Material core, Material first, Material second, double radius) {
        if (closed || cursor + 3 > parts.length || from.getWorld() != to.getWorld()
                || !Double.isFinite(radius) || radius <= 0) return false;
        Vector axis = to.toVector().subtract(from.toVector());
        double length = axis.length();
        if (!Double.isFinite(length) || length < .0001) return false;
        axis.multiply(1 / length);
        // Transport the last normal around bends, even when aiming through the vertical.
        if (right != null) right = right.clone().subtract(axis.clone().multiply(right.dot(axis)));
        if (right == null || right.lengthSquared() < .0001)
            right = axis.clone().crossProduct(Math.abs(axis.getY()) < .99 ? new Vector(0, 1, 0) : new Vector(0, 0, 1));
        right.normalize();
        if (cursor == 0) frameRight = right.clone();
        Vector up = right.clone().crossProduct(axis);
        Vector tail = previousOffset == null ? offset(up, radius) : previousOffset;
        angle += length * 1.1;
        Vector tip = offset(up, radius);
        previousOffset = tip;
        int i = cursor;
        cursor += 3;
        float strand = (float) (.44 * radius);
        if (!line(i, from, to, core, (float) (.64 * radius))
                || !line(i + 1, from.clone().add(tail), to.clone().add(tip), first, strand)
                || !line(i + 2, from.clone().subtract(tail), to.clone().subtract(tip), second, strand)) {
            for (int j = i; j < i + 3; j++) hide(j);
            return false;
        }
        return true;
    }

    private Vector offset(Vector up, double radius) {
        return right.clone().multiply(Math.cos(angle) * radius * .78)
                .add(up.clone().multiply(Math.sin(angle) * radius * .78));
    }

    private boolean line(int index, Location from, Location to, Material material, float width) {
        if (closed || !CastChecks.permitted(owner, from) || !CastChecks.permitted(owner, to)) return false;
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length < .0001) return false;
        Location center = from.clone().add(delta.clone().multiply(.5));
        if (!CastChecks.permitted(owner, center)) return false;
        BlockDisplay part = parts[index];
        if (part != null && !part.isValid()) {
            hide(index);
            part = null;
        }
        try {
            if (part == null) {
                if (closed || used >= LIMIT) return false;
                part = MovingBlock.spawn(owner, center, material.createBlockData(), width);
                if (part == null) return false;
                if (closed || parts[index] != null || used >= LIMIT) {
                    part.remove();
                    return false;
                }
                parts[index] = part;
                size = Math.max(size, index + 1);
                ++used;
                part.setBrightness(brightness);
                part.addScoreboardTag("psh.beam");
                // All pieces move on this frame. Interpolating each cuboid independently
                // leaves separated elbows and smears the old direction on a quick turn.
                part.setTeleportDuration(0);
                part.setInterpolationDuration(0);
            } else if (part.getWorld() != center.getWorld() || part.getLocation().distanceSquared(center) > .000001) {
                if (!MovingBlock.move(owner, part, center)) return false;
            }
            if (closed || parts[index] != part || !part.isValid() || part.getWorld() != center.getWorld()
                    || part.getLocation().distanceSquared(center) > .001) return false;
            if (part.getBlock().getMaterial() != material) part.setBlock(material.createBlockData());
            delta.multiply(1 / length);
            Quaternionf rotation = new Quaternionf().rotationTo(0, 0, 1,
                    (float) delta.getX(), (float) delta.getY(), (float) delta.getZ());
            MovingBlock.pose(part, width, width, (float) length + .01f, rotation);
            return true;
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
            return false;
        }
    }

    private void hide(int index) {
        BlockDisplay part = parts[index];
        if (part == null) return;
        parts[index] = null;
        --used;
        part.remove();
    }

    /** Drop pieces past a newly shortened tip on this frame, including a zero-length beam. */
    public void end() {
        while (size > cursor) hide(--size);
    }

    public void clear() {
        cursor = 0;
        end();
        frameRight = null;
    }

    @Override public void close() {
        closed = true;
        clear();
    }
}
