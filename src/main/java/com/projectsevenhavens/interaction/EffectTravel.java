package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;

/** Distance reached by a cast. The same front controls visuals, contacts and the handoff to the effect. */
public final class EffectTravel {
    private EffectTravel() {}

    public static double reach(long elapsedTicks, double speed, double limit) {
        return BloodRules.flying_reach(elapsedTicks, speed, limit);
    }

    /** Extend from the source toward the current endpoint. The caller validates both endpoints. */
    public static Location tip(Location source, Location destination, double reach) {
        double[] delta = new double[3];
        return BloodRules.flying_tip(source.getX(), source.getY(), source.getZ(),
                destination.getX(), destination.getY(), destination.getZ(), reach, delta)
                ? destination.clone() : source.clone().add(delta[0], delta[1], delta[2]);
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

        public boolean advance(CoreAbility owner) {
            var policy = BloodGate.EffectTravel_advance;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> end != null;
                    case 2 -> flight.advance(owner, end);
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }
        public Location head() { return flight.head(); }
        public boolean arrived() { return flight.arrived(); }
    }

    /** One travelling front tied to the owner's progress loop. Dropping the owner drops the flight. */
    public static final class Flight {
        private Location head;
        private final double speed;
        private final long[] clock = {CoreAbility.getCurrentTick(), 0};
        private final double[] delta = new double[5];

        public Flight(Location from, double speed) {
            head = from.clone();
            this.speed = speed;
        }

        public Location head() { return head.clone(); }
        public boolean arrived() { return clock[1] != 0; }

        /** Carry a channel to its first recipient. Its existing validity checks govern the sustained effect. */
        public boolean deliver(CoreAbility owner, LivingEntity target, Particle trail) {
            if (arrived()) return !owner.isRemoved();
            return deliver(owner, target.getBoundingBox().getCenter().toLocation(target.getWorld()), trail);
        }

        public boolean deliver(CoreAbility owner, Location target, Particle trail) {
            var gate1564 = BloodGate.EffectTravel_deliver_gate1.observe(arrived());
            if (gate1564.probe == 2) gate1564 = gate1564.observe(owner.isRemoved());
            if (gate1564.accept()) return arrived() && !owner.isRemoved();
            return update(owner, target, true, trail);
        }

        /** Never spend two movement steps in one tick, even if an input and progress coincide. */
        public boolean advance(CoreAbility owner, Location target) {
            return update(owner, target, false, null);
        }

        private boolean update(CoreAbility owner, Location target, boolean channel, Particle trail) {
            int plan = owner.isRemoved() || head.getWorld() != target.getWorld() ? -1
                    : BloodRules.flying_step(clock, CoreAbility.getCurrentTick(), speed,
                            head.getX(), head.getY(), head.getZ(), target.getX(), target.getY(), target.getZ(), delta);
            boolean permitted = plan >= 0;
            double distance = 0;
            if (plan > 0) {
                Location next = plan <= 2 ? target.clone() : head.clone().add(delta[0], delta[1], delta[2]);
                permitted = (plan & 1) != 0 ? CastChecks.permitted(owner, next)
                        : SurfaceMark.clear(owner, head, next);
                if (permitted) {
                    // Permission callbacks may have moved either endpoint.
                    head = next;
                    distance = head.distanceSquared(target);
                }
            }
            int action = BloodRules.flying_finish(clock, plan, permitted, distance, channel);
            var effectGate276 = BloodGate.EffectTravel_update_effect1.observe(action < 0);
            if (effectGate276.probe == 2) effectGate276 = effectGate276.observe(owner.isRemoved());
            if (effectGate276.accept()) owner.remove();
            if (action <= 1) return action == 1;
            head.getWorld().spawnParticle(trail, head, action, delta[3], delta[3], delta[3], delta[4]);
            var decision801 = BloodGate.EffectTravel_update_decision1.observe(arrived());
            if (decision801.probe == 2) decision801 = decision801.observe(owner.isRemoved());
            return decision801.accept();
        }
    }
}
