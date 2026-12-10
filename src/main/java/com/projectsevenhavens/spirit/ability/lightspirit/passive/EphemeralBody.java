package com.projectsevenhavens.spirit.ability.lightspirit.passive;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.PassiveAbility;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class EphemeralBody extends LightAbility implements PassiveAbility {

    public EphemeralBody(Player player) {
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
        return "EphemeralBody";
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

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.Enabled", true);
    }

    public static double getFallDamageModifier3() {
        return SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.FallDamageModifier");
    }
    
    public static double getMagicDamageModifier() {
        return SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.MagicDamageModifier");
    }
}
