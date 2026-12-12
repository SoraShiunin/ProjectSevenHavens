package com.projectsevenhavens.spirit.listeners;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.region.RegionProtection;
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
    private static boolean mirroring;
    private record Mirror(TetherAbility tether, LivingEntity source, LivingEntity recipient) {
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
            return !tether.isRemoved() && caster.getWorld() == companion.getWorld();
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
    public static void committedDamage(LivingEntity source, java.util.Map<TetherAbility, LivingEntity> links, double loss) {
        if (mirroring || links.isEmpty() || !(loss > 0) || !Double.isFinite(loss)) return;
        mirror(source, links, null, loss, false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (mirroring || !(event.getEntity() instanceof LivingEntity source)) return;
        if (DamageHandler.isReceivingDamage(source)) return;
        double amount = Math.min(source.getHealth(), event.getFinalDamage());
        if (!(amount > 0) || !Double.isFinite(amount)) return;
        mirror(source, TetherAbility.healthLinks(source), event, amount, false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void heal(EntityRegainHealthEvent event) {
        if (mirroring || !(event.getEntity() instanceof LivingEntity source)) return;
        var maximum = source.getAttribute(Attribute.MAX_HEALTH);
        if (maximum == null) return;
        double amount = Math.min(event.getAmount(), maximum.getValue() - source.getHealth());
        if (!(amount > 0) || !Double.isFinite(amount)) return;
        mirror(source, TetherAbility.healthLinks(source), event, amount, true);
    }

    // Spigot reports proposed health changes before they settle. Defer the mirror and recheck the original cast.
    private static void mirror(LivingEntity source, java.util.Map<TetherAbility, LivingEntity> links,
            Cancellable event, double amount, boolean healing) {
        if (links.isEmpty()) return;
        // Do not turn a friendly hit into damage just because teams or PvP changed before the next tick.
        var observed = new java.util.LinkedHashMap<>(links);
        if (!healing) observed.entrySet().removeIf(entry -> !new Mirror(entry.getKey(), source, entry.getValue()).permitted());
        if (observed.isEmpty()) return;
        Bukkit.getScheduler().runTask(SpiritModule.getInstance(), () -> {
            if (event != null && event.isCancelled()) return;
            double applied = event instanceof EntityDamageEvent damage ? Math.min(amount, damage.getFinalDamage())
                    : event instanceof EntityRegainHealthEvent restore ? Math.min(amount, restore.getAmount()) : amount;
            if (!(applied > 0) || !Double.isFinite(applied)) return;
            mirroring = true;
            try {
                for (var entry : observed.entrySet()) {
                    TetherAbility tether = entry.getKey();
                    LivingEntity target = entry.getValue();
                    if (healing) {
                        if (available(target) && tether.healthPartner(source) == target) restore(tether, source, target, applied);
                    } else {
                        var hit = new Mirror(tether, source, target);
                        if (!hit.permitted()) continue;
                        applying = hit;
                        try {
                            DamageHandler.damageEntity(target, tether.getPlayer(), applied, tether);
                        } finally {
                            applying = null;
                        }
                    }
                }
            } finally {
                mirroring = false;
            }
        });
    }

    private static void restore(TetherAbility tether, LivingEntity source, LivingEntity target, double amount) {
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

    private static boolean available(LivingEntity target) {
        return target.isValid() && !target.isDead() && (!(target instanceof Player player)
                || (player.isOnline() || player.hasMetadata("NPC")) && player.getGameMode() != GameMode.CREATIVE
                && player.getGameMode() != GameMode.SPECTATOR && !Commands.invincible.contains(player.getName()));
    }
}
