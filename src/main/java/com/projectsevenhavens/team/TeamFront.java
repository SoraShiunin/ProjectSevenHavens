package com.projectsevenhavens.team;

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
    private final Vector forward, side;
    private final float yaw;
    private Location center;

    TeamFront(CooperativeMove cast, Vector heading, int radius) {
        this.cast = cast;
        columns = new BlockDisplay[2 * radius + 1];
        Vector flat = heading.clone().setY(0);
        forward = flat.lengthSquared() < .000001 ? CastChecks.horizontal(cast.getPlayer()) : flat.normalize();
        side = new Vector(-forward.getZ(), 0, forward.getX());
        yaw = (float) Math.atan2(forward.getX(), forward.getZ());
        center = cast.contact();
    }

    Location center() { return center.clone(); }
    Vector motion(double speed) { return forward.clone().multiply(speed); }

    boolean abovePillar() {
        if (!allowed(center)) return false;
        if (!center.getBlock().isPassable()) center.setY(center.getBlockY() + 1.08);
        return allowed(center) && center.getBlock().isPassable();
    }

    boolean allowed(Location at) {
        return CastChecks.permitted(cast, at) && (cast.solo()
                || !RegionProtection.isRegionProtected(cast.partner(), at, cast))
                && !cast.isRemoved() && BlockSource.loaded(at);
    }

    boolean clear(Location from, Location to) {
        return allowed(from) && allowed(to) && AirMovementRoute.clear(cast, cast.partner(), from,
                to.toVector().subtract(from.toVector()), .02) && !AirShield.blocksAttack(cast, from, to);
    }

    boolean reaches(Location from, LivingEntity target) {
        return !target.hasMetadata("BendingMovementImmunity") && cast.enemy(target)
                && clear(from, target.getBoundingBox().getCenter().toLocation(target.getWorld()));
    }

    /** Follow gravity from the original impact. Never jump up over a barrier or through a roof. */
    boolean step(double speed, double drop) {
        Location next = center().add(motion(speed));
        if (next.getY() - next.getBlockY() < .04) next.setY(next.getBlockY() + .04);
        if (!clear(center, next) || !next.getBlock().isPassable()) return false;
        double limit = next.getY() - drop;
        while (true) {
            Location lower = next.clone().subtract(0, .2, 0);
            if (!allowed(lower)) return false;
            if (!lower.getBlock().isPassable()) break;
            if (lower.getY() - lower.getBlockY() < .04) lower.setY(lower.getBlockY() + .04);
            if (lower.getY() < limit - .00001 || !clear(next, lower)) return false;
            next = lower;
        }
        center = next;
        return true;
    }

    interface Section { boolean draw(int lane, Location base); }

    boolean spread(Section section) {
        if (!section.draw(0, center())) return false;
        for (int sign = -1; sign <= 1; sign += 2) {
            Location previous = center();
            boolean open = true;
            for (int i = 1; i <= columns.length / 2; i++) {
                int lane = sign * i;
                Location next = center().add(side.clone().multiply(lane));
                if (!open || !clear(previous, next) || !section.draw(lane, next)) {
                    retire(lane + columns.length / 2);
                    open = false;
                }
                if (cast.isRemoved()) return false;
                previous = next;
            }
        }
        return true;
    }

    boolean column(int lane, Location base, BlockData data, float height, float depth, float tilt) {
        return column(lane, base, data, height, depth, tilt, height);
    }

    boolean column(int lane, Location base, BlockData data, float height, float depth, float tilt, float visible) {
        int index = lane + columns.length / 2;
        Location at = base.clone().add(0, visible / 2, 0);
        if (!clear(base, base.clone().add(0, height, 0)) || !allowed(at)) return false;
        BlockDisplay display = columns[index];
        if (display == null) {
            display = MovingBlock.spawn(cast, at, data, 1);
            if (display == null) return false;
            columns[index] = display;
        } else if (!MovingBlock.move(cast, display, at)) return false;
        if (!data.equals(display.getBlock())) display.setBlock(data);
        MovingBlock.pose(display, 1.03f, visible, depth, new Quaternionf().rotationY(yaw).rotateX(tilt));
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
