package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import com.projectsevenhavens.Element;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import org.bukkit.Color;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

public final class LightTether
extends TetherAbility {

    public LightTether(Player player) {
        super(player);
    }

    public String getName() {
        return "LightTether";
    }

    @Override
    public Element getElement() {
        return SpiritElement.LIGHT;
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
        return "Tether your spirit to a nearby living entity. Eligible vanilla buffs, such as Speed or Resistance, are shared while linked.";
    }
}
