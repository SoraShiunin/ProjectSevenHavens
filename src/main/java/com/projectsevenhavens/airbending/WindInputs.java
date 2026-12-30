package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodRules;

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
        boolean meditate = "Meditate".equals(name);
        boolean up = action == Action.SNEAK_UP;
        int gesture = BloodRules.wind_gesture("DeflectStance".equals(name), "AirGlide".equals(name), meditate,
                action == Action.PUNCH, action == Action.SNEAK_DOWN, up, up && meditate && Meditate.charging(player));
        switch (gesture) {
            case 1 -> new DeflectStance(player);
            case 2 -> new AirGlide(player);
            case 3 -> new Meditate(player);
            case 4 -> CoreAbility.getAbility(player, Meditate.class).remove();
            default -> { return false; }
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSculk(BlockReceiveGameEvent event) {
        GameEvent vibration = event.getEvent();
        if ((vibration == GameEvent.STEP || vibration == GameEvent.HIT_GROUND)
                && event.getEntity() instanceof Player player && QuietStep.cushions(player, event.getBlock(), vibration)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Meditate meditation = CoreAbility.getAbility(player, Meditate.class);
        DeflectStance stance = CoreAbility.getAbility(player, DeflectStance.class);
        if (meditation == null && stance == null) return;
        long plan = BloodRules.binds_wind_hit(GeneralMethods.isFakeEvent(event), meditation != null,
                stance != null, event instanceof EntityDamageByEntityEvent);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case 1 -> meditation.hit(event);
                case 2 -> {
                    EntityDamageByEntityEvent hit = (EntityDamageByEntityEvent) event;
                    if (hit.getDamager() instanceof LivingEntity attacker
                            && BloodRules.wind_deflect(attacker == player, hit.getCause() == DamageCause.ENTITY_ATTACK,
                                    hit.getCause() == DamageCause.ENTITY_SWEEP_ATTACK, DamageHandler.isReceivingDamage(player))) stance.hit(hit, attacker);
                }
            }
        }
    }

    @Override
    public void leave(Player player) {
        for (long plan = BloodRules.binds_cleanup(2, false); plan != 0; plan >>>= 4) {
            Class<? extends CoreAbility> type = switch ((int) (plan & 15)) {
                case 1 -> AirGlide.class;
                case 2 -> DeflectStance.class;
                case 3 -> Meditate.class;
                case 4 -> Tailwind.class;
                case 5 -> SwiftStream.class;
                default -> throw new IllegalStateException("Unknown wind cast");
            };
            for (var ability : List.copyOf(CoreAbility.getAbilities(player, type))) ability.remove();
        }
    }
}
