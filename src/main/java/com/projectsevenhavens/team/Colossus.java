package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.team.SiegePillar.Column;

/** The boulder's momentum tips a slab about its bottom edge. No terrain is placed along the arc. */
public final class Colossus extends CooperativeMove {
    private static final int HEIGHT = BloodTuning.Constant_Colossus_HEIGHT;
    private record Piece(int row, int side, BlockDisplay display) {}
    private final List<Piece> slab = new ArrayList<>();
    private final DisplayMotion motion = new DisplayMotion();
    private final List<BlockData> stone = new ArrayList<>();
    private final Set<UUID> hit = new HashSet<>();
    private Column column;
    private final double[] basis = new double[8];
    private final double[] upright = new double[HEIGHT * 9];
    private final int[] order = new int[HEIGHT * 9];
    private int end;
    private Location pivot, front;
    private float yaw;
    private int age;

    public Colossus(Player player) { super(player); }

    @Override protected boolean prepare() {
        column = Column.read(this);
        if (column == null || !(finisherCast() instanceof EarthSmash smash)
                || smash.getDestination() == null || smash.getLocation() == null) return false;
        Vector travel = smash.getDestination().toVector().subtract(smash.getLocation().toVector());
        pivot = column.base().clone();
        if (!BloodRules.united_pivot(pivot.getX(), pivot.getY(), pivot.getZ(), travel.getX(), travel.getZ(), basis)) return false;
        pivot.setX(basis[0]);
        pivot.setY(basis[1]);
        pivot.setZ(basis[2]);
        yaw = (float) Math.atan2(basis[3], basis[4]);
        for (var layer : column.raised()) stone.add(layer.getBlockData().clone());
        for (var part : smash.getCurrentBlocks()) {
            var effectGate425 = BloodGate.Colossus_prepare_effect1.observe(part.getData() != null);
            if (effectGate425.probe == 2) effectGate425 = effectGate425.observe(part.getData().getMaterial().isSolid());
            if (effectGate425.accept()) stone.add(part.getData().clone());
        }
        end = BloodRules.siege_layout(basis, stone.size(), upright, order);
        return end > 0;
    }

    private Location position(int row, int side, double[] cells) {
        return cellAt((row * 3 + side + 1) * 3, cells);
    }

    private Location cellAt(int at, double[] cells) {
        Location point = pivot.clone();
        point.setX(cells[at]);
        point.setY(cells[at + 1]);
        point.setZ(cells[at + 2]);
        return point;
    }

    private boolean clear(Location from, Location to) {
        var policy = BloodGate.Colossus_clear;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> AirMovementRoute.clear(this, partner(), from, to.toVector().subtract(from.toVector()), .4);
                case 2 -> AirShield.blocksAttack(this, from, to);
                case 3 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override protected boolean activate() {
        front = contact();
        if (AirShield.blocksAttack(this, arrival(), front)) return false;
        // The entire upright slab must fit beyond the struck pillar before payment.
        int[] checks = new int[HEIGHT * 6];
        int count = BloodRules.teamstorm_slab(order, end, checks);
        Location middle = null;
        for (int i = 0; i < count; i += 2) {
            if (checks[i] >= 0) middle = cellAt(checks[i], upright);
            if (!clear(middle, cellAt(checks[i + 1], upright))) return false;
        }
        return true;
    }

    private boolean raise(int row) {
        Location middle = position(row, 0, upright);
        for (int i = row * 9; i < end && order[i] == row; i += 3) {
            int side = order[i+1];
            Location center = position(row, side, upright);
            if (!clear(middle, center)) return false;
            BlockData data = stone.get(order[i+2]);
            BlockDisplay display = MovingBlock.spawn(this, center, data, 1);
            if (display == null) return false;
            slab.add(new Piece(row, side, display));
            MovingBlock.pose(display, 1, 1, 1, new Quaternionf().rotationY(yaw));
            center.getWorld().spawnParticle(Particle.BLOCK, center, 8, .36, .34, .36, .05, data);
        }
        front = middle;
        middle.getWorld().playSound(middle, Sound.BLOCK_STONE_PLACE, .85f, .55f);
        return true;
    }

    private final double[] angles = new double[8];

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
        int action = BloodRules.siege_slab(age, Math.PI * .5, angles);
        age = (int) angles[2];
        if (action == -1) {
            if (!raise((int) angles[3])) remove();
            else if (age == HEIGHT) motion.due(); // The completed slab is a sample. Fall frames follow at +3, +6, +9, +12 and +15.
            return;
        }
        if (action <= 0) {
            if (action == -2) remove();
            return;
        }
        double[] before = new double[HEIGHT * 9], after = new double[HEIGHT * 9];
        BloodRules.siege_arc(basis, Math.sin(angles[0]), Math.cos(angles[0]),
                Math.sin(angles[1]), Math.cos(angles[1]), before, after);
        boolean draw = motion.due() || action == 2;
        Quaternionf rotation = draw ? new Quaternionf().rotationY(yaw).rotateX((float) angles[1]) : null;
        // Keep the slab rigid. Stop the whole fall at the first obstruction, before dealing any hits.
        for (Piece part : slab) {
            Location from = position(part.row(), part.side(), before);
            Location to = position(part.row(), part.side(), after);
            var gate2223 = BloodGate.Colossus_advance_gate1.observe(clear(from, to));
            if (gate2223.probe == 2) gate2223 = gate2223.observe(MovingBlock.move(this, part.display(), to, draw));
            if (gate2223.accept()) { remove(); return; }
            if (draw) MovingBlock.pose(part.display(), 1, 1, 1, rotation);
        }
        front = position((int) angles[4], 0, after);
        for (Piece part : slab) {
            Location to = position(part.row(), part.side(), after);
            if (action == 2) {
                to.getWorld().spawnParticle(Particle.BLOCK, to, 14, .43, .28, .43, .12, part.display().getBlock());
            }
            if (part.row() < angles[5]) continue; // The hinge never sweeps a body.
            Column.strike(this, hit, position(part.row(), part.side(), before), to, angles[6], angles[7],
                    new Vector(basis[5], basis[6], basis[7]));
            if (isRemoved()) return;
        }
        if (action == 2) front.getWorld().playSound(front, Sound.ENTITY_GENERIC_EXPLODE, 1.6f, .55f);
    }

    @Override protected void cleanup() {
        slab.forEach(piece -> piece.display().remove());
        slab.clear();
    }

    @Override public Location getLocation() { return front == null ? super.getLocation() : front.clone(); }
}
