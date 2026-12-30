package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.wilds.Wilds;

/** A held breath removes only accumulated freeze ticks, never fire, potions or health. */
public final class InnerWarmth extends HeatTechnique {
    private final int charge;
    private final int thaw;

    public InnerWarmth(Player player) {
        super(player);
        charge = Wilds.ticks(this, "charge", BloodTuning.Wilds_InnerWarmth_Charge);
        thaw = Wilds.ticks(this, "thaw", BloodTuning.Wilds_InnerWarmth_Thaw);
        CastChecks.open(this, () -> start(false));
    }

    @Override public void progress() {
        long age = getRunningTicks();
        double[] frame = new double[3];
        int phase = BloodRules.finalchiread_warmth(age, charge, thaw, frame);
        var gate1352 = BloodGate.InnerWarmth_progress_gate1.observe(CastChecks.maintain(this, true));
        if (gate1352.probe == 2) gate1352 = gate1352.observe(player.isSneaking());
        if (gate1352.probe == 3) gate1352 = gate1352.observe(phase < 0);
        if (gate1352.accept()) {
            remove();
            return;
        }
        Location chest = player.getLocation().add(0, 1.1, 0);
        if ((phase & 2) != 0) chest.getWorld().spawnParticle(flame(), chest, 2, .2, .2, .2, .005);
        if ((phase & 1) == 0) {
            double angle = age * .38;
            ember(chest.add(Math.cos(angle) * .44, frame[0], Math.sin(angle) * .44));
            return;
        }
        retireEmber();
        if (!commit()) {
            remove();
            return;
        }
        if (player.getFreezeTicks() > 0) {
            var gate1353 = BloodGate.InnerWarmth_progress_gate2.observe(Stamina.spendAmount(this, frame[1]));
            if (gate1353.probe == 2) gate1353 = gate1353.observe(CastChecks.active(this));
            if (gate1353.accept()) {
                remove();
                return;
            }
            player.setFreezeTicks(BloodRules.fire_thaw(player.getFreezeTicks(), (int) frame[2]));
        }
    }

    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.InnerWarmth.isHarmlessAbility; }
    @Override public String getName() { return "InnerWarmth"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.InnerWarmth.getCooldown); }
}
