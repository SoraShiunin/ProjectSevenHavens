package com.projectsevenhavens.spirit.ability.spirit.passive;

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
        return "SpiritualBody";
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

    public static double getFallDamageModifier() {
        var config = SpiritModule.getConfig();
        return Math.clamp(config.getDouble("Abilities.Spirits.Neutral.SpiritualBody.FallDamageModifier",
                config.getDouble("Abilities.Spirits.Neutral.Passive.SpiritualBody.FallDamageModifier")), 0, 1);
    }
}
