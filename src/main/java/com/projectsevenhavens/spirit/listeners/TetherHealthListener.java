package com.projectsevenhavens.spirit.listeners;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
            int[] checks = new int[9];
            int count = BloodRules.bindspirit_mirror(companion instanceof Player, original != null, checks);
            for (int i = 0; i < count; i++) {
                boolean pass = switch (checks[i]) {
                    case BloodRules.BINDSPIRIT_OP_AVAILABLE -> available(caster) && available(companion);
                    case BloodRules.BINDSPIRIT_OP_VULNERABLE -> !caster.isInvulnerable() && !companion.isInvulnerable();
                    case BloodRules.BINDSPIRIT_OP_IMMUNITY ->
                            !caster.hasMetadata("BendingImmunity") && !companion.hasMetadata("BendingImmunity");
                    case BloodRules.BINDSPIRIT_OP_PARTNER -> tether.healthPartner(source) == recipient;
                    case BloodRules.BINDSPIRIT_OP_OPPONENT -> Methods.canTargetOpponent(caster, companion, tether);
                    case BloodRules.BINDSPIRIT_OP_TEAM -> !BendingBoardManager.isTeammate((Player) companion, caster);
                    case BloodRules.BINDSPIRIT_OP_REGIONS -> {
                        Player other = (Player) companion;
                        yield !RegionProtection.isRegionProtected(other, caster.getLocation(), tether)
                                && !RegionProtection.isRegionProtected(other, other.getLocation(), tether);
                    }
                    case BloodRules.BINDSPIRIT_OP_ALIVE -> !tether.isRemoved() && caster.getWorld() == companion.getWorld();
                    case BloodRules.BINDSPIRIT_OP_ORIGINAL -> !original.isCancelled();
                    default -> false;
                };
                if (!pass) return false;
            }
            return count != 0;
        }
    }

    private static Mirror applying;

    /** AbilityDamageEntityEvent listeners may have ended the cord before Bukkit receives the hit. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void verifyMirror(EntityDamageEvent event) {
        var current = applying;
        var liveBranch616 = BloodGate.TetherHealthListener_verifyMirror_branch1.observe(current != null);
        if (liveBranch616.probe == 2) liveBranch616 = liveBranch616.observe(current.recipient() == event.getEntity());
        if (liveBranch616.probe == 3) liveBranch616 = liveBranch616.observe(DamageHandler.isReceivingDamage(current.recipient()));
        if (liveBranch616.probe == 4) liveBranch616 = liveBranch616.observe(current.permitted());
        if (liveBranch616.accept()) event.setCancelled(true);
    }

    /** Called around the plugin's own synchronous damage path, where the actual loss is known. */
    public static void committedDamage(LivingEntity source, Map<TetherAbility, LivingEntity> links, double loss) {
        var gate2136 = BloodGate.TetherHealthListener_committedDamage_gate1.observe(mirroring);
        if (gate2136.probe == 2) gate2136 = gate2136.observe(links.isEmpty());
        if (gate2136.probe == 3) gate2136 = gate2136.observe(loss > 0);
        if (gate2136.probe == 4) gate2136 = gate2136.observe(Double.isFinite(loss));
        if (gate2136.accept()) return;
        guarded(() -> mirror(source, links, null, loss));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (mirroring || !(event.getEntity() instanceof LivingEntity source)) return;
        var gate2137 = BloodGate.TetherHealthListener_damage_gate1.observe(DamageHandler.isReceivingDamage(source));
        if (gate2137.probe == 2) gate2137 = gate2137.observe(GeneralMethods.isFakeEvent(event));
        if (gate2137.accept()) return;
        observe(source, event, event.getFinalDamage());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void heal(EntityRegainHealthEvent event) {
        if (mirroring || !(event.getEntity() instanceof LivingEntity source)) return;
        var maximum = source.getAttribute(Attribute.MAX_HEALTH);
        if (maximum == null) return;
        double amount = BloodRules.soul_healing(event.getAmount(), source.getHealth(), maximum.getValue());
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
        var gate2138 = BloodGate.TetherHealthListener_guarded_gate1.observe(event.isCancelled());
        if (gate2138.probe == 2) gate2138 = gate2138.observe(amount > 0);
        if (gate2138.probe == 3) gate2138 = gate2138.observe(Double.isFinite(amount));
        if (gate2138.accept()) return;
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

    private static final class MonitorOrder {
        static final int[] ROWS = new int[6];
        static final boolean VALID = BloodRules.bindspirit_monitors(ROWS);
    }

    private boolean laterExternalMonitor(Event event) {
        if (!MonitorOrder.VALID) return true;
        int[] rows = MonitorOrder.ROWS;
        int state = 0;
        for (var handler : event.getHandlers().getRegisteredListeners()) {
            if (handler.getPriority() != EventPriority.MONITOR) continue;
            if (handler.getListener() == this) state = rows[state];
            else {
                var liveBranch617 = BloodGate.TetherHealthListener_laterExternalMonitor_branch1.observe(rows[state + 1] != 0);
                if (liveBranch617.probe == 2) liveBranch617 = liveBranch617.observe(handler.getPlugin() != SpiritModule.getInstance());
                if (liveBranch617.probe == 3) liveBranch617 = liveBranch617.observe(handler.getPlugin().isEnabled());
                if (liveBranch617.accept()) return true;
            }
        }
        return rows[state + 2] != 0;
    }

    private static void mirror(LivingEntity source, Map<TetherAbility, LivingEntity> links,
            Cancellable event, double amount) {
        var liveBranch618 = BloodGate.TetherHealthListener_mirror_branch1.observe(event != null);
        if (liveBranch618.probe == 2) liveBranch618 = liveBranch618.observe(event.isCancelled());
        if (liveBranch618.accept()) return;
        double settled = event instanceof EntityDamageEvent damage ? damage.getFinalDamage()
                : event instanceof EntityRegainHealthEvent restore ? restore.getAmount() : amount;
        double applied = BloodRules.soul_mirror(amount, settled);
        if (applied == 0) return;
        for (var entry : links.entrySet()) {
            TetherAbility tether = entry.getKey();
            LivingEntity target = entry.getValue();
            if (event instanceof EntityRegainHealthEvent healing) {
                var effectGate402 = BloodGate.TetherHealthListener_mirror_effect1.observe(available(target));
                if (effectGate402.probe == 2) effectGate402 = effectGate402.observe(tether.healthPartner(source) == target);
                if (effectGate402.probe == 3) effectGate402 = effectGate402.observe(healing.isCancelled());
                if (effectGate402.accept())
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
        double healing = BloodRules.soul_healing(amount, target.getHealth(), cap.getValue());
        if (!(healing > 0)) return;
        var copy = new EntityRegainHealthEvent(target, healing, EntityRegainHealthEvent.RegainReason.CUSTOM);
        Bukkit.getPluginManager().callEvent(copy);
        var gate2139 = BloodGate.TetherHealthListener_restore_gate1.observe(copy.isCancelled());
        if (gate2139.probe == 2) gate2139 = gate2139.observe(Double.isFinite(copy.getAmount()));
        if (gate2139.probe == 3) gate2139 = gate2139.observe(copy.getAmount() <= 0);
        if (gate2139.probe == 4) gate2139 = gate2139.observe(available(target));
        if (gate2139.probe == 5) gate2139 = gate2139.observe(tether.healthPartner(source) != target);
        if (gate2139.probe == 6) gate2139 = gate2139.observe(original.isCancelled());
        if (gate2139.accept()) return;
        target.setHealth(Math.min(cap.getValue(), target.getHealth() + copy.getAmount()));
    }

    private static boolean available(LivingEntity target) {
        Player player = target instanceof Player p ? p : null;
        return BloodRules.spirits_health_target(target.isValid(), target.isDead(), player != null,
                player != null && player.isOnline(), player != null && player.hasMetadata("NPC"),
                player != null && player.getGameMode() == GameMode.CREATIVE,
                player != null && player.getGameMode() == GameMode.SPECTATOR,
                player != null && Commands.invincible.contains(player.getName()));
    }
}
