package com.projectsevenhavens.airbending.passive;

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
        if (!player.isOnline() || player.isDead() || listener.getWorld() != player.getWorld()) return false;
        switch (listener.getType()) {
            case SCULK_SENSOR, CALIBRATED_SCULK_SENSOR, SCULK_SHRIEKER -> {
                var passive = getAbility(QuietStep.class);
                var profile = BendingPlayer.getBendingPlayer(player);
                return profile != null && PassiveManager.hasPassive(player, passive) && profile.canUsePassive(passive)
                        && !RegionProtection.isRegionProtected(player, listener.getLocation(), passive);
            }
            default -> { return false; }
        }
    }

    @Override public String getName() { return "QuietStep"; }
    @Override public void progress() {}
    @Override public Location getLocation() { return null; }
    @Override public long getCooldown() { return 0; }
    @Override public boolean isInstantiable() { return false; }
    @Override public boolean isProgressable() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
}
