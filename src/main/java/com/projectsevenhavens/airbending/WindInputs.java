package com.projectsevenhavens.airbending;

import java.util.List;

import org.bukkit.GameEvent;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockReceiveGameEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.combo.SwiftStream;
import com.projectsevenhavens.airbending.combo.Tailwind;
import com.projectsevenhavens.airbending.passive.QuietStep;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.WildsInput;

/** The movement abilities share native player inputs and observe settled combat events. */
public final class WindInputs implements WildsInput {
    @Override
    public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (action == Action.PUNCH && "DeflectStance".equals(name)) {
            new DeflectStance(player);
        } else if (action == Action.SNEAK_DOWN && "AirGlide".equals(name)) {
            new AirGlide(player);
        } else if (action == Action.SNEAK_DOWN && "Meditate".equals(name)) {
            new Meditate(player);
        } else if (action == Action.SNEAK_UP && "Meditate".equals(name) && Meditate.charging(player)) {
            CoreAbility.getAbility(player, Meditate.class).remove();
        } else return false;
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSculk(BlockReceiveGameEvent event) {
        if ((event.getEvent() == GameEvent.STEP || event.getEvent() == GameEvent.HIT_GROUND)
                && event.getEntity() instanceof Player player && QuietStep.cushions(player, event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Meditate meditation = CoreAbility.getAbility(player, Meditate.class);
        DeflectStance stance = CoreAbility.getAbility(player, DeflectStance.class);
        if (meditation == null && stance == null || GeneralMethods.isFakeEvent(event)) return;
        if (meditation != null) meditation.hit(event);
        if (stance != null && event instanceof EntityDamageByEntityEvent hit
                && hit.getDamager() instanceof LivingEntity attacker && attacker != player
                && (hit.getCause() == DamageCause.ENTITY_ATTACK || hit.getCause() == DamageCause.ENTITY_SWEEP_ATTACK)
                && !DamageHandler.isReceivingDamage(player)) stance.hit(hit, attacker);
    }

    @Override
    public void leave(Player player) {
        for (var type : List.<Class<? extends CoreAbility>>of(AirGlide.class, DeflectStance.class, Meditate.class,
                Tailwind.class, SwiftStream.class)) {
            for (var ability : List.copyOf(CoreAbility.getAbilities(player, type))) ability.remove();
        }
    }
}
