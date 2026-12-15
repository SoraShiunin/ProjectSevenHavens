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
    private static final int MAX_PARTS = 256;
    private static int activeParts;
    private final Shape shape;
    private final int count;
    private final SpiritDisplayParts parts;
    private boolean closed;
    private int frame;
    private boolean launching;

    private ProjectileVisual(Shape shape, int count) {
        this.shape = shape;
        this.count = count;
        parts = new SpiritDisplayParts(count);
        activeParts += count;
    }

    public static ProjectileVisual create(Shape shape, boolean enabled) {
        int count = shape == Shape.ICE ? 2 : 3;
        return enabled && activeParts + count <= MAX_PARTS ? new ProjectileVisual(shape, count) : null;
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
        double length = heading.length();
        if (!Double.isFinite(length) || length < 1E-6 || at.getWorld() == null
                || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) {
            close();
            return false;
        }
        Location anchor = at.clone();
        anchor.setYaw(0);
        anchor.setPitch(0);
        Quaternionf aim = new Quaternionf().rotationTo(0, 0, 1, (float) (heading.getX() / length),
                (float) (heading.getY() / length), (float) (heading.getZ() / length));
        float spin = frame * .31f;
        try {
            boolean shown = switch (shape) {
                case ICE -> {
                    // A long diamond-section shaft with a blue ice point, rolling around the shot axis.
                    aim.rotateZ(.7854f + spin);
                    yield part(0, anchor, Material.PACKED_ICE, aim, 0, 0, -.07f, .22f, .22f, .54f, 0, 0)
                            && part(1, anchor, Material.BLUE_ICE, aim, 0, 0, .18f, .22f, .22f, .22f, .61548f, .7854f);
                }
                case LIGHT -> {
                    // Counter-rotating ivory and gold vanes leave the luminous core visible.
                    boolean core = part(0, anchor, SpiritPalette.LIGHT.core, new Quaternionf(aim).rotateZ(-spin),
                            0, 0, 0, .32f, .32f, .32f, .61548f, .7854f);
                    aim.rotateZ(spin);
                    yield core && part(1, anchor, SpiritPalette.LIGHT.body, aim,
                            .24f, 0, -.09f, .10f, .21f, .50f, 0, -.38f)
                            && part(2, anchor, SpiritPalette.LIGHT.accent, aim,
                            -.24f, 0, -.09f, .10f, .21f, .50f, 0, .38f);
                }
                case DARK -> {
                    // A tumbling obsidian core with two unequal, orbiting amethyst fragments.
                    boolean core = part(0, anchor, SpiritPalette.DARK.core, aim, 0, 0, 0,
                            .40f, .40f, .40f, spin * .55f, spin * .33f);
                    aim.rotateZ(-spin);
                    yield core && part(1, anchor, SpiritPalette.DARK.accent, aim,
                            .40f, 0, .04f, .14f, .14f, .23f, spin, .65f)
                            && part(2, anchor, SpiritPalette.DARK.accent, aim,
                            -.38f, 0, -.13f, .12f, .12f, .18f, -spin, -.65f);
                }
            };
            if (!shown) close();
            frame++;
            return shown;
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
            close();
            return false;
        }
    }

    private boolean part(int index, Location at, Material material, Quaternionf axis,
                         float x, float y, float z, float width, float height, float depth, float pitch, float yaw) {
        if (!parts.due(index)) return true;
        Quaternionf rotation = new Quaternionf(axis).rotateX(pitch).rotateY(yaw);
        Vector3f center = axis.transform(new Vector3f(x, y, z));
        if (launching) center.mul(.45f);
        if (!parts.offsetPose(index, at, center, material, width, height, depth, rotation)) return true;
        var display = parts.place(index, at, material);
        if (display == null || closed) return false;
        // A tracking plugin may remove one piece. Reapply these settings if place() replaced it.
        if (frame == 0 || display.getTeleportDuration() == 0) {
            display.setInvulnerable(true);
            display.setGravity(false);
            DisplayMotion.smooth(display);
            display.setShadowRadius(0);
            if (shape == Shape.LIGHT) display.setBrightness(SpiritPalette.LIGHT.brightness);
            if (shape == Shape.DARK) display.setBrightness(SpiritPalette.DARK.brightness);
        }
        Vector3f offset = rotation.transform(new Vector3f(-width / 2, -height / 2, -depth / 2));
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
