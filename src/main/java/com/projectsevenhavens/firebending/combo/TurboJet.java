package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.firebending.JetInputs;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.wilds.Wilds;

/** HeatControl down, Jets up. Hold Back in midair to shed horizontal speed instead. */
public final class TurboJet extends FireAbility implements ComboAbility {
    private static final Set<UUID> OPENING = new HashSet<>();
    private long cooldown;

    public TurboJet(Player player) {
        super(player);
        var gate1430 = BloodGate.TurboJet_TurboJet_gate1.observe(bPlayer == null);
        if (gate1430.probe == 2) gate1430 = gate1430.observe(hasAbility(player, TurboJet.class));
        if (gate1430.probe == 3) gate1430 = gate1430.observe(JetInputs.available(this));
        if (gate1430.probe == 4) gate1430 = gate1430.observe(OPENING.add(player.getUniqueId()));
        if (gate1430.accept()) return;
        try {
            if (bPlayer.canBendIgnoreBinds(this)) launch();
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally { OPENING.remove(player.getUniqueId()); }
    }

    private boolean freeFall() {
        var decision759 = BloodGate.TurboJet_freeFall_decision1.observe(player.isOnGround());
        if (decision759.probe == 2) decision759 = decision759.observe(player.isInWater());
        if (decision759.probe == 3) decision759 = decision759.observe(player.isSwimming());
        if (decision759.probe == 4) decision759 = decision759.observe(player.isFlying());
        if (decision759.probe == 5) decision759 = decision759.observe(player.isInsideVehicle());
        if (decision759.probe == 6) decision759 = decision759.observe(player.isClimbing());
        if (decision759.probe == 7) decision759 = decision759.observe(player.isGliding());
        if (decision759.probe == 8) decision759 = decision759.observe(player.isRiptiding());
        if (decision759.probe == 9) decision759 = decision759.observe(bPlayer.isBloodbent());
        if (decision759.probe == 10) decision759 = decision759.observe(bPlayer.isControlledByMetalClips());
        if (decision759.probe == 11) decision759 = decision759.observe(bPlayer.isParalyzed());
        if (decision759.probe == 12) decision759 = decision759.observe(player.getLocation().getBlock().isLiquid());
        return decision759.accept();
    }

    private void launch() {
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_TurboJet_Cooldown);
        var decision760 = BloodGate.TurboJet_launch_decision1.observe(player.isOnGround());
        if (decision760.probe == 2) decision760 = decision760.observe(player.getCurrentInput().isBackward());
        boolean brake = decision760.accept();
        Vector before = player.getVelocity();
        var gate1431 = BloodGate.TurboJet_launch_gate1.observe(brake);
        if (gate1431.probe == 2) gate1431 = gate1431.observe(freeFall());
        if (gate1431.accept()) return;
        Vector basis = brake ? before : CastChecks.horizontal(player);
        double[] thrust = new double[17];
        int end = BloodRules.combojet_turbo(brake, basis.getX(), basis.getY(), basis.getZ(),
                brake ? Wilds.number(this, "brake-minimum", BloodTuning.Wilds_TurboJet_BrakeMinimum) : 0,
                brake ? Wilds.number(this, "brake-retained", BloodTuning.Wilds_TurboJet_BrakeRetained) : Wilds.number(this, "speed", BloodTuning.Wilds_TurboJet_Speed),
                brake ? 0 : Wilds.number(this, "lift", BloodTuning.Wilds_TurboJet_Lift), thrust);
        if (end == 0) return;
        Vector motion = new Vector(thrust[0], thrust[1], thrust[2]);
        if (!CastChecks.canMove(this, player, motion)) return;
        start(false);
        if (!CastChecks.active(this)) return;
        if (!JetInputs.thrust(this, motion.clone(), actual -> (!brake || actual.equals(motion)
                && freeFall() && before.equals(player.getVelocity())) && bPlayer.canBendIgnoreBinds(this)
                && bPlayer.canBendWithWeapons(getElement()) && CastChecks.active(this) && Stamina.spend(this, false))) {
            remove();
            return;
        }
        ChatUtil.castStarted(this);
        bPlayer.addCooldown(this);
        Location feet = player.getLocation();
        var gate1432 = BloodGate.TurboJet_launch_gate2.observe(CastChecks.permitted(this, feet));
        if (gate1432.probe == 2) gate1432 = gate1432.observe(reactAt(feet));
        if (gate1432.accept()) return;
        if (end > 3) {
            for (int i = 3; i < end; i += 2) {
                Location flare = feet.clone().add(thrust[i], 0, thrust[i+1]);
                if (CastChecks.permitted(this, flare)) playFirebendingParticles(flare, 2, .04, .03, .04);
            }
            if (getConfig().getBoolean("Properties.Fire.PlaySound"))
                feet.getWorld().playSound(feet, Sound.BLOCK_FIRE_EXTINGUISH, .45f, .72f);
            return;
        }
        playFirebendingParticles(feet, 8, .15, .15, .15);
        playFirebendingSound(feet);
    }

    @Override public Object createNewComboInstance(Player player) { return new TurboJet(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public void progress() { remove(); }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.TurboJet.consumesSustainedStamina; }
    @Override public String getName() { return "TurboJet"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.TurboJet.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.TurboJet.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.TurboJet.isCollidable; }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.FLAME; }
}
