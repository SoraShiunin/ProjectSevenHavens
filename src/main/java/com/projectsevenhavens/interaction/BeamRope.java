package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private static final int LIMIT = BloodTuning.Constant_BeamRope_LIMIT;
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
    private final double[] basis = new double[13];
    private final double[] section = new double[5];
    private int frameFlags;
    private double[] widthScratch;
    private boolean closed;

    public BeamRope(CoreAbility owner, int segments) {
        this(owner, segments, LIT);
    }

    public BeamRope(CoreAbility owner, int segments, Display.Brightness brightness) {
        this.owner = owner;
        this.parts = new BlockDisplay[Math.clamp(segments, BloodTuning.Rule_BeamRope_Bounds_segments_Min, BloodTuning.Rule_BeamRope_Bounds_segments_Max) * 3];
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
        frameFlags = BloodRules.debrisfall_begin(spans, radii.length, size, motion.due(), owner.getRunningTicks(), basis);
        drawCore = drawLeft = drawRight = draw = (frameFlags & 1) != 0;
        cursor = 0;
        previousOffset = null;
        right = frameRight == null ? null : frameRight.clone();
        angle = basis[12];
    }

    /** Centerline-only overload for callers that supply their own widths during the draw. */
    public void begin(int spans, IntFunction<Location> joint) {
        begin(spans);
        if ((frameFlags & 2) == 0) return;
        for (int i = 0; i <= spans; i++) centerline.put(i, joint.apply(i));
        boolean published = centerline.draw(spans + 1);
        drawCore = BloodRules.debrisfall_center(spans, size, published);
    }

    /** Project both moving braids before publishing any segment. A moving knot wakes the entire
     * strand, even when the beam origin, endpoint and every joint of the centerline are still. */
    public void begin(int spans, IntFunction<Location> joint, IntToDoubleFunction radiusAt) {
        begin(spans);
        if ((frameFlags & 8) == 0) return;
        planned = true;
        int flags = frameFlags;
        // A joint provider may re-enter this rope. Keep comparisons local to this frame.
        double[] widths = widthScratch;
        widthScratch = null;
        var liveBranch516 = BloodGate.BeamRope_begin_branch1.observe(widths == null);
        if (liveBranch516.probe == 2) liveBranch516 = liveBranch516.observe(widths.length < spans * 2);
        if (liveBranch516.accept()) widths = new double[spans * 2];
        Location from = joint.apply(0);
        centerline.put(0, from);
        for (int i = 0; i < spans; i++) {
            Location to = joint.apply(i + 1);
            double radius = radiusAt.applyAsDouble(i);
            widths[2*i] = radii[i];
            widths[2*i+1] = radius;
            radii[i] = radius;
            Vector tip = project(from, to, radius, i == 0);
            if (tip == null) {
                // A zero-length contact does not form a drawable rope.
                widthScratch = widths;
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
        boolean resized = BloodRules.debrisfall_braid(spans, flags, widths);
        widthScratch = widths;
        drawCore = centerline.draw(spans + 1, resized);
        drawLeft = left.draw(spans + 1, resized);
        drawRight = rightStrand.draw(spans + 1, resized);
    }

    private Vector project(Location from, Location to, double radius, boolean first) {
        Vector axis = difference(to, from);
        double length = axis.length();
        if (!Double.isFinite(length)) return null;
        if (right != null) {
            basis[0] = right.getX();
            basis[1] = right.getY();
            basis[2] = right.getZ();
        }
        double end = angle + length * 1.1;
        if (!BloodRules.react_braid(axis.getX(), axis.getY(), axis.getZ(), length, right != null,
                first, first && length >= .0001 ? owner.getPlayer().getWidth() : 0, radius,
                first ? Math.cos(angle) : 0, first ? Math.sin(angle) : 0, Math.cos(end), Math.sin(end), basis)) return null;
        if (right == null) right = new Vector();
        right.setX(basis[0]).setY(basis[1]).setZ(basis[2]);
        if (first) {
            frameRight = right.clone();
            previousOffset = new Vector(basis[6], basis[7], basis[8]);
        }
        angle = end;
        return new Vector(basis[9], basis[10], basis[11]);
    }

    /** Supply consecutive, already traced spans in order from the base to the tip. */
    public boolean segment(Location from, Location to, Material core, Material first, Material second, double radius) {
        var gate1543 = BloodGate.BeamRope_segment_gate1.observe(closed);
        if (gate1543.probe == 2) gate1543 = gate1543.observe(cursor + 3 > parts.length);
        if (gate1543.probe == 3) gate1543 = gate1543.observe(from.getWorld() != to.getWorld());
        if (gate1543.accept()) return false;
        int i = cursor;
        int n = BloodRules.visual_segment(i, parts.length, radius, section);
        if (n < 0) return false;
        float centerWidth = (float)section[0], strand = (float)section[1];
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
        var gate1544 = BloodGate.BeamRope_segment_gate2.observe(line(i, from, to, core, centerWidth));
        if (gate1544.probe == 2) gate1544 = gate1544.observe(line(i + 1, a, b, first, strand));
        if (gate1544.probe == 3) gate1544 = gate1544.observe(line(i + 2, c, d, second, strand));
        if (gate1544.accept()) {
            for (int j = i; j < i + 3; j++) hide(j);
            return false;
        }
        return true;
    }

    private static Vector difference(Location to, Location from) {
        return new Vector(to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ());
    }

    private boolean line(int index, Location from, Location to, Material material, float width) {
        return line(index, from, to, material, width, width, null);
    }

    /** A flat ribbon or tooth on an unbraided rope. The supplied frame follows the span along local Z. */
    public boolean ribbon(Location from, Location to, Material material, float width, float height, Quaternionf frame) {
        var gate1545 = BloodGate.BeamRope_ribbon_gate1.observe(closed);
        if (gate1545.probe == 2) gate1545 = gate1545.observe(cursor >= parts.length);
        if (gate1545.probe == 3) gate1545 = gate1545.observe(from.getWorld() != to.getWorld());
        if (gate1545.accept()) return false;
        int index = cursor++;
        if (line(index, from, to, material, width, height, frame)) return true;
        hide(index);
        return false;
    }

    private boolean line(int index, Location from, Location to, Material material, float width, float height, Quaternionf frame) {
        var gate1546 = BloodGate.BeamRope_line_gate1.observe(closed);
        if (gate1546.probe == 2) gate1546 = gate1546.observe(CastChecks.permitted(owner, from));
        if (gate1546.probe == 3) gate1546 = gate1546.observe(CastChecks.permitted(owner, to));
        if (gate1546.accept()) return false;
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
        boolean fresh = part == null;
        int action = BloodRules.visual_lane(index, draw, drawCore, drawLeft, drawRight, fresh, closed,
                used, LIMIT, delta.getX(), delta.getY(), delta.getZ(), length, section);
        if (action < 0) return false;
        if (action == 0) return (fresh || part.getWorld() == center.getWorld()) && CastChecks.active(owner);
        try {
            var effectGate268 = BloodGate.BeamRope_line_effect1.observe(action == 1);
            if (effectGate268.probe == 2) effectGate268 = effectGate268.observe(part.getBlock().getMaterial() == material);
            if (effectGate268.accept())
                return part.getWorld() == center.getWorld() && CastChecks.active(owner);
            // Snapshot before spawning. Bukkit may call the owner synchronously.
            float x = (float)section[0], y = (float)section[1], z = (float)section[2], span = (float)section[3];
            int lane = (int)section[4];
            if (fresh) {
                part = MovingBlock.spawn(owner, center, material.createBlockData(), width);
                if (part == null) return false;
                var gate1547 = BloodGate.BeamRope_line_gate2.observe(closed);
                if (gate1547.probe == 2) gate1547 = gate1547.observe(parts[index] != null);
                if (gate1547.probe == 3) gate1547 = gate1547.observe(used >= LIMIT);
                if (gate1547.accept()) {
                    part.remove();
                    return false;
                }
                parts[index] = part;
                size = Math.max(size, index + 1);
                ++used;
                part.setBrightness(brightness);
                part.addScoreboardTag("psh.beam");
            }
            Quaternionf rotation = frame != null ? frame : new Quaternionf().rotationTo(0, 0, 1, x, y, z);
            if (part.getWorld() != center.getWorld()) return false;
            if (frame != null) {
                var gate1548 = BloodGate.BeamRope_line_gate3.observe(motion.pose(index, part, center, width, height, span, rotation));
                if (gate1548.probe == 2) gate1548 = gate1548.observe(part.getBlock().getMaterial() == material);
                if (gate1548.accept()) return true;
            } else if (lane == 0) centerline.interpolate(part);
            else if (planned) (lane == 1 ? left : rightStrand).interpolate(part);
            var transform = part.getTransformation();
            var corner = rotation.transform(new Vector3f(-width / 2, -height / 2, -span / 2));
            part.getLocation(position);
            Location anchor = center;
            var effectGate269 = BloodGate.BeamRope_line_effect2.observe(fresh);
            if (effectGate269.probe == 2) effectGate269 = effectGate269.observe(synchronizedMotion(part));
            if (effectGate269.accept()) anchor = anchor(center, corner, transform.getTranslation());
            var gate1549 = BloodGate.BeamRope_line_gate4.observe(anchor != position);
            if (gate1549.probe == 2) gate1549 = gate1549.observe(fresh);
            if (gate1549.probe == 3) gate1549 = gate1549.observe(position.distanceSquared(anchor) > .000001);
            if (gate1549.probe == 4) gate1549 = gate1549.observe(MovingBlock.move(owner, part, anchor));
            if (gate1549.accept()) return false;
            var gate1550 = BloodGate.BeamRope_line_gate5.observe(closed);
            if (gate1550.probe == 2) gate1550 = gate1550.observe(parts[index] != part);
            if (gate1550.probe == 3) gate1550 = gate1550.observe(part.isValid());
            if (gate1550.probe == 4) gate1550 = gate1550.observe(part.getWorld() != center.getWorld());
            if (gate1550.probe == 5) gate1550 = gate1550.observe(CastChecks.active(owner));
            if (gate1550.probe == 6) gate1550 = gate1550.observe(anchor != position);
            if (gate1550.probe == 7) gate1550 = gate1550.observe(part.getLocation(position).distanceSquared(anchor) > .001);
            if (gate1550.accept()) return false;
            if (part.getBlock().getMaterial() != material) part.setBlock(material.createBlockData());
            MovingBlock.pose(part, width, height, span, rotation, transform, corner);
            return true;
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
            return false;
        }
    }

    // Reuse anchors only while movement and shape have matching interpolation clocks.
    private boolean synchronizedMotion(BlockDisplay part) {
        var policy = BloodGate.BeamRope_synchronizedMotion;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> position.getYaw() == 0;
                case 2 -> position.getPitch() == 0;
                case 3 -> part.getTeleportDuration() == DisplayMotion.TICKS;
                case 4 -> part.getTeleportDuration() == DisplayMotion.QUIET_TICKS;
                case 5 -> part.getInterpolationDuration() == part.getTeleportDuration();
                case 6 -> part.getBillboard() == Display.Billboard.FIXED;
                case 7 -> part.isInsideVehicle();
                case 8 -> part.isEmpty();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    // The visible corner is always anchor + translation. Keep one of those two
    // fields unchanged when possible, so a turn need not send both updates.
    private Location anchor(Location center, Vector3f corner, Vector3f previous) {
        int reuse = BloodRules.react_anchor(position.getX(), position.getY(), position.getZ(),
                center.getX(), center.getY(), center.getZ(), corner.x, corner.y, corner.z,
                previous.x, previous.y, previous.z, basis);
        if (reuse == 1) {
            corner.set((float) basis[0], (float) basis[1], (float) basis[2]);
            return position;
        }
        if (reuse == 2) {
            corner.set(previous);
            return center.clone().add(basis[0], basis[1], basis[2]);
        }
        return center;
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
