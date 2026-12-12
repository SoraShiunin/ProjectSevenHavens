package com.projectsevenhavens.spirit.listeners;

import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.darkspirit.passive.DarkAlliance;
import com.projectsevenhavens.spirit.ability.dark.Corruption;
import com.projectsevenhavens.spirit.ability.darkspirit.passive.EtherealBody;
import com.projectsevenhavens.spirit.ability.lightspirit.passive.EphemeralBody;
import com.projectsevenhavens.spirit.ability.primal.CallingRift;
import com.projectsevenhavens.spirit.ability.spirit.Calling;
import com.projectsevenhavens.spirit.ability.spirit.passive.SpiritualBody;

public class Passives implements Listener {

    private static double strongestReduction(double current, double factor) {
        return Double.isFinite(factor) ? Math.min(current, Math.clamp(factor, 0, 1)) : current;
    }

    private static boolean available(BendingPlayer player, Class<? extends CoreAbility> type) {
        CoreAbility passive = CoreAbility.getAbility(type);
        return passive != null && passive.isEnabled() && player.canUsePassive(passive) && player.canBendPassive(passive);
    }

    /** Fall reductions compete with Acrobatics, so all of them are applied together. */
    public static double fallMultiplier(BendingPlayer profile) {
        double factor = 1;
        if (profile.hasElement(SpiritElement.DARK) && available(profile, EtherealBody.class))
            factor = strongestReduction(factor, EtherealBody.getFallDamageModifier2());
        if (profile.hasElement(SpiritElement.LIGHT) && available(profile, EphemeralBody.class))
            factor = strongestReduction(factor, EphemeralBody.getFallDamageModifier3());
        if (profile.hasElement(SpiritElement.NEUTRAL) && available(profile, SpiritualBody.class))
            factor = strongestReduction(factor, SpiritualBody.getFallDamageModifier());
        return factor;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamageEventTriggered(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || com.projectsevenhavens.GeneralMethods.isFakeEvent(event)) return;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        if (profile == null) return;
        double factor;
        switch (event.getCause()) {
            case ENTITY_ATTACK -> {
                if (!(event instanceof org.bukkit.event.entity.EntityDamageByEntityEvent hit)
                        || !(hit.getDamager() instanceof org.bukkit.entity.LivingEntity)
                        || com.projectsevenhavens.util.DamageHandler.isReceivingDamage(player)
                        || !profile.hasElement(SpiritElement.DARK) || !available(profile, EtherealBody.class)) return;
                factor = EtherealBody.getAttackDamageModifier();
            }
            case MAGIC -> {
                if (!profile.hasElement(SpiritElement.LIGHT) || !available(profile, EphemeralBody.class)) return;
                factor = EphemeralBody.getMagicDamageModifier();
            }
            default -> { return; }
        }
        if (!Double.isFinite(factor)) return;
        double damage = event.getDamage() * Math.clamp(factor, 0, 1);
        event.setDamage(damage);
        if (damage == 0) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(event.getTarget() instanceof Player player)) return;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        if (profile != null && profile.hasElement(SpiritElement.DARK) && available(profile, DarkAlliance.class)) {
            event.setCancelled(true);
            event.setTarget(null);
            return;
        }
        // Only the caster's own summons are prevented from targeting them.
        var corruption = Corruption.forSpider(mob);
        var calling = Calling.forSummon(mob);
        var rift = CallingRift.forSummon(mob);
        if (corruption != null && corruption.getPlayer() == player
                || calling != null && calling.getPlayer() == player
                || rift != null && rift.getPlayer() == player) {
            event.setCancelled(true);
            event.setTarget(null);
        }
    }
}
