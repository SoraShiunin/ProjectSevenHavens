package com.projectsevenhavens.waterbending.blood;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.function.Predicate;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.BloodAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.wilds.Wilds;

/** Blood attacks share the server's bloodless list and the original bloodbender immunities. */
final class BloodTargets {
    private static final String BASE = "Abilities.Water.Bloodbending.";

    private static final double[] TRACE = new double[3];
    private static final int IMMUNITY = BloodRules.finalpulsewave_trace(TRACE);

    private BloodTargets() {}

    private static final BlockData BLOOD = Material.REDSTONE_BLOCK.createBlockData();

    /** A selection reserves no victim. Only a pulse that reaches the original body can take hold. */
    static final class Pulse {
        private final EffectTravel.Flight flight;
        private final long launched = CoreAbility.getCurrentTick();

        Pulse(BloodAbility cast) {
            flight = new EffectTravel.Flight(GeneralMethods.getBendingEye(cast.getPlayer()), TRACE[2]);
        }

        boolean advance(BloodAbility cast, LivingEntity target, double range) {
            var decision1284 = BloodGate.BloodTargets_advance_decision1.observe(BloodRules.plasma_pulse(CoreAbility.getCurrentTick(), launched, range));
            if (decision1284.probe == 2) decision1284 = decision1284.observe(reachable(cast, target, range));
            if (decision1284.probe == 3) decision1284 = decision1284.observe(flight.advance(cast, center(target)));
            if (decision1284.accept()) return false;
            pulse(flight.head());
            return true;
        }

        boolean arrived() { return flight.arrived(); }
    }

    static void pulse(Location head) {
        head.getWorld().spawnParticle(Particle.BLOCK, head, 2, .035, .035, .035, 0, BLOOD);
    }

    static boolean eligible(BloodAbility cast, LivingEntity target) {
        var decision1285 = BloodGate.BloodTargets_eligible_decision1.observe(target == null);
        if (decision1285.probe == 2) decision1285 = decision1285.observe(target instanceof ArmorStand);
        if (decision1285.probe == 3) decision1285 = decision1285.observe(target.hasMetadata("BloodImmunity"));
        if (decision1285.probe == 4) decision1285 = decision1285.observe(Wilds.hostile(cast, target));
        if (decision1285.probe == 5) decision1285 = decision1285.observe(cast.getPlayer().canSee(target));
        if (decision1285.probe == 6) decision1285 = decision1285.observe(CastChecks.permitted(cast, center(target)));
        if (decision1285.accept()) return false;
        for (var type : Bloodbending.getBloodlessEntities()) if (target.getType() == type) return false;
        var decision1286 = BloodGate.BloodTargets_eligible_decision2.observe(CoreAbility.getConfig().getBoolean(BASE + "CanBeUsedOnUndeadMobs", BloodTuning.Read_BloodTargets_CanBeUsedOnUndeadMobs));
        if (decision1286.probe == 2) decision1286 = decision1286.observe(GeneralMethods.isUndead(target));
        if (decision1286.accept()) return false;
        if (!(target instanceof Player other)) return true;
        var profile = BendingPlayer.getBendingPlayer(other);
        for (int checks = IMMUNITY; checks != 0; checks >>>= 4) {
            switch (checks & 15) {
                case BloodRules.PLASMA_OP_PROFILE -> { var liveBranch700 = BloodGate.BloodTargets_eligible_branch1.observe(profile == null);
                if (liveBranch700.probe == 2) liveBranch700 = liveBranch700.observe(profile.getPlayer() != other);
                if (liveBranch700.accept()) return false; }
                case BloodRules.PLASMA_OP_AVATAR -> { if (profile.isAvatarState()) return false; }
                case BloodRules.PLASMA_OP_VULNERABLE -> { if (!profile.canBeBloodbent()) return false; }
                case BloodRules.PLASMA_OP_BENDER -> {
                    var effectGate514 = BloodGate.BloodTargets_eligible_effect1.observe(CoreAbility.getConfig().getBoolean(BASE + "CanBloodbendOtherBloodbenders"));
                    if (effectGate514.probe == 2) effectGate514 = effectGate514.observe(profile.canBloodbend());
                    if (effectGate514.accept())
                        return false;
                }
                default -> throw new IllegalStateException("Unknown blood target immunity check");
            }
        }
        return true;
    }

