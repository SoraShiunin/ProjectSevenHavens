package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        InputPlan route = action.martial(name);
        if (route == InputPlan.PASS) return false;
        long tick = 0;
        Long previous = null;
        if (route == InputPlan.NINJA_TOGGLE) {
            tick = CoreAbility.getCurrentTick();
            previous = toggles.put(player.getUniqueId(), tick);
        }
        int operation = BloodRules.jabcast_input(route.ordinal(), target == null || target instanceof LivingEntity,
                previous != null, previous == null ? 0 : previous, tick);
        return switch (operation) {
            case BloodRules.JABCAST_OP_JAB -> Jab.contact(player, (LivingEntity) target, true);
            case BloodRules.JABCAST_OP_CONSUMED -> true;
            case BloodRules.JABCAST_OP_TOGGLE -> { new NinjaStance(player); yield true; }
            case BloodRules.JABCAST_OP_DOWN, BloodRules.JABCAST_OP_UP -> {
                NinjaStance stance = CoreAbility.getAbility(player, NinjaStance.class);
                if (stance == null) yield false;
                stance.sneak(operation == BloodRules.JABCAST_OP_DOWN);
                yield true;
            }
            default -> false;
        };
    }

    private static boolean unarmed(Player source) {
        return source.getInventory().getItemInMainHand().getType().isAir();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        var liveBranch119 = BloodGate.MartialInputs_onAttack_branch1.observe(event.getDamage() <= 0);
        if (liveBranch119.probe == 2) liveBranch119 = liveBranch119.observe(GeneralMethods.isFakeEvent(event));
        if (liveBranch119.probe == 3) liveBranch119 = liveBranch119.observe(BendingPlayer.isWorldDisabled(target.getWorld()));
        if (liveBranch119.accept()) return;
        Entity cause = event.getDamageSource().getCausingEntity();
        var gate482 = BloodGate.MartialInputs_onAttack_gate1.observe(cause == null);
        if (gate482.probe == 2) gate482 = gate482.observe(cause.equals(target));
        if (gate482.accept()) return;
        double incoming = WeakeningJab.incoming(target);
        double outgoing = 1;
        boolean owned = false;
        if (event.getCause() == DamageCause.ENTITY_ATTACK && event.getDamager() instanceof Player source
                && !DamageHandler.isReceivingDamage(target)) {
            // A swing-first SwiftKick combo already owns this tick's native punch.
            BendingPlayer profile = BendingPlayer.getBendingPlayer(source);
            var decision323 = BloodGate.MartialInputs_onAttack_decision1.observe(profile != null);
            if (decision323.probe == 2) decision323 = decision323.observe(profile.getBoundAbility() instanceof SwiftKick);
            if (decision323.probe == 3) decision323 = decision323.observe(FlyingKick.launchedThisTick(source));
            owned = decision323.accept();
            if (!owned) {
                NinjaStance stance = CoreAbility.getAbility(source, NinjaStance.class);
                var effectGate75 = BloodGate.MartialInputs_onAttack_effect1.observe(stance != null);
                if (effectGate75.probe == 2) effectGate75 = effectGate75.observe(unarmed(source));
                if (effectGate75.accept()) outgoing = stance.unarmedMultiplier();
            }
        }
        var gate483 = BloodGate.MartialInputs_onAttack_gate2.observe(owned);
        if (gate483.probe == 2) gate483 = gate483.observe(incoming == 1);
        if (gate483.probe == 3) gate483 = gate483.observe(outgoing == 1);
        if (gate483.accept()) return;
        double[] damage = { event.getDamage() };
        int decision = BloodRules.tools_attack(owned, incoming, outgoing, damage);
        if (decision < 0) event.setCancelled(true);
        else if (decision > 0) event.setDamage(damage[0]);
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
        var effectGate76 = BloodGate.MartialInputs_onCommittedHit_effect1.observe(stance != null);
        if (effectGate76.probe == 2) effectGate76 = effectGate76.observe(unarmed(source));
        if (effectGate76.accept()) stance.interrupt();
        BendingPlayer profile = BendingPlayer.getBendingPlayer(source);
        if (profile != null && profile.getPlayer() == source && profile.getBoundAbility() instanceof Jab jab
                && !MultiAbilityManager.hasMultiAbilityBound(source) && Wilds.flag(jab, "contact-melee", BloodTuning.Wilds_MartialInputs_ContactMelee)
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
