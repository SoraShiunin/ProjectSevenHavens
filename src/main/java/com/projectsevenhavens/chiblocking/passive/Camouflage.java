package com.projectsevenhavens.chiblocking.passive;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.chiblocking.StanceEffects;

/** Both the player's feet and eyes must be concealed. The short effect fades outside cover. */
public final class Camouflage extends ChiAbility implements PassiveAbility {
    private final StanceEffects cover = new StanceEffects(10);

    public Camouflage(Player player) {
        super(player);
    }

    @Override public void progress() {
        if (player.isSneaking() && player.getLocation().getBlock().getType() == Material.TALL_GRASS
                && player.getEyeLocation().getBlock().getType() == Material.TALL_GRASS
                && bPlayer.canBendPassive(this) && bPlayer.canUsePassive(this) && !isRemoved()) {
            cover.maintain(player, PotionEffectType.INVISIBILITY, 10);
        }
    }

    @Override public void remove() {
        if (player != null && !isRemoved()) {
            super.remove();
            cover.clear(player);
        }
    }

    @Override public boolean isProgressable() { return true; }
    @Override public boolean isInstantiable() { return true; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Camouflage"; }
    @Override public long getCooldown() { return 0; }
}
