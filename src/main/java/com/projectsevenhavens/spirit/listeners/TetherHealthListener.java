package com.projectsevenhavens.spirit.listeners;

import com.projectsevenhavens.command.Commands;
import java.util.Set;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;


public final class TetherHealthListener
implements Listener {
    private boolean mirroring;

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void damage(EntityDamageEvent event) {
        Entity entity;
        if (this.mirroring || !((entity = event.getEntity()) instanceof LivingEntity)) {
            return;
        }
        LivingEntity source = (LivingEntity)entity;
        double amount = Math.min(source.getHealth(), event.getFinalDamage());
        if (!(amount > 0.0) || !Double.isFinite(amount)) {
            return;
        }
        Set<LivingEntity> partners = TetherAbility.healthPartners(source);
        if (partners.isEmpty()) {
            return;
        }
        Bukkit.getScheduler().runTask(SpiritModule.getInstance(), () -> {
            this.mirroring = true;
            try {
                if (event.isCancelled()) {
                    return;
                }
                for (LivingEntity target : partners) {
                    if (!this.available(target) || !TetherAbility.healthPartners(source).contains(target)) continue;
                    EntityDamageEvent copy = new EntityDamageEvent((Entity)target, EntityDamageEvent.DamageCause.CUSTOM, amount);
                    Bukkit.getPluginManager().callEvent((Event)copy);
                    if (copy.isCancelled() || !this.available(target)) continue;
                    double loss = (Double.isFinite(copy.getDamage()) ? Math.max(0.0, copy.getDamage()) : 0.0);
                    target.setLastDamageCause(copy);
                    target.setHealth(Math.max(0.0, target.getHealth() - loss));
                }
            }
            finally {
                this.mirroring = false;
            }
        });
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void heal(EntityRegainHealthEvent event) {
        Entity entity;
        if (this.mirroring || !((entity = event.getEntity()) instanceof LivingEntity)) {
            return;
        }
        LivingEntity source = (LivingEntity)entity;
        AttributeInstance maximum = source.getAttribute(Attribute.MAX_HEALTH);
        if (maximum == null) {
            return;
        }
        double amount = Math.min(event.getAmount(), maximum.getValue() - source.getHealth());
        if (!(amount > 0.0) || !Double.isFinite(amount)) {
            return;
        }
        Set<LivingEntity> partners = TetherAbility.healthPartners(source);
        if (partners.isEmpty()) {
            return;
        }
        Bukkit.getScheduler().runTask(SpiritModule.getInstance(), () -> {
            this.mirroring = true;
            try {
                if (event.isCancelled()) {
                    return;
                }
                for (LivingEntity target : partners) {
                    double healing;
                    AttributeInstance cap;
                    if (!this.available(target) || !TetherAbility.healthPartners(source).contains(target) || (cap = target.getAttribute(Attribute.MAX_HEALTH)) == null || (healing = Math.min(amount, cap.getValue() - target.getHealth())) <= 0.0) continue;
                    EntityRegainHealthEvent copy = new EntityRegainHealthEvent((Entity)target, healing, EntityRegainHealthEvent.RegainReason.CUSTOM);
                    Bukkit.getPluginManager().callEvent((Event)copy);
                    if (copy.isCancelled() || !this.available(target)) continue;
                    target.setHealth(Math.min(cap.getValue(), target.getHealth() + (Double.isFinite(copy.getAmount()) ? Math.max(0.0, copy.getAmount()) : 0.0)));
                }
            }
            finally {
                this.mirroring = false;
            }
        });
    }

    private boolean available(LivingEntity target) {
        Player player;
        return target.isValid() && !target.isDead() && (!(target instanceof Player) || ((player = (Player)target).isOnline() || player.hasMetadata("NPC")) && player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR && !Commands.invincible.contains(player.getName()));
    }
}
