package com.projectsevenhavens.spirit.ability.darkspirit.passive;

import com.projectsevenhavens.util.BloodTuning;

import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.PassiveAbility;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class DarkAlliance extends DarkAbility implements PassiveAbility {
	
	private static String path = "Abilities.Spirits.DarkSpirit.Passive.DarkAlliance.";
	FileConfiguration config = SpiritModule.getConfig();
	
	public DarkAlliance(Player player) {
		super(player);
	}
	
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", BloodTuning.Read_DarkAlliance_Enabled);
    }
    
	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.DarkAlliance.getCooldown;
	}

	@Override
	public Location getLocation() {
		return null;
	}

	@Override
	public String getName() {
		return "DarkAlliance";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.DarkAlliance.isSneakAbility;
	}

	@Override
	public void progress() {}

	@Override
	public boolean isInstantiable() {
		return com.projectsevenhavens.util.BloodCatalog.DarkAlliance.isInstantiable;
	}

	@Override
	public boolean isProgressable() {
		return com.projectsevenhavens.util.BloodCatalog.DarkAlliance.isProgressable;
	}

	@Override
	public String getAbilityType() {
		return SpiritAbility.PASSIVE;
	}

	@Override
	public boolean isExplosiveAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		// TODO Auto-generated method stub
		return false;
	}
}
