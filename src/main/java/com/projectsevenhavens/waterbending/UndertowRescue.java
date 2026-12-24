package com.projectsevenhavens.waterbending;

import java.util.List;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.TeamComboAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** A straight current ending beside the bank. The caster cannot steer or switch riders. */
public final class UndertowRescue extends WaterAbility implements HeldTechnique, TeamComboAbility {
    private static final int SOLO_WINDOW = 200;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private double range, speed, length;
    private int charge, duration, slot;
    private Player rider;
    private Location shore, entry, end;
    private Vector towardShore;
    private long arrivedAt = -1, ridingSince = -1;
    private boolean closing, solo, released;

    public UndertowRescue(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            range = Math.clamp(Wilds.number(this, "range", 7), 1, 16);
            charge = Math.clamp(Wilds.ticks(this, "charge", 10), 1, 100);
            duration = Math.clamp(Wilds.ticks(this, "duration", 24), 1, 100);
            speed = Math.clamp(Wilds.number(this, "speed", .35), .01, .35);
            cooldown = Wilds.cooldown(this, 9000);
            slot = player.getInventory().getHeldItemSlot();
            shore = player.getLocation();
            if (!SurfaceMark.grounded(player) || !CastChecks.permitted(this, shore)) return;
            rider = aimed();
            if (rider == null) {
                if (!TeamComboManager.canSolo(player)) return;
                Block mark = BlockSource.aimed(player, range);
                if (mark == null) return;
                solo = true;
                rider = player;
                entry = mark.getLocation().add(.5, .25, .5);
                if (!naturalWater(entry)) return;
            } else {
                if (!swimming()) return;
                entry = rider.getLocation();
            }
            if (!markLane() || !clearLane() || !Stamina.canAffordActivation(player, this)) return;
            start(false);
            if (!solo && CastChecks.active(this) && TeamComboManager.teammates(player, rider)) {
                rider.sendMessage(UiColors.LINK + "Undertow Rescue will pull you toward shore. Swim aside or Sneak to opt out.");
            }
        });
    }

    private Player aimed() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector direction = eye.getDirection();
        double distance = BlockSource.openReach(eye, direction, range);
        if (distance <= 0) return null;
        var hit = eye.getWorld().rayTraceEntities(eye, direction, distance, .12,
                entity -> entity instanceof Player other && other != player && player.canSee(other)
                        && other.getGameMode() != GameMode.SPECTATOR);
        return hit != null && hit.getHitEntity() instanceof Player other ? other : null;
    }

    private boolean swimming() {
        if (!rider.isOnline() || !rider.isValid() || rider.isDead() || rider.getWorld() != shore.getWorld()
                || !rider.isInWater() || !rider.isSwimming() && rider.isOnGround()
                || rider.isInsideVehicle() || !rider.getPassengers().isEmpty() || rider.isFlying()
                || rider.isGliding() || rider.isRiptiding() || rider.isSneaking()
                || rider.hasMetadata("NPC")
                || rider.hasMetadata("BendingImmunity") || rider.hasMetadata("BendingMovementImmunity")
                || MovementHandler.isStopped(rider)
                || !(solo ? TeamComboManager.canSolo(player) : TeamComboManager.teammates(player, rider))) return false;
        var profile = BendingPlayer.getBendingPlayer(rider);
        return profile == null || !profile.isParalyzed() && !profile.isBloodbent() && !profile.isControlledByMetalClips();
    }

    /** Keep the swimmer at least a half-width short of the bank, including diagonal approaches. */
    private boolean markLane() {
        Location support = shore.clone().subtract(0, .05, 0);
        int bankHeight = support.getBlockY() - entry.getBlockY();
        if (!CastChecks.permitted(this, support) || bankHeight < 0 || bankHeight > 1
                || shore.distanceSquared(entry) > range * range) return false;
        Vector bank = support.getBlock().getLocation().add(.5, 0, .5).toVector();
        towardShore = bank.subtract(entry.toVector()).setY(0);
        double distance = towardShore.length();
        if (distance < 1) return false;
        towardShore.multiply(1 / distance);
        double normal = Math.max(Math.abs(towardShore.getX()), Math.abs(towardShore.getZ()));
        double half = rider.getWidth() * .5;
        for (double inset = (.5 + half + .08) / normal; inset <= 1.5; inset += .1) {
            length = distance - inset;
            if (length < .25) return false;
            end = entry.clone().add(towardShore.clone().multiply(length));
            if (wetFootprint(BoundingBox.of(end.toVector(), half, .01, half))) return true;
        }
        return false;
    }

    private boolean naturalWater(Location at) {
        if (!CastChecks.permitted(this, at) || !solo && RegionProtection.isRegionProtected(rider, at, this)) return false;
        Block block = at.getBlock();
        return block.getType() == Material.WATER && block.getBlockData() instanceof Levelled level
                && level.getLevel() == 0 && !TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block);
    }

    private boolean wetFootprint(BoundingBox swept) {
        for (int x = Location.locToBlock(swept.getMinX()); x <= Location.locToBlock(swept.getMaxX()); x++)
            for (int z = Location.locToBlock(swept.getMinZ()); z <= Location.locToBlock(swept.getMaxZ()); z++)
                if (!naturalWater(new Location(entry.getWorld(), x + .5, entry.getBlockY() + .5, z + .5))) return false;
        return true;
    }

    /** Check the full swim corridor, including corners crossed by the rider's current pose. */
    private boolean clearLane() {
        return clearLane(solo && ridingSince < 0);
    }

    private boolean clearLane(boolean preview) {
        Location feet = rider.getLocation();
        if (feet.getWorld() != entry.getWorld()) return false;
        if (!preview && (feet.getBlockY() != entry.getBlockY() || !naturalWater(feet))) return false;
        int count = (int) Math.ceil(length / .4);
        Vector step = towardShore.clone().multiply(length / count);
        // The solo opener is still on shore. Preview at the water's height, then validate
        // the swimmer's real position and pose before charging for the ride.
        Vector shift = entry.toVector().subtract(feet.toVector());
        if (!preview) shift.setY(0);
        var box = rider.getBoundingBox().clone().shift(shift);
        for (int i = 0; i < count; i++) {
            var swept = box.clone().expandDirectional(step.getX(), 0, step.getZ()).expand(-.0001);
            if (!wetFootprint(swept) || !CastChecks.clearBody(this, rider, swept, null)) return false;
            box.shift(step);
        }
        return !isRemoved();
    }

    private boolean channel() {
        if (!CastChecks.maintain(this, true) || player.getWorld() != shore.getWorld()
                || player.getInventory().getHeldItemSlot() != slot) return false;
        Location support = shore.clone().subtract(0, .05, 0);
        if (!CastChecks.permitted(this, support)) return false;
        if (solo) {
            if (!TeamComboManager.canSolo(player) || !support.getBlock().getType().isSolid()
                    || Math.abs(GeneralMethods.collisionTop(support.getBlock(), shore) - shore.getY()) >= .06) return false;
            if (released) {
                if (ridingSince >= 0) return swimming() && clearLane();
                return player.getLocation().distanceSquared(shore) <= (range + 1) * (range + 1)
                        && (getRunningTicks() % 5 != 0 || clearLane());
            }
        }
        return player.isSneaking() && player.getLocation().distanceSquared(shore) <= .04
                && SurfaceMark.grounded(player) && (solo || swimming()) && clearLane();
    }

    private boolean waiting() {
        return (solo || rider.getLocation().getBlock().equals(entry.getBlock()) && inLane() && player.hasLineOfSight(rider))
                && !bPlayer.isOnCooldown(this) && Stamina.canAffordActivation(player, this);
    }

    private boolean inFoam() {
        return released && swimming() && rider.getLocation().getBlockY() == entry.getBlockY() && inLane();
    }

    private boolean inLane() {
        Vector offset = rider.getLocation().toVector().subtract(entry.toVector()).setY(0);
        double along = offset.dot(towardShore);
        return along >= -.5 && length - along >= .25 && offset.lengthSquared() - along * along <= .25;
    }

    private boolean acceptRide() {
        if (ridingSince >= 0 || !TeamComboManager.linked(this, rider) || !channel() || !waiting()) return false;
        if (solo) {
            if (!inFoam()) return false;
            // Join anywhere along the foam. Keep the original bank and never snap to the far end.
            entry = rider.getLocation();
            towardShore = end.toVector().subtract(entry.toVector()).setY(0);
            length = towardShore.length();
            if (length < .25 || length > range) return false;
            towardShore.multiply(1 / length);
            if (!clearLane(false)) return false;
        }
        if (!CastChecks.pay(this)) return false;
        ridingSince = getCurrentTick();
        bPlayer.addCooldown(this);
        return !isRemoved();
    }

    @Override public void progress() {
        if (getRunningTicks() == 0) return;
        if (!channel() || arrivedAt >= 0 && !TeamComboManager.linked(this, rider)) { remove(); return; }
        if (ridingSince >= 0) {
            if (getCurrentTick() - ridingSince >= duration || !carry()) remove();
            return;
        }
        if (!waiting()) { remove(); return; }
        long age = getRunningTicks() - charge;
        // The solo water mark is fixed on press, before crouching lowers the eye.
        if (age <= 0 && !solo && aimed() != rider) { remove(); return; }
        if (arrivedAt < 0) {
            double reach = EffectTravel.reach(age, WaterPace.UTILITY.scale(1), length);
            foam(reach, 4);
            if (reach < length) return;
            if (!TeamComboManager.connect(this, rider)) { remove(); return; }
            arrivedAt = getCurrentTick();
            if (solo) player.sendMessage(UiColors.LINK + "Release Sneak and swim into the foam within " + SOLO_WINDOW / 20 + " seconds.");
        }
        if (solo && getCurrentTick() - arrivedAt > SOLO_WINDOW) { remove(); return; }
        if (solo && !inFoam()) {
            if (getRunningTicks() % 5 == 0) {
                for (double d = 0; d < length; d += .6) foam(d, 1);
                foam(length, 2);
            }
            return;
        }
        if (!acceptRide()) remove();
    }

    private void foam(double fromBank, int count) {
        Location point = end.clone().subtract(towardShore.clone().multiply(fromBank));
        point.setY(entry.getBlockY() + .98);
        point.getWorld().spawnParticle(Particle.SPLASH, point, count, .06, .025, .06, .015);
    }

    private boolean carry() {
        Location feet = rider.getLocation();
        Vector offset = feet.toVector().subtract(entry.toVector()).setY(0);
        double along = offset.dot(towardShore);
        double remaining = length - along;
        if (remaining <= .08 || along < -.5 || offset.lengthSquared() - along * along > .5 * .5) return false;
        // Preserve buoyancy and lateral input. Swimming across the lane lets the rider break away.
        Vector velocity = rider.getVelocity();
        double current = velocity.dot(towardShore);
        double add = Math.min(speed, Math.min(remaining, speed) - current);
        if (add <= 0) return true;
        Vector motion = velocity.add(towardShore.clone().multiply(add));
        Location next = feet.clone().add(motion);
        var swept = rider.getBoundingBox().clone().expandDirectional(motion.getX(), 0, motion.getZ());
        if (next.getBlockY() != entry.getBlockY() || !wetFootprint(swept)
                || !CastChecks.canMove(this, rider, motion)) return false;
        Vector expected = motion.clone();
        if (!GeneralMethods.tryDirectMotion(this, rider, motion, (actor, actual) ->
                actor == rider && actual.equals(expected) && TeamComboManager.linked(this, rider)
                && channel() && rider.getLocation().distanceSquared(feet) < .000001
                && wetFootprint(swept) && CastChecks.canMove(this, rider, actual))) return false;
        foam(Math.min(length, remaining), 3);
        return true;
    }

    public void interrupt() { remove(); }

    @Override public List<String> soloInstructions() {
        return List.of("Use /b teamcombo solo and select UndertowRescue.",
                "From the bank, aim at open natural water clear of players. Hold Sneak until the foam reaches the mark, then release.",
                "Stay on this slot and swim into the foam within " + SOLO_WINDOW / 20 + " seconds. It picks you up automatically.",
                "Pickup spends stamina and starts the cooldown. Sneak to cancel.");
    }

    @Override public void release() {
        if (solo && arrivedAt >= 0 && TeamComboManager.canSolo(player)) released = true;
        else remove();
    }

    @Override public void remove() {
        if (closing || isRemoved() || player == null) return;
        closing = true;
        TeamComboManager.end(this);
        super.remove();
    }

    @Override public boolean holding() { return true; }
    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public String getName() { return "UndertowRescue"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return end == null ? null : end.clone(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
}
