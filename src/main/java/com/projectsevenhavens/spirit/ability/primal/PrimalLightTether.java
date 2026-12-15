package com.projectsevenhavens.spirit.ability.primal;

import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import com.projectsevenhavens.Element;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import org.bukkit.Color;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

public final class PrimalLightTether
extends TetherAbility {

    public PrimalLightTether(Player player) {
        super(player);
    }

    public String getName() {
        return "PrimalLightTether";
    }

    @Override
    public Element getElement() {
        return SpiritElement.PRIMAL;
    }

    @Override
    protected boolean isAreaTether() {
        return true;
    }

    @Override
    protected boolean sharesEffects() {
        return false;
    }

    @Override
    protected PotionEffectType intrinsicEffect() {
        return PotionEffectType.REGENERATION;
    }

    @Override
    protected Color tetherColor() {
        return SpiritPalette.LIGHT.color;
    }

    @Override
    public String getDescription() {
        return "Connect your primal spirit to surrounding living entities. These bonds can have positive effects while the entities remain nearby.";
    }

    @Override
    public String getInstructions() {
        return "Hold sneak until the spirals tether surrounding living entities. Tap sneak again to disconnect this tether. Each link breaks when its target strays too far.";
    }
}
