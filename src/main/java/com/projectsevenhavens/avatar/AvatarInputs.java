package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        InputPlan route = action.avatar(name);
        ElementSphere sphere = null;
        EnergyBeam beam = null;
        switch (route) {
            case SPHERE_CONTROLS, SPHERE_PUNCH -> sphere = CoreAbility.getAbility(player, ElementSphere.class);
            case BEAM_START, BEAM_STOP, BEAM_CYCLE -> beam = CoreAbility.getAbility(player, EnergyBeam.class);
            default -> { return false; }
        }
        switch (BloodRules.cosmic_route(route.ordinal(), sphere != null || beam != null)) {
            case 1 -> new ElementSphere(player);
            case 2 -> sphere.punch();
            case 3 -> { return sphere.controls(); }
            case 4 -> beam.cycle();
            case 5 -> { return true; }
            case 6 -> new EnergyBeam(player);
            case 7 -> beam.remove();
            default -> { return false; }
        }
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void switched(PlayerItemHeldEvent event) {
        int selected = event.getNewSlot();
        int previous = selected == ElementSphere.ENDING ? event.getPreviousSlot() : selected;
        if (!BloodRules.force_switch(previous, selected, ElementSphere.ENDING)) return;
        Player player = event.getPlayer();
        ElementSphere sphere = CoreAbility.getAbility(player, ElementSphere.class);
        var liveBranch73 = BloodGate.AvatarInputs_switched_branch1.observe(sphere != null);
        if (liveBranch73.probe == 2) liveBranch73 = liveBranch73.observe(sphere.getPlayer() == player);
        if (liveBranch73.accept()) sphere.requestEnd();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void fall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player player)) return;
        ElementSphere sphere = CoreAbility.getAbility(player, ElementSphere.class);
        var liveBranch74 = BloodGate.AvatarInputs_fall_branch1.observe(sphere != null);
        if (liveBranch74.probe == 2) liveBranch74 = liveBranch74.observe(sphere.controls());
        if (liveBranch74.accept()) event.setCancelled(true);
    }

    @Override public void leave(Player player) {
        for (var type : List.of(ElementSphere.class, EnergyBeam.class)) {
            var active = CoreAbility.getAbility(player, type);
            var liveBranch75 = BloodGate.AvatarInputs_leave_branch1.observe(active != null);
            if (liveBranch75.probe == 2) liveBranch75 = liveBranch75.observe(active.getPlayer() == player);
            if (liveBranch75.accept()) active.remove();
        }
        SpiritAvatar passive = CoreAbility.getAbility(player, SpiritAvatar.class);
        var effectGate51 = BloodGate.AvatarInputs_leave_effect1.observe(passive != null);
        if (effectGate51.probe == 2) effectGate51 = effectGate51.observe(passive.getPlayer() == player);
        if (effectGate51.accept()) passive.reset();
        EnergyBeam.forget(player);
    }

    @Override public void clear() {
        for (var type : List.of(ElementSphere.class, EnergyBeam.class, SpiritAvatar.class))
            for (var active : List.copyOf(CoreAbility.getAbilities(type))) active.remove();
        EnergyBeam.forgetColors();
    }
}
