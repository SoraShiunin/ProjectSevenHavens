package com.projectsevenhavens.ability;

import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;

public abstract class IceAbility extends WaterAbility implements SubAbility {

	public IceAbility(final Player player) {
		super(player);
	}

	@Override
	public Class<? extends Ability> getParentAbility() {
		return WaterAbility.class;
	}

	@Override
	public Element getElement() {
		return Element.ICE;
	}

}
