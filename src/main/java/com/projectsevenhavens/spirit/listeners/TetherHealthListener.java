package com.projectsevenhavens.spirit.listeners;

import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;

public final class TetherHealthListener implements Listener {
    private boolean mirroring;

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (mirroring || !(event.getEntity() instanceof LivingEntity source)) return;
        double amount = Math.min(source.getHealth(), event.getFinalDamage());
        if (!(amount > 0) || !Double.isFinite(amount)) return;
        mirror(source, event, amount, false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void heal(EntityRegainHealthEvent event) {
        if (mirroring || !(event.getEntity() instanceof LivingEntity source)) return;
        var maximum = source.getAttribute(Attribute.MAX_HEALTH);
        if (maximum == null) return;
        double amount = Math.min(event.getAmount(), maximum.getValue() - source.getHealth());
        if (!(amount > 0) || !Double.isFinite(amount)) return;
        mirror(source, event, amount, true);
    }

    // Spigot reports proposed health changes before they settle. Defer the mirror and recheck the original cast.
    private void mirror(LivingEntity source, Cancellable event, double amount, boolean healing) {
        var links = TetherAbility.healthLinks(source);
        if (links.isEmpty()) return;
        Bukkit.getScheduler().runTask(SpiritModule.getInstance(), () -> {
            if (event.isCancelled()) return;
            mirroring = true;
            try {
                for (var entry : links.entrySet()) {
                    TetherAbility tether = entry.getKey();
                    LivingEntity target = entry.getValue();
                    if (!available(target) || tether.healthPartner(source) != target) continue;
                    if (healing) restore(tether, source, target, amount);
                    else DamageHandler.damageEntity(target, tether.getPlayer(), amount, tether);
                }
            } finally {
                mirroring = false;
            }
        });
    }

    private void restore(TetherAbility tether, LivingEntity source, LivingEntity target, double amount) {
        var cap = target.getAttribute(Attribute.MAX_HEALTH);
        if (cap == null) return;
        double healing = Math.min(amount, cap.getValue() - target.getHealth());
        if (!(healing > 0)) return;
        var copy = new EntityRegainHealthEvent(target, healing, EntityRegainHealthEvent.RegainReason.CUSTOM);
        Bukkit.getPluginManager().callEvent(copy);
        if (copy.isCancelled() || !Double.isFinite(copy.getAmount()) || copy.getAmount() <= 0
                || !available(target) || tether.healthPartner(source) != target) return;
        target.setHealth(Math.min(cap.getValue(), target.getHealth() + copy.getAmount()));
    }

    private boolean available(LivingEntity target) {
        return target.isValid() && !target.isDead() && (!(target instanceof Player player)
                || (player.isOnline() || player.hasMetadata("NPC")) && player.getGameMode() != GameMode.CREATIVE
                && player.getGameMode() != GameMode.SPECTATOR && !Commands.invincible.contains(player.getName()));
    }
}
