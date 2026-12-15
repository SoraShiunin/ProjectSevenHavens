package com.projectsevenhavens.ability;

import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;

public abstract class EnergyAbility extends AvatarAbility implements SubAbility {

	public EnergyAbility(final Player player) {
		super(player);
	}

	@Override
	public Class<? extends Ability> getParentAbility() {
		return AvatarAbility.class;
	}

	@Override
	public Element getElement() {
		return Element.ENERGY;
	}
}
