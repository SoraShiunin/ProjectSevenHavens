package com.projectsevenhavens.spirit.ability.spirit;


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
        return Color.fromRGB((int)75, (int)175, (int)255);
    }

    @Override
    public String getDescription() {
        return "Bind your spirit to another living entity. Damage taken and health recovered by either partner are mirrored in full to the other, without splitting the original amount.";
    }
}
