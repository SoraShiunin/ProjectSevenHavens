package com.projectsevenhavens.waterbending.plant;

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

import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.util.TetherPath;

/** Reuse the same lit stem and leaf pieces as each new node opens. */
final class PlantVisuals implements AutoCloseable {
    private static final int LIMIT = BloodTuning.Constant_PlantVisuals_LIMIT;
    private static int reserved;
    private static final Display.Brightness LIGHT = new Display.Brightness(11, 15);
    private final PlantAbility cast;
    private final int size;
    private final SpiritDisplayParts pieces;
    private final double[] leafShape = new double[6];
    private final int[] allocation = new int[2];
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
        if (!BloodRules.pulse_leaf(direction.getX(), direction.getY(), direction.getZ(), length, width, leafShape))
            return false;
        var turn = new Quaternionf().rotationTo(0, 0, 1, (float) leafShape[0], (float) leafShape[1], (float) leafShape[2])
                .rotateZ((float) roll).rotateY((float) Math.PI / 4);
        float side = (float) leafShape[3];
        var scale = new Vector3f(side, (float) leafShape[4], side);
        var offset = new Vector3f(-side, (float) leafShape[5], 0).rotate(turn);
        return draw(node, material, new Transformation(offset, turn, scale, new Quaternionf()));
    }

    boolean bud(Location center, Material material, float size) {
        return draw(center, material, new Transformation(new Vector3f(-size / 2), new Quaternionf(),
                new Vector3f(size), new Quaternionf()));
    }

    private boolean draw(Location anchor, Material material, Transformation shape) {
        var gate3006 = BloodGate.PlantVisuals_draw_gate1.observe(closed);
        if (gate3006.probe == 2) gate3006 = gate3006.observe(used >= size);
        if (gate3006.probe == 3) gate3006 = gate3006.observe(CastChecks.permitted(cast, anchor));
        if (gate3006.accept()) return false;
        int index = BloodRules.growvine_draw(closed, admitted, used, size, reserved, LIMIT, allocation);
        if (index < 0) return false;
        admitted = true;
        reserved = allocation[0];
        Location at = anchor.clone();
        at.setYaw(0);
        at.setPitch(0);
        used = allocation[1];
        if (!pieces.due(index)) return true;
        var size = shape.getScale();
        if (!pieces.pose(index, DisplayMotion.center(at, shape), material,
                size.x, size.y, size.z, shape.getLeftRotation())) return true;
        var display = pieces.place(index, at, material);
        var liveBranch781 = BloodGate.PlantVisuals_draw_branch1.observe(display == null);
        if (liveBranch781.probe == 2) liveBranch781 = liveBranch781.observe(closed);
        if (liveBranch781.accept()) return false;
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
