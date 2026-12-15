package com.projectsevenhavens.chiblocking.passive;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.firebending.TrainingInputs;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Only ordinary recovery receives this bonus. Sprint and exhaustion timers still apply. */
public final class TrainedBody extends ChiAbility implements PassiveAbility {
    public TrainedBody(Player player) { super(player); }

    public static double multiplier(Player player) {
        var passive = getAbility(TrainedBody.class);
        return TrainingInputs.available(player, passive)
                ? Math.clamp(Wilds.number(passive, "stamina-regeneration-multiplier", 1.5), 0, 10) : 1;
    }

    @Override public String getName() { return "TrainedBody"; }
    @Override public boolean isInstantiable() { return false; }
    @Override public boolean isProgressable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public long getCooldown() { return 0; }
    @Override public Location getLocation() { return null; }
    @Override public void progress() {}
}
