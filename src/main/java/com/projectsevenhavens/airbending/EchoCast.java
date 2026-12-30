package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
            range = Wilds.number(this, "range", BloodTuning.Wilds_EchoCast_Range);
            hearing = Wilds.number(this, "hearing", BloodTuning.Wilds_EchoCast_Hearing);
            double[] values = new double[1];
            range = BloodRules.pressure_echo_open(range, hearing, values);
            hearing = values[0];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_EchoCast_Cooldown);
            face = SurfaceMark.aim(this, range);
            origin = GeneralMethods.getBendingEye(player);
            if (face != null) destination = face.point();
            else {
                Vector look = origin.getDirection();
                double[] aim = {look.getX(), look.getY(), look.getZ()};
                BloodRules.pressure_echo_goal(origin.getX(), origin.getY(), origin.getZ(), range, aim);
                destination = origin.clone();
                destination.setX(aim[0]);
                destination.setY(aim[1]);
                destination.setZ(aim[2]);
            }
            if (!clear()) return;
            point = origin.clone();
            start(false);
            var gate262 = BloodGate.EchoCast_EchoCast_gate1.observe(CastChecks.active(this));
            if (gate262.probe == 2) gate262 = gate262.observe(clear());
            if (gate262.probe == 3) gate262 = gate262.observe(CastChecks.pay(this));
            if (gate262.accept()) { remove(); return; }
            if (face != null) BlockSource.reserveMiningClick(player, face.block());
            travel = BloodRules.pressure_travel(origin.distance(destination));
            bPlayer.addCooldown(this);
        });
    }

    private boolean clear() {
        var policy = BloodGate.EchoCast_clear;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> face == null;
                case 2 -> face.intact(this);
                case 3 -> SurfaceMark.clear(this, origin, destination);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public boolean holding() { return com.projectsevenhavens.util.BloodCatalog.EchoCast.holding; }

    @Override public void progress() {
        var gate263 = BloodGate.EchoCast_progress_gate1.observe(CastChecks.maintain(this, false));
        if (gate263.probe == 2) gate263 = gate263.observe(clear());
        if (gate263.accept()) { remove(); return; }
        long age = getRunningTicks();
        double[] echo = {destination.getX(), destination.getY(), destination.getZ()};
        int phase = BloodRules.pressure_echo(age, travel, origin.getX(), origin.getY(), origin.getZ(), echo);
        point = origin.clone().add(echo[0], echo[1], echo[2]);
        if ((phase & 1) != 0) point.getWorld().spawnParticle(Particle.CLOUD, point, 1, .02, .02, .02, 0);
        else if ((phase & 2) != 0) tap();
        if ((phase & 4) != 0) remove();
    }

    private static final double[] TAP_TRIG = new double[16];
    static {
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            TAP_TRIG[2 * i] = Math.cos(angle);
            TAP_TRIG[2 * i + 1] = Math.sin(angle);
        }
    }

    private void tap() {
        boolean sound = getConfig().getBoolean("Properties.Air.PlaySound");
        Vector normal = face == null ? new Vector(0, 1, 0) : face.face().getDirection();
        double[] dots = new double[24];
        int end = BloodRules.gusts_echo_tap(point.getX(), point.getY(), point.getZ(),
                normal.getX(), normal.getY(), normal.getZ(), TAP_TRIG, dots);
        for (Player listener : point.getWorld().getPlayers()) {
            float pitch = BloodRules.pressure_hear(listener == player,
                    listener == player ? 0 : listener.getLocation().distanceSquared(point), hearing, sound, getRunningTicks(), travel);
            if (pitch < 0) continue;
            if (pitch > 0) listener.playSound(point, Sound.BLOCK_WOOD_STEP, 1f, pitch);
            for (int i = 0; i < end; i += 3) {
                Location spot = new Location(point.getWorld(), dots[i], dots[i+1], dots[i+2]);
                listener.spawnParticle(Particle.CLOUD, spot, 1, 0, 0, 0, .002);
            }
        }
    }

    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.EchoCast.consumesSustainedStamina; }
    @Override public String getName() { return "EchoCast"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return point == null ? null : point.clone(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.EchoCast.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.EchoCast.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.EchoCast.isHarmlessAbility; }
}
