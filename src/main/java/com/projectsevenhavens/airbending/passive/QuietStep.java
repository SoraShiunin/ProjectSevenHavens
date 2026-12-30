package com.projectsevenhavens.airbending.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.GameEvent;
import org.bukkit.Material;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.region.RegionProtection;

/** Suppress a movement vibration only at a listening sculk block. Warden senses are unchanged. */
public final class QuietStep extends AirAbility implements PassiveAbility {
    public QuietStep(Player player) {
        super(player);
    }

    public static boolean cushions(Player player, Block listener) {
        return cushions(player, listener, GameEvent.STEP);
    }

    public static boolean cushions(Player player, Block listener, GameEvent vibration) {
        Material material = listener.getType();
        if (!BloodRules.wind_quiet_step(vibration == GameEvent.STEP, vibration == GameEvent.HIT_GROUND,
                material == Material.SCULK_SENSOR, material == Material.CALIBRATED_SCULK_SENSOR,
                material == Material.SCULK_SHRIEKER, player.isOnline(), player.isDead(),
                listener.getWorld() == player.getWorld())) return false;
        var passive = getAbility(QuietStep.class);
        var profile = BendingPlayer.getBendingPlayer(player);
        var decision263 = BloodGate.QuietStep_cushions_decision1.observe(profile != null);
        if (decision263.probe == 2) decision263 = decision263.observe(PassiveManager.hasPassive(player, passive));
        if (decision263.probe == 3) decision263 = decision263.observe(profile.canUsePassive(passive));
        if (decision263.probe == 4) decision263 = decision263.observe(RegionProtection.isRegionProtected(player, listener.getLocation(), passive));
        return decision263.accept();
    }

    @Override public String getName() { return "QuietStep"; }
    @Override public void progress() {}
    @Override public Location getLocation() { return null; }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.QuietStep.getCooldown; }
    @Override public boolean isInstantiable() { return com.projectsevenhavens.util.BloodCatalog.QuietStep.isInstantiable; }
    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.QuietStep.isProgressable; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.QuietStep.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.QuietStep.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.QuietStep.isHarmlessAbility; }
}
