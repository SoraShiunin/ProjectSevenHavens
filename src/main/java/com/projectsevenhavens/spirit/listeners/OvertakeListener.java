package com.projectsevenhavens.spirit.listeners;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;

import com.projectsevenhavens.spirit.ability.dark.combo.Overtake;

public final class OvertakeListener implements Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        if (event.getEntity() instanceof Mob mob && event.getTarget() != null
                && !Overtake.permits(mob, event.getTarget())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity victim)) return;
        Mob mob = event.getDamager() instanceof Mob direct ? direct
                : event.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Mob source ? source : null;
        if (mob != null && !Overtake.permits(mob, victim)) event.setCancelled(true);
    }
}