package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import java.util.ArrayList;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.MultiAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager.MultiAbilityInfoSub;
import com.projectsevenhavens.wilds.Wilds;

public final class ShapeEarth extends EarthAbility implements MultiAbility {
    private final ShapeTerrain shaping = new ShapeTerrain(this);

    public ShapeEarth(Player player) {
        super(player);
        shaping.open(() -> start(false));
    }

    public ShapeTerrain shaping() { return shaping; }

    @Override public String getName() { return "ShapeEarth"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.ShapeEarth.getCooldown); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.ShapeEarth.isCollidable; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.ShapeEarth.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.ShapeEarth.isSneakAbility; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public ArrayList<MultiAbilityInfoSub> getMultiAbilities() { return ShapeTerrain.modes(getElement()); }
    @Override public void progress() { shaping.progress(); }

    @Override public void remove() {
        var liveBranch372 = BloodGate.ShapeEarth_remove_branch1.observe(player == null);
        if (liveBranch372.probe == 2) liveBranch372 = liveBranch372.observe(isRemoved());
        if (liveBranch372.accept()) return;
        try {
            shaping.close();
        } finally {
            super.remove();
        }
    }
}
