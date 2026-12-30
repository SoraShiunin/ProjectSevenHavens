package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;

/** Reusable, noncollectible metalwork. Reserve the complete model or use a particle trail. */
final class MetalModel implements AutoCloseable {
    private static final int LIMIT = BloodTuning.Constant_MetalModel_LIMIT;
    private static int active;
    private final CoreAbility owner;
    private final int count;
    private final SpiritDisplayParts parts;
    private boolean closed;
    private boolean allocated;
    private final double[] unit = new double[3];

    MetalModel(CoreAbility owner, int count) {
        this.owner = owner;
        this.count = count;
        parts = new SpiritDisplayParts(count);
    }

    boolean piece(int index, Location center, Material material, Vector heading,
                  double width, double height, double depth) {
        if (closed) return false;
        var gate811 = BloodGate.MetalModel_piece_gate1.observe(CastChecks.permitted(owner, center));
        if (gate811.probe == 2) gate811 = gate811.observe(owner.isRemoved());
        if (gate811.accept()) {
            parts.clear();
            return false;
        }
        int next = BloodRules.ground_model(active, count, LIMIT, allocated, heading.getX(), heading.getY(),
                heading.getZ(), heading.lengthSquared(), heading.length(), unit);
        if (next < 0) {
            if (next == -2) parts.clear();
            return false;
        }
        active = next;
        allocated = true;
        Location anchor = center.clone();
        anchor.setYaw(0);
        anchor.setPitch(0);
        if (!parts.due(index)) return true;
        Quaternionf axis = new Quaternionf().rotationTo(0, 0, 1, (float) unit[0], (float) unit[1], (float) unit[2]);
        Vector3f scale = new Vector3f((float) width, (float) height, (float) depth);
        if (!parts.pose(index, anchor, material, scale.x, scale.y, scale.z, axis)) return true;
        var display = parts.place(index, anchor, material);
        var gate812 = BloodGate.MetalModel_piece_gate2.observe(display == null);
        if (gate812.probe == 2) gate812 = gate812.observe(closed);
        if (gate812.probe == 3) gate812 = gate812.observe(owner.isRemoved());
        if (gate812.accept()) {
            close();
            return false;
        }
        if (display.getTeleportDuration() == 0) {
            display.setInvulnerable(true);
            display.setGravity(false);
            DisplayMotion.smooth(display);
            display.setShadowRadius(0);
            display.setBrightness(new Display.Brightness(12, 14));
        }
        DisplayMotion.transform(display, new Transformation(axis.transform(new Vector3f(scale).mul(-.5f)),
                axis, scale, new Quaternionf()));
        return true;
    }

    void launched() { parts.launched(); }

    @Override public void close() {
        if (closed) return;
        closed = true;
        if (allocated) active -= count;
        parts.close();
    }
}
