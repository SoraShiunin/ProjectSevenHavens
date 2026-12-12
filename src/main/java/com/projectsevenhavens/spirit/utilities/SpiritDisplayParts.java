package com.projectsevenhavens.spirit.utilities;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;

/** Independent pieces of a ring or burst keep their original indices across gaps. */
public final class SpiritDisplayParts {
    private final BlockDisplay[] parts;
    private boolean closed;

    public SpiritDisplayParts(int count) {
        parts = new BlockDisplay[count];
    }

    /** The caller checks permission for this particular point before placing it. */
    public BlockDisplay place(int index, Location at, Material material) {
        if (closed) return null;
        if (parts[index] != null && !parts[index].isValid()) hide(index);
        if (closed) return null;
        BlockDisplay part = parts[index];
        if (part == null) {
            part = at.getWorld().spawn(at, BlockDisplay.class, display -> {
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
                || part.getWorld() != at.getWorld() || part.getLocation().distanceSquared(at) > .01) {
            if (parts[index] == part) hide(index);
            return null;
        }
        return part;
    }

    public void hide(int index) {
        BlockDisplay part = parts[index];
        parts[index] = null;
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
