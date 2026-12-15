package com.projectsevenhavens.airbending;

import java.util.List;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.wilds.WildsInput;

/** The two gust combos use ComboManager's ordinary recipe handling. */
public final class GustInputs implements WildsInput {
    private static final List<Class<? extends CoreAbility>> TYPES = List.of(AirBlade.class, AirKick.class,
            AirSlam.class, AirSpin.class, GaleGust.class, SonicBlast.class);

    @Override
    public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (action == Action.PUNCH && "AirBlade".equals(name)) new AirBlade(player);
        else if (action == Action.PUNCH && "GaleGust".equals(name)) new GaleGust(player);
        else if (action == Action.SNEAK_DOWN && "AirKick".equals(name)) new AirKick(player);
        else if (action == Action.SNEAK_DOWN && "SonicBlast".equals(name)) new SonicBlast(player);
        else if (action == Action.SNEAK_UP) {
            SonicBlast blast = SonicBlast.charging(player);
            if (blast == null) return false;
            if (!"SonicBlast".equals(name)) {
                blast.remove();
                return false;
            }
            blast.release();
        } else return false;
        return true;
    }

    @Override
    public void leave(Player player) {
        for (var type : TYPES) {
            for (var cast : List.copyOf(CoreAbility.getAbilities(player, type))) cast.remove();
        }
    }

    @Override public void clear() {
        for (var type : TYPES) {
            for (var cast : List.copyOf(CoreAbility.getAbilities(type))) cast.remove();
        }
    }
}
