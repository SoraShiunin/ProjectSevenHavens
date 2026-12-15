package com.projectsevenhavens.chiblocking;

import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A small, reversible impact. Only natural unclaimed cells can be borrowed. */
final class DaggerTerrain {
    private static final Set<Material> HARD = Set.of(Material.OBSIDIAN, Material.CRYING_OBSIDIAN,
            Material.END_PORTAL_FRAME, Material.ANVIL, Material.CHIPPED_ANVIL, Material.DAMAGED_ANVIL,
            Material.GRINDSTONE, Material.CARTOGRAPHY_TABLE, Material.LOOM, Material.SMITHING_TABLE,
            Material.ENCHANTING_TABLE, Material.BEACON, Material.BREWING_STAND, Material.SPAWNER);

    private DaggerTerrain() { }

    static void blast(DaggerThrow cast, Location at, double radius, ExplosionDebris debris) {
        int extent = (int) Math.ceil(radius);
        for (int x = -extent; x <= extent; x++) for (int z = -extent; z <= extent; z++) {
            for (int y = -extent; y <= extent; y++) {
                if (!CastChecks.active(cast)) return;
                Block cell = at.getBlock().getRelative(x, y, z);
                if (within(cast, at, cell, radius) && cell.getType().isSolid() && !HARD.contains(cell.getType())
                        && cell.getType().isOccluding() && !(cell.getBlockData() instanceof Waterlogged wet && wet.isWaterlogged()))
                    replace(cast, cell, false, debris);
            }
        }
        if (!Wilds.flag(cast, "place-fire", true)) return;
        for (int x = -extent; x <= extent; x++) for (int z = -extent; z <= extent; z++) {
            Block cell = at.getBlock().getRelative(x, 0, z);
            if (within(cast, at, cell, radius) && supported(cast, cell)) replace(cast, cell, true, debris);
        }
    }

    private static boolean within(DaggerThrow cast, Location at, Block cell, double radius) {
        Location center = cell.getLocation().add(.5, .5, .5);
        if (center.distanceSquared(at) > radius * radius || !PermanentTerrain.available(cast, cell)) return false;
        var delta = center.toVector().subtract(at.toVector());
        if (!AirMovementRoute.permitted(cast, at, delta)) return false;
        if (delta.lengthSquared() < .0001) return true;
        var hit = at.getWorld().rayTraceBlocks(at, delta.clone().normalize(), delta.length(), FluidCollisionMode.NEVER, true);
        return hit == null || cell.equals(hit.getHitBlock());
    }

    private static boolean supported(DaggerThrow cast, Block cell) {
        Block below = cell.getRelative(BlockFace.DOWN);
        return cell.getType().isAir() && PermanentTerrain.available(cast, below)
                && below.getType().isSolid() && below.getType().isOccluding() && !below.getType().isFlammable();
    }

    private static void replace(DaggerThrow cast, Block cell, boolean light, ExplosionDebris debris) {
        var before = cell.getBlockData();
        var replacement = (light ? Material.FIRE : Material.AIR).createBlockData();
        if (light) {
            var ignite = new BlockIgniteEvent(cell, BlockIgniteEvent.IgniteCause.EXPLOSION, cast.getPlayer());
            Bukkit.getPluginManager().callEvent(ignite);
            if (ignite.isCancelled()) return;
        } else {
            var permission = new BlockBreakEvent(cell, cast.getPlayer());
            permission.setDropItems(false);
            permission.setExpToDrop(0);
            Bukkit.getPluginManager().callEvent(permission);
            if (permission.isCancelled()) return;
        }
        if (!CastChecks.active(cast) || !TempBlock.loaded(cell) || !before.equals(cell.getBlockData())) return;
        var change = new EntityChangeBlockEvent(cast.getPlayer(), cell, replacement.clone());
        Bukkit.getPluginManager().callEvent(change);
        if (change.isCancelled() || !replacement.equals(change.getBlockData()) || !CastChecks.active(cast)
                || !PermanentTerrain.available(cast, cell) || light && !supported(cast, cell)
                || !before.equals(cell.getBlockData())) return;
        long lifetime = light ? Math.clamp(Wilds.ticks(cast, "revert-duration", 80), 1, 1200) * 50L
                : TempBlock.terrainRecoveryTime();
        var layer = new TempBlock(cell, replacement, lifetime, cast);
        if (!layer.isExposed()) return;
        if (light) layer.surface(ElementalPart.FLAME, null);
        else debris.changed(cell, before);
    }
}
