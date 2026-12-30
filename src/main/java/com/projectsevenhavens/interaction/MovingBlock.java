package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        var gate1581 = BloodGate.MovingBlock_spawn_gate1.observe(display.isValid());
        if (gate1581.probe == 2) gate1581 = gate1581.observe(CastChecks.active(owner));
        if (gate1581.accept()) {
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
        int action = BloodRules.impact_pose(offset.equals(ox, oy, oz), transform.getScale().equals(x, y, z),
                transform.getLeftRotation().equals(rotation), display.getInterpolationDuration(), display.getInterpolationDelay());
        if (action == 0) return;
        transform.getScale().set(x, y, z);
        transform.getLeftRotation().set(rotation);
        display.setTransformation(transform);
        if (action == 2) display.setInterpolationDelay(0);
    }

    public static boolean move(CoreAbility owner, BlockDisplay display, Location center) {
        return move(owner, display, center, true);
    }

    /** Validate every simulation step, even when the previous visual sample is still on screen. */
    public static boolean move(CoreAbility owner, BlockDisplay display, Location center, boolean draw) {
        var policy = BloodGate.MovingBlock_move;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> display != null;
                case 2 -> display.isValid();
                case 3 -> CastChecks.permitted(owner, center);
                case 4 -> display.getWorld() == center.getWorld();
                case 5 -> draw;
                case 6 -> display.teleport(upright(center));
                case 7 -> display.isValid();
                case 8 -> CastChecks.active(owner);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
}
