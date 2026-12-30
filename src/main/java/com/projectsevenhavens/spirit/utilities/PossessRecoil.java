package com.projectsevenhavens.spirit.utilities;

import org.bukkit.Location;

import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.spirit.Possess;

public class PossessRecoil extends SpiritAbility {

    public PossessRecoil(Possess possess) {
        super(possess.getPlayer());
        // This hidden damage label has no separate Enabled setting or player cast.
        this.player = possess.getPlayer();
        this.bPlayer = possess.getBendingPlayer();
    }

    @Override
    public boolean isHiddenAbility() {
        return com.projectsevenhavens.util.BloodCatalog.PossessRecoil.isHiddenAbility;
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    @Override
    public void progress() {}

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.PossessRecoil.isSneakAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.PossessRecoil.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.PossessRecoil.isIgniteAbility;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.PossessRecoil.isExplosiveAbility;
    }

    @Override
    public long getCooldown() {
        return com.projectsevenhavens.util.BloodCatalog.PossessRecoil.getCooldown;
    }

    @Override
    public String getName() {
        return "PossessRecoil";
    }

    @Override
    public Location getLocation() {
        return player == null ? null : player.getLocation();
    }
}
