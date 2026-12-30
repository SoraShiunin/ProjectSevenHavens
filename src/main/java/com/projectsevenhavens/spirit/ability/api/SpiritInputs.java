package com.projectsevenhavens.spirit.ability.api;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.List;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.spirit.ability.dark.Berserker;
import com.projectsevenhavens.spirit.ability.dark.Corruption;
import com.projectsevenhavens.spirit.ability.dark.DarkSoar;
import com.projectsevenhavens.spirit.ability.dark.HuntStance;
import com.projectsevenhavens.spirit.ability.dark.Intoxicate;
import com.projectsevenhavens.spirit.ability.dark.MaliceStance;
import com.projectsevenhavens.spirit.ability.dark.Onslaught;
import com.projectsevenhavens.spirit.ability.dark.PredatorStance;
import com.projectsevenhavens.spirit.ability.dark.Echoes;
import com.projectsevenhavens.spirit.ability.dark.Sap;
import com.projectsevenhavens.spirit.ability.dark.Shackle;
import com.projectsevenhavens.spirit.ability.dark.Shadow;
import com.projectsevenhavens.spirit.ability.dark.Strike;
import com.projectsevenhavens.spirit.ability.dark.combo.Infest;
import com.projectsevenhavens.spirit.ability.dark.combo.Nightmare;
import com.projectsevenhavens.spirit.ability.dark.combo.Overtake;
import com.projectsevenhavens.spirit.ability.dark.combo.Pandemonium;
import com.projectsevenhavens.spirit.ability.light.Alleviate;
import com.projectsevenhavens.spirit.ability.light.EnergyTransfer;
import com.projectsevenhavens.spirit.ability.light.Enlightenment;
import com.projectsevenhavens.spirit.ability.light.LightBarrier;
import com.projectsevenhavens.spirit.ability.light.LightSoar;
import com.projectsevenhavens.spirit.utilities.WishShield;
import com.projectsevenhavens.spirit.ability.light.LightDome;
import com.projectsevenhavens.spirit.ability.light.Orb;
import com.projectsevenhavens.spirit.ability.light.Safeguard;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.ability.light.Wish;
import com.projectsevenhavens.spirit.ability.light.Wish2;
import com.projectsevenhavens.spirit.ability.light.combo.RadiantCorruption;
import com.projectsevenhavens.spirit.ability.light.combo.Rejuvenate;
import com.projectsevenhavens.spirit.ability.light.combo.Sanctuary;
import com.projectsevenhavens.spirit.ability.spirit.Agility2;
import com.projectsevenhavens.spirit.ability.spirit.Dash;
import com.projectsevenhavens.spirit.ability.spirit.EnergyScreech;
import com.projectsevenhavens.spirit.ability.spirit.Float;
import com.projectsevenhavens.spirit.ability.spirit.Float2;
import com.projectsevenhavens.spirit.ability.spirit.MomentumExchange;
import com.projectsevenhavens.spirit.ability.spirit.Possess;
import com.projectsevenhavens.spirit.ability.spirit.SelfScale;
import com.projectsevenhavens.spirit.ability.spirit.Paint;
import com.projectsevenhavens.spirit.ability.spirit.Soar;
import com.projectsevenhavens.spirit.ability.spirit.SpiritStruck;
import com.projectsevenhavens.spirit.ability.spirit.Swap;
import com.projectsevenhavens.spirit.ability.spirit.Vanish;
import com.projectsevenhavens.spirit.ability.spirit.Vortex;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.ability.spirit.combo.Phase;
import com.projectsevenhavens.spirit.ability.spirit.combo.Skyrocket;
import com.projectsevenhavens.spirit.ability.water.SpiritConversion;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.spirit.ability.primal.PrimalLink2;

/** Shared input ownership for the built-in Spirit casts. No state is stored on the player. */
public final class SpiritInputs {
    private SpiritInputs() {}

