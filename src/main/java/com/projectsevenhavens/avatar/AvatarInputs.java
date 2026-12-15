package com.projectsevenhavens.avatar;

import java.util.List;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.wilds.WildsInput;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;

/** The sphere's temporary slots are all routed under its parent name. */
public final class AvatarInputs implements WildsInput {
    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if ("ElementSphere".equals(name) && action != Action.SNEAK_UP) {
            ElementSphere sphere = CoreAbility.getAbility(player, ElementSphere.class);
            if (action == Action.SNEAK_DOWN) return sphere != null && sphere.controls();
            if (action != Action.PUNCH) return false;
            if (sphere == null) new ElementSphere(player);
            else sphere.punch();
            return true;
        }
        if (action != Action.SNEAK_UP && !"EnergyBeam".equals(name)) return false;
        EnergyBeam beam = CoreAbility.getAbility(player, EnergyBeam.class);
        if (action == Action.SNEAK_DOWN) {
            if (beam == null) new EnergyBeam(player);
            return true;
        }
        if (beam == null) return false;
        if (action == Action.PUNCH) beam.cycle();
        else if (action == Action.SNEAK_UP) beam.remove();
        else return false;
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void switched(PlayerItemHeldEvent event) {
        if (event.getNewSlot() != ElementSphere.ENDING || event.getPreviousSlot() == event.getNewSlot()) return;
        Player player = event.getPlayer();
        ElementSphere sphere = CoreAbility.getAbility(player, ElementSphere.class);
        if (sphere != null && sphere.getPlayer() == player) sphere.requestEnd();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void fall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player player)) return;
        ElementSphere sphere = CoreAbility.getAbility(player, ElementSphere.class);
        if (sphere != null && sphere.controls()) event.setCancelled(true);
    }

    @Override public void leave(Player player) {
        for (var type : List.of(ElementSphere.class, EnergyBeam.class)) {
            var active = CoreAbility.getAbility(player, type);
            if (active != null && active.getPlayer() == player) active.remove();
        }
        SpiritAvatar passive = CoreAbility.getAbility(player, SpiritAvatar.class);
        if (passive != null && passive.getPlayer() == player) passive.reset();
        EnergyBeam.forget(player);
    }

    @Override public void clear() {
        for (var type : List.of(ElementSphere.class, EnergyBeam.class, SpiritAvatar.class))
            for (var active : List.copyOf(CoreAbility.getAbilities(type))) active.remove();
        EnergyBeam.forgetColors();
    }
}
