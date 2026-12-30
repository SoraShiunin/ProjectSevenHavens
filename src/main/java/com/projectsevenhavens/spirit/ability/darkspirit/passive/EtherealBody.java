package com.projectsevenhavens.spirit.ability.darkspirit.passive;

import com.projectsevenhavens.util.BloodTuning;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.PassiveAbility;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;

public class EtherealBody extends DarkAbility implements PassiveAbility {

    public EtherealBody(Player player) {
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
        return com.projectsevenhavens.util.BloodCatalog.EtherealBody.isSneakAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.EtherealBody.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.EtherealBody.isIgniteAbility;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.EtherealBody.isExplosiveAbility;
    }

    @Override
    public long getCooldown() {
        return com.projectsevenhavens.util.BloodCatalog.EtherealBody.getCooldown;
    }

    @Override
    public String getName() {
        return "EtherealBody";
    }

    @Override
    public Location getLocation() {
        return null;
    }

    @Override
    public boolean isInstantiable() {
        return com.projectsevenhavens.util.BloodCatalog.EtherealBody.isInstantiable;
    }

    @Override
    public boolean isProgressable() {
        return com.projectsevenhavens.util.BloodCatalog.EtherealBody.isProgressable;
    }

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.Enabled", BloodTuning.Read_Spirits_DarkSpirit_Passive_EtherealBody_Enabled);
    }

    public static double getFallDamageModifier2() {
        return SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.FallDamageModifier");
    }
    
    public static double getAttackDamageModifier() {
        return SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.AttackDamageModifier");
    }
}
