package com.projectsevenhavens.earthbending.lava;

import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.CauldronLevelChangeEvent;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityDamageByBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.WildsInput;

/** Player controls and native-world heat safeguards for the four temporary lava techniques. */
public final class LavaInputs implements WildsInput {
    @Override public void leave(Player player) {
        for (Class<? extends LavaCast> type : List.of(Fissure.class, LavaFlux.class, LavaDisc.class, LavaThrow.class)) {
            LavaCast active = CoreAbility.getAbility(player, type);
            if (active != null) active.remove();
        }
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        switch (name) {
            case "Fissure" -> {
                if (action == Action.PUNCH) { new Fissure(player); return true; }
                Fissure cast = CoreAbility.getAbility(player, Fissure.class);
                if (action == Action.SNEAK_DOWN && cast != null) { cast.tap(); return true; }
            }
            case "LavaFlux" -> {
                if (action == Action.PUNCH) { new LavaFlux(player); return true; }
            }
            case "LavaDisc" -> {
                LavaDisc cast = CoreAbility.getAbility(player, LavaDisc.class);
                if (action == Action.SNEAK_DOWN) {
                    if (cast == null) new LavaDisc(player);
                    else cast.recall();
                    return true;
                }
                if (action == Action.SNEAK_UP && cast != null) { cast.release(); return true; }
            }
            case "LavaThrow" -> {
                if (action != Action.PUNCH) return false;
                LavaThrow cast = CoreAbility.getAbility(player, LavaThrow.class);
                if (cast == null) new LavaThrow(player);
                else cast.punch();
                return true;
            }
        }
        return false;
    }

    private static TempBlock owned(Block cell, Material material) {
        if (cell == null) return null;
        TempBlock layer = TempBlock.get(cell);
        return layer != null && layer.getAbility().orElse(null) instanceof LavaCast
                && layer.getBlockData().getMaterial() == material && TempBlock.owns(cell) ? layer : null;
    }

    /** Vanilla lava contact can omit the damager block. Restrict fallback to the actual body. */
    private static TempBlock touching(Entity entity, Material material) {
        var box = entity.getBoundingBox();
        if (box.getWidthX() > 8 || box.getWidthZ() > 8 || box.getHeight() > 16) return null;
        var world = entity.getWorld();
        int bottom = Location.locToBlock(box.getMinY() - (material == Material.MAGMA_BLOCK ? .01 : 0));
        for (int x = Location.locToBlock(box.getMinX()); x < box.getMaxX(); x++) {
            for (int z = Location.locToBlock(box.getMinZ()); z < box.getMaxZ(); z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = Math.max(bottom, world.getMinHeight()); y < Math.min(world.getMaxHeight(), box.getMaxY()); y++) {
                    TempBlock layer = owned(world.getBlockAt(x, y, z), material);
                    if (layer != null) return layer;
                }
            }
        }
        return null;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void heat(EntityDamageEvent event) {
        Material material = switch (event.getCause()) {
            case LAVA -> Material.LAVA;
            case HOT_FLOOR -> Material.MAGMA_BLOCK;
            default -> null;
        };
        if (material == null) return;
        Block block = event instanceof EntityDamageByBlockEvent contact ? contact.getDamager() : null;
        TempBlock layer = block == null ? touching(event.getEntity(), material) : owned(block, material);
        if (layer == null || GeneralMethods.isFakeEvent(event)) return;
        event.setCancelled(true);
        if (layer.isExposed() && event.getEntity() instanceof LivingEntity victim
                && layer.getAbility().orElse(null) instanceof LavaCast cast)
            cast.contact(victim, cast.contactDamage(layer.getBlock()));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void combust(EntityCombustByBlockEvent event) {
        if ((event.getCombuster() == null ? touching(event.getEntity(), Material.LAVA)
                : owned(event.getCombuster(), Material.LAVA)) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void ignition(BlockIgniteEvent event) {
        if (event.getCause() == BlockIgniteEvent.IgniteCause.LAVA
                && owned(event.getIgnitingBlock(), Material.LAVA) != null) event.setCancelled(true);
    }

    /** A later natural flow meets lava through the same cooling rule as a bent water shot. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void quench(BlockFromToEvent event) {
        if (event.getBlock().getType() != Material.WATER) return;
        TempBlock layer = owned(event.getToBlock(), Material.LAVA);
        if (layer == null) return;
        event.setCancelled(true);
        if (layer.isExposed() && layer.getAbility().orElse(null) instanceof LavaCast cast
                && CastChecks.permitted(cast, event.getBlock().getLocation()))
            TerrainReactions.cool(cast, layer.getBlock(), TempBlock.terrainRecoveryTime());
    }

    /** TempBlock already vetoes bucket and dispenser draws. A dripstone must not mint a bucket either. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drip(CauldronLevelChangeEvent event) {
        if (event.getReason() != CauldronLevelChangeEvent.ChangeReason.NATURAL_FILL
                || event.getNewState().getType() != Material.LAVA_CAULDRON) return;
        for (int y = 1; y <= 24; y++) {
            Block cell = LavaCast.offset(event.getBlock(), 0, y, 0);
            if (cell == null) return;
            if (cell.getType() == Material.LAVA) {
                if (owned(cell, Material.LAVA) != null) event.setCancelled(true);
                return;
            }
        }
    }
}
