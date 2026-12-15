package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.spirit.utilities.SpiritPalette;


import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import org.bukkit.Color;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

public final class SpiritTether
extends TetherAbility {

    public SpiritTether(Player player) {
        super(player);
    }

    public String getName() {
        return "SpiritTether";
    }

    @Override
    protected boolean sharesEffects() {
        return false;
    }

    @Override
    protected boolean sharesHealth() {
        return true;
    }

    @Override
    protected PotionEffectType intrinsicEffect() {
        return null;
    }

    @Override
    protected Color tetherColor() {
        return SpiritPalette.SPIRIT.color;
    }

    @Override
    public String getDescription() {
        return "Bind your spirit to another living entity. Each partner shares damage and healing with the other while the link holds. The original amount is unchanged. The receiving partner's defenses still apply.";
    }
}
