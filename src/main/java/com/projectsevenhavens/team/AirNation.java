package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.UiColors;

/** Two Tornado roles anchor the column. Additional held AirBlasts widen it without resetting its age. */
public final class AirNation extends TeamWind {
    private record Support(Player actor, BendingPlayer profile, int slot) {}
    private final List<Support> helpers = new ArrayList<>();

    public AirNation(Player player) { super(player); }

    @Override protected boolean prepare() {
        center = contact();
        return open(center);
    }

    /** Called on a real flight sample. The AirBlast caller removes only a successfully donated shot. */
    public static boolean contribute(AirBlast blast, Location point) {
        var columns = getAbilities(AirNation.class);
        var gate2207 = BloodGate.AirNation_contribute_gate1.observe(columns.isEmpty());
        if (gate2207.probe == 2) gate2207 = gate2207.observe(blast.getSource() != null);
        if (gate2207.probe == 3) gate2207 = gate2207.observe(blast.getPlayer().isSneaking());
        if (gate2207.probe == 4) gate2207 = gate2207.observe(CastChecks.active(blast));
        if (gate2207.accept()) return false;
        Player actor = blast.getPlayer();
        var gate2208 = BloodGate.AirNation_contribute_gate2.observe(TeamComboManager.busy(actor));
        if (gate2208.probe == 2) gate2208 = gate2208.observe(blast.getBendingPlayer().isOnCooldown("AirNation"));
        if (gate2208.accept()) return false;
        for (AirNation column : columns) if (column.assisting(actor)) return false;
        for (AirNation column : columns) {
            // Never take a shot or stamina from a player who cannot increase the maximum tier.
            var liveBranch636 = BloodGate.AirNation_contribute_branch1.observe(BloodTuning.Quota_AirNation_helpers.admit(column.helpers.size()));
            if (liveBranch636.probe == 2) liveBranch636 = liveBranch636.observe(column.center == null);
            if (liveBranch636.probe == 3) liveBranch636 = liveBranch636.observe(column.center.getWorld() != point.getWorld());
            if (liveBranch636.probe == 4) liveBranch636 = liveBranch636.observe(column.holdingChannel());
            if (liveBranch636.accept()) continue;
            Vector inward = column.center.toVector().subtract(point.toVector());
            Vector travel = blast.getDirection();
            if (BloodRules.united_column(column.helpers.size(), 0, true, inward.getX(), -inward.getY(),
                    inward.getZ(), travel.getX(), travel.getY(), travel.getZ(), new int[2]) < 0) continue;
            Support helper = new Support(actor, blast.getBendingPlayer(), actor.getInventory().getHeldItemSlot());
            var gate2209 = BloodGate.AirNation_contribute_gate3.observe(column.eligible(helper));
            if (gate2209.probe == 2) gate2209 = gate2209.observe(column.open(point));
            if (gate2209.probe == 3) gate2209 = gate2209.observe(column.reachable(point));
            if (gate2209.probe == 4) gate2209 = gate2209.observe(RegionProtection.isRegionProtected(actor, point, column));
            if (gate2209.probe == 5) gate2209 = gate2209.observe(column.maintained());
            if (gate2209.probe == 6) gate2209 = gate2209.observe(CastChecks.active(blast));
            if (gate2209.probe == 7) gate2209 = gate2209.observe(Stamina.payTeam(actor, actor, column, blast, null));
            if (gate2209.accept()) continue;
            column.helpers.add(helper);
            ComboManager.forget(actor);
            helper.profile.addCooldown(column.getName(), column.getCooldown());
            actor.sendMessage(UiColors.POSITIVE + "AirNation" + UiColors.TEXT + " · Keep sneaking on AirBlast to sustain the vortex.");
            return true;
        }
        return false;
    }

    private boolean assisting(Entity target) {
        for (Support helper : helpers) if (helper.actor == target) return true;
        return false;
    }

