package com.projectsevenhavens.spirit.utilities;

import org.bukkit.Location;

import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.spirit.Possess;

public class PossessRecoil extends SpiritAbility {

    public PossessRecoil(Possess possess) {
        super(possess.getPlayer());
    }

    @Override
    public boolean isHiddenAbility() {
        return true;
    }

    @Override
    public String getAbilityType() {
        return null;
    }

    @Override
    public void progress() {}

    @Override
    public boolean isSneakAbility() {
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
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
        return "PossessRecoil";
    }

    @Override
    public Location getLocation() {
        return null;
    }
}