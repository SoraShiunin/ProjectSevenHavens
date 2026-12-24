package com.projectsevenhavens.spirit.ability.api;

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
        return PrimalConnectionLease.occupied(player) || PrimalLink2.awaiting(player) || Skyrocket.dive(player)
                || Possess.sneak(player) || Phase.finish(player);
    }

    public static boolean reserves(Player player, String selected, boolean releasing) {
        if (PrimalConnectionLease.controlsCaster(player) || TetherAbility.reserves(player, selected)
                || Methods.agilityReserves(player, releasing) || Skyrocket.flying(player)
                || CoreAbility.hasAbility(player, Possess.class) || CoreAbility.hasAbility(player, Phase.class)
                || CoreAbility.hasAbility(player, Levitation.class)
                || (CoreAbility.hasAbility(player, MomentumExchange.class) && !"MomentumExchange".equalsIgnoreCase(selected))) return true;
        if (releasing) return false;
        return SpiritBeam.reserves(player, selected) || CoreAbility.hasAbility(player, Vanish.class)
                || CoreAbility.hasAbility(player, Alleviate.class) || CoreAbility.hasAbility(player, EnergyTransfer.class)
                || CoreAbility.hasAbility(player, com.projectsevenhavens.spirit.ability.water.Purify.class)
                || CoreAbility.hasAbility(player, com.projectsevenhavens.spirit.ability.water.Corrupt.class)
                || Wish.isPreparing(player) || Wish2.isPreparing(player) || Orb.isPreparing(player)
                || (CoreAbility.hasAbility(player, EnergyScreech.class) && !"EnergyScreech".equalsIgnoreCase(selected))
                || (LightBarrier.isPreparing(player) && !"LightBarrier".equalsIgnoreCase(selected))
                || (Enlightenment.isPreparing(player) && !"Enlightenment".equalsIgnoreCase(selected));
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
            if (active != null && active.inputSlot() != newSlot + 1) active.remove();
        }
    }

    public static void bindingChanged(Player player, int slot, String replacement) {
        SpiritBeam.bindingChanged(player, slot, replacement);
        for (var type : BOUND) {
            SpiritAbility active = CoreAbility.getAbility(player, type);
            if (active != null && active.inputSlot() == slot && !active.getName().equalsIgnoreCase(replacement)) active.remove();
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
        return Phase.permitsMove(player, destination) && Levitation.permitsMove(player, destination);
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
