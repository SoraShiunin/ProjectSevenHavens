package com.projectsevenhavens.spirit.ability.light;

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
    private double range;
    private double rate;
    private double efficiency;
    private double reserve;
    private double maximum;
    private double donated;
    private long cooldown;

    public EnergyTransfer(Player player) {
        super(player);
        if (bPlayer == null || !Stamina.enabled() || hasAbility(player, EnergyTransfer.class)
                || !bPlayer.canBend(this)) return;
        var cfg = SpiritModule.getConfig();
        range = bounded(cfg.getDouble(PATH + "Range", 8), 1, 32, 8);
        rate = bounded(cfg.getDouble(PATH + "TransferPerSecond", 80), 1, 200, 80);
        efficiency = bounded(cfg.getDouble(PATH + "Efficiency", .8), .1, .95, .8);
        reserve = bounded(cfg.getDouble(PATH + "Reserve", 50), 1, 1000, 50);
        maximum = bounded(cfg.getDouble(PATH + "MaximumDonation", 200), 1, 1000, 200);
        cooldown = Math.clamp(cfg.getLong(PATH + "Cooldown", 5000), 0L, 60000L);
        world = player.getWorld();
        Location eye = GeneralMethods.getBendingEye(player);
        var direction = eye.getDirection().normalize();
        double nearest = Double.POSITIVE_INFINITY;
        for (var candidate : world.getNearbyEntities(eye, range + 1, range + 1, range + 1)) {
            if (!(candidate instanceof Player target) || target == player) continue;
            var bounds = target.getBoundingBox();
            var offset = bounds.getCenter().subtract(eye.toVector());
            double distance = offset.lengthSquared();
            if (distance >= nearest) continue;
            double radius = bounds.getWidthX() / 2 + .25;
            var projection = direction.clone().multiply(Math.clamp(offset.dot(direction), 0, range));
            if (offset.distanceSquared(projection) > radius * radius || !valid(target)) continue;
            recipient = target;
            nearest = distance;
        }
        energy = new EffectTravel.Flight(player.getEyeLocation(), 1);
        if (recipient != null && beginSelection() && (!selectedAtOrigin(world) || !valid(recipient))) remove();
    }

    private static double bounded(double value, double minimum, double maximum, double fallback) {
        return Double.isFinite(value) ? Math.clamp(value, minimum, maximum) : fallback;
    }

    private boolean valid(Player target) {
        var targetProfile = BendingPlayer.getBendingPlayer(target);
        return target != player && target.isOnline() && target.isValid() && !target.isDead()
                && target.getWorld() == world && player.getWorld() == world && !target.isInsideVehicle()
                && !target.hasMetadata("NPC") && !target.isInvisible() && player.canSee(target)
                && target.getGameMode() != GameMode.SPECTATOR && !PrimalConnectionLease.controlsCaster(target)
                && target.getPassengers().isEmpty() && targetProfile != null && !targetProfile.isChiBlocked()
                && player.getLocation().distanceSquared(target.getLocation()) <= range * range
                && SpiritRelocation.allowed(this, player.getLocation()) && SpiritRelocation.allowed(this, target.getLocation())
                && AirMovementRoute.clear(this, player.getEyeLocation(),
                    target.getBoundingBox().getCenter().subtract(player.getEyeLocation().toVector()), .05);
    }

    @Override public boolean consumesSustainedStamina() { return donated > 0; }

    @Override public void progress() {
        Player target = recipient;
        if (!selectedAtOrigin(world) || target == null || !player.isSneaking() || getRunningTicks() > 1200
                || !bPlayer.canBendIgnoreCooldowns(this) || !valid(target) || isRemoved()) {
            remove();
            return;
        }
        if (!energy.deliver(this, target, Particle.END_ROD) || getRunningTicks() % 5 != 0) return;
        double offered = Math.min(rate / 4, maximum - donated);
        if (offered <= .0001) { remove(); return; }
        double gained = Stamina.transfer(player, target, offered, efficiency, reserve, donated == 0 ? this : null);
        if (!Double.isFinite(gained) || gained <= .0001) {
            remove();
            return;
        }
        donated += gained / efficiency;
        if (isRemoved() || !selectedAtOrigin(world) || target.getWorld() != world) { remove(); return; }
        Location from = player.getLocation().add(0, 1, 0);
        var delta = target.getLocation().add(0, 1, 0).toVector().subtract(from.toVector());
        for (int step = 1; step <= 6; step++) {
            Location point = from.clone().add(delta.clone().multiply(step / 6.0));
            if (SpiritRelocation.allowed(this, point)) point.getWorld().spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
        }
        if (donated >= maximum - .0001) remove();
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
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }

}
