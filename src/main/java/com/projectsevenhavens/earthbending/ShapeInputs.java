package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.List;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.waterbending.ice.ShapeIce;
import com.projectsevenhavens.wilds.WildsInput;
import com.projectsevenhavens.earthbending.EarthInput.Intent;
import com.projectsevenhavens.earthbending.EarthInput.Technique;

public final class ShapeInputs implements WildsInput {
    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        var route = new EarthInput.Route(EarthInput.Family.SHAPE, name, action);
        if (route.technique() == Technique.Repressure) {
            Intent intent = route.intent(false, false);
            if (intent == Intent.PASS) return false;
            new Repressure(player, intent == Intent.HOLD);
            return true;
        }
        if (route.queries() != BloodRules.ROCKCAST_OP_OVERLAY) return false;
        boolean ice = route.technique() == Technique.ShapeIce;
        Intent intent = route.intent(MultiAbilityManager.hasMultiAbilityBound(player, name), false);
        switch (intent) {
            case START -> {
                if (ice) new ShapeIce(player);
                else new ShapeEarth(player);
            }
            case PUNCH_OVERLAY, SNEAK_OVERLAY -> {
                var bar = active(player);
                if (bar != null) bar.input(intent == Intent.PUNCH_OVERLAY, block);
            }
            default -> { return false; }
        }
        return true;
    }

    private static ShapeTerrain active(Player player) {
        var earth = CoreAbility.getAbility(player, ShapeEarth.class);
        var gate886 = BloodGate.ShapeInputs_active_gate1.observe(earth != null);
        if (gate886.probe == 2) gate886 = gate886.observe(earth.getPlayer() == player);
        if (gate886.accept()) return earth.shaping();
        var ice = CoreAbility.getAbility(player, ShapeIce.class);
        return ice != null && ice.getPlayer() == player ? ice.shaping() : null;
    }

    @Override public void leave(Player player) {
        var earth = CoreAbility.getAbility(player, ShapeEarth.class);
        var effectGate152 = BloodGate.ShapeInputs_leave_effect1.observe(earth != null);
        if (effectGate152.probe == 2) effectGate152 = effectGate152.observe(earth.getPlayer() == player);
        if (effectGate152.accept()) earth.remove();
        var ice = CoreAbility.getAbility(player, ShapeIce.class);
        var effectGate153 = BloodGate.ShapeInputs_leave_effect2.observe(ice != null);
        if (effectGate153.probe == 2) effectGate153 = effectGate153.observe(ice.getPlayer() == player);
        if (effectGate153.accept()) ice.remove();
    }

    @Override public void clear() {
        for (var earth : List.copyOf(CoreAbility.getAbilities(ShapeEarth.class))) earth.remove();
        for (var ice : List.copyOf(CoreAbility.getAbilities(ShapeIce.class))) ice.remove();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void switched(PlayerItemHeldEvent event) {
        if (!BloodRules.mining_slot(1, event.getPreviousSlot(), event.getNewSlot())) return;
        var bar = active(event.getPlayer());
        if (bar != null) bar.cancelPreview();
    }

    private static void edited(Block block) {
        for (var earth : CoreAbility.getAbilities(ShapeEarth.class)) earth.shaping().edited(block);
        for (var ice : CoreAbility.getAbilities(ShapeIce.class)) ice.shaping().edited(block);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent event) {
        if (!PermanentTerrain.checking(event)) edited(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void placed(BlockPlaceEvent event) {
        var gate887 = BloodGate.ShapeInputs_placed_gate1.observe(PermanentTerrain.checking(event));
        if (gate887.probe == 2) gate887 = gate887.observe(event.canBuild());
        if (gate887.accept()) return;
        if (event instanceof BlockMultiPlaceEvent multi) {
            for (var state : multi.getReplacedBlockStates()) edited(state.getBlock());
        } else edited(event.getBlockPlaced());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void changed(EntityChangeBlockEvent event) {
        if (!PermanentTerrain.checking(event)) edited(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void extended(BlockPistonExtendEvent event) {
        for (Block block : event.getBlocks()) {
            edited(block);
            edited(block.getRelative(event.getDirection()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void retracted(BlockPistonRetractEvent event) {
        for (Block block : event.getBlocks()) {
            edited(block);
            edited(block.getRelative(event.getDirection()));
        }
    }
}