    private boolean eligible(Support helper) {
        Player actor = helper.actor;
        var decision1039 = BloodGate.AirNation_eligible_decision1.observe(actor.isOnline());
        if (decision1039.probe == 2) decision1039 = decision1039.observe(actor.isValid());
        if (decision1039.probe == 3) decision1039 = decision1039.observe(actor.isDead());
        if (decision1039.probe == 4) decision1039 = decision1039.observe(actor.getWorld() != center.getWorld());
        if (decision1039.probe == 5) decision1039 = decision1039.observe(!BloodRules.dance_support(actor.isSneaking(), actor.getLocation().distanceSquared(center), helper.profile == BendingPlayer.getBendingPlayer(actor), TeamComboManager.busy(actor), actor.getInventory().getHeldItemSlot(), helper.slot));
        if (decision1039.probe == 6) decision1039 = decision1039.observe(BendingListener.useBlocked(actor));
        if (decision1039.probe == 7) decision1039 = decision1039.observe(MultiAbilityManager.hasMultiAbilityBound(actor));
        if (decision1039.probe == 8) decision1039 = decision1039.observe(helper.profile.canCurrentlyBendWithWeapons());
        if (decision1039.probe == 9) decision1039 = decision1039.observe(actor.hasPermission("bending.ability.AirNation"));
        if (decision1039.probe == 10) decision1039 = decision1039.observe(helper.profile.canBendIgnoreCooldowns(getAbility("AirBlast")));
        if (decision1039.probe == 11) decision1039 = decision1039.observe(RegionProtection.isRegionProtected(actor, actor.getLocation(), this));
        if (decision1039.probe == 12) decision1039 = decision1039.observe(RegionProtection.isRegionProtected(actor, center, this));
        if (decision1039.accept()) return false;
        Player other = TeamComboManager.partner(actor);
        var decision1040 = BloodGate.AirNation_eligible_decision2.observe(other != null);
        if (decision1040.probe == 2) decision1040 = decision1040.observe(other != actor);
        if (decision1040.probe == 3) decision1040 = decision1040.observe(allied(actor));
        return decision1040.accept();
    }

    @Override protected void advance(int tick) {
        helpers.removeIf(helper -> !eligible(helper));
        wind(tick, false, 0, helpers.size());
    }

    @Override protected boolean eligibleTarget(Entity target) {
        var gate2210 = BloodGate.AirNation_eligibleTarget_gate1.observe(assisting(target));
        if (gate2210.probe == 2) gate2210 = gate2210.observe(super.eligibleTarget(target));
        if (gate2210.accept()) return false;
        for (Support helper : helpers) if (BendingBoardManager.isTeammate(helper.actor, target)) return false;
        return true;
    }

    @Override protected boolean permittedMotion(Entity target, Vector motion) {
        if (!super.permittedMotion(target, motion)) return false;
        for (Support helper : helpers) {
            if (!AirMovementRoute.permitted(this, helper.actor, target.getLocation(), motion)) return false;
        }
        return true;
    }

    @Override protected void cleanup() { helpers.clear(); }
}

/** Fixed wind volumes use the same two owners' region checks and visible rotating streams. */
abstract class TeamWind extends CooperativeMove {
    protected Location center;

    TeamWind(Player player) { super(player); }

    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override protected boolean activate() { return open(center); }

