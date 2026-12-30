package com.projectsevenhavens.waterbending.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.wilds.Wilds;

/** A finite pulse never restarts another regeneration effect's healing timer. */
public final class WaterAffinity extends WaterAbility implements PassiveAbility {
    private final double threshold;
    private final long interval;

    public WaterAffinity(Player player) {
        super(player);
        threshold = Wilds.number(this, "health-threshold", BloodTuning.Wilds_WaterAffinity_HealthThreshold);
        interval = WaterPace.UTILITY.ticks(Math.max(1, Wilds.ticks(this, "pulse-interval", BloodTuning.Wilds_WaterAffinity_PulseInterval)));
    }

    @Override public void progress() {
        var decision1419 = BloodGate.WaterAffinity_progress_decision1.observe(BloodRules.glacier_affinity(getRunningTicks(), interval, player.getHealth(), threshold, player.isInWater()));
        if (decision1419.probe == 2) decision1419 = decision1419.observe(isWater(player.getLocation().getBlock()));
        if (decision1419.probe == 3) decision1419 = decision1419.observe(bPlayer.canBendPassive(this));
        if (decision1419.probe == 4) decision1419 = decision1419.observe(bPlayer.canUsePassive(this));
        if (decision1419.probe == 5) decision1419 = decision1419.observe(isRemoved());
        if (decision1419.accept()) return;
        if (!player.hasPotionEffect(PotionEffectType.REGENERATION)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 50, 0, true, false));
        }
        Location eye = player.getEyeLocation();
        Location spray = eye.clone().add(eye.getDirection().multiply(.6));
        var effectGate567 = BloodGate.WaterAffinity_progress_effect1.observe(CastChecks.permitted(this, spray));
        if (effectGate567.probe == 2) effectGate567 = effectGate567.observe(spray.getBlock().isPassable());
        if (effectGate567.accept())
            spray.getWorld().spawnParticle(Particle.DRIPPING_WATER, spray, 6, .2, .2, .2, 0);
    }

    @Override public boolean isInstantiable() { return com.projectsevenhavens.util.BloodCatalog.WaterAffinity.isInstantiable; }
    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.WaterAffinity.isProgressable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.WaterAffinity.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.WaterAffinity.isHarmlessAbility; }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.WaterAffinity.getCooldown; }
    @Override public String getName() { return "WaterAffinity"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
}
