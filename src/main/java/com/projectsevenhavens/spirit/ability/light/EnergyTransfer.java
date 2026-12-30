package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.GeneralMethods;
import org.bukkit.World;
import org.bukkit.GameMode;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

public final class EnergyTransfer extends LightAbility {
    private static final String PATH = "Abilities.Spirits.LightSpirit.EnergyTransfer.";
    private Player recipient;
    private EffectTravel.Flight energy;
    private World world;
    private final double[] path = new double[12];
    private double range;
    private double rate;
    private double efficiency;
    private double reserve;
    private double maximum;
    private double donated;
    private long cooldown;

    public EnergyTransfer(Player player) {
        super(player);
        var gate1794 = BloodGate.EnergyTransfer_EnergyTransfer_gate1.observe(bPlayer == null);
        if (gate1794.probe == 2) gate1794 = gate1794.observe(Stamina.enabled());
        if (gate1794.probe == 3) gate1794 = gate1794.observe(hasAbility(player, EnergyTransfer.class));
        if (gate1794.probe == 4) gate1794 = gate1794.observe(bPlayer.canBend(this));
        if (gate1794.accept()) return;
        var cfg = SpiritModule.getConfig();
        double[] settings = {cfg.getDouble(PATH + "Range", BloodTuning.Read_EnergyTransfer_Range), cfg.getDouble(PATH + "TransferPerSecond", BloodTuning.Read_EnergyTransfer_TransferPerSecond),
                cfg.getDouble(PATH + "Efficiency", BloodTuning.Read_EnergyTransfer_Efficiency), cfg.getDouble(PATH + "Reserve", BloodTuning.Read_EnergyTransfer_Reserve),
                cfg.getDouble(PATH + "MaximumDonation", BloodTuning.Read_EnergyTransfer_MaximumDonation)};
        cooldown = BloodRules.finalsymbiosis_transfer(cfg.getLong(PATH + "Cooldown", BloodTuning.Read_EnergyTransfer_Cooldown), settings, path);
        range = settings[0];
        rate = settings[1];
        efficiency = settings[2];
        reserve = settings[3];
        maximum = settings[4];
        world = player.getWorld();
        Location eye = GeneralMethods.getBendingEye(player);
        var direction = eye.getDirection().normalize();
        double nearest = Double.POSITIVE_INFINITY;
        for (var candidate : world.getNearbyEntities(eye, path[0], path[0], path[0])) {
            if (!(candidate instanceof Player target) || target == player) continue;
            var bounds = target.getBoundingBox();
            var center = bounds.getCenter();
            double distance = BloodRules.halo_aim(1, eye.getX(), eye.getY(), eye.getZ(),
                    center.getX(), center.getY(), center.getZ(), direction.getX(), direction.getY(), direction.getZ(),
                    range, bounds.getWidthX(), nearest);
            var gate1795 = BloodGate.EnergyTransfer_EnergyTransfer_gate2.observe(distance < 0);
            if (gate1795.probe == 2) gate1795 = gate1795.observe(valid(target));
            if (gate1795.accept()) continue;
            recipient = target;
            nearest = distance;
        }
        energy = new EffectTravel.Flight(player.getEyeLocation(), path[3]);
        var effectGate315 = BloodGate.EnergyTransfer_EnergyTransfer_effect1.observe(recipient != null);
        if (effectGate315.probe == 2) effectGate315 = effectGate315.observe(beginSelection());
        if (effectGate315.probe == 3) effectGate315 = effectGate315.observe(selectedAtOrigin(world));
        if (effectGate315.probe == 4) effectGate315 = effectGate315.observe(valid(recipient));
        if (effectGate315.accept()) remove();
    }

    private static double bounded(double value, double minimum, double maximum, double fallback) {
        return Double.isFinite(value) ? Math.clamp(value, minimum, maximum) : fallback;
    }

