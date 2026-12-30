package com.projectsevenhavens.spirit.ability.spirit.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
		var gate2102 = BloodGate.EnergyVeil_veilApply_gate1.observe(player.isOnline());
		if (gate2102.probe == 2) gate2102 = gate2102.observe(player.isValid());
		if (gate2102.probe == 3) gate2102 = gate2102.observe(player.isDead());
		if (gate2102.accept()) return 1;
		var config = SpiritModule.getConfig();
		var health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health == null) return 1;
        return BloodRules.ghosts_veil(player.getHealth(), health.getValue(),
                config.getDouble(PATH + "experienceMultiplier", BloodTuning.Read_EnergyVeil_experienceMultiplier), config.getDouble(PATH + "healthDivider", BloodTuning.Read_EnergyVeil_healthDivider),
                config.getDouble(PATH + "maxHPBonus", BloodTuning.Read_EnergyVeil_maxHPBonus));
	}

	@Override
	public boolean isEnabled() {
		return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_EnergyVeil_Enabled);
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
        return com.projectsevenhavens.util.BloodCatalog.EnergyVeil.isSneakAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.EnergyVeil.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.EnergyVeil.isIgniteAbility;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.EnergyVeil.isExplosiveAbility;
    }

    @Override
    public long getCooldown() {
        return com.projectsevenhavens.util.BloodCatalog.EnergyVeil.getCooldown;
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
        return com.projectsevenhavens.util.BloodCatalog.EnergyVeil.isInstantiable;
    }

    @Override
    public boolean isProgressable() {
        return com.projectsevenhavens.util.BloodCatalog.EnergyVeil.isProgressable;
    }

}
