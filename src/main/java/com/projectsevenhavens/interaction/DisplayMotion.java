package com.projectsevenhavens.interaction;

import com.projectsevenhavens.ability.CoreAbility;
import java.util.Arrays;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/**
 * Visual sampling only. Keep collisions, permissions, lifetime and removal on the simulation clock.
 * A cast owns its samples. No entity registry or per-display scheduler survives a cast.
 */
public final class DisplayMotion {
    public static final int TICKS = 3;
    public static final int QUIET_TICKS = 6;
    // At most half a texture pixel on a 16-pixel block between samples.
    private static final double STEP = 1.0 / 32;
    private static final double STEP_SQUARED = STEP * STEP;
    private static final double TURN = 4;
    private static final double MIN_DOT = Math.cos(Math.toRadians(TURN));
    private static final double TURN_SQUARED = Math.pow(Math.sin(Math.toRadians(TURN / 2)), 2);
    private long last = -TICKS;
    private Piece first;
    private Piece[] pieces;

    /** All parts of a model see the same three-tick opportunity to move, including while quiet. */
    public boolean due() {
        long now = CoreAbility.getCurrentTick();
        if (now - last >= TICKS) last = now;
        return now == last;
    }

    /** A launch pose must survive its spawn tick, then yield to the normal flight samples. */
    public void launched() {
        last = CoreAbility.getCurrentTick() - TICKS + 1;
    }

    public static void smooth(Display part) {
        part.setTeleportDuration(TICKS);
        part.setInterpolationDuration(TICKS);
    }

    /** Setting a new start tick is a packet, even when the transform itself is identical. */
    public static void transform(Display part, Transformation next) {
        if (part.getTransformation().equals(next)) return;
        part.setTransformation(next);
        if (part.getInterpolationDuration() != 0 || part.getInterpolationDelay() != 0)
            part.setInterpolationDelay(0);
    }

    /** Some shapes pivot at a joint rather than at the display entity. */
    public static Location center(Location anchor, Transformation shape) {
        var offset = new Vector3f(.5f);
        shape.getRightRotation().transform(offset).mul(shape.getScale());
        shape.getLeftRotation().transform(offset).add(shape.getTranslation());
        return anchor.clone().add(offset.x, offset.y, offset.z);
    }

    /** Require two small steps to settle. The first large step wakes on that sample. */
    private static class Pace {
        private long sampled = -QUIET_TICKS, published = -QUIET_TICKS;
        private int quietSteps;

        public boolean publish(boolean smallStep) {
            long now = CoreAbility.getCurrentTick();
            if (sampled == now) {
                // A later input on the very same tick may have moved or replaced the piece.
                // Never count that as another quiet sample.
                if (!smallStep) { quietSteps = 0; published = now; }
                return published == now;
            }
            quietSteps = smallStep && now - sampled == TICKS ? Math.min(2, quietSteps + 1) : 0;
            sampled = now;
            if (quietSteps == 2 && now - published < QUIET_TICKS) return false;
            published = now;
            return true;
        }

        /** Keep location and transformation in sync, leaving intentionally instant channels alone. */
        public void interpolate(Display part) {
            int duration = quietSteps == 2 ? QUIET_TICKS : TICKS;
            int move = part.getTeleportDuration(), pose = part.getInterpolationDuration();
            if (move != 0 && move != duration) part.setTeleportDuration(duration);
            if (pose != 0 && pose != duration) part.setInterpolationDuration(duration);
        }
    }

    /**
     * Connected rods must agree on every joint. Store the sampled knots (not just the caster
     * and target) and draw them together if even one knot is swinging or the topology changes.
     */
    public static final class Path extends Pace {
        private final Location[] knots;
        private final double[] coordinates;
        private int count;

        public Path(int capacity) {
            knots = new Location[capacity];
            coordinates = new double[3 * capacity];
        }

        public void put(int index, Location point) { knots[index] = point; }
        public Location at(int index) { return knots[index]; }

        /** Compare to the preceding sample even if that sample did not go out to the client. */
        public boolean draw(int size) {
            return draw(size, false);
        }

