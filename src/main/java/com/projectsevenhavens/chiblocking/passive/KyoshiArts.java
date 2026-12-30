package com.projectsevenhavens.chiblocking.passive;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.firebending.TrainingInputs;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Mitigate an incoming bending attack before armor and the native damage event. */
public final class KyoshiArts extends ChiAbility implements PassiveAbility {
    public KyoshiArts(Player player) { super(player); }

    public static double incoming(Player target) {
        var passive = getAbility(KyoshiArts.class);
        return TrainingInputs.available(target, passive)
                ? BloodRules.martial_factor(Wilds.number(passive, "bending-damage-factor", BloodTuning.Wilds_KyoshiArts_BendingDamageFactor), false) : 1;
    }

    @Override public String getName() { return "KyoshiArts"; }
    @Override public boolean isInstantiable() { return com.projectsevenhavens.util.BloodCatalog.KyoshiArts.isInstantiable; }
    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.KyoshiArts.isProgressable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.KyoshiArts.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.KyoshiArts.isHarmlessAbility; }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.KyoshiArts.getCooldown; }
    @Override public Location getLocation() { return null; }
    @Override public void progress() {}
}
