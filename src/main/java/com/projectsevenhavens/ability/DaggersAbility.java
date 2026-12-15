package com.projectsevenhavens.ability;

import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;

public abstract class DaggersAbility extends ChiAbility implements SubAbility {

	public DaggersAbility(final Player player) {
		super(player);
	}

	@Override
	public Class<? extends Ability> getParentAbility() {
		return ChiAbility.class;
	}

	@Override
	public Element getElement() {
		return Element.DAGGERS;
	}
}
