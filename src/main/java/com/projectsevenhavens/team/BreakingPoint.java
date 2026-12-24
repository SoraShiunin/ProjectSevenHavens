package com.projectsevenhavens.team;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.chiblocking.FlyingKick;
import com.projectsevenhavens.chiblocking.RapidPunch;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;

/** The struck Catapult scar sends a ridge to the Chi rider, who controls the airborne kick. */
public final class BreakingPoint extends CooperativeMove {
    private static final double FOOT_RADIUS = .34;
    private final Set<UUID> hit = new HashSet<>();
    private final DisplayMotion motion = new DisplayMotion();
    private BlockDisplay ridge;
    private List<Location> path;
    private int cursor, flightTicks;
    private Location front, lastFoot;
    private BendingPlayer rider;
    private CoreAbility kick;
    private double speed, damage;
    private boolean launched, airborne, kicking, pressing;

    public BreakingPoint(Player player) {
        super(player);
    }

    @Override protected boolean prepare() {
        // The Catapult player has already left the ground and may be far from takeoff.
        front = contact();
        return ground(front) != null;
    }

    @Override protected boolean activate() {
        Player chi = partner();
        rider = BendingPlayer.getBendingPlayer(chi);
        kick = getAbility(FlyingKick.class);
        if (rider == null || kick == null || !canKick()) {
            hint(chi, "FlyingKick must be ready");
            return false;
        }
        speed = Math.clamp(AvatarState.referenceValue(rider, "Power", Wilds.number(kick, "launch", 1.85)), 0, 5);
        damage = AvatarState.referenceValue(rider, "Damage", Wilds.number(kick, "damage", 2));
        if (!(speed > 0) || !Double.isFinite(damage) || damage <= 0) return false;
        if (!SurfaceMark.grounded(chi) || !plan(front, chi.getLocation())
                || !CastChecks.canMove(this, chi, lift(chi))) {
            hint(chi, "Stand on connected earth with room to launch");
            return false;
        }
        return true;
    }

