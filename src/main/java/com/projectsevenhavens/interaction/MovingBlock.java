package com.projectsevenhavens.interaction;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.ability.CoreAbility;

/** A centered, non-persistent renderable. A cast retains and retires its own displays. */
public final class MovingBlock {
    private MovingBlock() {}

    public static BlockDisplay spawn(CoreAbility owner, Location center, BlockData data, float scale) {
        if (!CastChecks.permitted(owner, center)) return null;
        BlockDisplay display = DisplaySpawn.block(upright(center), entity -> {
            entity.setPersistent(false);
            entity.setGravity(false);
            entity.setInvulnerable(true);
            DisplayMotion.smooth(entity);
            entity.setBlock(data);
            pose(entity, scale, scale, scale, new Quaternionf());
        }, true);
        if (!display.isValid() || !CastChecks.active(owner)) {
            display.remove();
            return null;
        }
        return display;
    }

    private static Location upright(Location at) {
        return new Location(at.getWorld(), at.getX(), at.getY(), at.getZ());
    }

    /** Rotate around the block center, so that orbiting/revolving parts do not wobble. */
    public static void pose(BlockDisplay display, float x, float y, float z, Quaternionf rotation) {
        pose(display, x, y, z, rotation, display.getTransformation(), null);
    }

    /** A beam may supply its already computed lower corner relative to an upright anchor. */
    static void pose(BlockDisplay display, float x, float y, float z, Quaternionf rotation,
                     Transformation transform, Vector3f corner) {
        var offset = transform.getTranslation();
        float ox = offset.x, oy = offset.y, oz = offset.z;
        if (corner == null) rotation.transform(offset.set(-x / 2, -y / 2, -z / 2));
        else offset.set(corner);
        if (!offset.equals(ox, oy, oz) || !transform.getScale().equals(x, y, z)
                || !transform.getLeftRotation().equals(rotation)) {
            transform.getScale().set(x, y, z);
            transform.getLeftRotation().set(rotation);
            display.setTransformation(transform);
        } else {
            // Travel and shape are independent. Identical poses have no interpolation to restart.
            return;
        }
        // Spigot forces a metadata update even when the delay is already zero.
        // Instant displays never use the start tick. Keep every restart on interpolated ones.
        if (display.getInterpolationDuration() != 0 || display.getInterpolationDelay() != 0)
            display.setInterpolationDelay(0);
    }

    public static boolean move(CoreAbility owner, BlockDisplay display, Location center) {
        return move(owner, display, center, true);
    }

    /** Validate every simulation step, even when the previous visual sample is still on screen. */
    public static boolean move(CoreAbility owner, BlockDisplay display, Location center, boolean draw) {
        return display != null && display.isValid() && CastChecks.permitted(owner, center)
                && display.getWorld() == center.getWorld() && (!draw || display.teleport(upright(center)))
                && display.isValid() && CastChecks.active(owner);
    }
}
