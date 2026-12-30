package com.projectsevenhavens.util;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A small, reusable model attached to an already validated projectile position.
 * The owning ability moves and retires it. No hit detection or scheduled work lives here.
 */
public final class ProjectileVisual implements AutoCloseable {
    public enum Shape { ICE, LIGHT, DARK }

    // Reserve complete models on the server thread. Excess shots keep their particle trails.
    private static final Material[] MATERIALS = { Material.PACKED_ICE, Material.BLUE_ICE,
            SpiritPalette.LIGHT.core, SpiritPalette.LIGHT.body, SpiritPalette.LIGHT.accent,
            SpiritPalette.DARK.core, SpiritPalette.DARK.accent };
    private static int activeParts;
    private final Shape shape;
    private final int count;
    private final SpiritDisplayParts parts;
    private boolean closed;
    private int frame;
    private final double[] pose = new double[44];
    private boolean launching;

    private ProjectileVisual(Shape shape, int count) {
        this.shape = shape;
        this.count = count;
        parts = new SpiritDisplayParts(count);
        activeParts += count;
    }

    public static ProjectileVisual create(Shape shape, boolean enabled) {
        int count = BloodRules.motion_reserve(shape == Shape.ICE, enabled, activeParts);
        return count == 0 ? null : new ProjectileVisual(shape, count);
    }

    /** Pose a newly fired shot at the caster before its first swept movement. */
    public void launch(CoreAbility owner, Vector heading) {
        Location root = DisplayOrigin.body(owner.getPlayer());
        if (!CastChecks.permitted(owner, root)) return;
        launching = true;
        try {
            if (move(root, heading)) parts.launched();
        } finally {
            launching = false;
        }
    }

    /** A vetoed display or unloaded chunk must never stop the actual projectile. */
    public boolean move(Location at, Vector heading) {
        if (closed) return false;
        int lighting = BloodRules.flying_model(shape.ordinal(), frame, heading.getX(), heading.getY(),
                heading.getZ(), launching, pose);
        var gate2346 = BloodGate.ProjectileVisual_move_gate1.observe(lighting == 0);
        if (gate2346.probe == 2) gate2346 = gate2346.observe(!at.isWorldLoaded());
        if (gate2346.probe == 3) gate2346 = gate2346.observe(!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
        if (gate2346.accept()) {
            close();
            return false;
        }
        Location anchor = at.clone();
        anchor.setYaw(0);
        anchor.setPitch(0);
        Quaternionf aim = new Quaternionf().rotationTo(0, 0, 1, (float)pose[27], (float)pose[28], (float)pose[29]);
        try {
            boolean shown = true;
            for (int i = 0; shown && i < count; i++) {
                Material material = MATERIALS[(int)pose[31+i]];
                int p = i * 9;
                Quaternionf axis = i < (int)pose[43] ? aim
                        : new Quaternionf(aim).rotateZ((float)pose[p]);
                shown = part(i, anchor, material, axis, lighting,
                        (float)pose[p+1], (float)pose[p+2], (float)pose[p+3],
                        (float)pose[p+4], (float)pose[p+5], (float)pose[p+6],
                        (float)pose[p+7], (float)pose[p+8]);
            }
            if (!shown) close();
            frame++;
            return shown;
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
            close();
            return false;
        }
    }

    private boolean part(int index, Location at, Material material, Quaternionf axis, int lighting,
                         float x, float y, float z, float width, float height, float depth, float pitch, float yaw) {
        if (!parts.due(index)) return true;
        Quaternionf rotation = new Quaternionf(axis).rotateX(pitch).rotateY(yaw);
        Vector3f center = axis.transform(new Vector3f(x, y, z));
        if (launching) center.mul((float)pose[30]);
        if (!parts.offsetPose(index, at, center, material, width, height, depth, rotation)) return true;
        int corner = 34 + 3 * index;
        Vector3f offset = new Vector3f((float)pose[corner], (float)pose[corner+1], (float)pose[corner+2]);
        var display = parts.place(index, at, material);
        var liveBranch666 = BloodGate.ProjectileVisual_part_branch1.observe(display == null);
        if (liveBranch666.probe == 2) liveBranch666 = liveBranch666.observe(closed);
        if (liveBranch666.accept()) return false;
        // A tracking plugin may remove one piece. Reapply these settings if place() replaced it.
        var liveBranch667 = BloodGate.ProjectileVisual_part_branch2.observe(frame == 0);
        if (liveBranch667.probe == 2) liveBranch667 = liveBranch667.observe(display.getTeleportDuration() == 0);
        if (liveBranch667.accept()) {
            display.setInvulnerable(true);
            display.setGravity(false);
            DisplayMotion.smooth(display);
            display.setShadowRadius(0);
            if (lighting == BloodRules.FLYING_OP_LIGHT) display.setBrightness(SpiritPalette.LIGHT.brightness);
            if (lighting == BloodRules.FLYING_OP_DARK) display.setBrightness(SpiritPalette.DARK.brightness);
        }
        rotation.transform(offset);
        offset.add(center);
        DisplayMotion.transform(display, new Transformation(offset, rotation, new Vector3f(width, height, depth), new Quaternionf()));
        return true;
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        activeParts -= count;
        parts.close();
    }
}
