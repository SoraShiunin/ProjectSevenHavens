package com.projectsevenhavens.util;

import org.bukkit.Location;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Shared display geometry. The curve has no influence on hit tests or player motion. */
public final class TetherPath {
    private final double[] state = {0, 0, 0, 0, 0, 0, 1, 0, 0};
    private final double[] xyz = new double[3];
    private Vector previousBody;

    public void reset() {
        previousBody = null;
        BloodRules.flying_follow(true, false, 0, 0, 0, 0, 0, 0, 0, 0, 0, state);
    }

    /** Keep the same lateral axis while looking straight up or down. */
    public void follow(Vector body, Vector delta) {
        Vector prior = previousBody;
        BloodRules.flying_follow(false, prior != null,
                prior == null ? 0 : body.getX(), prior == null ? 0 : body.getY(), prior == null ? 0 : body.getZ(),
                prior == null ? 0 : prior.getX(), prior == null ? 0 : prior.getY(), prior == null ? 0 : prior.getZ(),
                delta.getX(), delta.getY(), delta.getZ(), state);
        previousBody = body;
    }

    public Location point(Location from, Vector delta, double length, double fraction, long age,
                          double separation, double flex) {
        double phase = fraction * 5 - age * .09;
        BloodRules.moving_point(from.getX(), from.getY(), from.getZ(), delta.getX(), delta.getY(), delta.getZ(),
                length, fraction, separation, flex, Math.sin(Math.PI * fraction), Math.sin(phase), Math.cos(phase), state, xyz);
        Location at = from.clone();
        at.setX(xyz[0]);
        at.setY(xyz[1]);
        at.setZ(xyz[2]);
        return at;
    }

    /** One batch for a complete rope or vine, including its endpoint.
     * Keep Java's exact trig samples for the loaded-chunk boundary. */
    void knots(Location from, Vector delta, double length, int count, double[] layout, double[] points) {
        for (int i = 0; i < count; ++i) {
            points[3*i] = Math.sin(Math.PI * layout[2*i]);
            points[3*i+1] = Math.sin(layout[48+i]);
            points[3*i+2] = Math.cos(layout[48+i]);
        }
        for (int i = 0; i < count; i += 2)
            if (layout[72+i] != 0) layout[140+i/2] = Math.sin(layout[96+i/2]);
        BloodRules.visual_curve(from.getX(), from.getY(), from.getZ(), delta.getX(), delta.getY(), delta.getZ(),
                length, count, layout, state, xyz, points);
    }

    Vector side() { return new Vector(state[6], state[7], state[8]); }

    public static Transformation rod(Vector delta, float width, float overlap) {
        double[] shape = new double[7];
        BloodRules.visual_rod(delta.getX(), delta.getY(), delta.getZ(), width, overlap, shape);
        return rod(shape, 0);
    }

    public static Transformation rod(Location from, Location to, float width, float overlap) {
        double[] shape = new double[7];
        BloodRules.flying_rod(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), width, overlap, shape);
        return rod(shape, 0);
    }

    /** Read one packed rod from a single sample or a complete native path. */
    static Transformation rod(double[] shape, int p) {
        float width = (float)shape[p+5];
        var scale = new Vector3f(width, width, (float)shape[p+6]);
        var effectGate460 = BloodGate.TetherPath_rod_effect1.observe(shape[p] == 0);
        if (effectGate460.probe == 2) effectGate460 = effectGate460.observe(shape[p+1] == 0);
        if (effectGate460.probe == 3) effectGate460 = effectGate460.observe(shape[p+2] == 0);
        if (effectGate460.accept())
            return new Transformation(new Vector3f(), new Quaternionf(), scale, new Quaternionf());
        var direction = new Vector3f((float)shape[p], (float)shape[p+1], (float)shape[p+2]).normalize();
        var rotation = new Quaternionf().rotateTo(0, 0, 1, direction.x, direction.y, direction.z);
        float lateral = (float)shape[p+3];
        return new Transformation(new Vector3f(lateral, lateral, (float)shape[p+4]).rotate(rotation),
                rotation, scale, new Quaternionf());
    }
}
