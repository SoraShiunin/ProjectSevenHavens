package com.projectsevenhavens.waterbending;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;

/** Hold the drawn block by the hand, send it on release, and steer it back by sneaking again. */
public final class Stream extends WaterLash {
    private static final int UNITS = WaterSourceVolume.finiteUnits(3);
    private static final double REACH = 8;
    private Location exit;
    private boolean arrived;
    private boolean dispatched;
    private boolean recalling;
    private final int duration;
    private long activeFrom;

    public Stream(Player player) {
        super(player);
        duration = Math.clamp(Wilds.ticks(this, "duration", 400), 1, 2400);
        begin(UNITS, REACH, true, true);
    }

    void beginDraw() {
        exit = head;
        gather();
    }

    private Location hand(Vector forward) {
        Location chest = player.getLocation().add(0, 1, 0);
        double reach = BlockSource.openReach(chest, forward, 3);
        // Stop short enough for the travel sweep to remain above shallow beds.
        return chest.add(forward.clone().multiply(reach < 3 ? Math.max(0, reach - .12) : 3));
    }

    /** Clear the selected face before turning toward the hand. The patch stays intact in transit. */
    private boolean gather() {
        if (!validDraw(REACH) || !Stamina.canAffordActivation(player, this)) { remove(); return false; }
        Location next = exit != null ? exit : hand(GeneralMethods.getBendingEye(player).getDirection());
        WaterIntake.Status status = WaterIntake.step(this, getSourceBlock(), next, exit == null);
        if (status == WaterIntake.Status.BLOCKED) { remove(); return false; }
        if (status == WaterIntake.Status.MOVING) {
            head = WaterIntake.head(this);
            return false;
        }
        head = next;
        if (exit != null) {
            exit = null;
            return false;
        }
        if (!validDraw(REACH)) { remove(); return false; }
        draw(UNITS);
        if (!paid || !CastChecks.active(this)) { remove(); return false; }
        activeFrom = getRunningTicks();
        arrived = true;
        playWaterbendingSound(head);
        return true;
    }

    @Override public void progress() {
        if (player.getHealth() < initialHealth - 2) { remove(); return; }
        if (!paid && !gather()) return;
        if (!maintain()) { remove(); return; }
        boolean held = player.isSneaking();
        if (getRunningTicks() - activeFrom >= duration || !held && head.distanceSquared(player.getLocation()) > range * range) {
            finish();
            return;
        }
        if (!due(held && !arrived ? WaterPace.UTILITY : WaterPace.ATTACK)) return;
        Vector forward = GeneralMethods.getBendingEye(player).getDirection();
        Vector step = forward.clone();
        if (held) {
            Location hand = hand(forward);
            step = hand.toVector().subtract(head.toVector());
            if (step.lengthSquared() > 1) step.normalize();
            if (head.clone().add(step).distanceSquared(hand) <= 2.25) arrived = true;
        } else {
            arrived = true;
            dispatched = true;
        }
        recalling = held && dispatched;
        boolean pulling = held && head.distanceSquared(player.getLocation()) > 16;
        advance(step, forward.multiply(pulling ? -.5 : .5), !arrived);
        if (recalling && isCollidable()) {
            Location center = head.getBlock().getLocation().add(.5, .5, .5);
            double radius = .62 - .08 * (getRunningTicks() % 5);
            for (int i = 0; i < 6; i++) {
                double angle = i * Math.TAU / 6 + getRunningTicks() * .15;
                center.getWorld().spawnParticle(Particle.SPLASH, center.getX() + radius * Math.cos(angle),
                        center.getY() + .43, center.getZ() + radius * Math.sin(angle), 1, 0, 0, 0, 0);
            }
        }
    }

    boolean recalling() { return recalling; }

    @Override public boolean isCollidable() { return arrived && super.isCollidable(); }
    @Override public String getName() { return "Stream"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 1200); }
}
