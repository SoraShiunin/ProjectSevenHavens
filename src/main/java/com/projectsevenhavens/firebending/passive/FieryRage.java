package com.projectsevenhavens.firebending.passive;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.firebending.TrainingInputs;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;

import java.util.OptionalDouble;

/** A low-health replacement rate. It never advances the exhaustion or recovery deadline. */
public final class FieryRage extends FireAbility implements PassiveAbility {
    public FieryRage(Player player) { super(player); }

    public static OptionalDouble recovery(Player player, boolean ready) {
        var passive = getAbility(FieryRage.class);
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        if (passive == null || profile == null || !profile.hasElement(Element.FIRE)) return OptionalDouble.empty();
        var maximum = player.getAttribute(Attribute.MAX_HEALTH);
        if (maximum == null || !(maximum.getValue() > 0)
                || player.getHealth() > maximum.getValue() * Math.clamp(Wilds.number(passive, "stamina-health-fraction", .2), 0, 1)
                || !ready && !Wilds.flag(passive, "stamina-regeneration-ignore-delay", true)
                || !TrainingInputs.available(player, passive)) return OptionalDouble.empty();
        return OptionalDouble.of(Math.clamp(Wilds.number(passive, "stamina-regeneration-factor", .5), 0, 10));
    }

    @Override public String getName() { return "FieryRage"; }
    @Override public boolean isInstantiable() { return false; }
    @Override public boolean isProgressable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public long getCooldown() { return 0; }
    @Override public Location getLocation() { return null; }
    @Override public void progress() {}
}
