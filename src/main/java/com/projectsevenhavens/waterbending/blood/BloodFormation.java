package com.projectsevenhavens.waterbending.blood;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.waterbending.blood.BloodControl.Hold;
import com.projectsevenhavens.wilds.Wilds;

/** Anchors follow the caster only while guiding. Each compelled fighter pursues its own closest foe. */
final class BloodFormation {
    private final BloodControl cast;
    private long nextStrike;
    private LivingEntity attacker, recipient;

    BloodFormation(BloodControl cast) { this.cast = cast; }

    boolean compelled(LivingEntity body, LivingEntity target) {
        var policy = BloodGate.BloodFormation_compelled;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> attacker == body;
                case 2 -> recipient == target;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    void advance(List<Hold> group, double range, boolean guiding, boolean fighting) {
        if (guiding) arrange(group, range);
        long now = fighting ? CoreAbility.getCurrentTick() : 0;
        double[] limits = new double[2];
        int frame = BloodRules.finalpulsewave_frame(fighting, now, nextStrike, cast.getRunningTicks(), limits);
        boolean strike = false;
        if ((frame & 1) != 0) {
            long[] clock = new long[1];
            strike = BloodRules.plasma_fight(now, nextStrike,
                    Wilds.ticks(cast, "fight-interval", BloodTuning.Wilds_BloodFormation_FightInterval), clock);
            if (strike) nextStrike = clock[0];
        }
        for (Hold hold : group) {
            LivingEntity body = hold.body;
            if (BloodControl.owner(body) != cast) continue;
            if (body instanceof Mob mob && mob.getTarget() != null) {
                boolean previous = mob.getTarget() == hold.previous;
                mob.setTarget(null);
                var effectGate510 = BloodGate.BloodFormation_advance_effect1.observe(previous);
                if (effectGate510.probe == 2) effectGate510 = effectGate510.observe(mob.getTarget() == null);
                if (effectGate510.accept()) hold.clearedTarget = true;
            }
            if (!cast.valid(hold)) {
                if (BloodControl.owner(body) == cast) BloodControl.releaseBody(body);
                continue;
            }
            Vector velocity = fighting ? pursue(hold, strike) : steer(hold);
            if (BloodControl.owner(body) != cast) continue;
            // Native mobs can retain a small falling speed while standing on a solid floor.
            var liveBranch695 = BloodGate.BloodFormation_advance_branch1.observe(velocity.getY() < limits[1]);
            if (liveBranch695.probe == 2) liveBranch695 = liveBranch695.observe(body.isOnGround());
            if (liveBranch695.accept()) velocity.setY(limits[1]);
            Location from = body.getLocation();
            if (!CastChecks.canMove(cast, body, velocity) || !GeneralMethods.trySetVelocity(cast, body, velocity,
                    (affected, actual) -> affected == body && cast.valid(hold) && body.getWorld() == from.getWorld()
                            && body.getLocation().distanceSquared(from) < limits[0] && CastChecks.canMove(cast, body, actual)
                            && BloodControl.owner(body) == cast)) {
                if (BloodControl.owner(body) == cast) BloodControl.releaseBody(body);
                continue;
            }
            body.setFallDistance(0);
            AirAbility.breakBreathbendingHold(body);
            if (body instanceof Player player) {
                var liveBranch696 = BloodGate.BloodFormation_advance_branch2.observe(BloodControl.owner(body) == cast);
                if (liveBranch696.probe == 2) liveBranch696 = liveBranch696.observe((frame & 2) != 0);
                if (liveBranch696.probe == 3) liveBranch696 = liveBranch696.observe(cast.struggling(player));
                if (liveBranch696.accept()) {
                ChatUtil.sendActionBar(UiColors.NEGATIVE + "Held by BloodControl", player);
            }
            }
        }
    }

    private Vector steer(Hold hold) {
        Vector delta = hold.anchor.toVector().subtract(hold.body.getLocation().toVector());
        return steer(delta, hold.body.hasGravity());
    }

    static Vector steer(Vector delta, boolean gravity) {
        double[] impulse = new double[3];
        if (!BloodRules.vine_steer(delta.getX(), delta.getY(), delta.getZ(), gravity, impulse))
            throw new IllegalStateException("Incomplete hold motion");
        return new Vector(impulse[0], impulse[1], impulse[2]);
    }

    private void arrange(List<Hold> group, double range) {
        Location eye = GeneralMethods.getBendingEye(cast.getPlayer());
        Vector aim = eye.getDirection();
        double[] widths = group.stream().mapToDouble(hold -> hold.body.getWidth()).toArray();
        double[] offsets = new double[group.size() * 2];
        double[] steps = new double[256 * 3];
        int count = BloodRules.plasma_route(widths, aim.getX(), aim.getY(), aim.getZ(), range,
                Wilds.number(cast, "distance", BloodTuning.Wilds_BloodFormation_Distance), offsets, steps);
        if (count < 0) throw new IllegalStateException("Incomplete hold route");
        Location center = eye;
        for (int step = 0; step < count; step++) {
            Location next = eye.clone().add(steps[3*step], steps[3*step+1], steps[3*step+2]);
            if (!BloodTargets.clear(cast, center, next)) break;
            center = next;
        }
        for (int i = 0; i < group.size(); i++) {
            Location desired = center.clone().add(offsets[i*2], 0, offsets[i*2+1]);
            Hold hold = group.get(i);
            hold.anchor = BloodTargets.clear(cast, center, desired) ? desired : hold.body.getLocation();
        }
    }

    private Vector pursue(Hold hold, boolean strike) {
        LivingEntity body = hold.body;
        hold.anchor = body.getLocation();
        double[] limits = new double[1];
        double radius = BloodRules.plasma_enemy_range(Wilds.number(cast, "fight-range",
                BloodTuning.Wilds_BloodFormation_FightRange), limits);
        double best = limits[0];
        LivingEntity enemy = null;
        for (var entity : body.getNearbyEntities(radius, radius, radius)) {
            if (!(entity instanceof LivingEntity other)) continue;
            var liveBranch697 = BloodGate.BloodFormation_pursue_branch1.observe(other == body);
            if (liveBranch697.probe == 2) liveBranch697 = liveBranch697.observe(other.getWorld() != hold.anchor.getWorld());
            if (liveBranch697.accept()) continue;
            double distance = hold.anchor.distanceSquared(other.getLocation());
            var gate2671 = BloodGate.BloodFormation_pursue_gate1.observe(distance < best);
            if (gate2671.probe == 2) gate2671 = gate2671.observe(opponent(body, other));
            if (gate2671.accept()) { best = distance; enemy = other; }
        }
        if (enemy == null) return new Vector();
        Vector flat = enemy.getLocation().toVector().subtract(hold.anchor.toVector()).setY(0);
        double[] motion = {flat.getX(), flat.getZ()};
        int action = BloodRules.seed_pursue(strike, best, motion);
        var effectGate511 = BloodGate.BloodFormation_pursue_effect1.observe((action & 1) != 0);
        if (effectGate511.probe == 2) effectGate511 = effectGate511.observe(body.hasLineOfSight(enemy));
        if (effectGate511.accept()) attack(hold, enemy);
        return (action & 2) != 0 ? new Vector(motion[0], body.getVelocity().getY(), motion[1]) : new Vector();
    }

    private boolean opponent(LivingEntity body, LivingEntity other) {
        var decision1275 = BloodGate.BloodFormation_opponent_decision1.observe(other instanceof ArmorStand);
        if (decision1275.probe == 2) decision1275 = decision1275.observe(BloodControl.held(other));
        if (decision1275.probe == 3) decision1275 = decision1275.observe(Bloodbending.isBloodbent(other));
        if (decision1275.probe == 4) decision1275 = decision1275.observe(Wilds.hostile(cast, other));
        if (decision1275.probe == 5) decision1275 = decision1275.observe(BloodTargets.clear(cast, BloodTargets.center(body), BloodTargets.center(other)));
        if (decision1275.accept()) return false;
        if (body instanceof Player player) {
            var gate2672 = BloodGate.BloodFormation_opponent_gate1.observe(player.canSee(other));
            if (gate2672.probe == 2) gate2672 = gate2672.observe(BendingBoardManager.isTeammate(player, other));
            if (gate2672.probe == 3) gate2672 = gate2672.observe(RegionProtection.isRegionProtected(player, other.getLocation(), cast));
            if (gate2672.accept()) return false;
        } else if (other instanceof Player player) {
            if (BendingBoardManager.isTeammate(player, body)) return false;
        } else {
            var team = Bukkit.getScoreboardManager().getMainScoreboard().getEntryTeam(body.getUniqueId().toString());
            var gate2673 = BloodGate.BloodFormation_opponent_gate2.observe(team != null);
            if (gate2673.probe == 2) gate2673 = gate2673.observe(team.hasEntry(other.getUniqueId().toString()));
            if (gate2673.accept()) return false;
        }
        return true;
    }

    private void attack(Hold hold, LivingEntity target) {
        LivingEntity body = hold.body;
        double amount = BloodRules.plasma_attack(Wilds.number(cast, "fight-damage", BloodTuning.Wilds_BloodFormation_FightDamage), false, false);
        var gate2674 = BloodGate.BloodFormation_attack_gate1.observe(amount <= 0);
        if (gate2674.probe == 2) gate2674 = gate2674.observe(cast.valid(hold));
        if (gate2674.accept()) return;
        // The controller owns the PSH check. Bukkit still sees the actual attacking body.
        var event = new AbilityDamageEntityEvent(target, cast, amount, false);
        Bukkit.getPluginManager().callEvent(event);
        boolean cancelled = event.isCancelled();
        double[] limits = new double[1];
        var liveBranch698 = BloodGate.BloodFormation_attack_branch1.observe(BloodRules.finalpulsewave_melee(cancelled ? 0 : event.getDamage(), cancelled, limits));
        if (liveBranch698.probe == 2) liveBranch698 = liveBranch698.observe(cast.valid(hold));
        if (liveBranch698.probe == 3) liveBranch698 = liveBranch698.observe(opponent(body, target));
        if (liveBranch698.probe == 4) liveBranch698 = liveBranch698.observe(body.getLocation().distanceSquared(target.getLocation()) > limits[0]);
        if (liveBranch698.probe == 5) liveBranch698 = liveBranch698.observe(body.hasLineOfSight(target));
        if (liveBranch698.accept()) return;
        attacker = body;
        recipient = target;
        try {
            body.swingMainHand();
            target.damage(event.getDamage(), body);
        } finally {
            attacker = null;
            recipient = null;
        }
    }
}
