package com.projectsevenhavens.airbending;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.Set;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.airbending.combo.WindCombos;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** Lift once, steer the airborne target for eight ticks, then observe its native flight. */
public final class AirSlam extends AirAbility implements ComboAbility {
    private LivingEntity target;
    private RaiseEarth pillar;
    private Block impact;
    private Location face;
    private Location previous;
    private EffectTravel.Flight gust;
    private long lifted;
    private boolean collided;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute("Power") private double power;
    @Attribute("CollisionDamage") private double collisionDamage;
    @Attribute("CollisionSelfDamage") private double selfDamage;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private AirWallImpact wall;

    public AirSlam(Player player) {
        super(player);
        WindCombos.open(this, this::lift);
    }

    private void lift() {
        if (hasAbility(player, AirSlam.class)) return;
        Location eye = GeneralMethods.getBendingEye(player);
        range = Wilds.number(this, "range", 7);
        power = Wilds.number(this, "power", 7);
        cooldown = Wilds.cooldown(this, 2000);
        collisionDamage = Wilds.number(this, "collision-damage", 2);
        selfDamage = Wilds.number(this, "collision-self-damage", 1);
        if (power <= 0 || range <= 0 || !CastChecks.permitted(this, eye)) return;
        start(false);
        if (!CastChecks.active(this)) return;
        range = Math.clamp(range, 0, 32);
        Location end = eye.clone().add(eye.getDirection().multiply(range));
        for (var entity : ProjectileContact.between(this, eye, end, .15)) {
            if (entity instanceof LivingEntity living && GustContact.movable(this, living)
                    && GustContact.exposed(this, eye, living)) {
                target = living;
                break;
            }
        }
        if (target == null && !aimAtPillar(eye)) { remove(); return; }
        gust = new EffectTravel.Flight(eye, 1.15);
        previous = eye;
    }