    protected final boolean allied(Entity target) {
        var policy = BloodGate.AirNation_allied;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> target == player;
                case 2 -> target == partner();
                case 3 -> BendingBoardManager.isTeammate(player, target);
                case 4 -> solo();
                case 5 -> BendingBoardManager.isTeammate(partner(), target);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    protected final boolean open(Location at) {
        var policy = BloodGate.AirNation_open;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.permitted(this, at);
                case 2 -> solo();
                case 3 -> RegionProtection.isRegionProtected(partner(), at, this);
                case 4 -> at.getBlock().isPassable();
                case 5 -> at.getBlock().isLiquid();
                case 6 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    protected final boolean reachable(Location at) {
        Location start = center.clone().add(0, .1, 0);
        return AirMovementRoute.clear(this, partner(), start, at.toVector().subtract(start.toVector()), .035);
    }

    protected boolean eligibleTarget(Entity target) {
        return target instanceof LivingEntity living && !(living instanceof ArmorStand) && enemy(living);
    }

    protected boolean permittedMotion(Entity target, Vector motion) {
        var policy = BloodGate.AirNation_permittedMotion;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.canMove(this, target, motion);
                case 2 -> solo();
                case 3 -> AirMovementRoute.permitted(this, partner(), target.getLocation(), motion);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    // Velocity listeners can redirect a valid push across another participant's region boundary.
    protected final boolean push(Entity target, Vector motion) {
        Location before = target.getLocation();
        return GeneralMethods.canContact(this, target) && permittedMotion(target, motion)
                && GeneralMethods.tryDirectMotion(this, target, motion,
                        (actual, adjusted) -> actual == target && CastChecks.active(this) && holdingChannel()
                                && before.getWorld() == target.getWorld() && target.getLocation().distanceSquared(before) < .000001
                                && eligibleTarget(target) && permittedMotion(target, adjusted));
    }

    // Fetch bodies only after the live center passes protection. Eligibility
    // precedes the shield calculation but follows the column's geometry.
    protected final void wind(int tick, boolean shield, double radius, int helpers) {
        double[] field = new double[4];
        int phase = BloodRules.dance_field(tick, shield, radius, helpers, new int[2], field);
        var gate2211 = BloodGate.AirNation_wind_gate1.observe(phase < 0);
        if (gate2211.probe == 2) gate2211 = gate2211.observe(open(center));
        if (gate2211.accept()) { remove(); return; }
        Location middle = shield ? center : center.clone().add(0, field[2], 0);
        int considered = 0;
        double[] velocity = new double[4];
        for (Entity target : center.getWorld().getNearbyEntities(middle, field[0], field[3], field[0])) {
            if (isRemoved()) break;
            if (shield ? !eligibleTarget(target) : !(target instanceof LivingEntity)) continue;
            Location at = target.getBoundingBox().getCenter().toLocation(center.getWorld());
            Vector shot = shield && target instanceof Projectile ? target.getVelocity() : null;
            double x = at.getX() - center.getX(), y = at.getY() - center.getY(), z = at.getZ() - center.getZ();
            int accepted = BloodRules.dance_target(shield, x, y, z, shield ? 0 : Math.hypot(x, z), field,
                    shot != null, shot == null ? 0 : shot.getX(), shot == null ? 0 : shot.getY(),
                    shot == null ? 0 : shot.getZ(), Math.cos(.38), Math.sin(.38), considered, velocity);
            var gate2212 = BloodGate.AirNation_wind_gate2.observe(accepted == 0);
            if (gate2212.probe == 2) gate2212 = gate2212.observe(shield);
            if (gate2212.probe == 3) gate2212 = gate2212.observe(eligibleTarget(target));
            if (gate2212.accept()) continue;
            if (accepted < 0) break;
            considered = accepted;
            var gate2213 = BloodGate.AirNation_wind_gate3.observe(open(at));
            if (gate2213.probe == 2) gate2213 = gate2213.observe(reachable(at));
            if (gate2213.probe == 3) gate2213 = gate2213.observe(shield);
            if (gate2213.probe == 4) gate2213 = gate2213.observe(AirShield.blocksAttack(this, center, at));
            if (gate2213.accept()) continue;
            Vector motion = new Vector(velocity[0], velocity[1], velocity[2]);
            var effectGate422 = BloodGate.AirNation_wind_effect1.observe(shield);
            if (effectGate422.probe == 2) effectGate422 = effectGate422.observe(target.isOnGround());
            if (effectGate422.probe == 3) effectGate422 = effectGate422.observe(CastChecks.canMove(this, target, motion));
            if (effectGate422.accept()) motion.setY(velocity[3]);
            if (push(target, motion)) target.setFallDistance(0);
        }
        spiral(tick, field[0], field[1], !shield);
        if (phase == 1) remove();
    }

    protected final void spiral(int tick, double radius, double height, boolean down) {
        if (isRemoved()) return;
        double[] strands = new double[36 * 3];
        int pulse = BloodRules.united_wind(tick, radius, height, down, Math.PI, strands);
        if (pulse == 0) return;
        if (pulse == 2) AirAbility.playAirbendingSound(center);
        for (int i = 0; i < strands.length; i += 3) {
            double angle = strands[i], spread = strands[i + 1];
            Location at = center.clone().add(spread * Math.cos(angle), strands[i + 2], spread * Math.sin(angle));
            if (open(at)) AirAbility.playAirbendingParticles(at, 2, .12, .09, .12);
        }
    }
}
