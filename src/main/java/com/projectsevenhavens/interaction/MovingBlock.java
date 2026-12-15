package com.projectsevenhavens.interaction;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.ability.CoreAbility;

/** A centered, non-persistent renderable. A cast retains and retires its own displays. */
public final class MovingBlock {
    private MovingBlock() {}

    public static BlockDisplay spawn(CoreAbility owner, Location center, BlockData data, float scale) {
        if (!CastChecks.permitted(owner, center)) return null;
        BlockDisplay display = center.getWorld().spawn(upright(center), BlockDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.setGravity(false);
            entity.setInvulnerable(true);
            entity.setTeleportDuration(1);
            entity.setInterpolationDuration(1);
            entity.setBlock(data);
            pose(entity, scale, scale, scale, new Quaternionf());
        });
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
        var transform = display.getTransformation();
        transform.getScale().set(x, y, z);
        transform.getLeftRotation().set(rotation);
        transform.getTranslation().set(rotation.transform(new Vector3f(-x / 2, -y / 2, -z / 2)));
        display.setTransformation(transform);
        display.setInterpolationDelay(0);
    }

    public static boolean move(CoreAbility owner, BlockDisplay display, Location center) {
        return display != null && display.isValid() && CastChecks.permitted(owner, center)
                && display.getWorld() == center.getWorld() && display.teleport(upright(center))
                && display.isValid() && CastChecks.active(owner);
    }
}
