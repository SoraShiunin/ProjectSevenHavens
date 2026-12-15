package com.projectsevenhavens.waterbending.blood;

import java.util.ArrayList;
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
        return attacker == body && recipient == target;
    }

    void advance(List<Hold> group, double range, boolean guiding, boolean fighting) {
        if (guiding) arrange(group, range);
        boolean strike = fighting && CoreAbility.getCurrentTick() >= nextStrike;
        if (strike) nextStrike = CoreAbility.getCurrentTick() + Math.clamp(Wilds.ticks(cast, "fight-interval", 20), 1, 1200);
        for (Hold hold : group) {
            LivingEntity body = hold.body;
            if (BloodControl.owner(body) != cast) continue;
            if (body instanceof Mob mob && mob.getTarget() != null) {
                boolean previous = mob.getTarget() == hold.previous;
                mob.setTarget(null);
                if (previous && mob.getTarget() == null) hold.clearedTarget = true;
            }
            if (!cast.valid(hold)) {
                if (BloodControl.owner(body) == cast) BloodControl.releaseBody(body);
                continue;
            }
            Vector velocity = fighting ? pursue(hold, strike) : steer(hold);
            if (BloodControl.owner(body) != cast) continue;
            // Native mobs can retain a small falling speed while standing on a solid floor.
            if (velocity.getY() < 0 && body.isOnGround()) velocity.setY(0);
            Location from = body.getLocation();
            if (!CastChecks.canMove(cast, body, velocity) || !GeneralMethods.trySetVelocity(cast, body, velocity,
                    (affected, actual) -> affected == body && cast.valid(hold) && body.getWorld() == from.getWorld()
                            && body.getLocation().distanceSquared(from) < .000001 && CastChecks.canMove(cast, body, actual)
                            && BloodControl.owner(body) == cast)) {
                if (BloodControl.owner(body) == cast) BloodControl.releaseBody(body);
                continue;
            }
            body.setFallDistance(0);
            AirAbility.breakBreathbendingHold(body);
            if (body instanceof Player player && BloodControl.owner(body) == cast
                    && cast.getRunningTicks() % 10 == 0 && !cast.struggling(player)) {
                ChatUtil.sendActionBar(UiColors.NEGATIVE + "Held by BloodControl", player);
            }
        }
    }

    private Vector steer(Hold hold) {
        Vector delta = hold.anchor.toVector().subtract(hold.body.getLocation().toVector());
        double distance = delta.length();
        Vector motion = distance > .12
                ? delta.multiply(WaterPace.ATTACK.scale(Math.min(.5, distance * .35)) / distance) : new Vector();
        if (hold.body.hasGravity()) motion.setY(motion.getY() + .0784);
        return motion;
    }

    private void arrange(List<Hold> group, double range) {
        Location eye = GeneralMethods.getBendingEye(cast.getPlayer());
        Vector aim = eye.getDirection();
        Vector forward = aim.clone().setY(0);
        if (forward.lengthSquared() < 1e-8) forward.setZ(1);
        forward.normalize();
        Vector side = new Vector(forward.getZ(), 0, -forward.getX());
        double spacing = group.stream().mapToDouble(hold -> hold.body.getWidth() + .25).reduce(1.25, Math::max);
        int columns = (int) Math.ceil(Math.sqrt(group.size()));
        var offsets = new ArrayList<Vector>();
        Vector mean = new Vector();
        for (int i = 0; i < group.size(); i++) {
            Vector offset = side.clone().multiply(i % columns * spacing).add(forward.clone().multiply(i / columns * spacing));
            mean.add(offset);
            offsets.add(offset);
        }
        mean.multiply(1d / group.size());
        double spread = 0;
        for (Vector offset : offsets) spread = Math.max(spread, offset.subtract(mean).length());
        double distance = Math.min(Math.clamp(Wilds.number(cast, "distance", 6), 1, range), Math.max(1, range - spread - 1.7));
        Location center = eye;
        for (double d = .25; d <= distance; d += .25) {
            Location next = eye.clone().add(aim.clone().multiply(d));
            if (!BloodTargets.clear(cast, center, next)) break;
            center = next;
        }
        for (int i = 0; i < group.size(); i++) {
            Location desired = center.clone().add(offsets.get(i));
            Hold hold = group.get(i);
            hold.anchor = BloodTargets.clear(cast, center, desired) ? desired : hold.body.getLocation();
        }
    }

    private Vector pursue(Hold hold, boolean strike) {
        LivingEntity body = hold.body;
        hold.anchor = body.getLocation();
        double radius = Math.clamp(Wilds.number(cast, "fight-range", 6), 1, 16);
        double best = radius * radius;
        LivingEntity enemy = null;
        for (var entity : body.getNearbyEntities(radius, radius, radius)) {
            if (!(entity instanceof LivingEntity other) || other == body || other.getWorld() != hold.anchor.getWorld()) continue;
            double distance = hold.anchor.distanceSquared(other.getLocation());
            if (distance < best && opponent(body, other)) { best = distance; enemy = other; }
        }
        if (enemy == null) return new Vector();
        Vector flat = enemy.getLocation().toVector().subtract(hold.anchor.toVector()).setY(0);
        if (strike && best <= 2.5 * 2.5 && body.hasLineOfSight(enemy)) attack(hold, enemy);
        return best > 1.5 * 1.5 && flat.lengthSquared() > .1
                ? flat.normalize().multiply(WaterPace.ATTACK.scale(.22)).setY(body.getVelocity().getY()) : new Vector();
    }

    private boolean opponent(LivingEntity body, LivingEntity other) {
        if (other instanceof ArmorStand || BloodControl.held(other) || Bloodbending.isBloodbent(other)
                || !Wilds.hostile(cast, other) || !BloodTargets.clear(cast, BloodTargets.center(body), BloodTargets.center(other))) return false;
        if (body instanceof Player player) {
            if (!player.canSee(other) || BendingBoardManager.isTeammate(player, other)
                    || RegionProtection.isRegionProtected(player, other.getLocation(), cast)) return false;
        } else if (other instanceof Player player) {
            if (BendingBoardManager.isTeammate(player, body)) return false;
        } else {
            var team = Bukkit.getScoreboardManager().getMainScoreboard().getEntryTeam(body.getUniqueId().toString());
            if (team != null && team.hasEntry(other.getUniqueId().toString())) return false;
        }
        return true;
    }

    private void attack(Hold hold, LivingEntity target) {
        LivingEntity body = hold.body;
        double amount = Math.clamp(Wilds.number(cast, "fight-damage", 2), 0, 100);
        if (amount <= 0 || !cast.valid(hold)) return;
        // The controller owns the PSH check. Bukkit still sees the actual attacking body.
        var event = new AbilityDamageEntityEvent(target, cast, amount, false);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !Double.isFinite(event.getDamage()) || event.getDamage() <= 0 || event.getDamage() > 100
                || !cast.valid(hold) || !opponent(body, target)
                || body.getLocation().distanceSquared(target.getLocation()) > 2.5 * 2.5 || !body.hasLineOfSight(target)) return;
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
