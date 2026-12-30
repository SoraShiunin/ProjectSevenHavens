package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.function.BooleanSupplier;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.earthbending.metal.MetalClips;
import com.projectsevenhavens.interaction.BeamRope;
import com.projectsevenhavens.interaction.CastChecks;

/** The second ingot must hit the living wearer of the first band, even in solo mode. */
public final class BeifongAssault extends CooperativeMove {
    private static final int[] GATES = new int[60];
    static {
        if (!BloodRules.finalresonance_cables(GATES)) throw new IllegalStateException("Invalid team contact plan");
    }
    private final BeamRope left = new BeamRope(this, 1), right = new BeamRope(this, 1);
    private LivingEntity target;
    private Location anchor;
    private double range;
    private final double[] bind = new double[6];

    public BeifongAssault(Player player) { super(player); }

    public static boolean linked(MetalClips first, MetalClips last) {
        if (first == null) return false;
        int[] checks = new int[6];
        int end = BloodRules.siege_link(TeamComboManager.partner(last.getPlayer()) == first.getPlayer(), checks);
        if (end < 0) return false;
        for (int i = 0; i < end; i++) {
            MetalClips clips = (checks[i] & 1) == 1 ? first : last;
            boolean ok = switch (checks[i]) {
                case 1, 2 -> !TeamComboManager.busy(clips.getPlayer());
                case 3, 4 -> clips.getPlayer().hasPermission("bending.ability.BeifongAssault");
                case 5, 6 -> !clips.getBendingPlayer().isOnCooldown("BeifongAssault");
                default -> false;
            };
            if (!ok) return false;
        }
        return getConfig().getBoolean("TeamCombos.BeifongAssault.Enabled",
                BloodTuning.Read_BeifongAssault_TeamCombos_BeifongAssault_Enabled);
    }

    public static boolean catchTarget(MetalClips first, MetalClips last, LivingEntity victim, BooleanSupplier live) {
        var gate2214 = BloodGate.BeifongAssault_catchTarget_gate1.observe(CastChecks.active(first));
        if (gate2214.probe == 2) gate2214 = gate2214.observe(CastChecks.active(last));
        if (gate2214.probe == 3) gate2214 = gate2214.observe(live.getAsBoolean());
        if (gate2214.accept()) return false;
        Player owner = first.getPlayer();
        BeifongAssault move = new BeifongAssault(owner);
        move.target = victim;
        Location hit = victim.getBoundingBox().getCenter().toLocation(victim.getWorld());
        if (!move.fuse(first, first.getBendingPlayer().getCurrentSlot(), last.getPlayer(), last, hit, hit,
                hit.toVector().subtract(owner.getEyeLocation().toVector()), () -> live.getAsBoolean()
                    && victim.getWorld() == hit.getWorld() && victim.getBoundingBox().contains(hit.toVector()))) return false;
        TeamContact.forget(owner);
        first.remove();
        var effectGate423 = BloodGate.BeifongAssault_catchTarget_effect1.observe(last != first);
        if (effectGate423.probe == 2) effectGate423 = effectGate423.observe(last.isRemoved());
        if (effectGate423.accept()) last.remove();
        return true;
    }

    @Override protected boolean prepare() {
        range = CastChecks.number("Abilities.Earth.MetalClips.ControlRange", BloodTuning.Limit_Earth_MetalClips_ControlRange_Initial, BloodTuning.Limit_Earth_MetalClips_ControlRange_Min, BloodTuning.Limit_Earth_MetalClips_ControlRange_Max);
        for (BeifongAssault other : getAbilities(BeifongAssault.class))
            {
                var liveBranch637 = BloodGate.BeifongAssault_prepare_branch1.observe(other != this);
                if (liveBranch637.probe == 2) liveBranch637 = liveBranch637.observe(other.target == target);
                if (liveBranch637.accept()) return false;
            }
        anchor = target.getLocation();
        Location a = solo() ? anchor : player.getLocation();
        Location b = solo() ? anchor : partner().getLocation();
        double[] point = {anchor.getX(), anchor.getY(), anchor.getZ()};
        BloodRules.siege_anchor(solo(), a.getX(), a.getZ(), b.getX(), b.getZ(), range, point, bind);
        anchor.setX(point[0]);
        anchor.setY(point[1]);
        anchor.setZ(point[2]);
        var decision1041 = BloodGate.BeifongAssault_prepare_decision1.observe(taut());
        if (decision1041.probe == 2) decision1041 = decision1041.observe(CastChecks.canMove(this, target, pull()));
        return decision1041.accept();
    }

    // Check both actual hand paths before the shared cast spends stamina or releases the clips.
    @Override protected boolean activate() {
        return tension(0);
    }