    static Location center(LivingEntity target) {
        return target.getBoundingBox().getCenter().toLocation(target.getWorld());
    }

    static boolean clear(BloodAbility cast, Location from, Location to) {
        var policy = BloodGate.BloodTargets_clear;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> from.getWorld() == to.getWorld();
                case 2 -> from.getWorld() == cast.getPlayer().getWorld();
                case 3 -> AirMovementRoute.clear(cast, from, to.toVector().subtract(from.toVector()), TRACE[1]);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Test the real body as well as the padded aim ray, so its padding cannot protrude through cover. */
    static boolean reachable(BloodAbility cast, LivingEntity target, double range) {
        return reachable(cast, target, range, false);
    }

    private static boolean reachable(BloodAbility cast, LivingEntity target, double range, boolean traced) {
        Location eye = GeneralMethods.getBendingEye(cast.getPlayer());
        if (target.getWorld() != eye.getWorld()) return false;
        var box = target.getBoundingBox();
        double[] point = new double[3];
        if (!BloodRules.finalpulsewave_reach(eye.getX(), eye.getY(), eye.getZ(),
                box.getMinX(), box.getMinY(), box.getMinZ(),
                box.getMaxX(), box.getMaxY(), box.getMaxZ(), range, traced, point)) return false;
        Location nearest = new Location(eye.getWorld(), point[0], point[1], point[2]);
        var decision1287 = BloodGate.BloodTargets_reachable_decision1.observe(clear(cast, eye, nearest));
        if (decision1287.probe == 2) decision1287 = decision1287.observe(clear(cast, eye, center(target)));
        return decision1287.accept();
    }

    /** Add looks past already held bodies. Kill can select only a body in the current group. */
    static LivingEntity select(BloodControl cast, double range, Predicate<LivingEntity> selectable) {
        Location eye = GeneralMethods.getBendingEye(cast.getPlayer());
        var hit = eye.getWorld().rayTraceEntities(eye, eye.getDirection(), range, TRACE[0], entity ->
                entity instanceof LivingEntity living && selectable.test(living) && eligible(cast, living));
        if (hit == null || !(hit.getHitEntity() instanceof LivingEntity target)
                || !clear(cast, eye, hit.getHitPosition().toLocation(eye.getWorld()))
                || !reachable(cast, target, range, true)) return null;
        return target;
    }

    /** Keep the original close-focus cone. A nearer immune body cannot be used to aim through it. */
    static LivingEntity focus(BloodAbility cast, double range) {
        Player player = cast.getPlayer();
        Location eye = GeneralMethods.getBendingEye(player);
        Vector aim = eye.getDirection();
        LivingEntity nearest = null;
        double best = 0;
        for (var entity : eye.getWorld().getNearbyEntities(eye, range, range, range)) {
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch701 = BloodGate.BloodTargets_focus_branch1.observe(target == player);
            if (liveBranch701.probe == 2) liveBranch701 = liveBranch701.observe(target.isDead());
            if (liveBranch701.probe == 3) liveBranch701 = liveBranch701.observe(target.isValid());
            if (liveBranch701.probe == 4) liveBranch701 = liveBranch701.observe(target instanceof ArmorStand);
            if (liveBranch701.probe == 5) liveBranch701 = liveBranch701.observe(player.canSee(target));
            if (liveBranch701.accept()) continue;
            Location center = center(target);
            double distance = BloodRules.finalpulsewave_focus(center.getX(), eye.getX(), center.getY(), eye.getY(),
                    center.getZ(), eye.getZ(), aim.getX(), aim.getY(), aim.getZ(), range,
                    nearest != null, best, target.getWidth());
            var gate2685 = BloodGate.BloodTargets_focus_gate1.observe(distance < 0);
            if (gate2685.probe == 2) gate2685 = gate2685.observe(clear(cast, eye, center));
            if (gate2685.accept()) continue;
            best = distance;
            nearest = target;
        }
        return nearest != null && eligible(cast, nearest) ? nearest : null;
    }
}
