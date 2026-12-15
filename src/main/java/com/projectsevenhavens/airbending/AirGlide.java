package com.projectsevenhavens.airbending;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.airbending.combo.SwiftStream;
import com.projectsevenhavens.airbending.flight.FlightMultiAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.wilds.Wilds;

/** A pitched, horizontal glide. Neither flight permission nor fall distance is changed. */
public final class AirGlide extends AirAbility {
    private static final int LIMIT = 12000;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private World world;
    private int duration, particles;
    private double fall;
    private boolean paid, requireGround, spoutConflict, waiting;
    private long refreshAt;

    public AirGlide(Player player) {
        super(player);
        AirGlide active = getAbility(player, AirGlide.class);
        if (active != null) {
            active.stopGliding();
            return;
        }
        CastChecks.open(this, () -> {
            world = player.getWorld();
            spoutConflict = Wilds.flag(this, "spout-conflict", true);
            if (!airborne()) return;
            speed = Wilds.number(this, "speed", .75);
            fall = Math.clamp(Wilds.number(this, "fall-speed", .05), 0, 1);
            particles = Math.clamp(Wilds.ticks(this, "particles", 4), 0, 32);
            duration = Math.clamp(Wilds.ticks(this, "duration", 0), 0, LIMIT);
            cooldown = Wilds.cooldown(this, 0);
            requireGround = Wilds.flag(this, "require-ground", false);
            start(false);
            if (!CastChecks.active(this)) return;
            if (!steer()) remove();
            else BendingBoardManager.updateBoard(player, getName(), false, 0);
        });
    }

    private boolean airborne() {
        return world == player.getWorld() && !player.isOnGround() && !player.isInsideVehicle()
                && player.getPassengers().isEmpty() && !hasAbility(player, FlightMultiAbility.class)
                && (!spoutConflict || !hasAbility(player, AirSpout.class) && !hasAbility(player, WaterSpout.class));
    }

    private boolean steer() {
        if (!airborne() || AirInput.slots(this) == 0) return false;
        if (SwiftStream.launching(player)) return paid;
        // Project after scaling so looking vertically slows the glide without introducing lift.
        Vector motion = GeneralMethods.getBendingEye(player).getDirection().multiply(Math.clamp(speed, 0, 3)).setY(-fall);
        Location here = player.getLocation();
        if (!CastChecks.canMove(this, player, motion)
                || !GeneralMethods.tryDirectMotion(this, player, motion, (target, adjusted) ->
                target == player && !waiting && airborne() && CastChecks.maintain(this, false)
                        && here.getWorld() == player.getWorld() && here.distanceSquared(player.getLocation()) < .000001
                        && AirInput.slots(this) != 0 && CastChecks.canMove(this, player, adjusted)
                        && (paid || CastChecks.pay(this)))) return false;
        paid = true;
        if (particles > 0) world.spawnParticle(Particle.CLOUD, here, particles, .08, .02, .08, 0);
        return true;
    }

    private void stopGliding() {
        if (waiting || isRemoved()) return;
        if (paid && requireGround && cooldown > 0 && !player.isOnGround()
                && player.getWorld() == world && getRunningTicks() < LIMIT) {
            waiting = true;
            refresh();
        } else remove();
    }

    private void refresh() {
        refreshAt = getCurrentTick() + Math.max(1, cooldown / 100);
        bPlayer.addCooldown(this);
    }

    @Override public void progress() {
        long age = getRunningTicks();
        if (waiting) {
            if (player.isOnGround() || player.getWorld() != world || age >= LIMIT) remove();
            else if (getCurrentTick() >= refreshAt) refresh();
        } else if (age >= LIMIT || duration > 0 && age >= duration || age > 0 && !steer()) {
            stopGliding();
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (paid && !waiting) {
            bPlayer.addCooldown(this);
            BendingBoardManager.updateBoard(player, getName(), false, 0);
        }
    }

    @Override public String getMovePreviewWithoutCooldownTimer(Player viewer, boolean forceCooldown) {
        String label = super.getMovePreviewWithoutCooldownTimer(viewer, forceCooldown);
        AirGlide active = getAbility(viewer, AirGlide.class);
        if (active == null || active.isRemoved() || !active.paid || active.waiting) return label;
        return label.replace(getName(), ChatColor.BOLD.toString() + ChatColor.UNDERLINE + getName());
    }

    @Override public boolean consumesSustainedStamina() { return paid && !waiting; }
    @Override public String getName() { return "AirGlide"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, 0); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
}
