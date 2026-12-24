package com.projectsevenhavens.airbending;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** A grounded sidestep. Its direction is sampled once, with no dodge immunity or vertical impulse. */
public final class SlipstreamStep extends AirAbility implements HeldTechnique {
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private double distance;
    private Location origin;
    private Vector direction;
    private static final int STRIDES = 4;

    public SlipstreamStep(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            origin = player.getLocation();
            if (!SurfaceMark.grounded(player) || !free()) return;
            distance = Math.clamp(Wilds.number(this, "distance", 2.5), .5, 2.5);
            cooldown = Wilds.cooldown(this, 4000);
            start(false);
            if (CastChecks.active(this)) launch();
        });
    }

    private boolean free() {
        return origin.getWorld() == player.getWorld() && !bPlayer.isBloodbent() && !bPlayer.isControlledByMetalClips()
                && !bPlayer.isParalyzed() && !player.isRiptiding() && !player.isInsideVehicle()
                && !player.isFlying() && !player.isGliding() && !player.isInWater()
                && CastChecks.permitted(this, player.getLocation());
    }

    @Override public boolean holding() { return false; }

    private void launch() {
        var keys = player.getCurrentInput();
        Vector forward = CastChecks.horizontal(player);
        int along = keys == null ? 0 : (keys.isForward() ? 1 : 0) - (keys.isBackward() ? 1 : 0);
        int across = keys == null ? 0 : (keys.isLeft() ? 1 : 0) - (keys.isRight() ? 1 : 0);
        Vector left = new Vector(forward.getZ(), 0, -forward.getX());
        direction = along == 0 && across == 0 ? forward
                : forward.multiply(along).add(left.multiply(across)).normalize();
        origin = player.getLocation();
        if (!stride(true)) { remove(); return; }
        bPlayer.addCooldown(this);
        playAirbendingSound(origin);
        origin.getWorld().spawnParticle(Particle.CLOUD, origin.clone().add(0, .13, 0), 8, .14, .06, .14, .025);
    }

    private boolean clear(Vector velocity) {
        // Vanilla can report downward gravity into the floor while grounded. Sweep the actual travel.
        Vector path = velocity.clone();
        if (player.isOnGround() && path.getY() < 0) path.setY(0);
        return CastChecks.canMove(this, player, path);
    }

    private boolean stride(boolean opening) {
        Location feet = player.getLocation();
        Vector offset = feet.toVector().subtract(origin.toVector());
        double traveled = offset.dot(direction);
        if (traveled < -.15 || traveled >= distance || Math.abs(offset.getX() * direction.getZ()
                - offset.getZ() * direction.getX()) > .4) return false;
        Vector motion = direction.clone().multiply(Math.min(distance / STRIDES, distance - traveled))
                .setY(player.getVelocity().getY());
        return clear(motion) && GeneralMethods.tryDirectMotion(this, player, motion.clone(),
                (subject, adjusted) -> subject == player && adjusted.equals(motion) && CastChecks.active(this)
                        && free() && feet.distanceSquared(player.getLocation()) < .000001 && clear(adjusted)
                        && (!opening || SurfaceMark.grounded(player) && CastChecks.pay(this)));
    }

    public void externalMotion(Vector motion) {
        if (motion.lengthSquared() < .0001) return;
        if (direction == null || motion.clone().setY(0).distanceSquared(direction.clone().multiply(distance / STRIDES)) > .01)
            remove();
    }

    private void stopDrift() {
        Vector velocity = player.getVelocity();
        double forward = velocity.dot(direction);
        if (forward <= 0 || forward > distance / STRIDES + .05) return;
        // Only retire our step, preserving gravity and any perpendicular motion.
        Vector stop = velocity.subtract(direction.clone().multiply(forward));
        GeneralMethods.tryDirectMotion(this, player, stop.clone(), (subject, adjusted) ->
                subject == player && adjusted.equals(stop) && free() && clear(adjusted));
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || !free()) { remove(); return; }
        if (getRunningTicks() == 0) return;
        if (getRunningTicks() >= STRIDES || !stride(false)) {
            stopDrift();
            remove();
        }
    }

    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public String getName() { return "SlipstreamStep"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
}
