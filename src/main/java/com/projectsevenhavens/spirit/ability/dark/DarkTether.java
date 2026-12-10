package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.Element;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import org.bukkit.Color;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

public final class DarkTether
extends TetherAbility {

    public DarkTether(Player player) {
        super(player);
    }

    public String getName() {
        return "DarkTether";
    }

    @Override
    public Element getElement() {
        return SpiritElement.DARK;
    }

    @Override
    protected PotionEffectType intrinsicEffect() {
        return PotionEffectType.RESISTANCE;
    }

    @Override
    protected Color tetherColor() {
        return Color.fromRGB((int)125, (int)75, (int)210);
    }

    @Override
    public String getDescription() {
        return "Tether your spirit to a nearby living entity. Tethered entities share your beneficial effects, including those gained while linked.";
    }
}
