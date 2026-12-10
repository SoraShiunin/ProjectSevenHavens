package com.projectsevenhavens.spirit.ability.api;

import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;

import com.projectsevenhavens.spirit.SpiritElement;

public abstract class DarkAbility extends SpiritAbility {

    public DarkAbility(Player player) {
        super(player);
    }

    @Override
    public Element getElement() {
        return SpiritElement.DARK;
    }
}
