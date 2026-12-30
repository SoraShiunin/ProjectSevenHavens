package com.projectsevenhavens.waterbending.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.chiblocking.StanceEffects;
import com.projectsevenhavens.wilds.Wilds;

/** Swimming gets a short native effect. Never compete with a current by assigning velocity. */
public final class Hydrojet extends WaterAbility implements PassiveAbility {
    private final int amplifier;
    private StanceEffects grace;
    private final int[] effect = new int[1];

    public Hydrojet(Player player) {
        super(player);
        amplifier = Wilds.ticks(this, "swim-amplifier", BloodTuning.Wilds_Hydrojet_SwimAmplifier);
    }

    @Override public void progress() {
        boolean swimming = player.isSwimming();
        var decision1417 = BloodGate.Hydrojet_progress_decision1.observe(swimming);
        if (decision1417.probe == 2) decision1417 = decision1417.observe(player.isInWater());
        boolean wet = decision1417.accept();
        var decision1418 = BloodGate.Hydrojet_progress_decision2.observe(wet);
        if (decision1418.probe == 2) decision1418 = decision1418.observe(bPlayer.canBendPassive(this));
        if (decision1418.probe == 3) decision1418 = decision1418.observe(bPlayer.canUsePassive(this));
        if (decision1418.probe == 4) decision1418 = decision1418.observe(isRemoved());
        boolean allowed = decision1418.accept();
        int lease = BloodRules.armswing_jet(swimming, wet, allowed, grace != null, amplifier, effect);
        if (lease == -2) release();
        if (lease < 0) return;
        if (lease > 0) grace = new StanceEffects(lease);
        grace.maintain(player, PotionEffectType.DOLPHINS_GRACE, effect[0]);
    }

    private void release() {
        var owned = grace;
        grace = null;
        if (owned != null) owned.clear(player);
    }

    @Override public void remove() {
        release();
        super.remove();
    }

    @Override public boolean isInstantiable() { return com.projectsevenhavens.util.BloodCatalog.Hydrojet.isInstantiable; }
    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.Hydrojet.isProgressable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Hydrojet.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Hydrojet.isHarmlessAbility; }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.Hydrojet.getCooldown; }
    @Override public String getName() { return "Hydrojet"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
}
