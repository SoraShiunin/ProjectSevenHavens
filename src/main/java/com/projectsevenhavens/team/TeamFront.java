package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;

/** Shared moving cross-section. A blocked wing clips off at the obstruction. */
final class TeamFront {
    private final CooperativeMove cast;
    private final BlockDisplay[] columns;
    private final Vector forward;
    private final double[] lanes;
    private final int laneEnd;
    private final float yaw;
    private Location center;

    TeamFront(CooperativeMove cast, Vector heading, int radius) {
        this.cast = cast;
        columns = new BlockDisplay[2 * radius + 1];
        lanes = new double[4 + radius * 10];
        int end = BloodRules.siege_wings(radius, heading.getX(), heading.getZ(), false, lanes);
        if (end < 0) {
            Vector eye = CastChecks.horizontal(cast.getPlayer());
            end = BloodRules.siege_wings(radius, eye.getX(), eye.getZ(), true, lanes);
        }
        laneEnd = end;
        forward = new Vector(lanes[0], 0, lanes[1]);
        yaw = (float) Math.atan2(forward.getX(), forward.getZ());
        center = cast.contact();
    }

    Location center() { return center.clone(); }
    Vector motion(double speed) { return forward.clone().multiply(speed); }

    boolean abovePillar() {
        if (!allowed(center)) return false;
        if (!center.getBlock().isPassable()) center.setY(center.getBlockY() + lanes[3]);
        var decision1071 = BloodGate.TeamFront_abovePillar_decision1.observe(allowed(center));
        if (decision1071.probe == 2) decision1071 = decision1071.observe(center.getBlock().isPassable());
        return decision1071.accept();
    }

    boolean allowed(Location at) {
        var policy = BloodGate.TeamFront_allowed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.permitted(cast, at);
                case 2 -> cast.solo();
                case 3 -> RegionProtection.isRegionProtected(cast.partner(), at, cast);
                case 4 -> cast.isRemoved();
                case 5 -> BlockSource.loaded(at);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    boolean clear(Location from, Location to) {
        var policy = BloodGate.TeamFront_clear;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> allowed(from);
                case 2 -> allowed(to);
                case 3 -> AirMovementRoute.clear(cast, cast.partner(), from, to.toVector().subtract(from.toVector()), lanes[2]);
                case 4 -> AirShield.blocksAttack(cast, from, to);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    boolean reaches(Location from, LivingEntity target) {
        var policy = BloodGate.TeamFront_reaches;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> target.hasMetadata("BendingMovementImmunity");
                case 2 -> cast.enemy(target);
                case 3 -> clear(from, target.getBoundingBox().getCenter().toLocation(target.getWorld()));
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Follow gravity from the original impact. Never jump up over a barrier or through a roof. */
    boolean step(double speed, double drop) {
        // Five blocks of drop, plus the final obstruction probe.
        double[] plan = new double[80];
        int limit = BloodRules.joint_front(center.getX(), center.getY(), center.getZ(),
                forward.getX(), forward.getZ(), speed, drop, plan);
        if (limit < 0) return false;
        Location next = center();
        next.setX(plan[0]);
        next.setY(plan[1]);
        next.setZ(plan[2]);
        var gate2271 = BloodGate.TeamFront_step_gate1.observe(clear(center, next));
        if (gate2271.probe == 2) gate2271 = gate2271.observe(next.getBlock().isPassable());
        if (gate2271.accept()) return false;
        for (int probe = 3; probe <= limit; probe += 2) {
            Location lower = next.clone();
            lower.setY(plan[probe]);
            if (!allowed(lower)) return false;
            if (!lower.getBlock().isPassable()) break;
            lower.setY(plan[probe + 1]);
            var gate2272 = BloodGate.TeamFront_step_gate2.observe(probe == limit);
            if (gate2272.probe == 2) gate2272 = gate2272.observe(clear(next, lower));
            if (gate2272.accept()) return false;
            next = lower;
        }
        center = next;
        return true;
    }

    interface Section { boolean draw(int lane, Location base); }

    boolean spread(Section section) {
        if (!section.draw(0, center())) return false;
        Location previous = null;
        boolean open = true;
        for (int i = 4; i < laneEnd; i += 5) {
            int lane = (int) lanes[i];
            if (lanes[i+4] != 0) {
                previous = center();
                open = true;
            }
            Location next = center().add(lanes[i+1], 0, lanes[i+2]);
            var gate2273 = BloodGate.TeamFront_spread_gate1.observe(open);
            if (gate2273.probe == 2) gate2273 = gate2273.observe(clear(previous, next));
            if (gate2273.probe == 3) gate2273 = gate2273.observe(section.draw(lane, next));
            if (gate2273.accept()) {
                retire((int) lanes[i+3]);
                open = false;
            }
            if (cast.isRemoved()) return false;
            previous = next;
        }
        return true;
    }

    boolean column(int lane, Location base, BlockData data, float height, float depth, float tilt) {
        return column(lane, base, data, height, depth, tilt, height);
    }

    boolean column(int lane, Location base, BlockData data, float height, float depth, float tilt, float visible) {
        double[] pose = new double[3];
        int index = BloodRules.siege_pose(lane, columns.length, base.getY(), height, visible, pose);
        Location at = base.clone(), top = base.clone();
        at.setY(pose[0]);
        top.setY(pose[1]);
        var gate2274 = BloodGate.TeamFront_column_gate1.observe(clear(base, top));
        if (gate2274.probe == 2) gate2274 = gate2274.observe(allowed(at));
        if (gate2274.accept()) return false;
        BlockDisplay display = columns[index];
        if (display == null) {
            display = MovingBlock.spawn(cast, at, data, 1);
            if (display == null) return false;
            columns[index] = display;
        } else if (!MovingBlock.move(cast, display, at)) return false;
        if (!data.equals(display.getBlock())) display.setBlock(data);
        MovingBlock.pose(display, (float) pose[2], visible, depth, new Quaternionf().rotationY(yaw).rotateX(tilt));
        return true;
    }

    private void retire(int index) {
        if (columns[index] != null) columns[index].remove();
        columns[index] = null;
    }

    void close() {
        for (int i = 0; i < columns.length; i++) retire(i);
    }
}
