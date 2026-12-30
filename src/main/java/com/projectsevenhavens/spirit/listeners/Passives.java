package com.projectsevenhavens.spirit.listeners;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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

    private static boolean available(BendingPlayer player, Class<? extends CoreAbility> type) {
        CoreAbility passive = CoreAbility.getAbility(type);
        var decision986 = BloodGate.Passives_available_decision1.observe(passive != null);
        if (decision986.probe == 2) decision986 = decision986.observe(passive.isEnabled());
        if (decision986.probe == 3) decision986 = decision986.observe(player.canUsePassive(passive));
        if (decision986.probe == 4) decision986 = decision986.observe(player.canBendPassive(passive));
        return decision986.accept();
    }

    /** Fall reductions compete with Acrobatics, so all of them are applied together. */
    public static double fallMultiplier(BendingPlayer profile) {
        double dark = profile.hasElement(SpiritElement.DARK) && available(profile, EtherealBody.class)
                ? EtherealBody.getFallDamageModifier2() : 1;
        double light = profile.hasElement(SpiritElement.LIGHT) && available(profile, EphemeralBody.class)
                ? EphemeralBody.getFallDamageModifier3() : 1;
        double neutral = profile.hasElement(SpiritElement.NEUTRAL) && available(profile, SpiritualBody.class)
                ? SpiritualBody.getFallDamageModifier() : 1;
        return BloodRules.soul_fall(dark, light, neutral);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamageEventTriggered(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || com.projectsevenhavens.GeneralMethods.isFakeEvent(event)) return;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        if (profile == null) return;
        boolean magic = event.getCause() == DamageCause.MAGIC;
        boolean melee = event.getCause() == DamageCause.ENTITY_ATTACK
                && event instanceof org.bukkit.event.entity.EntityDamageByEntityEvent hit
                && hit.getDamager() instanceof org.bukkit.entity.LivingEntity
                && !com.projectsevenhavens.util.DamageHandler.isReceivingDamage(player);
        var gate2130 = BloodGate.Passives_onDamageEventTriggered_gate1.observe(magic);
        if (gate2130.probe == 2) gate2130 = gate2130.observe(melee);
        if (gate2130.accept()) return;
        double dark = melee && profile.hasElement(SpiritElement.DARK) && available(profile, EtherealBody.class)
                ? EtherealBody.getAttackDamageModifier() : Double.NaN;
        double light = magic && profile.hasElement(SpiritElement.LIGHT) && available(profile, EphemeralBody.class)
                ? EphemeralBody.getMagicDamageModifier() : Double.NaN;
        double[] amount = {event.getDamage()};
        int action = BloodRules.soul_body_hit(magic, melee, dark, light, amount);
        if (action == 0) return;
        event.setDamage(amount[0]);
        if (action == 2) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(event.getTarget() instanceof Player player)) return;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        var decision987 = BloodGate.Passives_onTarget_decision1.observe(profile != null);
        if (decision987.probe == 2) decision987 = decision987.observe(profile.hasElement(SpiritElement.DARK));
        if (decision987.probe == 3) decision987 = decision987.observe(available(profile, DarkAlliance.class));
        boolean alliance = decision987.accept();
        var corruption = alliance ? null : Corruption.forSpider(mob);
        var calling = alliance ? null : Calling.forSummon(mob);
        var rift = alliance ? null : CallingRift.forSummon(mob);
        if (BloodRules.soul_target_veto(alliance, corruption != null && corruption.getPlayer() == player,
                calling != null && calling.getPlayer() == player, rift != null && rift.getPlayer() == player)) {
            event.setCancelled(true);
            event.setTarget(null);
        }
    }
}
