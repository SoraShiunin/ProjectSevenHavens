package com.projectsevenhavens.spirit.listeners;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.DamageHandler;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;

public final class TetherHealthListener implements Listener {
    private static boolean mirroring;
    private record Mirror(TetherAbility tether, LivingEntity source, LivingEntity recipient, Cancellable original) {
        boolean permitted() {
            Player caster = tether.getPlayer();
            LivingEntity companion = caster == source ? recipient : source;
            if (!available(caster) || !available(companion) || caster.isInvulnerable() || companion.isInvulnerable()
                    || caster.hasMetadata("BendingImmunity") || companion.hasMetadata("BendingImmunity")
                    || tether.healthPartner(source) != recipient || !Methods.canTargetOpponent(caster, companion, tether)) return false;
            if (companion instanceof Player other) {
                if (BendingBoardManager.isTeammate(other, caster)
                        || RegionProtection.isRegionProtected(other, caster.getLocation(), tether)
                        || RegionProtection.isRegionProtected(other, other.getLocation(), tether)) return false;
            }
            return !tether.isRemoved() && caster.getWorld() == companion.getWorld()
                    && (original == null || !original.isCancelled());
        }
    }

    private static Mirror applying;

    /** AbilityDamageEntityEvent listeners may have ended the cord before Bukkit receives the hit. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void verifyMirror(EntityDamageEvent event) {
        var current = applying;
        if (current != null && current.recipient() == event.getEntity()
                && DamageHandler.isReceivingDamage(current.recipient()) && !current.permitted()) event.setCancelled(true);
    }

    /** Called around the plugin's own synchronous damage path, where the actual loss is known. */
    public static void committedDamage(LivingEntity source, Map<TetherAbility, LivingEntity> links, double loss) {
        if (mirroring || links.isEmpty() || !(loss > 0) || !Double.isFinite(loss)) return;
        guarded(() -> mirror(source, links, null, loss));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (mirroring || !(event.getEntity() instanceof LivingEntity source)) return;
        if (DamageHandler.isReceivingDamage(source) || GeneralMethods.isFakeEvent(event)) return;
        observe(source, event, event.getFinalDamage());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void heal(EntityRegainHealthEvent event) {
        if (mirroring || !(event.getEntity() instanceof LivingEntity source)) return;
        var maximum = source.getAttribute(Attribute.MAX_HEALTH);
        if (maximum == null) return;
        double amount = Math.min(event.getAmount(), maximum.getValue() - source.getHealth());
        observe(source, event, amount);
    }

    // Include the authority callbacks in the guard, since checking a link can dispatch other events.
    private static void guarded(Runnable action) {
        if (mirroring) return;
        mirroring = true;
        try {
            action.run();
        } finally {
            mirroring = false;
        }
    }

    private <E extends Event & Cancellable> void observe(LivingEntity source, E event, double amount) {
        if (event.isCancelled() || !(amount > 0) || !Double.isFinite(amount)) return;
        guarded(() -> {
            var links = TetherAbility.healthLinks(source);
            if (links.isEmpty()) return;
            if (!laterExternalMonitor(event)) {
                mirror(source, links, event, amount);
                return;
            }
            // A later plugin may still veto this event. Preserve both the original and final
            // protection decisions, and never transfer a queued hit onto a replacement cord.
            var observed = new LinkedHashMap<>(links);
            if (event instanceof EntityDamageEvent) observed.entrySet().removeIf(entry ->
                    !new Mirror(entry.getKey(), source, entry.getValue(), event).permitted());
            if (!observed.isEmpty()) Bukkit.getScheduler().runTask(SpiritModule.getInstance(),
                    () -> guarded(() -> mirror(source, observed, event, amount)));
        });
    }

    private boolean laterExternalMonitor(Event event) {
        boolean seen = false;
        for (var handler : event.getHandlers().getRegisteredListeners()) {
            if (handler.getPriority() != EventPriority.MONITOR) continue;
            if (handler.getListener() == this) seen = true;
            else if (seen && handler.getPlugin() != SpiritModule.getInstance() && handler.getPlugin().isEnabled()) return true;
        }
        return !seen;
    }

    private static void mirror(LivingEntity source, Map<TetherAbility, LivingEntity> links,
            Cancellable event, double amount) {
        if (event != null && event.isCancelled()) return;
        double applied = event instanceof EntityDamageEvent damage ? Math.min(amount, damage.getFinalDamage())
                : event instanceof EntityRegainHealthEvent restore ? Math.min(amount, restore.getAmount()) : amount;
        if (!(applied > 0) || !Double.isFinite(applied)) return;
        for (var entry : links.entrySet()) {
            TetherAbility tether = entry.getKey();
            LivingEntity target = entry.getValue();
            if (event instanceof EntityRegainHealthEvent healing) {
                if (available(target) && tether.healthPartner(source) == target && !healing.isCancelled())
                    restore(tether, source, target, applied, healing);
            } else {
                var hit = new Mirror(tether, source, target, event);
                if (!hit.permitted()) continue;
                applying = hit;
                try {
                    if (target == tether.getPlayer()) DamageHandler.damageSelf(tether, applied, false);
                    else DamageHandler.damageEntity(target, tether.getPlayer(), applied, tether);
                } finally {
                    applying = null;
                }
            }
        }
    }

    private static void restore(TetherAbility tether, LivingEntity source, LivingEntity target, double amount,
            EntityRegainHealthEvent original) {
        var cap = target.getAttribute(Attribute.MAX_HEALTH);
        if (cap == null) return;
        double healing = Math.min(amount, cap.getValue() - target.getHealth());
        if (!(healing > 0)) return;
        var copy = new EntityRegainHealthEvent(target, healing, EntityRegainHealthEvent.RegainReason.CUSTOM);
        Bukkit.getPluginManager().callEvent(copy);
        if (copy.isCancelled() || !Double.isFinite(copy.getAmount()) || copy.getAmount() <= 0
                || !available(target) || tether.healthPartner(source) != target || original.isCancelled()) return;
        target.setHealth(Math.min(cap.getValue(), target.getHealth() + copy.getAmount()));
    }

    private static boolean available(LivingEntity target) {
        return target.isValid() && !target.isDead() && (!(target instanceof Player player)
                || (player.isOnline() || player.hasMetadata("NPC")) && player.getGameMode() != GameMode.CREATIVE
                && player.getGameMode() != GameMode.SPECTATOR && !Commands.invincible.contains(player.getName()));
    }
}
