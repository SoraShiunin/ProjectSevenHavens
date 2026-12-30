package com.projectsevenhavens.airbending.passive;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.PassiveAbility;

public class GracefulDescent extends AirAbility implements PassiveAbility {

	public GracefulDescent(final Player player) {
		super(player);
	}

	@Override
	public void progress() {

	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.GracefulDescent.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.GracefulDescent.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.GracefulDescent.getCooldown;
	}

	@Override
	public String getName() {
		return "GracefulDescent";
	}

	@Override
	public Location getLocation() {
		return null;
	}

	@Override
	public boolean isInstantiable() {
		return com.projectsevenhavens.util.BloodCatalog.GracefulDescent.isInstantiable;
	}

	@Override
	public boolean isProgressable() {
		return com.projectsevenhavens.util.BloodCatalog.GracefulDescent.isProgressable;
	}
}
