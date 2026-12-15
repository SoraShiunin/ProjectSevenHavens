package com.projectsevenhavens.ability;

import com.projectsevenhavens.GeneralMethods;
import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;

public abstract class LightningAbility extends FireAbility implements SubAbility {

	public LightningAbility(final Player player) {
		super(player);
	}

	@Override
	public Class<? extends Ability> getParentAbility() {
		return FireAbility.class;
	}

	@Override
	public Element getElement() {
		return Element.LIGHTNING;
	}

	public boolean allowed(org.bukkit.Location at) {
		return CastChecks.permitted(this, at);
	}

	@Override
	public ElementalPart elementAt(org.bukkit.Location point) {
		return ElementalPart.ELECTRIC;
	}

	@Override
	public boolean isIgniteAbility() {
		return false;
	}

	//Overriding these methods to make sure Lightning abilities don't get buffed by blue fire
	@Override
	public double applyModifiersDamage(double value) {
		return GeneralMethods.applyModifiers(value, getDayFactor(1.0));
	}

	@Override
	public double applyModifiersRange(double value) {
		return GeneralMethods.applyModifiers(value, getDayFactor(1.0));
	}

	@Override
	public long applyModifiersCooldown(long value) {
		return (long) GeneralMethods.applyInverseModifiers(value, getDayFactor(1.0));
	}

}
