package com.projectsevenhavens.earthbending;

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

public final class ShapeInputs implements WildsInput {
    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (action != Action.PUNCH && action != Action.SNEAK_DOWN) return false;
        if ("Repressure".equals(name)) {
            new Repressure(player, action == Action.SNEAK_DOWN);
            return true;
        }
        boolean ice = "ShapeIce".equals(name);
        if (!ice && !"ShapeEarth".equals(name)) return false;
        if (MultiAbilityManager.hasMultiAbilityBound(player, name)) {
            var bar = active(player);
            if (bar != null) bar.input(action == Action.PUNCH, block);
        } else if (action == Action.SNEAK_DOWN) {
            if (ice) new ShapeIce(player);
            else new ShapeEarth(player);
        } else return false;
        return true;
    }

    private static ShapeTerrain active(Player player) {
        var earth = CoreAbility.getAbility(player, ShapeEarth.class);
        if (earth != null && earth.getPlayer() == player) return earth.shaping();
        var ice = CoreAbility.getAbility(player, ShapeIce.class);
        return ice != null && ice.getPlayer() == player ? ice.shaping() : null;
    }

    @Override public void leave(Player player) {
        var earth = CoreAbility.getAbility(player, ShapeEarth.class);
        if (earth != null && earth.getPlayer() == player) earth.remove();
        var ice = CoreAbility.getAbility(player, ShapeIce.class);
        if (ice != null && ice.getPlayer() == player) ice.remove();
    }

    @Override public void clear() {
        for (var earth : List.copyOf(CoreAbility.getAbilities(ShapeEarth.class))) earth.remove();
        for (var ice : List.copyOf(CoreAbility.getAbilities(ShapeIce.class))) ice.remove();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void switched(PlayerItemHeldEvent event) {
        if (event.getPreviousSlot() != 6 || event.getNewSlot() == 6) return;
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
        if (PermanentTerrain.checking(event) || !event.canBuild()) return;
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
