package com.projectsevenhavens.airbending;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.SoundAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** One punch sends two footsteps to the crosshair. The destination stays fixed after launch. */
public final class EchoCast extends SoundAbility implements HeldTechnique {
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double range;
    private double hearing;
    private SurfaceMark face;
    private Location origin, point, destination;
    private int travel;

    public EchoCast(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            range = Math.clamp(Wilds.number(this, "range", 12), 1, 24);
            hearing = Math.clamp(Wilds.number(this, "hearing", 8), 1, 32);
            cooldown = Wilds.cooldown(this, 5000);
            face = SurfaceMark.aim(this, range);
            origin = GeneralMethods.getBendingEye(player);
            destination = face != null ? face.point() : origin.clone().add(origin.getDirection().multiply(range));
            if (!clear()) return;
            point = origin.clone();
            start(false);
            if (!CastChecks.active(this) || !clear() || !CastChecks.pay(this)) { remove(); return; }
            if (face != null) BlockSource.reserveMiningClick(player, face.block());
            travel = Math.clamp((int) Math.ceil(origin.distance(destination) / 2), 1, 12);
            bPlayer.addCooldown(this);
        });
    }

    private boolean clear() {
        return (face == null || face.intact(this)) && SurfaceMark.clear(this, origin, destination);
    }

    @Override public boolean holding() { return false; }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || !clear()) { remove(); return; }
        long age = getRunningTicks();
        Vector path = destination.toVector().subtract(origin.toVector());
        point = origin.clone().add(path.multiply(Math.min(1, age / (double) travel)));
        if (age < travel) point.getWorld().spawnParticle(Particle.CLOUD, point, 1, .02, .02, .02, 0);
        else if (age == travel || age == travel + 5) tap();
        if (age >= travel + 5) remove();
    }

    private void tap() {
        boolean sound = getConfig().getBoolean("Properties.Air.PlaySound");
        Vector normal = face == null ? new Vector(0, 1, 0) : face.face().getDirection();
        Vector side = normal.getY() == 0 ? new Vector(0, 1, 0) : new Vector(1, 0, 0);
        Vector across = normal.crossProduct(side);
        for (Player listener : point.getWorld().getPlayers()) {
            if (listener != player && listener.getLocation().distanceSquared(point) > hearing * hearing) continue;
            if (sound) listener.playSound(point, Sound.BLOCK_WOOD_STEP, 1f, getRunningTicks() == travel ? .9f : 1.04f);
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4;
                Location spot = point.clone().add(side.clone().multiply(.19 * Math.cos(angle)))
                        .add(across.clone().multiply(.19 * Math.sin(angle)));
                listener.spawnParticle(Particle.CLOUD, spot, 1, 0, 0, 0, .002);
            }
        }
    }

    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public String getName() { return "EchoCast"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return point == null ? null : point.clone(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
}
