package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodRules;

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
        SonicBlast blast = action == Action.SNEAK_UP ? SonicBlast.charging(player) : null;
        switch (BloodRules.breeze_gesture(action == Action.PUNCH, action == Action.SNEAK_DOWN,
                action == Action.SNEAK_UP, "AirBlade".equals(name), "GaleGust".equals(name),
                "AirKick".equals(name), "SonicBlast".equals(name), blast != null)) {
            case -1 -> { blast.remove(); return false; }
            case 1 -> new AirBlade(player);
            case 2 -> new GaleGust(player);
            case 3 -> new AirKick(player);
            case 4 -> new SonicBlast(player);
            case 5 -> blast.release();
            default -> { return false; }
        }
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
