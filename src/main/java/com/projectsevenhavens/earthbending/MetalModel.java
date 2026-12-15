package com.projectsevenhavens.earthbending;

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
    private static final int LIMIT = 512;
    private static int active;
    private final CoreAbility owner;
    private final int count;
    private final SpiritDisplayParts parts;
    private boolean closed;
    private boolean allocated;

    MetalModel(CoreAbility owner, int count) {
        this.owner = owner;
        this.count = count;
        parts = new SpiritDisplayParts(count);
    }

    boolean piece(int index, Location center, Material material, Vector heading,
                  double width, double height, double depth) {
        if (closed) return false;
        if (!CastChecks.permitted(owner, center) || owner.isRemoved() || heading.lengthSquared() < 1e-8) {
            parts.clear();
            return false;
        }
        if (!allocated) {
            if (active + count > LIMIT) return false;
            active += count;
            allocated = true;
        }
        Location anchor = center.clone();
        anchor.setYaw(0);
        anchor.setPitch(0);
        if (!parts.due(index)) return true;
        Vector unit = heading.clone().normalize();
        Quaternionf axis = new Quaternionf().rotationTo(0, 0, 1, (float) unit.getX(), (float) unit.getY(), (float) unit.getZ());
        Vector3f scale = new Vector3f((float) width, (float) height, (float) depth);
        if (!parts.pose(index, anchor, material, scale.x, scale.y, scale.z, axis)) return true;
        var display = parts.place(index, anchor, material);
        if (display == null || closed || owner.isRemoved()) {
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
