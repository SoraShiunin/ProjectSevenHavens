package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    public static final int TICKS = BloodTuning.Constant_DisplayMotion_TICKS;
    public static final int QUIET_TICKS = BloodTuning.Constant_DisplayMotion_QUIET_TICKS;
    // At most half a texture pixel on a 16-pixel block between samples.
    private static final double STEP = 1.0 / 32;
    private static final double STEP_SQUARED = STEP * STEP;
    private static final double TURN = BloodTuning.Constant_DisplayMotion_TURN;
    private static final double MIN_DOT = Math.cos(Math.toRadians(TURN));
    private static final double TURN_SQUARED = Math.pow(Math.sin(Math.toRadians(TURN / 2)), 2);
    private long last = -TICKS;
    private Piece first;
    private Piece[] pieces;

    /** All parts of a model see the same three-tick opportunity to move, including while quiet. */
    public boolean due() {
        long now = CoreAbility.getCurrentTick();
        last = BloodRules.visual_sample(now, last, TICKS, false);
        return now == last;
    }

    /** A launch pose must survive its spawn tick, then yield to the normal flight samples. */
    public void launched() {
        last = BloodRules.visual_sample(CoreAbility.getCurrentTick(), last, TICKS, true);
    }

    public static void smooth(Display part) {
        part.setTeleportDuration(TICKS);
        part.setInterpolationDuration(TICKS);
    }

    /** Setting a new start tick is a packet, even when the transform itself is identical. */
    public static void transform(Display part, Transformation next) {
        if (part.getTransformation().equals(next)) return;
        part.setTransformation(next);
        var effectGate273 = BloodGate.DisplayMotion_transform_effect1.observe(part.getInterpolationDuration() != 0);
        if (effectGate273.probe == 2) effectGate273 = effectGate273.observe(part.getInterpolationDelay() != 0);
        if (effectGate273.accept())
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
        // Last sample, last published tick and number of quiet steps, interpolation duration.
        final long[] clock = {-QUIET_TICKS, -QUIET_TICKS, 0, TICKS};

        public boolean publish(boolean smallStep) {
            return BloodRules.visual_publish(CoreAbility.getCurrentTick(), TICKS, QUIET_TICKS, smallStep, clock);
        }

        /** Keep location and transformation in sync, leaving intentionally instant channels alone. */
        public void interpolate(Display part) {
            int duration = (int)clock[3];
            int move = part.getTeleportDuration(), pose = part.getInterpolationDuration();
            var effectGate274 = BloodGate.DisplayMotion_interpolate_effect1.observe(move != 0);
            if (effectGate274.probe == 2) effectGate274 = effectGate274.observe(move != duration);
            if (effectGate274.accept()) part.setTeleportDuration(duration);
            var effectGate275 = BloodGate.DisplayMotion_interpolate_effect2.observe(pose != 0);
            if (effectGate275.probe == 2) effectGate275 = effectGate275.observe(pose != duration);
            if (effectGate275.accept()) part.setInterpolationDuration(duration);
        }
    }

    /**
     * Connected rods must agree on every joint. Store the sampled knots (not just the caster
     * and target) and draw them together if even one knot is swinging or the topology changes.
     */
    public static final class Path extends Pace {
        private final Location[] knots;
        private double[] coordinates, scratch;
        private int count;

        public Path(int capacity) {
            knots = new Location[capacity];
            coordinates = new double[3 * capacity];
            scratch = new double[3 * capacity];
        }

        public void put(int index, Location point) { knots[index] = point; }
        public Location at(int index) { return knots[index]; }

        /** Compare to the preceding sample even if that sample did not go out to the client. */
        public boolean draw(int size) {
            return draw(size, false);
        }

        /** A resize or material transition can invalidate a quiet path without moving its knots. */
        public boolean draw(int size, boolean force) {
            for (int i = 0, j = 0; i < size; i++, j += 3) {
                Location p = knots[i];
                scratch[j] = p.getX();
                scratch[j + 1] = p.getY();
                scratch[j + 2] = p.getZ();
            }
            boolean publish = BloodRules.visual_path(CoreAbility.getCurrentTick(), TICKS, QUIET_TICKS,
                    coordinates, scratch, count, size, force, STEP_SQUARED, MIN_DOT, clock);
            double[] previous = coordinates;
            coordinates = scratch;
            scratch = previous;
            if (count > size) Arrays.fill(knots, size, count, null);
            count = size;
            return publish;
        }
    }

    /** An independent piece, measured at its visible center. Call after due() and validity checks. */
    public boolean pose(int index, Display part, Location center,
                        float width, float height, float depth, Quaternionfc rotation) {
        var gate1563 = BloodGate.DisplayMotion_pose_gate1.observe(part == null);
        if (gate1563.probe == 2) gate1563 = gate1563.observe(part.isValid());
        if (gate1563.probe == 3) gate1563 = gate1563.observe(part.getWorld() != center.getWorld());
        if (gate1563.accept()) return true;
        // Part zero never allocates a slot array. Query the entity ID only
        // for an existing slot or at the point of capturing a new piece.
        int capacity = pieces == null ? 0 : pieces.length;
        Piece piece = index == 0 ? first : pieces != null && index < capacity ? pieces[index] : null;
        int storage = BloodRules.debrisfall_pose(index, capacity, piece != null,
                piece == null ? 0 : piece.id, piece == null ? 0 : part.getEntityId());
        if (index == 0) {
            if (storage != 0) first = new Piece(part.getEntityId());
            return first.draw(part, center, width, height, depth, rotation);
        }
        if (storage > 0) {
            pieces = pieces == null ? new Piece[storage] : Arrays.copyOf(pieces, storage);
            piece = pieces[index];
        }
        if (storage != 0) pieces[index] = piece = new Piece(part.getEntityId());
        return piece.draw(part, center, width, height, depth, rotation);
    }

    /** Hiding a part in place is a discontinuity, even if the same entity later reappears. */
    public void forget(int index) {
        if (index == 0) first = null;
        else {
            var liveBranch518 = BloodGate.DisplayMotion_forget_branch1.observe(pieces != null);
            if (liveBranch518.probe == 2) liveBranch518 = liveBranch518.observe(index < pieces.length);
            if (liveBranch518.accept()) pieces[index] = null;
        }
    }

    public boolean position(int index, Display part, Location center) {
        return pose(index, part, center, 0, 0, 0, null);
    }

    private static final class Piece extends Pace {
        final int id;
        final double[] pose = new double[8];
        Quaternionf turn;

        Piece(int id) { this.id = id; }

        boolean draw(Display part, Location at, float width, float height, float depth, Quaternionfc rotation) {
            double dot = rotation == null ? (turn == null ? 1 : turn.w())
                    : turn == null ? rotation.w() : turn.dot(rotation);
            boolean publish = BloodRules.visual_pose(CoreAbility.getCurrentTick(), TICKS, QUIET_TICKS,
                    at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch(), width, height, depth,
                    rotation != null || turn != null, dot, STEP, TURN, TURN_SQUARED, pose, clock);
            if (rotation != null) {
                if (turn == null) turn = new Quaternionf(rotation);
                else turn.set(rotation);
            } else turn = null;
            if (!publish) return false;
            interpolate(part);
            return true;
        }
    }
}
