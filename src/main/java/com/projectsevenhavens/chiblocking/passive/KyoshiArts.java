package com.projectsevenhavens.chiblocking.passive;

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
                ? Math.clamp(Wilds.number(passive, "bending-damage-factor", .8), 0, 4) : 1;
    }

    @Override public String getName() { return "KyoshiArts"; }
    @Override public boolean isInstantiable() { return false; }
    @Override public boolean isProgressable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public long getCooldown() { return 0; }
    @Override public Location getLocation() { return null; }
    @Override public void progress() {}
}
