package com.projectsevenhavens.interaction;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;

/** Distance reached by a cast. The same front controls visuals, contacts and the handoff to the effect. */
public final class EffectTravel {
    private EffectTravel() {}

    public static double reach(long elapsedTicks, double speed, double limit) {
        if (elapsedTicks <= 0 || !Double.isFinite(speed) || !Double.isFinite(limit)) return 0;
        return Math.max(0, Math.min(limit, elapsedTicks * speed));
    }

    /** Extend from the source toward the current endpoint. The caller validates both endpoints. */
    public static Location tip(Location source, Location destination, double reach) {
        Vector line = destination.toVector().subtract(source.toVector());
        if (line.lengthSquared() <= reach * reach) return destination.clone();
        return source.clone().add(line.normalize().multiply(reach));
    }

    /** Stop on the exposed side of a solid target. The last step must never enter the wall. */
    public static final class ToBlock {
        private final Flight flight;
        private final Location end;

        public ToBlock(CoreAbility owner, Block block, double speed) {
            Location eye = GeneralMethods.getBendingEye(owner.getPlayer());
            flight = new Flight(eye, speed);
            end = SourceExit.toward(owner, block, eye, 0);
        }

        public boolean advance(CoreAbility owner) { return end != null && flight.advance(owner, end); }
        public Location head() { return flight.head(); }
        public boolean arrived() { return flight.arrived(); }
    }

    /** One travelling front tied to the owner's progress loop. Dropping the owner drops the flight. */
    public static final class Flight {
        private Location head;
        private final double speed;
        private long updated = CoreAbility.getCurrentTick();
        private boolean arrived;

        public Flight(Location from, double speed) {
            head = from.clone();
            this.speed = speed;
        }

        public Location head() { return head.clone(); }
        public boolean arrived() { return arrived; }

        /** Carry a channel to its first recipient. Its existing validity checks govern the sustained effect. */
        public boolean deliver(CoreAbility owner, LivingEntity target, Particle trail) {
            if (arrived) return !owner.isRemoved();
            return deliver(owner, target.getBoundingBox().getCenter().toLocation(target.getWorld()), trail);
        }

        public boolean deliver(CoreAbility owner, Location target, Particle trail) {
            if (arrived || owner.isRemoved()) return arrived && !owner.isRemoved();
            if (!advance(owner, target)) {
                if (!owner.isRemoved()) owner.remove();
                return false;
            }
            head.getWorld().spawnParticle(trail, head, 3, .045, .045, .045, .002);
            return arrived && !owner.isRemoved();
        }

        /** Never spend two movement steps in one tick, even if an input and progress coincide. */
        public boolean advance(CoreAbility owner, Location target) {
            if (owner.isRemoved() || head.getWorld() != target.getWorld()) return false;
            if (arrived || updated == CoreAbility.getCurrentTick()) return true;
            updated = CoreAbility.getCurrentTick();
            Location next = tip(head, target, speed);
            if (head.distanceSquared(next) <= .012 * .012 ? !CastChecks.permitted(owner, next)
                    : !SurfaceMark.clear(owner, head, next)) return false;
            head = next;
            arrived = head.distanceSquared(target) < 1e-10;
            return true;
        }
    }
}
