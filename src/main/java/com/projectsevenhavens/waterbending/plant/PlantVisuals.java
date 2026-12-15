package com.projectsevenhavens.waterbending.plant;

import com.projectsevenhavens.interaction.DisplayMotion;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.util.TetherPath;

/** Reuse the same lit stem and leaf pieces as each new node opens. */
final class PlantVisuals implements AutoCloseable {
    private static final int LIMIT = 1024;
    private static int reserved;
    private static final Display.Brightness LIGHT = new Display.Brightness(11, 15);
    private final PlantAbility cast;
    private final int size;
    private final SpiritDisplayParts pieces;
    private int used, previous;
    private boolean admitted, closed;

    PlantVisuals(PlantAbility cast, int size) {
        this.cast = cast;
        this.size = size;
        pieces = new SpiritDisplayParts(size);
    }

    void stem(Location from, Location to, float width) {
        draw(from, Material.MOSS_BLOCK, TetherPath.rod(from, to, width, .03f));
    }

    boolean leaf(Location node, Vector direction, double length, double width, double roll, Material material) {
        if (direction.lengthSquared() < .000001 || length <= .001) return false;
        Vector axis = direction.clone().normalize();
        var turn = new Quaternionf().rotationTo(0, 0, 1, (float) axis.getX(), (float) axis.getY(), (float) axis.getZ())
                .rotateZ((float) roll).rotateY((float) Math.PI / 4);
        float side = (float) (length / Math.sqrt(2));
        var scale = new Vector3f(side, (float) width, side);
        var offset = new Vector3f(-side, (float) -width / 2, 0).rotate(turn);
        return draw(node, material, new Transformation(offset, turn, scale, new Quaternionf()));
    }

    boolean bud(Location center, Material material, float size) {
        return draw(center, material, new Transformation(new Vector3f(-size / 2), new Quaternionf(),
                new Vector3f(size), new Quaternionf()));
    }

    private boolean draw(Location anchor, Material material, Transformation shape) {
        if (closed || used >= size || !CastChecks.permitted(cast, anchor) || closed) return false;
        if (!admitted) {
            if (reserved + size > LIMIT) return false;
            admitted = true;
            reserved += size;
        }
        Location at = anchor.clone();
        at.setYaw(0);
        at.setPitch(0);
        int index = used++;
        if (!pieces.due(index)) return true;
        var size = shape.getScale();
        if (!pieces.pose(index, DisplayMotion.center(at, shape), material,
                size.x, size.y, size.z, shape.getLeftRotation())) return true;
        var display = pieces.place(index, at, material);
        if (display == null || closed) return false;
        if (display.getBlock().getMaterial() != material) display.setBlock(material.createBlockData());
        if (display.getTeleportDuration() == 0) {
            display.addScoreboardTag("psh_plant_growth");
            display.setInvulnerable(true);
            display.setGravity(false);
            DisplayMotion.smooth(display);
            display.setShadowRadius(0);
            display.setBrightness(LIGHT);
        }
        DisplayMotion.transform(display, shape);
        return true;
    }

    void endFrame() {
        for (int i = used; i < previous; i++) pieces.hide(i);
        previous = used;
        used = 0;
        if (previous == 0) release();
    }

    private void release() {
        if (admitted) reserved -= size;
        admitted = false;
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        release();
        pieces.close();
    }
}
