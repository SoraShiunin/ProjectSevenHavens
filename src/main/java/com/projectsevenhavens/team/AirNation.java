package com.projectsevenhavens.team;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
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
    private record Tier(int radius, int height, int ticks) {}
    private static final Tier[] TIERS = {new Tier(5, 12, 100), new Tier(7, 17, 140),
            new Tier(9, 22, 180), new Tier(12, 30, 240)};
    private record Support(Player actor, BendingPlayer profile, int slot) {}
    private final List<Support> helpers = new ArrayList<>();

    public AirNation(Player player) { super(player); }

    @Override protected boolean prepare() {
        center = contact();
        return open(center);
    }

    private Tier tier() { return TIERS[helpers.size()]; }

    /** Called on a real flight sample. The AirBlast caller removes only a successfully donated shot. */
    public static boolean contribute(AirBlast blast, Location point) {
        var columns = getAbilities(AirNation.class);
        if (columns.isEmpty() || blast.getSource() != null || !blast.getPlayer().isSneaking()
                || !CastChecks.active(blast)) return false;
        Player actor = blast.getPlayer();
        if (TeamComboManager.busy(actor) || blast.getBendingPlayer().isOnCooldown("AirNation")) return false;
        for (AirNation column : columns) if (column.assisting(actor)) return false;
        for (AirNation column : columns) {
            // Never take a shot or stamina from a player who cannot increase the maximum tier.
            if (column.helpers.size() >= TIERS.length - 1 || column.center == null || column.center.getWorld() != point.getWorld()
                    || !column.holdingChannel()) continue;
            Vector inward = column.center.toVector().subtract(point.toVector());
            double y = -inward.getY();
            Tier size = column.tier();
            if (y < 0 || y > size.height || inward.setY(0).lengthSquared() > size.radius * size.radius
                    || inward.dot(blast.getDirection()) <= 0) continue;
            Support helper = new Support(actor, blast.getBendingPlayer(), actor.getInventory().getHeldItemSlot());
            if (!column.eligible(helper) || !column.open(point) || !column.reachable(point)
                    || RegionProtection.isRegionProtected(actor, point, column)
                    || !column.maintained() || !CastChecks.active(blast)
                    || !Stamina.payTeam(actor, actor, column, blast, null)) continue;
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
        if (!actor.isOnline() || !actor.isValid() || actor.isDead() || !actor.isSneaking()
                || actor.getWorld() != center.getWorld() || actor.getLocation().distanceSquared(center) > 32 * 32
                || helper.profile != BendingPlayer.getBendingPlayer(actor) || TeamComboManager.busy(actor)
                || actor.getInventory().getHeldItemSlot() != helper.slot || BendingListener.useBlocked(actor)
                || MultiAbilityManager.hasMultiAbilityBound(actor) || !helper.profile.canCurrentlyBendWithWeapons()
                || !actor.hasPermission("bending.ability.AirNation") || !helper.profile.canBendIgnoreCooldowns(getAbility("AirBlast"))
                || RegionProtection.isRegionProtected(actor, actor.getLocation(), this)
                || RegionProtection.isRegionProtected(actor, center, this)) return false;
        Player other = TeamComboManager.partner(actor);
        return other != null && other != actor || allied(actor);
    }

    @Override protected void advance(int tick) {
        helpers.removeIf(helper -> !eligible(helper));
        Tier size = tier();
        if (tick > size.ticks || !open(center)) { remove(); return; }
        Location middle = center.clone().add(0, size.height * .5, 0);
        int considered = 0;
        for (Entity entity : center.getWorld().getNearbyEntities(middle, size.radius, size.height * .5, size.radius)) {
            if (isRemoved()) break;
            if (!(entity instanceof LivingEntity target)) continue;
            Location at = target.getBoundingBox().getCenter().toLocation(center.getWorld());
            double x = at.getX() - center.getX(), z = at.getZ() - center.getZ(), y = at.getY() - center.getY();
            double distance = Math.hypot(x, z);
            if (distance > size.radius || y < 0 || y > size.height || !eligibleTarget(target)) continue;
            if (++considered > 128) break;
            if (!open(at) || !reachable(at) || AirShield.blocksAttack(this, center, at)) continue;
            double scale = 1 / Math.max(1, distance);
            Vector motion = new Vector(-.46 * x - .24 * z, 0, -.46 * z + .24 * x).multiply(scale);
            if (!target.isOnGround()) motion.setY(-.55);
            // A floor may stop the downward component without breaking the inward pull.
            if (motion.getY() < 0 && !CastChecks.canMove(this, target, motion)) motion.setY(0);
            if (push(target, motion)) target.setFallDistance(0);
        }
        spiral(tick, size.radius, size.height, true);
        if (tick == size.ticks) remove();
    }

    @Override protected boolean eligibleTarget(Entity target) {
        if (assisting(target) || !super.eligibleTarget(target)) return false;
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
        return target == player || target == partner() || BendingBoardManager.isTeammate(player, target)
                || !solo() && BendingBoardManager.isTeammate(partner(), target);
    }

    protected final boolean open(Location at) {
        return CastChecks.permitted(this, at) && (solo() || !RegionProtection.isRegionProtected(partner(), at, this))
                && at.getBlock().isPassable() && !at.getBlock().isLiquid() && !isRemoved();
    }

    protected final boolean reachable(Location at) {
        Location start = center.clone().add(0, .1, 0);
        return AirMovementRoute.clear(this, partner(), start, at.toVector().subtract(start.toVector()), .035);
    }

    protected boolean eligibleTarget(Entity target) {
        return target instanceof LivingEntity living && !(living instanceof ArmorStand) && enemy(living);
    }

    protected boolean permittedMotion(Entity target, Vector motion) {
        return CastChecks.canMove(this, target, motion)
                && (solo() || AirMovementRoute.permitted(this, partner(), target.getLocation(), motion));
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

    protected final void spiral(int tick, double radius, double height, boolean down) {
        if (isRemoved() || tick % 2 == 0) return;
        if (tick % 12 == 1) AirAbility.playAirbendingSound(center);
        for (int i = 0; i < 36; i++) {
            double t = i / 36.0 + tick * (down ? -.017 : .017);
            t -= Math.floor(t);
            double angle = tick * .19 + t * 5 + i % 3 * Math.PI * 2 / 3;
            // AirNation pulls across its full radius at every height. CycloneShield is spherical.
            double spread = down ? radius : radius * Math.sqrt(4 * t * (1 - t));
            Location at = center.clone().add(spread * Math.cos(angle), (down ? t : t - .5) * height, spread * Math.sin(angle));
            if (open(at)) AirAbility.playAirbendingParticles(at, 2, .12, .09, .12);
        }
    }
}
