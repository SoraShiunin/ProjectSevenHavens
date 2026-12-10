package com.projectsevenhavens.spirit.ability.darkspirit.passive;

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
        return "EtherealBody";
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
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.Enabled", true);
    }

    public static double getFallDamageModifier2() {
        return SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.FallDamageModifier");
    }
    
    public static double getAttackDamageModifier() {
        return SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.AttackDamageModifier");
    }
}
