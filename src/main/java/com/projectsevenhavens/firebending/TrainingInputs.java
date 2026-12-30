package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.chiblocking.passive.KyoshiArts;
import com.projectsevenhavens.chiblocking.passive.WeaponProspector;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.event.AbilityRecalculateAttributeEvent;
import com.projectsevenhavens.firebending.passive.FieryCalm;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.WildsInput;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/** Fire and Chi training use the player's current permissions, toggles and restrictions. */
public final class TrainingInputs implements WildsInput {
    public static boolean available(Player player, CoreAbility passive) {
        var gate1369 = BloodGate.TrainingInputs_available_gate1.observe(passive == null);
        if (gate1369.probe == 2) gate1369 = gate1369.observe(player == null);
        if (gate1369.probe == 3) gate1369 = gate1369.observe(player.isOnline());
        if (gate1369.probe == 4) gate1369 = gate1369.observe(player.isDead());
        if (gate1369.accept()) return false;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        var decision731 = BloodGate.TrainingInputs_available_decision1.observe(profile != null);
        if (decision731.probe == 2) decision731 = decision731.observe(profile.getPlayer() == player);
        if (decision731.probe == 3) decision731 = decision731.observe(profile.canActivatePassive(passive));
        return decision731.accept();
    }

    @EventHandler
    public void attributes(AbilityRecalculateAttributeEvent event) {
        FieryCalm.adjust(event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void bendingHit(AbilityDamageEntityEvent event) {
        if (!(event.getEntity() instanceof Player target)) return;
        var liveBranch494 = BloodGate.TrainingInputs_bendingHit_branch1.observe(event.getSource() == null);
        if (liveBranch494.probe == 2) liveBranch494 = liveBranch494.observe(target.equals(event.getSource()));
        if (liveBranch494.probe == 3) liveBranch494 = liveBranch494.observe(event.getDamage() > 0);
        if (liveBranch494.accept()) return;
        double factor = KyoshiArts.incoming(target);
        double[] adjusted = {event.getDamage()};
        int action = BloodRules.heat_training(factor, adjusted);
        if (action < 0) event.setCancelled(true);
        else if (action > 0) event.setDamage(adjusted[0]);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void weaponHit(EntityDamageByEntityEvent event) {
        // A bending hit also generates a native hit, even if the caster is holding a weapon.
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        var liveBranch495 = BloodGate.TrainingInputs_weaponHit_branch1.observe(DamageHandler.isReceivingDamage(target));
        if (liveBranch495.probe == 2) liveBranch495 = liveBranch495.observe(event.getDamage() > 0);
        if (liveBranch495.probe == 3) liveBranch495 = liveBranch495.observe(GeneralMethods.isFakeEvent(event));
        if (liveBranch495.accept()) return;
        double factor = WeaponProspector.outgoing(event, target);
        double[] adjusted = {event.getDamage()};
        int action = BloodRules.heat_training(factor, adjusted);
        if (action < 0) event.setCancelled(true);
        else if (action > 0) event.setDamage(adjusted[0]);
    }
}
