package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private int strides;

    public SlipstreamStep(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            origin = player.getLocation();
            var gate279 = BloodGate.SlipstreamStep_SlipstreamStep_gate1.observe(SurfaceMark.grounded(player));
            if (gate279.probe == 2) gate279 = gate279.observe(free());
            if (gate279.accept()) return;
            distance = Wilds.number(this, "distance", BloodTuning.Wilds_SlipstreamStep_Distance);
            int[] settings = new int[1];
            distance = BloodRules.pressure_stride_open(distance, settings);
            strides = settings[0];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_SlipstreamStep_Cooldown);
            start(false);
            if (CastChecks.active(this)) launch();
        });
    }

    private boolean free() {
        var decision175 = BloodGate.SlipstreamStep_free_decision1.observe(BloodRules.gusts_free(origin.getWorld() == player.getWorld(), bPlayer.isBloodbent(), bPlayer.isControlledByMetalClips(), bPlayer.isParalyzed(), player.isRiptiding(), player.isInsideVehicle(), player.isFlying(), player.isGliding(), player.isInWater()));
        if (decision175.probe == 2) decision175 = decision175.observe(CastChecks.permitted(this, player.getLocation()));
        return decision175.accept();
    }

    @Override public boolean holding() { return com.projectsevenhavens.util.BloodCatalog.SlipstreamStep.holding; }

    private void launch() {
        var keys = player.getCurrentInput();
        Vector forward = CastChecks.horizontal(player);
        double[] facing = {forward.getX(), forward.getY(), forward.getZ()};
        BloodRules.gusts_sidestepping(keys != null && keys.isForward(), keys != null && keys.isBackward(),
                keys != null && keys.isLeft(), keys != null && keys.isRight(), facing);
        direction = new Vector(facing[0], facing[1], facing[2]);
        origin = player.getLocation();
        if (!stride(true)) { remove(); return; }
        bPlayer.addCooldown(this);
        playAirbendingSound(origin);
        origin.getWorld().spawnParticle(Particle.CLOUD, origin.clone().add(0, .13, 0), 8, .14, .06, .14, .025);
    }

    private boolean clear(Vector velocity) {
        // Vanilla can report downward gravity into the floor while grounded. Sweep the actual travel.
        Vector path = velocity.clone();
        path.setY(BloodRules.pressure_floor_path(player.isOnGround(), path.getY()));
        return CastChecks.canMove(this, player, path);
    }

    private boolean stride(boolean opening) {
        Location feet = player.getLocation();
        Vector offset = feet.toVector().subtract(origin.toVector());
        double[] stride = {0, player.getVelocity().getY(), 0};
        if (!BloodRules.wind_stride(offset.getX(), offset.getZ(), direction.getX(), direction.getZ(),
                distance, strides, stride)) return false;
        Vector motion = new Vector(stride[0], stride[1], stride[2]);
        return clear(motion) && GeneralMethods.tryDirectMotion(this, player, motion.clone(),
                (subject, adjusted) -> {
                    var gate280 = BloodGate.SlipstreamStep_clear_gate1.observe(subject != player);
                    if (gate280.probe == 2) gate280 = gate280.observe(adjusted.equals(motion));
                    if (gate280.probe == 3) gate280 = gate280.observe(CastChecks.active(this));
                    if (gate280.probe == 4) gate280 = gate280.observe(free());
                    if (gate280.accept()) return false;
                    int commit = BloodRules.pressure_stride_commit(feet.distanceSquared(player.getLocation()), opening);
                    var gate281 = BloodGate.SlipstreamStep_clear_gate2.observe(commit < 0);
                    if (gate281.probe == 2) gate281 = gate281.observe(clear(adjusted));
                    if (gate281.accept()) return false;
                    var decision176 = BloodGate.SlipstreamStep_clear_decision1.observe(commit == 0);
                    if (decision176.probe == 2) decision176 = decision176.observe(SurfaceMark.grounded(player));
                    if (decision176.probe == 3) decision176 = decision176.observe(CastChecks.pay(this));
                    return decision176.accept();
                });
    }

    public void externalMotion(Vector motion) {
        if (BloodRules.gusts_external(motion.getX(), motion.getY(), motion.getZ(), direction != null,
                direction == null ? 0 : direction.getX(), direction == null ? 0 : direction.getY(),
                direction == null ? 0 : direction.getZ(), distance, strides)) remove();
    }

    private void stopDrift() {
        Vector velocity = player.getVelocity();
        double[] coast = {velocity.getX(), velocity.getY(), velocity.getZ()};
        if (!BloodRules.wind_stop_stride(direction.getX(), direction.getZ(), distance, strides, coast)) return;
        Vector stop = new Vector(coast[0], coast[1], coast[2]);
        GeneralMethods.tryDirectMotion(this, player, stop.clone(), (subject, adjusted) ->
                subject == player && adjusted.equals(stop) && free() && clear(adjusted));
    }

    @Override public void progress() {
        var decision177 = BloodGate.SlipstreamStep_progress_decision1.observe(CastChecks.maintain(this, false));
        if (decision177.probe == 2) decision177 = decision177.observe(free());
        boolean live = decision177.accept();
        int phase = BloodRules.pressure_stride_tick(live, live ? getRunningTicks() : 0, strides);
        if (phase < 0) { remove(); return; }
        if (phase == 0) return;
        var gate282 = BloodGate.SlipstreamStep_progress_gate1.observe(phase == 2);
        if (gate282.probe == 2) gate282 = gate282.observe(stride(false));
        if (gate282.accept()) {
            stopDrift();
            remove();
        }
    }

    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.SlipstreamStep.consumesSustainedStamina; }
    @Override public String getName() { return "SlipstreamStep"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.SlipstreamStep.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.SlipstreamStep.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.SlipstreamStep.isHarmlessAbility; }
}
