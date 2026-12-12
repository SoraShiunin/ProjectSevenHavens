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
        return true;
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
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
        return player == null ? null : player.getLocation();
    }
}
