package com.projectsevenhavens.team;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.earthbending.EarthSmash;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.team.SiegePillar.Column;

/** The boulder's momentum tips a slab about its bottom edge. No terrain is placed along the arc. */
public final class Colossus extends CooperativeMove {
    private static final int HEIGHT = 6, FALL = 15;
    private record Piece(int row, int side, BlockDisplay display) {}
    private final List<Piece> slab = new ArrayList<>();
    private final List<BlockData> stone = new ArrayList<>();
    private final Set<UUID> hit = new HashSet<>();
    private Column column;
    private Vector forward, lateral;
    private Location pivot, front;
    private float yaw;
    private int age;

    public Colossus(Player player) { super(player); }

    @Override protected boolean prepare() {
        column = Column.read(this);
        if (column == null || !(finisherCast() instanceof EarthSmash smash)
                || smash.getDestination() == null || smash.getLocation() == null) return false;
        forward = smash.getDestination().toVector().subtract(smash.getLocation().toVector()).setY(0);
        if (forward.lengthSquared() < .000001) return false;
        forward.normalize();
        lateral = new Vector(forward.getZ(), 0, -forward.getX());
        yaw = (float) Math.atan2(forward.getX(), forward.getZ());
        // The rotated slab needs extra clearance at a diagonal to clear its own pillar.
        double clearance = Math.abs(forward.getX()) + Math.abs(forward.getZ());
        pivot = column.base().clone().add(0, .5, 0).add(forward.clone().multiply(clearance));
        for (var layer : column.raised()) stone.add(layer.getBlockData().clone());
        for (var part : smash.getCurrentBlocks()) {
            if (part.getData() != null && part.getData().getMaterial().isSolid()) stone.add(part.getData().clone());
        }
        return !stone.isEmpty();
    }

    private Location position(int row, int side, double tilt) {
        return pivot.clone().add(lateral.clone().multiply(side))
                .add(forward.clone().multiply(row * Math.sin(tilt))).add(0, row * Math.cos(tilt), 0);
    }

    private boolean clear(Location from, Location to) {
        return AirMovementRoute.clear(this, partner(), from, to.toVector().subtract(from.toVector()), .4)
                && !AirShield.blocksAttack(this, from, to) && !isRemoved();
    }

    @Override protected boolean activate() {
        front = contact();
        if (AirShield.blocksAttack(this, arrival(), front)) return false;
        // The entire upright slab must fit beyond the struck pillar before payment.
        for (int row = 0; row < HEIGHT; row++) {
            Location middle = position(row, 0, 0);
            for (int side = -1; side <= 1; side++) {
                if (!clear(middle, position(row, side, 0))) return false;
            }
        }
        return true;
    }

    private boolean raise(int row) {
        Location middle = position(row, 0, 0);
        for (int side = -1; side <= 1; side++) {
            Location center = position(row, side, 0);
            if (!clear(middle, center)) return false;
            BlockData data = stone.get((row * 3 + side + 1) % stone.size());
            BlockDisplay display = MovingBlock.spawn(this, center, data, 1);
            if (display == null) return false;
            slab.add(new Piece(row, side, display));
            display.setInterpolationDuration(1);
            display.setTeleportDuration(1);
            MovingBlock.pose(display, 1, 1, 1, new Quaternionf().rotationY(yaw));
            center.getWorld().spawnParticle(Particle.BLOCK, center, 8, .36, .34, .36, .05, data);
        }
        front = middle;
        middle.getWorld().playSound(middle, Sound.BLOCK_STONE_PLACE, .85f, .55f);
        return true;
    }

    private static double angle(int step) {
        double fraction = step / (double) FALL;
        return Math.PI * .5 * fraction * fraction;
    }

    @Override protected void advance(int tick) {
        if (age == 0) {
            while (!column.raised().isEmpty()) {
                if (!column.lower(this)) { remove(); return; }
            }
            Location hinge = column.base().clone().add(0, .5, 0);
            if (column.permanent() ? !AirMovementRoute.clearFromSource(this, partner(), hinge,
                    pivot.toVector().subtract(hinge.toVector()), .4) || AirShield.blocksAttack(this, hinge, pivot)
                    : !clear(hinge, pivot)) { remove(); return; }
        }
        int step = ++age - HEIGHT;
        if (step <= 0) {
            if (!raise(age - 1)) remove();
            return;
        }
        if (step > FALL) {
            if (step >= FALL + 3) remove();
            return;
        }
        double before = angle(step - 1), after = angle(step);
        Quaternionf rotation = new Quaternionf().rotationY(yaw).rotateX((float) after);
        // Keep the slab rigid. Stop the whole fall at the first obstruction, before dealing any hits.
        for (Piece part : slab) {
            Location from = position(part.row(), part.side(), before);
            Location to = position(part.row(), part.side(), after);
            if (!clear(from, to) || !MovingBlock.move(this, part.display(), to)) { remove(); return; }
            MovingBlock.pose(part.display(), 1, 1, 1, rotation);
        }
        front = position(HEIGHT - 1, 0, after);
        for (Piece part : slab) {
            Location to = position(part.row(), part.side(), after);
            if (step == FALL) {
                to.getWorld().spawnParticle(Particle.BLOCK, to, 14, .43, .28, .43, .12, part.display().getBlock());
            }
            if (part.row() == 0) continue; // The hinge never sweeps a body.
            Column.strike(this, hit, position(part.row(), part.side(), before), to, .4, 8,
                    forward.clone().multiply(.85).setY(.18));
            if (isRemoved()) return;
        }
        if (step == FALL) front.getWorld().playSound(front, Sound.ENTITY_GENERIC_EXPLODE, 1.6f, .55f);
    }

    @Override protected void cleanup() {
        slab.forEach(piece -> piece.display().remove());
        slab.clear();
    }

    @Override public Location getLocation() { return front == null ? super.getLocation() : front.clone(); }
}
