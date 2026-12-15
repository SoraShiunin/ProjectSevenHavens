package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.waterbending.ice.IceClaws;
import com.projectsevenhavens.waterbending.ice.IceWalk;
import com.projectsevenhavens.waterbending.ice.IceWall;
import com.projectsevenhavens.wilds.WildsInput;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** IceWalk's exit is available even after switching away from PhaseChange. */
public final class FrostInputs implements WildsInput {
    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (action == Action.PUNCH && player.isSneaking()) {
            IceWalk walk = CoreAbility.getAbility(player, IceWalk.class);
            if (walk != null) {
                walk.remove();
                return true;
            }
        }
        if (action == Action.SNEAK_DOWN && "IceWall".equalsIgnoreCase(name)) {
            IceWall.sneak(player);
            return true;
        }
        if (!"IceClaws".equalsIgnoreCase(name)) return false;
        if (action == Action.SNEAK_DOWN) {
            new IceClaws(player);
            return true;
        }
        IceClaws claws = CoreAbility.getAbility(player, IceClaws.class);
        if (claws == null || claws.fired()) return false;
        if (action == Action.PUNCH) {
            claws.fire();
            return true;
        }
        if (action == Action.SNEAK_UP && !claws.formed()) {
            claws.remove();
            return true;
        }
        return false;
    }
}
