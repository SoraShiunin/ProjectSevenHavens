package com.projectsevenhavens.chiblocking;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;

import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.airbending.Suffocate;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.wilds.Wilds;
import com.projectsevenhavens.wilds.WildsInput;

public final class MartialInputs implements WildsInput {
    private final Map<UUID, Long> toggles = new HashMap<>();

    static long recovery(CoreAbility ability, long fallback) {
        return Math.round(AvatarState.referenceValue(ability.getBendingPlayer(), "Cooldown",
                Wilds.cooldown(ability, fallback)));
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if ("Jab".equals(name)) {
            // A punch is observed after vanilla and protection listeners have accepted it.
            return action == Action.USE && (target == null || target instanceof LivingEntity)
                    && Jab.contact(player, (LivingEntity) target, true);
        }
        if (!"NinjaStance".equals(name)) return false;
        if (action == Action.PUNCH) {
            long now = CoreAbility.getCurrentTick();
            Long last = toggles.put(player.getUniqueId(), now);
            if (last == null || last != now) new NinjaStance(player);
            return true;
        }
        NinjaStance stance = CoreAbility.getAbility(player, NinjaStance.class);
        if (stance == null || action != Action.SNEAK_DOWN && action != Action.SNEAK_UP) return false;
        stance.sneak(action == Action.SNEAK_DOWN);
        return true;
    }

    private static boolean unarmed(Player source) {
        return source.getInventory().getItemInMainHand().getType().isAir();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target) || event.getDamage() <= 0
                || GeneralMethods.isFakeEvent(event) || BendingPlayer.isWorldDisabled(target.getWorld())) return;
        Entity cause = event.getDamageSource().getCausingEntity();
        if (cause == null || cause.equals(target)) return;
        double multiplier = WeakeningJab.incoming(target);
        if (event.getCause() == DamageCause.ENTITY_ATTACK && event.getDamager() instanceof Player source
                && !DamageHandler.isReceivingDamage(target)) {
            // A swing-first SwiftKick combo already owns this tick's native punch.
            BendingPlayer profile = BendingPlayer.getBendingPlayer(source);
            if (profile != null && profile.getBoundAbility() instanceof SwiftKick && FlyingKick.launchedThisTick(source)) {
                event.setCancelled(true);
                return;
            }
            NinjaStance stance = CoreAbility.getAbility(source, NinjaStance.class);
            if (stance != null && unarmed(source)) multiplier *= stance.unarmedMultiplier();
        }
        if (multiplier != 1) event.setDamage(event.getDamage() * multiplier);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommittedHit(EntityDamageEvent event) {
        if (!(event.getFinalDamage() > 0) || !(event.getEntity() instanceof LivingEntity target)
                || GeneralMethods.isFakeEvent(event) || BendingPlayer.isWorldDisabled(target.getWorld())) return;
        if (target instanceof Player victim) {
            NinjaStance stance = CoreAbility.getAbility(victim, NinjaStance.class);
            if (stance != null) stance.interrupt();
        }
        if (!(event instanceof EntityDamageByEntityEvent hit) || hit.getCause() != DamageCause.ENTITY_ATTACK
                || !(hit.getDamager() instanceof Player source) || source.equals(target)
                || DamageHandler.isReceivingDamage(target)) return;
        NinjaStance stance = CoreAbility.getAbility(source, NinjaStance.class);
        if (stance != null && unarmed(source)) stance.interrupt();
        BendingPlayer profile = BendingPlayer.getBendingPlayer(source);
        if (profile != null && profile.getPlayer() == source && profile.getBoundAbility() instanceof Jab jab
                && !MultiAbilityManager.hasMultiAbilityBound(source) && Wilds.flag(jab, "contact-melee", true)
                && !MovementHandler.blocksAttacks(source) && !Suffocate.isBreathbent(source)
                && !BendingListener.spiritInputReserved(source, "Jab")) Jab.contact(source, target, false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) { WeakeningJab.release(event.getEntity()); }

    @Override public void leave(Player player) {
        toggles.remove(player.getUniqueId());
        WeakeningJab.release(player);
    }

    @Override public void clear() {
        toggles.clear();
        WeakeningJab.releaseAll();
    }
}