    private static final List<Class<? extends SpiritAbility>> BOUND = List.of(
            Dash.class, Soar.class, Agility2.class, LightSoar.class, DarkSoar.class, Float.class, Float2.class,
            EnergyTransfer.class, EnergyScreech.class, MomentumExchange.class);

    /** Exit and dive controls win even when the owner switched to an unrelated bind. */
    public static boolean punch(Player player) {
        if (Skyrocket.dive(player)) return true;
        Possess.punchPossessing(player);
        return PrimalConnectionLease.controlsCaster(player);
    }

    public static boolean sneak(Player player) {
        var policy = BloodGate.SpiritInputs_sneak;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> PrimalConnectionLease.occupied(player);
                case 2 -> PrimalLink2.awaiting(player);
                case 3 -> Skyrocket.dive(player);
                case 4 -> Possess.sneak(player);
                case 5 -> Phase.finish(player);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean reserves(Player player, String selected, boolean releasing) {
        var gate1630 = BloodGate.SpiritInputs_reserves_gate1.observe(PrimalConnectionLease.controlsCaster(player));
        if (gate1630.probe == 2) gate1630 = gate1630.observe(TetherAbility.reserves(player, selected));
        if (gate1630.probe == 3) gate1630 = gate1630.observe(Methods.agilityReserves(player, releasing));
        if (gate1630.probe == 4) gate1630 = gate1630.observe(Skyrocket.flying(player));
        if (gate1630.accept()) return true;
        var decision827 = BloodGate.SpiritInputs_reserves_decision1.observe(CoreAbility.hasAbility(player, Possess.class));
        if (decision827.probe == 2) decision827 = decision827.observe(CoreAbility.hasAbility(player, Phase.class));
        if (decision827.probe == 3) decision827 = decision827.observe(CoreAbility.hasAbility(player, Levitation.class));
        boolean locked = decision827.accept();
        return BloodRules.spirits_reserve(releasing, locked,
                CoreAbility.hasAbility(player, MomentumExchange.class), "MomentumExchange".equalsIgnoreCase(selected),
                !releasing && SpiritBeam.reserves(player, selected),
                !releasing && (CoreAbility.hasAbility(player, Vanish.class) || CoreAbility.hasAbility(player, Alleviate.class)
                        || CoreAbility.hasAbility(player, EnergyTransfer.class)
                        || CoreAbility.hasAbility(player, com.projectsevenhavens.spirit.ability.water.Purify.class)
                        || CoreAbility.hasAbility(player, com.projectsevenhavens.spirit.ability.water.Corrupt.class)),
                !releasing && (Wish.isPreparing(player) || Wish2.isPreparing(player) || Orb.isPreparing(player)),
                !releasing && CoreAbility.hasAbility(player, EnergyScreech.class), "EnergyScreech".equalsIgnoreCase(selected),
                !releasing && LightBarrier.isPreparing(player), "LightBarrier".equalsIgnoreCase(selected),
                !releasing && Enlightenment.isPreparing(player), "Enlightenment".equalsIgnoreCase(selected));
    }

    /** Apply only after an uncancelled release. Bukkit's sneaking flag can still reflect the previous tick. */
    public static void release(Player player) {
        TetherAbility.release(player);
        SpiritBeam.release(player);
        Methods.releaseSoar(player);
        stop(player, EnergyTransfer.class);
        stop(player, EnergyScreech.class);
        Vanish.release(player);
        Possess.release(player);
        Paint.release(player);
        SpiritConversion.release(player);
        Alleviate.release(player);
        LightDome.release(player);
        Shelter.release(player);
        LightBarrier.release(player);
        Enlightenment.release(player);
        Wish.release(player);
        Wish2.release(player);
        Orb.release(player);
    }

    public static void slotChanged(Player player, int newSlot) {
        TetherAbility.preparationSlotChanged(player, newSlot);
        Methods.neutralSlotChanged(player, newSlot);
        SpiritConversion.slotChanged(player, newSlot);
        for (Class<? extends SpiritAbility> type : List.of(EnergyTransfer.class, EnergyScreech.class, MomentumExchange.class)) {
            SpiritAbility active = CoreAbility.getAbility(player, type);
            var effectGate285 = BloodGate.SpiritInputs_slotChanged_effect1.observe(active != null);
            if (effectGate285.probe == 2) effectGate285 = effectGate285.observe(active.inputSlot() != newSlot + 1);
            if (effectGate285.accept()) active.remove();
        }
    }

    public static void bindingChanged(Player player, int slot, String replacement) {
        SpiritBeam.bindingChanged(player, slot, replacement);
        for (var type : BOUND) {
            SpiritAbility active = CoreAbility.getAbility(player, type);
            var effectGate286 = BloodGate.SpiritInputs_bindingChanged_effect1.observe(active != null);
            if (effectGate286.probe == 2) effectGate286 = effectGate286.observe(active.inputSlot() == slot);
            if (effectGate286.probe == 3) effectGate286 = effectGate286.observe(active.getName().equalsIgnoreCase(replacement));
            if (effectGate286.accept()) active.remove();
        }
        Vanish.bindingChanged(player, slot, replacement);
        Possess.bindingChanged(player, slot, replacement);
        Swap.bindingChanged(player, slot, replacement);
        SpiritConversion.bindingChanged(player, slot, replacement);
        Alleviate.bindingChanged(player, slot, replacement);
        LightDome.bindingChanged(player, slot, replacement);
        Shelter.bindingChanged(player, slot, replacement);
        LightBarrier.bindingChanged(player, slot, replacement);
        Enlightenment.bindingChanged(player, slot, replacement);
        Wish.bindingChanged(player, slot, replacement);
        Wish2.bindingChanged(player, slot, replacement);
        Orb.bindingChanged(player, slot, replacement);
    }

    public static boolean permitsMove(Player player, Location destination) {
        var policy = BloodGate.SpiritInputs_permitsMove;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Phase.permitsMove(player, destination);
                case 2 -> Levitation.permitsMove(player, destination);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static void gameModeChanged(Player player) {
        stop(player, Phase.class);
        stop(player, Levitation.class);
    }

    /** Death, world change and disconnect cancel holds without triggering release rewards or blinks. */
    public static void leave(Player player) {
        com.projectsevenhavens.spirit.listeners.SpiritReactions.leave(player);
        WishShield.release(player);
        LightBarrier.unshare(player);
        TetherAbility.endOwned(player);
        Possess.leave(player);
        stop(player, SelfScale.class);
        stop(player, Paint.class);
        SpiritBeam.release(player);
        SpiritConversion.leave(player);
        // Never synthesize a sneak release here. A release blinks Shadow and fires Nightmare.
        for (var type : List.of(Shadow.class, Nightmare.class, Onslaught.class, Intoxicate.class, Echoes.class,
                Sap.class, Strike.class, Shackle.class, SpiritStruck.class, Overtake.class, Corruption.class,
                Berserker.class, HuntStance.class, PredatorStance.class, MaliceStance.class)) stop(player, type);
        for (var type : BOUND) stop(player, type);
        for (var type : List.of(Vortex.class, Infest.class, Pandemonium.class, RadiantCorruption.class,
                Rejuvenate.class, Sanctuary.class)) stop(player, type);
        for (var type : List.of(Phase.class, Levitation.class, Skyrocket.class, Vanish.class, Swap.class,
                LightDome.class, Safeguard.class, Shelter.class, Alleviate.class, LightBarrier.class,
                Enlightenment.class, Wish.class, Wish2.class, Orb.class)) stop(player, type);
    }

    private static void stop(Player player, Class<? extends CoreAbility> type) {
        for (var active : List.copyOf(CoreAbility.getAbilities(player, type))) {
            if (!active.isRemoved()) active.remove();
        }
    }
}
