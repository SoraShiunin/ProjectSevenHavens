package com.projectsevenhavens.spirit.ability.spirit.passive;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.PassiveAbility;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class SpiritualBody extends SpiritAbility implements PassiveAbility {

    public SpiritualBody(Player player) {
        super(player);
    }

    @Override
    public String getAbilityType() {
        return PASSIVE;
    }

    @Override
    public void progress() {}

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritualBody.isSneakAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritualBody.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritualBody.isIgniteAbility;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritualBody.isExplosiveAbility;
    }

    @Override
    public long getCooldown() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritualBody.getCooldown;
    }

    @Override
    public String getName() {
        return "SpiritualBody";
    }

    @Override
    public Location getLocation() {
        return null;
    }

    @Override
    public boolean isInstantiable() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritualBody.isInstantiable;
    }

    @Override
    public boolean isProgressable() {
        return com.projectsevenhavens.util.BloodCatalog.SpiritualBody.isProgressable;
    }

    public static double getFallDamageModifier() {
        var config = SpiritModule.getConfig();
        return BloodRules.ghosts_fall(config.getDouble("Abilities.Spirits.Neutral.SpiritualBody.FallDamageModifier",
                config.getDouble("Abilities.Spirits.Neutral.Passive.SpiritualBody.FallDamageModifier")));
    }
}
