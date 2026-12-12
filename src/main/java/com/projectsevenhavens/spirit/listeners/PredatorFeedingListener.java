package com.projectsevenhavens.spirit.listeners;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.spirit.ability.dark.PredatorStance;
import com.projectsevenhavens.util.DamageHandler;

/** Feed only from the successful native melee events used by the Wilds reference. */
public final class PredatorFeedingListener implements Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void feed(EntityDamageByEntityEvent event) {
        if (!(event.getFinalDamage() > 0) || !Double.isFinite(event.getFinalDamage())
                || event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                || com.projectsevenhavens.GeneralMethods.isFakeEvent(event)
                || !(event.getDamager() instanceof Player attacker)
                || !(event.getEntity() instanceof LivingEntity victim)
                || DamageHandler.isReceivingDamage(victim)) return;
        BendingPlayer bender = BendingPlayer.getBendingPlayer(attacker);
        if (bender != null && bender.getStance() instanceof PredatorStance predator) predator.feed(victim);
    }
}