    private void hint(Player recipient, String message) {
        ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.TEXT, message), recipient);
    }

    private boolean canKick() {
        Player chi = rider.getPlayer();
        return !isRemoved() && BendingPlayer.getBendingPlayer(chi) == rider
                && !hasAbility(chi, FlyingKick.class) && !hasAbility(chi, RapidPunch.class)
                && rider.canBendIgnoreBinds(kick) && !isRemoved();
    }

    /** Check the full lane before payment. Recheck each surface when the wave actually reaches it. */
    private boolean plan(Location start, Location goal) {
        if (goal.getWorld() != start.getWorld() || start.distanceSquared(goal) > 32 * 32 || ground(start) == null)
            return false;
        Vector span = goal.toVector().subtract(start.toVector()).setY(0);
        int samples = Math.max(4, (int) Math.ceil(span.length() / .35));
        path = new ArrayList<>(samples + 1);
        path.add(start);
        Location previous = start;
        for (int i = 1; i <= samples; i++) {
            Location next = start.clone().add(span.clone().multiply(i / (double) samples));
            // Follow one-block steps, never tunnel under a wall or jump a gap.
            int y = Location.locToBlock(previous.getY() + .9999);
            for (; y >= Location.locToBlock(previous.getY() - 1.05); y--) {
                next.setY(y);
                if (!allowed(next)) return false;
                double top = GeneralMethods.collisionTop(next.getBlock(), next);
                if (!Double.isFinite(top)) continue;
                next.setY(top);
                break;
            }
            if (Math.abs(next.getY() - previous.getY()) > 1.001 || ground(next) == null
                    || GeneralMethods.crossesClosedCorner(previous, next)) return false;
            path.add(next);
            previous = next;
        }
        return previous.distanceSquared(goal) < .004;
    }

    private boolean allowed(Location at) {
        Player chi = partner();
        return CastChecks.permitted(this, at) && (chi == null || chi == player
                || chi.getWorld() == at.getWorld() && !RegionProtection.isRegionProtected(chi, at, this))
                && !isRemoved() && BlockSource.loaded(at);
    }

    private Block ground(Location feet) {
        Location under = feet.clone().subtract(0, .05, 0);
        if (!allowed(feet) || !allowed(under)) return null;
        Block floor = under.getBlock();
        Block above = feet.getBlock();
        if (!floor.getType().isSolid() || EarthAbility.isWater(floor.getBlockData()) || above.isLiquid()
                || !above.equals(floor) && !above.isPassable()
                || Math.abs(GeneralMethods.collisionTop(floor, feet) - feet.getY()) > .06
                || (TempBlock.isTempBlock(floor) || TempBlock.hasRecoveryRecord(floor)) && !EarthLayers.settledSource(floor)
                || !EarthAbility.isEarthbendable(player, getName(), floor)) return null;
        return floor;
    }

    private static void rubble(Location at, Block floor, int count, double height) {
        at.getWorld().spawnParticle(Particle.BLOCK, at.clone().add(0, height, 0), count,
                .25, height * .5, .25, .02, floor.getBlockData());
    }

    /** A tilted slice of local earth rides the crest. It never replaces a real block. */
    private void crest(Block floor) {
        boolean arrived = cursor == path.size();
        Location center = front.clone().add(0, arrived ? .26 : .04, 0);
        if (!allowed(center)) return;
        if (ridge == null) {
            ridge = MovingBlock.spawn(this, center, floor.getBlockData(), .6f);
            if (ridge == null) return;
            Vector direction = path.getLast().toVector().subtract(path.getFirst().toVector());
            if (direction.lengthSquared() < .001) direction = CastChecks.horizontal(partner());
            float yaw = (float) Math.atan2(direction.getX(), direction.getZ());
            MovingBlock.pose(ridge, 1.15f, .52f, .9f, new Quaternionf().rotationY(yaw).rotateX(-.42f));
            motion.launched();
        } else if (arrived || motion.due()) {
            if (MovingBlock.move(this, ridge, center)) ridge.setBlock(floor.getBlockData());
            else clearRidge();
        }
    }

    private void clearRidge() {
        if (ridge != null) ridge.remove();
        ridge = null;
    }

    @Override protected void advance(int tick) {
        Player chi = partner();
        if (!launched) {
            if (tick == 1) hint(chi, "Stay on the ridge and face the launch direction");
            for (int i = 0; i < 2 && cursor < path.size(); i++) {
                front = path.get(cursor++);
                Block floor = ground(front);
                if (floor == null) { remove(); return; }
                rubble(front, floor, 10, .2);
                if (cursor % 6 == 1) front.getWorld().playSound(front, Sound.BLOCK_STONE_HIT, .7f, .8f);
                if (i == 1 || cursor == path.size()) crest(floor);
            }
            if (!isRemoved() && cursor == path.size()) launch(chi);
            return;
        }
        if (++flightTicks == 4) clearRidge();
        if (flightTicks > 24 || !mobile(chi) || !rider.canBendIgnoreBindsCooldowns(kick)) {
            remove();
            return;
        }
        if (!chi.isOnGround()) airborne = true;
        if (kicking) sweep(chi);
        else if (airborne && !chi.isOnGround() && flightTicks % 5 == 0) prompt(chi);
        if (chi.isOnGround() && (airborne || flightTicks > 4)) remove();
    }

    private boolean mobile(Player chi) {
        return chi.getWorld() == front.getWorld() && !chi.isFlying() && !chi.isGliding() && !chi.isInsideVehicle()
                && !chi.isSwimming() && !chi.isInWater() && !chi.isClimbing() && allowed(chi.getLocation());
    }

    private static Vector lift(Player chi) {
        return CastChecks.horizontal(chi).multiply(.6).setY(.6);
    }

    private void launch(Player chi) {
        Location feet = chi.getLocation();
        if (!SurfaceMark.grounded(chi) || feet.getWorld() != front.getWorld() || Math.abs(feet.getY() - front.getY()) > .06
                || !BoundingBox.of(front, .5, .06, .5).overlaps(chi.getBoundingBox())
                || ground(feet) == null || !canKick() || !impulse(chi, lift(chi), true)) {
            if (!isRemoved()) hint(chi, "Launch missed · stay on the ridge with a clear path");
            remove();
            return;
        }
        launched = true;
        rubble(front, front.clone().subtract(0, .05, 0).getBlock(), 32, .45);
        front.getWorld().playSound(front, Sound.BLOCK_STONE_BREAK, 1, .7f);
        prompt(chi);
    }

    private void prompt(Player chi) {
        hint(chi, "Aim and punch in the air for FlyingKick");
    }

    private boolean impulse(Player chi, Vector velocity, boolean rising) {
        Location origin = chi.getLocation();
        return CastChecks.canMove(this, chi, velocity) && GeneralMethods.tryDirectMotion(this, chi, velocity,
                (body, adjusted) -> body == chi && adjusted.lengthSquared() > .0001 && canKick()
                        && mobile(chi) && (rising ? adjusted.getY() > 0 && SurfaceMark.grounded(chi)
                            && ground(front) != null && ground(origin) != null : !chi.isOnGround())
                        && CastChecks.canMove(this, chi, adjusted) && CastChecks.active(this)
                        && chi.getWorld() == origin.getWorld() && chi.getLocation().distanceSquared(origin) < .000001);
    }

    @Override protected boolean acceptsPunch(Player actor) {
        return actor == partner() && launched && !kicking && !pressing && !actor.isOnGround();
    }

    @Override protected void trigger(Player actor) {
        pressing = true;
        try {
            if (!mobile(actor) || !canKick()) return;
            // The player supplies the aim. Limit upward lift so the kick cannot become a second catapult.
            Vector kickMotion = GeneralMethods.getBendingEye(actor).getDirection().multiply(speed);
            kickMotion.setY(Math.min(.16, kickMotion.getY()));
            if (!impulse(actor, kickMotion, false)) {
                if (!isRemoved()) hint(actor, "Path blocked · aim again and punch");
                return;
            }
            airborne = kicking = true;
            lastFoot = foot(actor);
            actor.getWorld().playSound(lastFoot, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 1.25f);
            hint(actor, "FlyingKick!");
        } finally {
            pressing = false;
        }
    }

    private static Location foot(Player chi) {
        return chi.getLocation().add(0, FOOT_RADIUS + .01, 0);
    }

    /** Only the visible foot trail deals damage, including the final segment on landing. */
    private void sweep(Player chi) {
        Location from = lastFoot;
        Location to = foot(chi);
        Vector travel = to.toVector().subtract(from.toVector());
        if (travel.lengthSquared() > 25 || !AirMovementRoute.clear(this, chi, from, travel, FOOT_RADIUS)) {
            remove();
            return;
        }
        lastFoot = to;
        int samples = Math.max(1, (int) Math.ceil(travel.length() / .25));
        for (int i = 1; i <= samples; i++) {
            Location at = from.clone().add(travel.clone().multiply(i / (double) samples));
            at.getWorld().spawnParticle(Particle.ENCHANTED_HIT, at, 4, .17, .17, .17, 0);
        }
        for (var body : ProjectileContact.between(this, from, to, FOOT_RADIUS)) {
            if (isRemoved() || hit.size() >= 128 || chi.getWorld() != to.getWorld()
                    || foot(chi).distanceSquared(to) > .000001) return;
            if (!(body instanceof LivingEntity victim) || hit.contains(body.getUniqueId()) || !enemy(victim)
                    || !Wilds.hostile(kick, chi, victim) || isRemoved()
                    || !ProjectileContact.touches(from, to, FOOT_RADIUS, victim.getBoundingBox())) continue;
            hit.add(victim.getUniqueId());
            DamageHandler.damageEntity(victim, chi, damage, this);
        }
    }

    @Override protected void cleanup() {
        clearRidge();
        if (kicking && BendingPlayer.getBendingPlayer(rider.getPlayer()) == rider) {
            rider.addCooldown(kick, Math.round(AvatarState.referenceValue(rider, "Cooldown", Wilds.cooldown(kick, 4000))));
        }
    }

    @Override public Location getLocation() {
        if (launched) return rider.getPlayer().getLocation();
        if (front != null) return front.clone();
        return partner() == null ? super.getLocation() : contact();
    }
}
