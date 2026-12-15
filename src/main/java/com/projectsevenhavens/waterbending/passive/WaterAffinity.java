package com.projectsevenhavens.waterbending.passive;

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
        threshold = Wilds.number(this, "health-threshold", 10);
        interval = WaterPace.UTILITY.ticks(Math.max(1, Wilds.ticks(this, "pulse-interval", 40)));
    }

    @Override public void progress() {
        if (getRunningTicks() % interval != 0 || player.getHealth() > threshold
                || !player.isInWater() || !isWater(player.getLocation().getBlock())
                || !bPlayer.canBendPassive(this) || !bPlayer.canUsePassive(this) || isRemoved()) return;
        if (!player.hasPotionEffect(PotionEffectType.REGENERATION)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 50, 0, true, false));
        }
        Location eye = player.getEyeLocation();
        Location spray = eye.clone().add(eye.getDirection().multiply(.6));
        if (CastChecks.permitted(this, spray) && spray.getBlock().isPassable())
            spray.getWorld().spawnParticle(Particle.DRIPPING_WATER, spray, 6, .2, .2, .2, 0);
    }

    @Override public boolean isInstantiable() { return true; }
    @Override public boolean isProgressable() { return true; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public long getCooldown() { return 0; }
    @Override public String getName() { return "WaterAffinity"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
}
