package com.projectsevenhavens.firebending.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
        var gate1536 = BloodGate.FieryRage_recovery_gate1.observe(passive == null);
        if (gate1536.probe == 2) gate1536 = gate1536.observe(profile == null);
        if (gate1536.probe == 3) gate1536 = gate1536.observe(profile.hasElement(Element.FIRE));
        if (gate1536.accept()) return OptionalDouble.empty();
        var maximum = player.getAttribute(Attribute.MAX_HEALTH);
        var decision790 = BloodGate.FieryRage_recovery_decision1.observe(maximum == null);
        if (decision790.probe == 2) decision790 = decision790.observe(maximum.getValue() > 0);
        if (decision790.probe == 3) decision790 = decision790.observe(BloodRules.fire_passive_health(player.getHealth(), maximum.getValue(), Wilds.number(passive, "stamina-health-fraction", BloodTuning.Wilds_FieryRage_StaminaHealthFraction), true));
        if (decision790.probe == 4) decision790 = decision790.observe(ready);
        if (decision790.probe == 5) decision790 = decision790.observe(Wilds.flag(passive, "stamina-regeneration-ignore-delay", BloodTuning.Wilds_FieryRage_StaminaRegenerationIgnoreDelay));
        if (decision790.probe == 6) decision790 = decision790.observe(TrainingInputs.available(player, passive));
        if (decision790.accept()) return OptionalDouble.empty();
        return OptionalDouble.of(Math.clamp(Wilds.number(passive, "stamina-regeneration-factor", BloodTuning.Wilds_FieryRage_StaminaRegenerationFactor), BloodTuning.Rule_FieryRage_Bounds_stamina_regeneration_factor_Min, BloodTuning.Rule_FieryRage_Bounds_stamina_regeneration_factor_Max));
    }

    @Override public String getName() { return "FieryRage"; }
    @Override public boolean isInstantiable() { return com.projectsevenhavens.util.BloodCatalog.FieryRage.isInstantiable; }
    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.FieryRage.isProgressable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.FieryRage.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.FieryRage.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.FieryRage.isIgniteAbility; }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.FieryRage.getCooldown; }
    @Override public Location getLocation() { return null; }
    @Override public void progress() {}
}
