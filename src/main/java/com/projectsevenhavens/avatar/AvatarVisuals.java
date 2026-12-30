package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.ability.AvatarAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.joml.Quaternionf;

/** Reuse a fixed set of pieces per model. The display budget never limits gameplay. */
final class AvatarVisuals implements AutoCloseable {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final Display.Brightness LIT = new Display.Brightness(15, 15);
    private enum Update { REJECT, SPAWN, MOVE, POSE }
    private static final Update[] UPDATES = Update.values();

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
        double[] linePose = new double[6];
        float length = BloodRules.force_line(to.getX() - from.getX(), to.getY() - from.getY(),
                to.getZ() - from.getZ(), linePose);
        var gate367 = BloodGate.AvatarVisuals_line_gate1.observe(length == 0);
        if (gate367.probe == 2) gate367 = gate367.observe(CastChecks.permitted(owner, from));
        if (gate367.probe == 3) gate367 = gate367.observe(CastChecks.permitted(owner, to));
        if (gate367.accept()) {
            hide(index);
            return false;
        }
        Location center = from.clone().add(linePose[0], linePose[1], linePose[2]);
        Quaternionf angle = new Quaternionf().rotationTo(0, 0, 1,
                (float) linePose[3], (float) linePose[4], (float) linePose[5]);
        return place(index, center, data, width, length, angle);
    }

    boolean place(int index, Location at, BlockData data, float width, float length, Quaternionf angle) {
        var gate368 = BloodGate.AvatarVisuals_place_gate1.observe(closed);
        if (gate368.probe == 2) gate368 = gate368.observe(CastChecks.permitted(owner, at));
        if (gate368.accept()) {
            hide(index);
            return false;
        }
        BlockDisplay part = pieces[index];
        if (part != null && !part.isValid()) {
            hide(index);
            part = null;
        }
        var gate369 = BloodGate.AvatarVisuals_place_gate2.observe(part != null);
        if (gate369.probe == 2) gate369 = gate369.observe(part.getWorld() == at.getWorld());
        if (gate369.probe == 3) gate369 = gate369.observe(displayMotion.due());
        if (gate369.probe == 4) gate369 = gate369.observe(part.getBlock().equals(data));
        if (gate369.probe == 5) gate369 = gate369.observe(displayMotion.pose(index, part, at, width, width, length, angle));
        if (gate369.accept()) return true;
        boolean same = part != null && part.getWorld() == at.getWorld();
        Update update = UPDATES[BloodRules.force_display(part != null, same,
                same ? part.getLocation(position).distanceSquared(at) : 0, closed, used)];
        if (update == Update.REJECT) return false;
        if (update == Update.SPAWN) {
            part = MovingBlock.spawn(owner, at, data, width);
            if (part == null) return false;
            if (!BloodRules.force_claim(closed, pieces[index] != null, used)) {
                part.remove();
                return false;
            }
            pieces[index] = part;
            ++used;
            part.setBrightness(LIT);
        } else if (update == Update.MOVE) {
            var gate370 = BloodGate.AvatarVisuals_place_gate3.observe(MovingBlock.move(owner, part, at));
            if (gate370.probe == 2) gate370 = gate370.observe(closed);
            if (gate370.probe == 3) gate370 = gate370.observe(pieces[index] != part);
            if (gate370.accept()) {
                if (pieces[index] == part) hide(index);
                return false;
            }
        }
        var gate371 = BloodGate.AvatarVisuals_place_gate4.observe(part.isValid());
        if (gate371.probe == 2) gate371 = gate371.observe(part.getWorld() != at.getWorld());
        if (gate371.probe == 3) gate371 = gate371.observe(part.getLocation(position).distanceSquared(at) > .001);
        if (gate371.accept()) {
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
