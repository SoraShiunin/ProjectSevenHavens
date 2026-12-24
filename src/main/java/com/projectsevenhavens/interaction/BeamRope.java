package com.projectsevenhavens.interaction;

import java.util.function.IntFunction;
import java.util.function.IntToDoubleFunction;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.ability.CoreAbility;

/** A swept centerline with two strands. Adjacent spans share the very same end offsets. */
public final class BeamRope implements AutoCloseable {
    private final DisplayMotion motion = new DisplayMotion();
    private static final Display.Brightness LIT = new Display.Brightness(15, 15);
    private static final int LIMIT = 1152;
    private static int used;
    private final CoreAbility owner;
    private final BlockDisplay[] parts;
    private final Display.Brightness brightness;
    private final Location position = new Location(null, 0, 0, 0);
    private int cursor, size;
    private final DisplayMotion.Path centerline, left, rightStrand;
    private final double[] radii;
    private boolean draw, drawCore, drawLeft, drawRight, planned;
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
        radii = new double[parts.length / 3];
        centerline = new DisplayMotion.Path(radii.length + 1);
        left = new DisplayMotion.Path(radii.length + 1);
        rightStrand = new DisplayMotion.Path(radii.length + 1);
    }

    public void begin() {
        begin(parts.length / 3);
    }

    /** Clip a shortened beam immediately. New spans join their neighbors on the next sample. */
    public void begin(int spans) {
        planned = false;
        drawCore = drawLeft = drawRight = draw = motion.due() || size == 0 || spans * 3 < size;
        cursor = 0;
        previousOffset = null;
        right = frameRight == null ? null : frameRight.clone();
        angle = -owner.getRunningTicks() * .32;
    }

    /** Centerline-only overload for callers that supply their own widths during the draw. */
    public void begin(int spans, IntFunction<Location> joint) {
        begin(spans);
        if (!draw || spans == 0 || spans > parts.length / 3) return;
        for (int i = 0; i <= spans; i++) centerline.put(i, joint.apply(i));
        drawCore = centerline.draw(spans + 1) || spans * 3 != size;
    }

    /** Project both moving braids before publishing any segment. A moving knot wakes the entire
     * strand, even when the beam origin, endpoint and every joint of the centerline are still. */
    public void begin(int spans, IntFunction<Location> joint, IntToDoubleFunction radiusAt) {
        begin(spans);
        if (!draw || spans <= 0 || spans > radii.length) return;
        planned = true;
        boolean resized = spans * 3 != size;
        Location from = joint.apply(0);
        centerline.put(0, from);
        for (int i = 0; i < spans; i++) {
            Location to = joint.apply(i + 1);
            double radius = radiusAt.applyAsDouble(i);
            resized |= radii[i] != radius;
            radii[i] = radius;
            Vector tip = project(from, to, radius, i == 0);
            if (tip == null) {
                // A zero-length contact does not form a drawable rope.
                planned = false;
                begin(spans);
                return;
            }
            if (i == 0) {
                left.put(0, from.clone().add(previousOffset));
                rightStrand.put(0, from.clone().subtract(previousOffset));
            }
            centerline.put(i + 1, to);
            left.put(i + 1, to.clone().add(tip));
            rightStrand.put(i + 1, to.clone().subtract(tip));
            from = to;
        }
        drawCore = centerline.draw(spans + 1, resized);
        drawLeft = left.draw(spans + 1, resized);
        drawRight = rightStrand.draw(spans + 1, resized);
    }

    private Vector project(Location from, Location to, double radius, boolean first) {
        Vector axis = difference(to, from);
        double length = axis.length();
        if (!Double.isFinite(length) || length < .0001) return null;
        axis.multiply(1 / length);
        // Transport the last normal around bends, even when aiming through the vertical.
        if (right != null) {
            double dot = right.dot(axis);
            right.setX(right.getX() - axis.getX() * dot);
            right.setY(right.getY() - axis.getY() * dot);
            right.setZ(right.getZ() - axis.getZ() * dot);
        }
        if (right == null || right.lengthSquared() < .0001)
            right = axis.clone().crossProduct(Math.abs(axis.getY()) < .99 ? new Vector(0, 1, 0) : new Vector(0, 0, 1));
        right.normalize();
        if (first) frameRight = right.clone();
        Vector up = right.clone().crossProduct(axis);
        // Pull both outside strands into the cast at the root, even for wide beams.
        if (first) previousOffset = offset(up, Math.min(radius, owner.getPlayer().getWidth() * .28));
        angle += length * 1.1;
        return offset(up, radius);
    }

    /** Supply consecutive, already traced spans in order from the base to the tip. */
    public boolean segment(Location from, Location to, Material core, Material first, Material second, double radius) {
        if (closed || cursor + 3 > parts.length || from.getWorld() != to.getWorld()
                || !Double.isFinite(radius) || radius <= 0) return false;
        int i = cursor;
        int n = i / 3;
        Location a, b, c, d;
        if (planned) {
            a = left.at(n);
            b = left.at(n + 1);
            c = rightStrand.at(n);
            d = rightStrand.at(n + 1);
        } else {
            // Between samples, still check the live path against region and cast permissions.
            Vector tip = project(from, to, radius, i == 0);
            if (tip == null) return false;
            a = from.clone().add(previousOffset);
            b = to.clone().add(tip);
            c = from.clone().subtract(previousOffset);
            d = to.clone().subtract(tip);
            previousOffset = tip;
        }
        cursor += 3;
        float strand = (float) (.44 * radius);
        if (!line(i, from, to, core, (float) (.64 * radius))
                || !line(i + 1, a, b, first, strand)
                || !line(i + 2, c, d, second, strand)) {
            for (int j = i; j < i + 3; j++) hide(j);
            return false;
        }
        return true;
    }

    private Vector offset(Vector up, double radius) {
        double x = Math.cos(angle) * radius * .78, y = Math.sin(angle) * radius * .78;
        return new Vector(right.getX() * x + up.getX() * y, right.getY() * x + up.getY() * y,
                right.getZ() * x + up.getZ() * y);
    }

    private static Vector difference(Location to, Location from) {
        return new Vector(to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ());
    }

    private boolean line(int index, Location from, Location to, Material material, float width) {
        return line(index, from, to, material, width, width, null);
    }

    /** A flat ribbon or tooth on an unbraided rope. The supplied frame follows the span along local Z. */
    public boolean ribbon(Location from, Location to, Material material, float width, float height, Quaternionf frame) {
        if (closed || cursor >= parts.length || from.getWorld() != to.getWorld()) return false;
        int index = cursor++;
        if (line(index, from, to, material, width, height, frame)) return true;
        hide(index);
        return false;
    }

    private boolean line(int index, Location from, Location to, Material material, float width, float height, Quaternionf frame) {
        if (closed || !CastChecks.permitted(owner, from) || !CastChecks.permitted(owner, to)) return false;
        Vector delta = difference(to, from);
        double length = delta.length();
        if (length < .0001) return false;
        Location center = from.clone().add(delta.getX() * .5, delta.getY() * .5, delta.getZ() * .5);
        if (!CastChecks.permitted(owner, center)) return false;
        BlockDisplay part = parts[index];
        if (part != null && !part.isValid()) {
            hide(index);
            part = null;
        }
        if (!draw) return (part == null || part.getWorld() == center.getWorld()) && CastChecks.active(owner);
        try {
            boolean fresh = part == null;
            int lane = index % 3;
            boolean publish = lane == 0 ? drawCore : lane == 1 ? drawLeft : drawRight;
            if (!fresh && !publish && part.getBlock().getMaterial() == material)
                return part.getWorld() == center.getWorld() && CastChecks.active(owner);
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
            }
            delta.multiply(1 / length);
            Quaternionf rotation = frame != null ? frame : new Quaternionf().rotationTo(0, 0, 1,
                    (float) delta.getX(), (float) delta.getY(), (float) delta.getZ());
            float span = (float) length + .01f;
            if (part.getWorld() != center.getWorld()) return false;
            if (frame != null) {
                if (!motion.pose(index, part, center, width, height, span, rotation)
                        && part.getBlock().getMaterial() == material) return true;
            } else if (lane == 0) centerline.interpolate(part);
            else if (planned) (lane == 1 ? left : rightStrand).interpolate(part);
            var transform = part.getTransformation();
            var corner = rotation.transform(new Vector3f(-width / 2, -height / 2, -span / 2));
            part.getLocation(position);
            Location anchor = center;
            if (!fresh && synchronizedMotion(part)) anchor = anchor(center, corner, transform.getTranslation());
            if (anchor != position && !fresh && position.distanceSquared(anchor) > .000001
                    && !MovingBlock.move(owner, part, anchor)) return false;
            if (closed || parts[index] != part || !part.isValid() || part.getWorld() != center.getWorld()
                    || !CastChecks.active(owner) || (anchor != position
                    && part.getLocation(position).distanceSquared(anchor) > .001)) return false;
            if (part.getBlock().getMaterial() != material) part.setBlock(material.createBlockData());
            MovingBlock.pose(part, width, height, span, rotation, transform, corner);
            return true;
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
            return false;
        }
    }

    // Reuse anchors only while movement and shape have matching interpolation clocks.
    private boolean synchronizedMotion(BlockDisplay part) {
        return position.getYaw() == 0 && position.getPitch() == 0
                && (part.getTeleportDuration() == DisplayMotion.TICKS || part.getTeleportDuration() == DisplayMotion.QUIET_TICKS)
                && part.getInterpolationDuration() == part.getTeleportDuration()
                && part.getBillboard() == Display.Billboard.FIXED && !part.isInsideVehicle() && part.isEmpty();
    }

    // The visible corner is always anchor + translation. Keep one of those two
    // fields unchanged when possible, so a turn need not send both updates.
    private Location anchor(Location center, Vector3f corner, Vector3f previous) {
        if (near(position, center)) {
            corner.set((float) (corner.x + (center.getX() - position.getX())),
                    (float) (corner.y + (center.getY() - position.getY())),
                    (float) (corner.z + (center.getZ() - position.getZ())));
            return position;
        }
        // A larger move already needs a position packet. Retain the old translation
        // only if the resulting move is large enough for the tracker to send it.
        Location next = center.clone().add((double) corner.x - previous.x,
                (double) corner.y - previous.y, (double) corner.z - previous.z);
        if (near(next, center) && position.distanceSquared(next) > .000016) {
            corner.set(previous);
            return next;
        }
        return center;
    }

    // Bound the offset and keep the tracker in the same block as the rendered
    // center, including when a beam crosses protected cells or chunk boundaries.
    private static boolean near(Location anchor, Location center) {
        return anchor.distanceSquared(center) <= .25
                && anchor.getBlockX() == center.getBlockX() && anchor.getBlockY() == center.getBlockY()
                && anchor.getBlockZ() == center.getBlockZ();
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
