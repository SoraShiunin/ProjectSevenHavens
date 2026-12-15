package com.projectsevenhavens.waterbending.passive;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.chiblocking.StanceEffects;
import com.projectsevenhavens.wilds.Wilds;

/** Swimming gets a short native effect. Never compete with a current by assigning velocity. */
public final class Hydrojet extends WaterAbility implements PassiveAbility {
    private final int amplifier;
    private StanceEffects grace;

    public Hydrojet(Player player) {
        super(player);
        amplifier = Math.clamp(Wilds.ticks(this, "swim-amplifier", 8), 0, 255);
    }

    @Override public void progress() {
        if (!player.isSwimming() || !player.isInWater() || !bPlayer.canBendPassive(this)
                || !bPlayer.canUsePassive(this) || isRemoved()) {
            release();
            return;
        }
        if (grace == null) grace = new StanceEffects(25);
        grace.maintain(player, PotionEffectType.DOLPHINS_GRACE, amplifier);
    }

    private void release() {
        var owned = grace;
        grace = null;
        if (owned != null) owned.clear(player);
    }

    @Override public void remove() {
        release();
        super.remove();
    }

    @Override public boolean isInstantiable() { return true; }
    @Override public boolean isProgressable() { return true; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public long getCooldown() { return 0; }
    @Override public String getName() { return "Hydrojet"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
}
