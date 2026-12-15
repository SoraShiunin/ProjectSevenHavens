package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;

/** Independent pieces of a ring or burst keep their original indices across gaps. */
public final class SpiritDisplayParts {
    private final DisplayMotion motion = new DisplayMotion();
    private final BlockDisplay[] parts;
    private final Location position = new Location(null, 0, 0, 0);
    private boolean closed;

    public SpiritDisplayParts(int count) {
        parts = new BlockDisplay[count];
    }

    /** Always create missing pieces immediately, even between motion samples. */
    public boolean due(int index) {
        return motion.due() || closed || parts[index] == null || !parts[index].isValid();
    }

    public void launched() { motion.launched(); }

    /** Measure pieces separately, so a moving satellite never slows down with a still center. */
    public boolean pose(int index, Location at, Material material,
                        float width, float height, float depth, Quaternionfc rotation) {
        BlockDisplay part = parts[index];
        return closed || part == null || !part.isValid() || part.getBlock().getMaterial() != material
                || motion.pose(index, part, at, width, height, depth, rotation);
    }

    /** Projectile pieces may share an anchor but orbit at different radii. */
    public boolean offsetPose(int index, Location at, Vector3fc offset, Material material,
                              float width, float height, float depth, Quaternionfc rotation) {
        return pose(index, at.clone().add(offset.x(), offset.y(), offset.z()), material, width, height, depth, rotation);
    }

    /** The caller checks permission for this particular point before placing it. */
    public BlockDisplay place(int index, Location at, Material material) {
        if (closed) return null;
        if (parts[index] != null && !parts[index].isValid()) hide(index);
        if (closed) return null;
        BlockDisplay part = parts[index];
        if (part == null) {
            part = DisplaySpawn.block(at, display -> {
                display.setPersistent(false);
                display.setBlock(material.createBlockData());
            });
            if (closed || parts[index] != null || !part.isValid()) {
                part.remove();
                return null;
            }
            parts[index] = part;
        }
        // A teleport hook can veto or redirect just this piece, or cancel the whole cast.
        if (!part.teleport(at) || closed || parts[index] != part || !part.isValid()
                || part.getWorld() != at.getWorld() || part.getLocation(position).distanceSquared(at) > .01) {
            if (parts[index] == part) hide(index);
            return null;
        }
        return part;
    }

    public void hide(int index) {
        BlockDisplay part = parts[index];
        parts[index] = null;
        motion.forget(index);
        if (part != null) part.remove();
    }

    public boolean isEmpty() {
        for (BlockDisplay part : parts) if (part != null) return false;
        return true;
    }

    public void clear() {
        for (int i = 0; i < parts.length; i++) hide(i);
    }

    public void close() {
        closed = true;
        clear();
    }
}