    private boolean valid(Player target) {
        var targetProfile = BendingPlayer.getBendingPlayer(target);
        var decision869 = BloodGate.EnergyTransfer_valid_decision1.observe(target != player);
        if (decision869.probe == 2) decision869 = decision869.observe(target.isOnline());
        if (decision869.probe == 3) decision869 = decision869.observe(target.isValid());
        if (decision869.probe == 4) decision869 = decision869.observe(target.isDead());
        if (decision869.probe == 5) decision869 = decision869.observe(target.getWorld() == world);
        if (decision869.probe == 6) decision869 = decision869.observe(player.getWorld() == world);
        if (decision869.probe == 7) decision869 = decision869.observe(target.isInsideVehicle());
        if (decision869.probe == 8) decision869 = decision869.observe(target.hasMetadata("NPC"));
        if (decision869.probe == 9) decision869 = decision869.observe(target.isInvisible());
        if (decision869.probe == 10) decision869 = decision869.observe(player.canSee(target));
        if (decision869.probe == 11) decision869 = decision869.observe(target.getGameMode() != GameMode.SPECTATOR);
        if (decision869.probe == 12) decision869 = decision869.observe(PrimalConnectionLease.controlsCaster(target));
        if (decision869.probe == 13) decision869 = decision869.observe(target.getPassengers().isEmpty());
        if (decision869.probe == 14) decision869 = decision869.observe(targetProfile != null);
        if (decision869.probe == 15) decision869 = decision869.observe(targetProfile.isChiBlocked());
        if (decision869.probe == 16) decision869 = decision869.observe(player.getLocation().distanceSquared(target.getLocation()) <= path[1]);
        if (decision869.probe == 17) decision869 = decision869.observe(SpiritRelocation.allowed(this, player.getLocation()));
        if (decision869.probe == 18) decision869 = decision869.observe(SpiritRelocation.allowed(this, target.getLocation()));
        if (decision869.probe == 19) decision869 = decision869.observe(AirMovementRoute.clear(this, player.getEyeLocation(), target.getBoundingBox().getCenter().subtract(player.getEyeLocation().toVector()), path[2]));
        return decision869.accept();
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.EnergyTransfer_consumesSustainedStamina.observe(donated > 0).accept(); }

    @Override public void progress() {
        Player target = recipient;
        var gate1796 = BloodGate.EnergyTransfer_progress_gate1.observe(selectedAtOrigin(world));
        if (gate1796.probe == 2) gate1796 = gate1796.observe(target == null);
        if (gate1796.probe == 3) gate1796 = gate1796.observe(player.isSneaking());
        if (gate1796.probe == 4) gate1796 = gate1796.observe(getRunningTicks() > (long) path[4]);
        if (gate1796.probe == 5) gate1796 = gate1796.observe(bPlayer.canBendIgnoreCooldowns(this));
        if (gate1796.probe == 6) gate1796 = gate1796.observe(valid(target));
        if (gate1796.probe == 7) gate1796 = gate1796.observe(isRemoved());
        if (gate1796.accept()) {
            remove();
            return;
        }
        if (!energy.deliver(this, target, Particle.END_ROD)) return;
        double[] receipt = new double[2];
        int payment = BloodRules.finalsymbiosis_donate(getRunningTicks(), rate, maximum, donated, receipt);
        if (payment == 0) return;
        if (payment < 0) { remove(); return; }
        double gained = Stamina.transfer(player, target, receipt[0], efficiency, reserve, payment == 1 ? this : null, receipt[1]);
        int result = BloodRules.halo_transfer_commit(gained, efficiency, donated, maximum, receipt);
        if (result < 0) { remove(); return; }
        donated = receipt[0];
        var gate1797 = BloodGate.EnergyTransfer_progress_gate2.observe(isRemoved());
        if (gate1797.probe == 2) gate1797 = gate1797.observe(selectedAtOrigin(world));
        if (gate1797.probe == 3) gate1797 = gate1797.observe(target.getWorld() != world);
        if (gate1797.accept()) { remove(); return; }
        Location from = player.getLocation().add(0, path[5], 0);
        var delta = target.getLocation().add(0, path[5], 0).toVector().subtract(from.toVector());
        for (int step = 6; step < path.length; step++) {
            Location point = from.clone().add(delta.clone().multiply(path[step]));
            if (SpiritRelocation.allowed(this, point)) point.getWorld().spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
        }
        if (result > 0) remove();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        boolean paid = donated > 0;
        super.remove();
        if (paid) bPlayer.addCooldown(this);
    }

    @Override public String getName() { return "EnergyTransfer"; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_EnergyTransfer_Enabled); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyTransfer.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyTransfer.isHarmlessAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyTransfer.isExplosiveAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyTransfer.isIgniteAbility; }

}