        /** A resize or material transition can invalidate a quiet path without moving its knots. */
        public boolean draw(int size, boolean force) {
            boolean settled = !force && count == size;
            double px = 0, py = 0, pz = 0;
            for (int i = 0, j = 0; i < size; i++, j += 3) {
                Location p = knots[i];
                double dx = p.getX() - coordinates[j], dy = p.getY() - coordinates[j + 1], dz = p.getZ() - coordinates[j + 2];
                settled &= dx * dx + dy * dy + dz * dz <= STEP_SQUARED;
                // Two nearby knots can swivel a short segment sharply without translating far.
                if (settled && i > 0) {
                    double ax = coordinates[j] - px, ay = coordinates[j + 1] - py, az = coordinates[j + 2] - pz;
                    double bx = p.getX() - coordinates[j - 3], by = p.getY() - coordinates[j - 2], bz = p.getZ() - coordinates[j - 1];
                    double before = ax * ax + ay * ay + az * az, after = bx * bx + by * by + bz * bz;
                    settled = before == 0 || after == 0 ? before == after
                            : ax * bx + ay * by + az * bz >= MIN_DOT * Math.sqrt(before * after);
                }
                px = coordinates[j]; py = coordinates[j + 1]; pz = coordinates[j + 2];
                coordinates[j] = p.getX();
                coordinates[j + 1] = p.getY();
                coordinates[j + 2] = p.getZ();
            }
            if (count > size) Arrays.fill(knots, size, count, null);
            count = size;
            return publish(settled);
        }
    }

    /** An independent piece, measured at its visible center. Call after due() and validity checks. */
    public boolean pose(int index, Display part, Location center,
                        float width, float height, float depth, Quaternionfc rotation) {
        if (part == null || !part.isValid() || part.getWorld() != center.getWorld()) return true;
        // Single-piece casts and independently retired fragments need no index array.
        if (index == 0) {
            if (first == null || first.id != part.getEntityId()) first = new Piece(part.getEntityId());
            return first.draw(part, center, width, height, depth, rotation);
        }
        if (pieces == null) pieces = new Piece[Math.max(4, index + 1)];
        else if (index >= pieces.length) pieces = Arrays.copyOf(pieces, Math.max(pieces.length * 2, index + 1));
        Piece piece = pieces[index];
        if (piece == null || piece.id != part.getEntityId()) pieces[index] = piece = new Piece(part.getEntityId());
        return piece.draw(part, center, width, height, depth, rotation);
    }

    /** Hiding a part in place is a discontinuity, even if the same entity later reappears. */
    public void forget(int index) {
        if (index == 0) first = null;
        else if (pieces != null && index < pieces.length) pieces[index] = null;
    }

    public boolean position(int index, Display part, Location center) {
        return pose(index, part, center, 0, 0, 0, null);
    }

    private static final class Piece extends Pace {
        final int id;
        double x, y, z;
        float w, h, d, yaw, pitch;
        Quaternionf turn;

        Piece(int id) { this.id = id; }

        boolean draw(Display part, Location at, float width, float height, float depth, Quaternionfc rotation) {
            double dx = at.getX() - x, dy = at.getY() - y, dz = at.getZ() - z;
            double distance = dx * dx + dy * dy + dz * dz;
            boolean small = distance <= STEP_SQUARED && Math.abs(yaw - at.getYaw()) <= TURN
                    && Math.abs(pitch - at.getPitch()) <= TURN;
            if (small && (rotation != null || turn != null || width != w || height != h || depth != d)) {
                // A fixed anchor can still hide a large rotation or a growing block.
                // Bound travel of a corner, counting q and -q as the same orientation.
                double dw = width - w, dh = height - h, dd = depth - d;
                double dot = rotation == null ? (turn == null ? 1 : turn.w())
                        : turn == null ? rotation.w() : turn.dot(rotation);
                double sineSquared = Math.max(0, 1 - dot * dot);
                double diagonalSquared = w * w + h * h + d * d;
                small = sineSquared <= TURN_SQUARED && Math.sqrt(distance)
                        + .5 * Math.sqrt(dw * dw + dh * dh + dd * dd)
                        + Math.sqrt(diagonalSquared * sineSquared) <= STEP;
            }
            x = at.getX(); y = at.getY(); z = at.getZ();
            w = width; h = height; d = depth;
            yaw = at.getYaw(); pitch = at.getPitch();
            if (rotation != null) {
                if (turn == null) turn = new Quaternionf(rotation);
                else turn.set(rotation);
            } else turn = null;
            if (!publish(small)) return false;
            interpolate(part);
            return true;
        }
    }
}