    private boolean tension(int tick) {
        int action = BloodRules.siege_bind(tick, solo(), range, bind);
        int op = 16;
        while (op > 0) {
            boolean result = switch (op) {
                case 16 -> action < 0;
                case 17 -> taut();
                case 18 -> cable(left, player, bind[0], tick);
                case 19 -> cable(right, partner(), bind[1], tick);
                case 20 -> action == 1;
                case 21 -> AirMovementRoute.permitted(this, partner(), target.getLocation(), pull());
                default -> throw new IllegalStateException("Unknown team contact check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        return op == -1;
    }

    private boolean flanking() {
        Vector center = target.getLocation().toVector();
        Vector a = player.getLocation().toVector().subtract(center).setY(0);
        Vector b = partner().getLocation().toVector().subtract(center).setY(0);
        // Require at least a right angle around the victim, irrespective of elevation.
        return BloodRules.joint_flank(a.getX(), a.getZ(), b.getX(), b.getZ());
    }

    private boolean taut() {
        int op = 1;
        while (op > 0) {
            boolean result = switch (op) {
                case 1 -> target.isValid();
                case 2 -> target.isDead();
                case 3 -> target.getWorld() == anchor.getWorld();
                case 4 -> target.isInvisible();
                case 5 -> target.hasMetadata("BendingImmunity");
                case 6 -> target.hasMetadata("BendingMovementImmunity");
                case 7 -> enemy(target);
                case 8 -> inReach(player);
                case 9 -> bind[5] == 1;
                case 10 -> inReach(partner());
                case 11 -> flanking();
                default -> throw new IllegalStateException("Unknown team contact check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        return op == -1;
    }

    private boolean inReach(Player actor) {
        int op = 12;
        while (op > 0) {
            boolean result = switch (op) {
                case 12 -> actor.getWorld() == target.getWorld();
                case 13 -> actor.canSee(target);
                case 14 -> actor.getLocation().distanceSquared(target.getLocation()) <= bind[2];
                case 15 -> actor.hasLineOfSight(target);
                default -> throw new IllegalStateException("Unknown team contact check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        return op == -1;
    }

    private Vector pull() {
        Vector step = anchor.toVector().subtract(target.getLocation().toVector());
        double[] horizontal = new double[2];
        double y = BloodRules.joint_pull(step.getX(), step.getY(), step.getZ(), horizontal);
        return new Vector(horizontal[0], y, horizontal[1]);
    }

    @Override protected void advance(int tick) {
        if (!tension(tick)) {
            remove();
            return;
        }
        Location before = target.getLocation();
        if (!GeneralMethods.trySetVelocity(this, target, pull(), (actual, step) ->
                acceptImpulse(actual, step, before))) {
            remove();
            return;
        }
        target.setFallDistance(0);
    }

    private boolean acceptImpulse(org.bukkit.entity.Entity actual, Vector step, Location before) {
        int op = 22;
        while (op > 0) {
            boolean result = switch (op) {
                case 22 -> actual == target;
                case 23 -> maintained();
                case 24 -> taut();
                case 25 -> BloodRules.siege_impulse(true, step.lengthSquared());
                case 26 -> target.getLocation().equals(before);
                case 27 -> CastChecks.canMove(this, target, step);
                case 28 -> solo();
                case 29 -> AirMovementRoute.permitted(this, partner(), before, step);
                default -> throw new IllegalStateException("Unknown team contact check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        return op == -1;
    }

    private boolean cable(BeamRope rope, Player actor, double offset, int tick) {
        Location hand = actor.getEyeLocation();
        Vector rightward = CastChecks.horizontal(actor).rotateAroundY(-Math.PI / 2);
        Location end = target.getBoundingBox().getCenter().toLocation(target.getWorld());
        double[] plan = new double[9 + 3 * 23];
        plan[0] = end.getX();
        plan[1] = end.getY();
        plan[2] = end.getZ();
        int limit = BloodRules.siege_cable(hand.getX(), hand.getY(), hand.getZ(), rightward.getX(),
                rightward.getZ(), offset, tick, plan);
        hand.setX(plan[0]);
        hand.setY(plan[1]);
        hand.setZ(plan[2]);
        Vector span = new Vector(plan[3], plan[4], plan[5]);
        var gate2215 = BloodGate.BeifongAssault_cable_gate1.observe(hand.getWorld() != end.getWorld());
        if (gate2215.probe == 2) gate2215 = gate2215.observe(limit < 0);
        if (gate2215.probe == 3) gate2215 = gate2215.observe(AirMovementRoute.clear(this, partner(), hand, span, bind[3]));
        if (gate2215.probe == 4) gate2215 = gate2215.observe(AirShield.blocksAttack(this, hand, end));
        if (gate2215.probe == 5) gate2215 = gate2215.observe(isRemoved());
        if (gate2215.accept()) return false;
        if (limit == 0) return true;
        rope.begin();
        boolean drawn = rope.segment(hand, end, Material.IRON_BLOCK, Material.IRON_BLOCK, Material.IRON_BLOCK, bind[4]);
        rope.end();
        // A busy display pool must not break an otherwise clear cable.
        var liveBranch638 = BloodGate.BeifongAssault_cable_branch1.observe(drawn);
        if (liveBranch638.probe == 2) liveBranch638 = liveBranch638.observe(isRemoved());
        if (liveBranch638.probe == 3) liveBranch638 = liveBranch638.observe(limit > 9);
        if (liveBranch638.accept()) {
            var iron = Material.IRON_BLOCK.createBlockData();
            for (int i = 9; i < limit; i += 3) {
                hand.setX(plan[i]);
                hand.setY(plan[i+1]);
                hand.setZ(plan[i+2]);
                hand.getWorld().spawnParticle(Particle.BLOCK, hand, 1, 0, 0, 0, 0, iron);
            }
        }
        return !isRemoved();
    }

    @Override protected void cleanup() {
        left.close();
        right.close();
    }
}
