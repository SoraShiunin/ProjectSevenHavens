package com.projectsevenhavens.team;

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
    private final BeamRope left = new BeamRope(this, 1), right = new BeamRope(this, 1);
    private LivingEntity target;
    private Location anchor;
    private double range;

    public BeifongAssault(Player player) { super(player); }

    public static boolean linked(MetalClips first, MetalClips last) {
        return first != null && TeamComboManager.partner(last.getPlayer()) == first.getPlayer()
                && !TeamComboManager.busy(last.getPlayer()) && !TeamComboManager.busy(first.getPlayer())
                && first.getPlayer().hasPermission("bending.ability.BeifongAssault")
                && last.getPlayer().hasPermission("bending.ability.BeifongAssault")
                && !first.getBendingPlayer().isOnCooldown("BeifongAssault")
                && !last.getBendingPlayer().isOnCooldown("BeifongAssault")
                && getConfig().getBoolean("TeamCombos.BeifongAssault.Enabled", true);
    }

    public static boolean catchTarget(MetalClips first, MetalClips last, LivingEntity victim, BooleanSupplier live) {
        if (!CastChecks.active(first) || !CastChecks.active(last) || !live.getAsBoolean()) return false;
        Player owner = first.getPlayer();
        BeifongAssault move = new BeifongAssault(owner);
        move.target = victim;
        Location hit = victim.getBoundingBox().getCenter().toLocation(victim.getWorld());
        if (!move.fuse(first, first.getBendingPlayer().getCurrentSlot(), last.getPlayer(), last, hit, hit,
                hit.toVector().subtract(owner.getEyeLocation().toVector()), () -> live.getAsBoolean()
                    && victim.getWorld() == hit.getWorld() && victim.getBoundingBox().contains(hit.toVector()))) return false;
        TeamContact.forget(owner);
        first.remove();
        if (last != first && !last.isRemoved()) last.remove();
        return true;
    }

    @Override protected boolean prepare() {
        range = CastChecks.number("Abilities.Earth.MetalClips.ControlRange", 20, 0, 48);
        for (BeifongAssault other : getAbilities(BeifongAssault.class))
            if (other != this && other.target == target) return false;
        anchor = target.getLocation().add(0, 1.4, 0);
        if (!solo()) {
            Location middle = player.getLocation().add(partner().getLocation()).multiply(.5);
            anchor.setX(middle.getX());
            anchor.setZ(middle.getZ());
        }
        return taut() && CastChecks.canMove(this, target, pull());
    }

    // Check both actual hand paths before the shared cast spends stamina or releases the clips.
    @Override protected boolean activate() {
        return taut() && cable(left, player, -.28, 0) && cable(right, partner(), .28, 0)
                && (solo() || AirMovementRoute.permitted(this, partner(), target.getLocation(), pull()));
    }

    private boolean flanking() {
        Vector center = target.getLocation().toVector();
        Vector a = player.getLocation().toVector().subtract(center).setY(0);
        Vector b = partner().getLocation().toVector().subtract(center).setY(0);
        // Require at least a right angle around the victim, irrespective of elevation.
        return a.lengthSquared() > .0001 && b.lengthSquared() > .0001 && a.dot(b) <= 0;
    }

    private boolean taut() {
        return target.isValid() && !target.isDead() && target.getWorld() == anchor.getWorld()
                && !target.isInvisible() && !target.hasMetadata("BendingImmunity")
                && !target.hasMetadata("BendingMovementImmunity") && enemy(target)
                && inReach(player) && (solo() || inReach(partner()) && flanking());
    }

    private boolean inReach(Player actor) {
        return actor.getWorld() == target.getWorld() && actor.canSee(target)
                && actor.getLocation().distanceSquared(target.getLocation()) <= range * range
                && actor.hasLineOfSight(target);
    }

    private Vector pull() {
        Vector step = anchor.toVector().subtract(target.getLocation().toVector()).multiply(.4);
        return step.lengthSquared() > .36 ? step.normalize().multiply(.6) : step;
    }

    @Override protected void advance(int tick) {
        if (tick > 40 || !taut() || !cable(left, player, -.28, tick) || !cable(right, partner(), .28, tick)) {
            remove();
            return;
        }
        Location before = target.getLocation();
        if (!GeneralMethods.trySetVelocity(this, target, pull(), (actual, step) ->
                actual == target && maintained() && taut() && step.lengthSquared() <= .360001
                && target.getLocation().equals(before) && CastChecks.canMove(this, target, step)
                && (solo() || AirMovementRoute.permitted(this, partner(), before, step)))) {
            remove();
            return;
        }
        target.setFallDistance(0);
    }

    private boolean cable(BeamRope rope, Player actor, double offset, int tick) {
        Location hand = actor.getEyeLocation().subtract(0, .35, 0);
        hand.add(CastChecks.horizontal(actor).rotateAroundY(-Math.PI / 2).multiply(offset));
        Location end = target.getBoundingBox().getCenter().toLocation(target.getWorld());
        Vector span = end.toVector().subtract(hand.toVector());
        if (hand.getWorld() != end.getWorld() || span.lengthSquared() < .0001
                || !AirMovementRoute.clear(this, partner(), hand, span, .05)
                || AirShield.blocksAttack(this, hand, end) || isRemoved()) return false;
        if (tick == 0) return true;
        rope.begin();
        boolean drawn = rope.segment(hand, end, Material.IRON_BLOCK, Material.IRON_BLOCK, Material.IRON_BLOCK, .075);
        rope.end();
        // A busy display pool must not break an otherwise clear cable.
        if (!drawn && !isRemoved() && tick % 5 == 1) {
            int dots = Math.clamp((int) Math.ceil(span.length() * 2), 2, 24);
            Vector step = span.multiply(1.0 / dots);
            var iron = Material.IRON_BLOCK.createBlockData();
            for (int i = 1; i < dots; i++)
                hand.getWorld().spawnParticle(Particle.BLOCK, hand.add(step), 1, 0, 0, 0, 0, iron);
        }
        return !isRemoved();
    }

    @Override protected void cleanup() {
        left.close();
        right.close();
    }
}
