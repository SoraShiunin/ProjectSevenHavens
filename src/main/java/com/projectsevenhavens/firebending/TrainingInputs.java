package com.projectsevenhavens.firebending;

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
        if (passive == null || player == null || !player.isOnline() || player.isDead()) return false;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        return profile != null && profile.getPlayer() == player
                && profile.canBendPassive(passive) && profile.canUsePassive(passive);
    }

    @EventHandler
    public void attributes(AbilityRecalculateAttributeEvent event) {
        FieryCalm.adjust(event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void bendingHit(AbilityDamageEntityEvent event) {
        if (!(event.getEntity() instanceof Player target) || event.getSource() == null
                || target.equals(event.getSource()) || !(event.getDamage() > 0)) return;
        double factor = KyoshiArts.incoming(target);
        if (factor == 0) event.setCancelled(true);
        else if (factor != 1) event.setDamage(event.getDamage() * factor);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void weaponHit(EntityDamageByEntityEvent event) {
        // A bending hit also generates a native hit, even if the caster is holding a weapon.
        if (!(event.getEntity() instanceof LivingEntity target) || DamageHandler.isReceivingDamage(target)
                || !(event.getDamage() > 0) || GeneralMethods.isFakeEvent(event)) return;
        double factor = WeaponProspector.outgoing(event, target);
        if (factor == 0) event.setCancelled(true);
        else if (factor != 1) event.setDamage(event.getDamage() * factor);
    }
}
