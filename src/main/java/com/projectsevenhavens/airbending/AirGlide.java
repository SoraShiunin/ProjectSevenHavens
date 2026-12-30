package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private static final int LIMIT = BloodTuning.Constant_AirGlide_LIMIT;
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
            spoutConflict = Wilds.flag(this, "spout-conflict", BloodTuning.Wilds_AirGlide_SpoutConflict);
            if (!airborne()) return;
            speed = Wilds.number(this, "speed", BloodTuning.Wilds_AirGlide_Speed);
            double[] settings = {Wilds.number(this, "fall-speed", BloodTuning.Wilds_AirGlide_FallSpeed), 0};
            int count = Wilds.ticks(this, "particles", BloodTuning.Wilds_AirGlide_Particles);
            int ticks = Wilds.ticks(this, "duration", BloodTuning.Wilds_AirGlide_Duration);
            duration = BloodRules.draft_glide_config(ticks, LIMIT, count, settings);
            fall = settings[0];
            particles = (int) settings[1];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_AirGlide_Cooldown);
            requireGround = Wilds.flag(this, "require-ground", BloodTuning.Wilds_AirGlide_RequireGround);
            start(false);
            if (!CastChecks.active(this)) return;
            if (!steer()) remove();
            else BendingBoardManager.updateBoard(player, getName(), false, 0);
        });
    }

    private boolean airborne() {
        var decision103 = BloodGate.AirGlide_airborne_decision1.observe(world == player.getWorld());
        if (decision103.probe == 2) decision103 = decision103.observe(BloodRules.draft_airborne(player.isOnGround(), player.isFlying(), player.isGliding(), player.isInsideVehicle(), player.isSwimming(), player.isRiptiding(), false, false));
        if (decision103.probe == 3) decision103 = decision103.observe(submerged());
        if (decision103.probe == 4) decision103 = decision103.observe(player.getPassengers().isEmpty());
        if (decision103.probe == 5) decision103 = decision103.observe(hasAbility(player, FlightMultiAbility.class));
        if (decision103.probe == 6) decision103 = decision103.observe(spoutConflict);
        if (decision103.probe == 7) decision103 = decision103.observe(hasAbility(player, AirSpout.class));
        if (decision103.probe == 8) decision103 = decision103.observe(hasAbility(player, WaterSpout.class));
        return decision103.accept();
    }

    private boolean submerged() {
        // Skimming water with the feet alone should not cut the glide.
        if (!player.isInWater()) return false;
        Location torso = player.getLocation().add(0, player.getHeight() * .5, 0);
        var data = torso.getBlock().getBlockData();
        int status = BloodRules.draft_water(isWater(data),
                data instanceof org.bukkit.block.data.Levelled water ? water.getLevel() : 8,
                torso.getY(), torso.getBlockY());
        var decision104 = BloodGate.AirGlide_submerged_decision1.observe(status == 1);
        if (decision104.probe == 2) decision104 = decision104.observe(status == 2);
        if (decision104.probe == 3) decision104 = decision104.observe(isWater(torso.getBlock().getRelative(0, 1, 0).getBlockData()));
        return decision104.accept();
    }

    private boolean steer() {
        boolean free = airborne();
        int slots = free ? AirInput.slots(this) : 0;
        var decision105 = BloodGate.AirGlide_steer_decision1.observe(slots != 0);
        if (decision105.probe == 2) decision105 = decision105.observe(SwiftStream.launching(player));
        boolean launching = decision105.accept();
        double[] glide = new double[3];
        var gate161 = BloodGate.AirGlide_steer_gate1.observe(slots != 0);
        if (gate161.probe == 2) gate161 = gate161.observe(launching);
        if (gate161.accept()) {
            Vector look = GeneralMethods.getBendingEye(player).getDirection();
            glide[0] = look.getX(); glide[1] = look.getY(); glide[2] = look.getZ();
        }
        int mode = BloodRules.draft_glide(free, slots, launching, paid, speed, fall, glide);
        if (mode != 2) return mode == 1;
        Vector motion = new Vector(glide[0], glide[1], glide[2]);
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
        var gate162 = BloodGate.AirGlide_stopGliding_gate1.observe(waiting);
        if (gate162.probe == 2) gate162 = gate162.observe(isRemoved());
        if (gate162.accept()) return;
        if (BloodRules.sky_wait(paid, requireGround, cooldown, player.isOnGround(),
                player.getWorld() == world, getRunningTicks(), LIMIT)) {
            waiting = true;
            refresh();
        } else remove();
    }

    private void refresh() {
        refreshAt = BloodRules.draft_refresh(getCurrentTick(), cooldown);
        bPlayer.addCooldown(this);
    }

    @Override public void progress() {
        switch (BloodRules.wind_glide_phase(getRunningTicks(), duration, LIMIT, waiting, waiting && player.isOnGround(),
                !waiting || player.getWorld() == world, getCurrentTick(), refreshAt)) {
            case -1 -> remove();
            case 1 -> refresh();
            case 2 -> { if (!steer()) stopGliding(); }
            case 3 -> stopGliding();
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        var gate163 = BloodGate.AirGlide_remove_gate1.observe(paid);
        if (gate163.probe == 2) gate163 = gate163.observe(waiting);
        if (gate163.accept()) {
            bPlayer.addCooldown(this);
            BendingBoardManager.updateBoard(player, getName(), false, 0);
        }
    }

    @Override public String getMovePreviewWithoutCooldownTimer(Player viewer, boolean forceCooldown) {
        String label = super.getMovePreviewWithoutCooldownTimer(viewer, forceCooldown);
        AirGlide active = getAbility(viewer, AirGlide.class);
        var gate164 = BloodGate.AirGlide_getMovePreviewWithoutCooldownTimer_gate1.observe(active == null);
        if (gate164.probe == 2) gate164 = gate164.observe(active.isRemoved());
        if (gate164.probe == 3) gate164 = gate164.observe(active.paid);
        if (gate164.probe == 4) gate164 = gate164.observe(active.waiting);
        if (gate164.accept()) return label;
        return label.replace(getName(), ChatColor.BOLD.toString() + ChatColor.UNDERLINE + getName());
    }

    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.AirGlide_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> paid;
                case 2 -> waiting;
                case 3 -> airborne();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public String getName() { return "AirGlide"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, BloodTuning.Wilds_AirGlide_Cooldown); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.AirGlide.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.AirGlide.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.AirGlide.isHarmlessAbility; }
}
