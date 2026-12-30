package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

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
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.ShapeIce.getCooldown); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.ShapeIce.isCollidable; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.ShapeIce.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.ShapeIce.isSneakAbility; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public ArrayList<MultiAbilityInfoSub> getMultiAbilities() { return ShapeTerrain.modes(getElement()); }
    @Override public void progress() { shaping.progress(); }

    @Override public void remove() {
        var liveBranch749 = BloodGate.ShapeIce_remove_branch1.observe(player == null);
        if (liveBranch749.probe == 2) liveBranch749 = liveBranch749.observe(isRemoved());
        if (liveBranch749.accept()) return;
        try {
            shaping.close();
        } finally {
            super.remove();
        }
    }
}