    // Let the same travelling gust strike a partner's raised block without requiring a mob.
    private boolean aimAtPillar(Location eye) {
        if (TeamLinks.partner(player.getUniqueId()) == null) return false;
        Block cell = BlockSource.aimed(player, range);
        RaiseEarth column = cell == null ? null : TeamContact.slamColumn(player, cell);
        if (column == null || !TeamLinks.linked(player, column.getPlayer())) return false;
        var hit = cell.rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER);
        if (hit == null || eye.toVector().distanceSquared(hit.getHitPosition()) < .01) return false;
        pillar = column;
        impact = cell;
        face = hit.getHitPosition().subtract(eye.getDirection().multiply(.005)).toLocation(eye.getWorld());
        return true;
    }

    private void strikePillar() {
        if (getRunningTicks() > 40 || !CastChecks.maintain(this, false)
                || !TeamLinks.linked(player, pillar.getPlayer()) || !pillar.liveRaisedCell(impact)
                || !gust.advance(this, face) || !GustContact.clear(this, previous, gust.head(), 0)) {
            remove();
            return;
        }
        previous = gust.head();
        GustContact.cloud(previous, 4, .095);
        if (!gust.arrived()) return;
        Location center = impact.getLocation().add(.5, .5, .5);
        if (CastChecks.permitted(this, center) && TeamContact.awaitingSlam(player, center) && WindCombos.commit(this)) {
            bPlayer.addCooldown(this);
            TeamContact.sample(this, center);
        }
        remove();
    }

    private void catchTarget() {
        Location eye = GeneralMethods.getBendingEye(player);
        Location center = GustContact.center(target);
        if (getRunningTicks() > 40 || eye.distanceSquared(center) > (range + 1) * (range + 1)
                || !GustContact.exposed(this, eye, target) || !gust.advance(this, center)
                || !GustContact.clear(this, previous, gust.head(), .02)) { remove(); return; }
        previous = gust.head();
        GustContact.cloud(previous, 4, .095);
        if (!gust.arrived()) return;
        gust = null;
        lifted = getRunningTicks();
        // The velocity hook may veto the lift or move its subject. Neither case spends stamina.
        if (!CastChecks.active(this) || !GeneralMethods.tryLiftGroup(this, Set.of(target), new Vector(0, 2, 0),
                (entity, lift) -> entity == target && CastChecks.active(this) && GustContact.movable(this, target)
                        && previous.getWorld() == target.getWorld() && GustContact.center(target).distanceSquared(previous) < 1e-6
                        && GustContact.exposed(this, eye, target) && AirMovementRoute.permitsImpulse(this, target, lift)
                        && CastChecks.canMove(this, target, new Vector(0, .1, 0)),
                () -> WindCombos.commit(this))) {
            remove();
            return;
        }
        bPlayer.addCooldown(this);
    }

    @Override public void progress() {
        if (pillar != null) { strikePillar(); return; }
        long age = getRunningTicks() - lifted;
        if (age > 600 || !CastChecks.maintain(this, false) || !GustContact.movable(this, target)
                || previous.getWorld() != target.getWorld()
                || target.getLocation().distanceSquared(player.getLocation()) > 128 * 128) {
            remove();
            return;
        }
        if (gust != null) { catchTarget(); return; }
        Location center = GustContact.center(target);
        if (previous.distanceSquared(center) > 64 || !GustContact.clear(this, previous, center, .02)) {
            remove();
            return;
        }
        if (age > 1 && age <= 9) {
            Location eye = GeneralMethods.getBendingEye(player);
            Vector force = eye.getDirection().setY(.05).multiply(Math.clamp(power, 0, 32));
            if (!WindImpulse.push(this, target, force, () -> CastChecks.maintain(this, false), () -> true)) {
                remove();
                return;
            }
            target.setFallDistance(0);
            if (age == 9) wall = AirWallImpact.observe(this, target, target.getVelocity(), 0);
        }
        if (age <= 8) {
            Location at = target.getLocation();
            if (reactAt(at, target.getVelocity()) || isRemoved()) { remove(); return; }
            GustContact.cloud(at, 10, .12);
        }
        boolean flight = age > 1 && !collided && Wilds.flag(this, "mob-collisions", true) && !target.isOnGround();
        if (flight) checkCollision(center);
        previous = center;
        if (wall != null && !wall.advance()) wall = null;
        if (age >= 9 && wall == null && (!flight || collided)) remove();
    }

    /** At most one secondary body impact, even if the victim sweeps through a crowd. */
    private void checkCollision(Location center) {
        int count = 0;
        for (var entity : ProjectileContact.between(this, previous, center, 2)) {
            if (++count > 128 || isRemoved()) return;
            if (!(entity instanceof LivingEntity other) || other == target || !GustContact.movable(this, other)
                    || !GustContact.exposed(this, center, other)) continue;
            Vector motion = target.getVelocity();
            Vector separation = other.getLocation().toVector().subtract(target.getLocation().toVector());
            double damage = Math.clamp(collisionDamage, 0, 1000);
            if (damage > 0 && !DamageHandler.damageEntityConfirmed(other, damage, this)) continue;
            collided = true;
            if (isRemoved()) return;
            if (GustContact.movable(this, other)) {
                GustContact.push(this, other, motion.clone().multiply(.125).add(separation.multiply(2)), () -> true);
            }
            if (!GustContact.movable(this, target) || isRemoved()) return;
            double self = Math.clamp(selfDamage, 0, 1000);
            if (self == 0 || DamageHandler.damageEntityConfirmed(target, self, this)) {
                GustContact.push(this, target, motion.multiply(.5), () -> true);
            }
            if (!isRemoved()) GustContact.cloud(center, 10, .55);
            return;
        }
    }

    @Override public void remove() {
        if (wall != null) {
            wall.finish();
            wall = null;
        }
        super.remove();
    }

    @Override public Object createNewComboInstance(Player player) { return new AirSlam(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "AirSlam"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, 2000); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public Location getLocation() { return previous; }
    @Override public ElementalPart elementAt(Location at) { return ElementalPart.WIND; }
}
