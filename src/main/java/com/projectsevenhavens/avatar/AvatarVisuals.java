package com.projectsevenhavens.avatar;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.ability.AvatarAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

/** Reuse a fixed set of pieces per model. The display budget never limits gameplay. */
final class AvatarVisuals implements AutoCloseable {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final Display.Brightness LIT = new Display.Brightness(15, 15);
    private static final int LIMIT = 768;
    private static int used;
    private final AvatarAbility owner;
    private final BlockDisplay[] pieces;
    private final Location position = new Location(null, 0, 0, 0);
    private boolean closed;

    AvatarVisuals(AvatarAbility owner, int count) {
        this.owner = owner;
        pieces = new BlockDisplay[count];
    }

    boolean line(int index, Location from, Location to, BlockData data, float width) {
        Vector axis = new Vector(to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ());
        double length = axis.length();
        if (!Double.isFinite(length) || length < .001 || !CastChecks.permitted(owner, from)
                || !CastChecks.permitted(owner, to)) {
            hide(index);
            return false;
        }
        Location center = from.clone().add(axis.getX() * .5, axis.getY() * .5, axis.getZ() * .5);
        axis.normalize();
        Quaternionf angle = new Quaternionf().rotationTo(0, 0, 1,
                (float) axis.getX(), (float) axis.getY(), (float) axis.getZ());
        return place(index, center, data, width, (float) length + .01f, angle);
    }

    boolean place(int index, Location at, BlockData data, float width, float length, Quaternionf angle) {
        if (closed || !CastChecks.permitted(owner, at)) {
            hide(index);
            return false;
        }
        BlockDisplay part = pieces[index];
        if (part != null && !part.isValid()) {
            hide(index);
            part = null;
        }
        if (part != null && part.getWorld() == at.getWorld()
                && (!displayMotion.due() || part.getBlock().equals(data)
                && !displayMotion.pose(index, part, at, width, width, length, angle))) return true;
        if (part == null) {
            if (used >= LIMIT || closed) return false;
            part = MovingBlock.spawn(owner, at, data, width);
            if (part == null) return false;
            if (closed || pieces[index] != null || used >= LIMIT) {
                part.remove();
                return false;
            }
            pieces[index] = part;
            ++used;
            part.setBrightness(LIT);
        } else if (part.getWorld() != at.getWorld() || part.getLocation(position).distanceSquared(at) > .000001) {
            if (!MovingBlock.move(owner, part, at) || closed || pieces[index] != part) {
                if (pieces[index] == part) hide(index);
                return false;
            }
        }
        if (!part.isValid() || part.getWorld() != at.getWorld() || part.getLocation(position).distanceSquared(at) > .001) {
            hide(index);
            return false;
        }
        if (!part.getBlock().equals(data)) part.setBlock(data);
        MovingBlock.pose(part, width, width, length, angle);
        return true;
    }

    void hide(int index) {
        BlockDisplay part = pieces[index];
        if (part == null) return;
        pieces[index] = null;
        --used;
        part.remove();
    }

    void trim(int first) {
        for (int i = first; i < pieces.length; i++) hide(i);
    }

    @Override public void close() {
        closed = true;
        trim(0);
    }
}
