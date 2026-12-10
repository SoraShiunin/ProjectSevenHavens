package com.projectsevenhavens.spirit.ability.spirit.passive;

import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.PassiveAbility;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;


public class EnergyVeil extends SpiritAbility implements PassiveAbility {
	
	private static final String PATH = "Abilities.Spirits.Neutral.Passive.EnergyVeil.";

	public static double veilApply2(double expAmount) {
		return expAmount;
	}

	public static double veilApply(Player player) {
		var config = SpiritModule.getConfig();
		double maximum = player.getAttribute(Attribute.MAX_HEALTH).getValue();
		double fraction = Math.clamp(player.getHealth() / Math.max(1, maximum), 0, 1);
		double multiplier = config.getDouble(PATH + "experienceMultiplier", 1)
				+ fraction * config.getDouble(PATH + "healthDivider", 1);
		if (player.getHealth() >= maximum) multiplier += config.getDouble(PATH + "maxHPBonus", 1);
		return Double.isFinite(multiplier) ? Math.clamp(multiplier, 1, 10) : 1;
	}

	@Override
	public boolean isEnabled() {
		return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true);
	}
	public static double veilApply;
	
	@Override
	public void progress() {		
	}
	
    public EnergyVeil(Player player) {
        super(player);
    }

    @Override
    public String getAbilityType() {
        return PASSIVE;
    }

    @Override
    public boolean isSneakAbility() {
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return true;
    }

    @Override
    public boolean isIgniteAbility() {
        return false;
    }

    @Override
    public boolean isExplosiveAbility() {
        return false;
    }

    @Override
    public long getCooldown() {
        return 0;
    }

    @Override
    public String getName() {
        return "EnergyVeil";
    }

    @Override
    public Location getLocation() {
        return null;
    }

    @Override
    public boolean isInstantiable() {
        return false;
    }

    @Override
    public boolean isProgressable() {
        return false;
    }

}
