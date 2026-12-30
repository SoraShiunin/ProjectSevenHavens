package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
        boolean punch = action == Action.PUNCH, down = action == Action.SNEAK_DOWN;
        IceWalk walk = punch && player.isSneaking() ? CoreAbility.getAbility(player, IceWalk.class) : null;
        boolean clawsBind = "IceClaws".equalsIgnoreCase(name);
        boolean wallBind = "IceWall".equalsIgnoreCase(name);
        var gate2414 = BloodGate.FrostInputs_handle_gate1.observe(walk == null);
        if (gate2414.probe == 2) gate2414 = gate2414.observe(clawsBind);
        if (gate2414.probe == 3) gate2414 = gate2414.observe(wallBind);
        if (gate2414.accept()) return false;
        IceClaws claws = walk == null && clawsBind && !down ? CoreAbility.getAbility(player, IceClaws.class) : null;
        int gesture = BloodRules.freeze_gesture(punch, down, action == Action.SNEAK_UP, walk != null,
                wallBind, clawsBind, claws != null, claws != null && claws.fired(), claws != null && claws.formed());
        switch (gesture) {
            case 1 -> walk.remove();
            case 2 -> IceWall.sneak(player);
            case 3 -> new IceClaws(player);
            case 4 -> claws.fire();
            case 5 -> claws.remove();
            default -> { return false; }
        }
        return true;
    }
}
