package com.projectsevenhavens.spirit.ability.light;

import java.util.UUID;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

public final class EnergyTransfer extends LightAbility {
    private static final String PATH = "Abilities.Spirits.LightSpirit.EnergyTransfer.";
    private UUID recipient;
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
        Location eye = player.getEyeLocation();
        var direction = eye.getDirection();
        var blocked = player.getWorld().rayTraceBlocks(eye, direction, range, FluidCollisionMode.NEVER, true);
        double visibleRange = blocked == null ? range : eye.toVector().distance(blocked.getHitPosition());
        if (visibleRange < .1) return;
        var selection = player.getWorld().rayTraceEntities(eye, direction, visibleRange, .25, e -> e instanceof Player p && valid(p));
        if (selection == null || !(selection.getHitEntity() instanceof Player target)) return;
        recipient = target.getUniqueId();
        start(false);
    }

    private static double bounded(double value, double minimum, double maximum, double fallback) {
        return Double.isFinite(value) ? Math.clamp(value, minimum, maximum) : fallback;
    }

    private boolean valid(Player target) {
        var targetProfile = BendingPlayer.getBendingPlayer(target);
        return target != player && target.isOnline() && target.isValid() && !target.isDead()
                && target.getWorld() == player.getWorld() && !target.isInsideVehicle()
                && target.getPassengers().isEmpty() && targetProfile != null && !targetProfile.isChiBlocked()
                && player.getLocation().distanceSquared(target.getLocation()) <= range * range
                && player.hasLineOfSight(target)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
                && !GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation());
    }

    @Override public void progress() {
        Player target = recipient == null ? null : Bukkit.getPlayer(recipient);
        if (target == null || !player.isOnline() || player.isDead() || !player.isSneaking() || getRunningTicks() > 1200
                || !bPlayer.canBendIgnoreCooldowns(this) || !valid(target)) {
            remove();
            return;
        }
        if (getRunningTicks() % 5 != 0) return;
        double offered = Math.min(rate / 4, maximum - donated);
        double gained = Stamina.transfer(player, target, offered, efficiency, reserve);
        if (gained <= 1e-9) {
            remove();
            return;
        }
        if (donated == 0) bPlayer.addCooldown(this);
        donated += gained / efficiency;
        Location from = player.getLocation().add(0, 1, 0);
        var delta = target.getLocation().add(0, 1, 0).toVector().subtract(from.toVector());
        for (int step = 1; step <= 6; step++) {
            Location point = from.clone().add(delta.clone().multiply(step / 6.0));
            if (!GeneralMethods.isRegionProtectedFromBuild(this, point)) point.getWorld().spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
        }
        if (donated >= maximum - 1e-9) remove();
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
    @Override public String getDescription() { return "Donate stamina to a selected player. By default they receive 80% of what you give; you keep at least 50 and donate at most 200 per cast."; }
    @Override public String getInstructions() { return "Aim at a player and hold sneak. Keep line of sight; release sneak or change selected moves to stop."; }
}
