package com.projectsevenhavens.spirit.ability.api;

import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;

import com.projectsevenhavens.spirit.SpiritElement;

public abstract class LightAbility extends SpiritAbility {

    public LightAbility(Player player) {
        super(player);
    }

    @Override
    public Element getElement() {
        return SpiritElement.LIGHT;
    }
}
