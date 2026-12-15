package com.projectsevenhavens.waterbending.ice;

import java.util.ArrayList;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.MultiAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager.MultiAbilityInfoSub;
import com.projectsevenhavens.earthbending.ShapeTerrain;
import com.projectsevenhavens.wilds.Wilds;

public final class ShapeIce extends IceAbility implements MultiAbility {
    private final ShapeTerrain shaping = new ShapeTerrain(this);

    public ShapeIce(Player player) {
        super(player);
        shaping.open(() -> start(false));
    }

    public ShapeTerrain shaping() { return shaping; }

    @Override public String getName() { return "ShapeIce"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 500); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public ArrayList<MultiAbilityInfoSub> getMultiAbilities() { return ShapeTerrain.modes(getElement()); }
    @Override public void progress() { shaping.progress(); }

    @Override public void remove() {
        if (player == null || isRemoved()) return;
        try {
            shaping.close();
        } finally {
            super.remove();
        }
    }
}
