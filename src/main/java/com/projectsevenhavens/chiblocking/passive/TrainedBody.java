package com.projectsevenhavens.chiblocking.passive;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
                ? BloodRules.martial_factor(Wilds.number(passive, "stamina-regeneration-multiplier", BloodTuning.Wilds_TrainedBody_StaminaRegenerationMultiplier), true) : 1;
    }

    @Override public String getName() { return "TrainedBody"; }
    @Override public boolean isInstantiable() { return com.projectsevenhavens.util.BloodCatalog.TrainedBody.isInstantiable; }
    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.TrainedBody.isProgressable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.TrainedBody.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.TrainedBody.isHarmlessAbility; }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.TrainedBody.getCooldown; }
    @Override public Location getLocation() { return null; }
    @Override public void progress() {}
}
