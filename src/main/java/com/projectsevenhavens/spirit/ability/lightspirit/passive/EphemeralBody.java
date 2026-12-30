package com.projectsevenhavens.spirit.ability.lightspirit.passive;

import com.projectsevenhavens.util.BloodTuning;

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
        return com.projectsevenhavens.util.BloodCatalog.EphemeralBody.isSneakAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.EphemeralBody.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.EphemeralBody.isIgniteAbility;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.EphemeralBody.isExplosiveAbility;
    }

    @Override
    public long getCooldown() {
        return com.projectsevenhavens.util.BloodCatalog.EphemeralBody.getCooldown;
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
        return com.projectsevenhavens.util.BloodCatalog.EphemeralBody.isInstantiable;
    }

    @Override
    public boolean isProgressable() {
        return com.projectsevenhavens.util.BloodCatalog.EphemeralBody.isProgressable;
    }

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.Enabled", BloodTuning.Read_Spirits_LightSpirit_Passive_EphemeralBody_Enabled);
    }

    public static double getFallDamageModifier3() {
        return SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.FallDamageModifier");
    }
    
    public static double getMagicDamageModifier() {
        return SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.MagicDamageModifier");
    }
}
