package com.projectsevenhavens.util;

import org.bukkit.Location;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Shared display geometry. The curve has no influence on hit tests or player motion. */
public final class TetherPath {
    private final Vector lag = new Vector(), swing = new Vector();
    private Vector previousBody, side = new Vector(1, 0, 0);

    public void reset() {
        previousBody = null;
        lag.zero();
        swing.zero();
    }

    /** Keep the same lateral axis while looking straight up or down. */
    public void follow(Vector body, Vector delta) {
        if (previousBody != null) {
            Vector step = body.clone().subtract(previousBody);
            if (step.lengthSquared() > 25) {
                lag.zero();
                swing.zero();
            } else {
                swing.multiply(.72).subtract(lag.clone().multiply(.16)).subtract(step.multiply(.55));
                lag.add(swing);
                if (lag.lengthSquared() > 1.21) lag.normalize().multiply(1.1);
            }
        }
        previousBody = body;
        if (delta.lengthSquared() < 1e-8) return;
        Vector axis = delta.clone().normalize();
        side.subtract(axis.clone().multiply(axis.dot(side)));
        if (side.lengthSquared() < .01)
            side = axis.crossProduct(Math.abs(axis.getY()) > .9 ? new Vector(0,0,1) : new Vector(0,1,0));
        side.normalize();
    }

    public Location point(Location from, Vector delta, double length, double fraction, long age,
                          double separation, double flex) {
        double envelope = Math.sin(Math.PI * fraction), phase = fraction * 5 - age * .09;
        return from.clone().add(delta.clone().multiply(fraction))
                .add(side.clone().multiply((Math.sin(phase) * Math.min(.08, length * .025) * flex + separation) * envelope))
                .add(0, (Math.cos(phase) * .03 - Math.min(.8, length * .085)) * envelope * flex, 0)
                .add(lag.clone().multiply(envelope * flex));
    }

    Vector side() { return side.clone(); }

    public static Transformation rod(Vector delta, float width, float overlap) {
        double length = delta.length();
        if (length < 1e-6) return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(.001f), new Quaternionf());
        var direction = new Vector3f((float) delta.getX(), (float) delta.getY(), (float) delta.getZ()).normalize();
        var rotation = new Quaternionf().rotateTo(new Vector3f(0, 0, 1), direction);
        return new Transformation(new Vector3f(-width / 2, -width / 2, -overlap / 2).rotate(rotation),
                rotation, new Vector3f(width, width, (float) length + overlap), new Quaternionf());
    }
}
