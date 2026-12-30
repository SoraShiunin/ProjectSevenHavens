package com.projectsevenhavens.chiblocking.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.chiblocking.StanceEffects;

/** Both the player's feet and eyes must be concealed. The short effect fades outside cover. */
public final class Camouflage extends ChiAbility implements PassiveAbility {
    private final StanceEffects cover = new StanceEffects(10);

    public Camouflage(Player player) {
        super(player);
    }

    @Override public void progress() {
        if (BloodGate.Camouflage_sneakEdge.observe(player.isSneaking()).accept()) return;
        boolean feet = player.getLocation().getBlock().getType() == Material.TALL_GRASS;
        int level = BloodRules.martial_conceal(feet, feet && player.getEyeLocation().getBlock().getType() == Material.TALL_GRASS);
        var gate528 = BloodGate.Camouflage_progress_gate1.observe(level >= 0);
        if (gate528.probe == 2) gate528 = gate528.observe(bPlayer.canBendPassive(this));
        if (gate528.probe == 3) gate528 = gate528.observe(bPlayer.canUsePassive(this));
        if (gate528.probe == 4) gate528 = gate528.observe(isRemoved());
        if (gate528.accept()) {
            cover.maintain(player, PotionEffectType.INVISIBILITY, level);
        }
    }

    @Override public void remove() {
        var liveBranch121 = BloodGate.Camouflage_remove_branch1.observe(player != null);
        if (liveBranch121.probe == 2) liveBranch121 = liveBranch121.observe(isRemoved());
        if (liveBranch121.accept()) {
            super.remove();
            cover.clear(player);
        }
    }

    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.Camouflage.isProgressable; }
    @Override public boolean isInstantiable() { return com.projectsevenhavens.util.BloodCatalog.Camouflage.isInstantiable; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Camouflage.isCollidable; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Camouflage.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Camouflage.isSneakAbility; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Camouflage"; }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.Camouflage.getCooldown; }
}
