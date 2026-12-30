package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        // At most a five-cell cube followed by a five-cell square of fire.
        int[] cells = new int[451];
        int split = BloodRules.tools_blast(at.getX(), at.getY(), at.getZ(),
                at.getBlockX(), at.getBlockY(), at.getBlockZ(), radius, cells);
        if (split == 0) return;
        for (int i = 1; i < split; i += 3) {
            if (!CastChecks.active(cast)) return;
            Block cell = at.getBlock().getRelative(cells[i], cells[i + 1], cells[i + 2]);
            if (within(cast, at, cell, radius) && cell.getType().isSolid() && !HARD.contains(cell.getType())
                    && cell.getType().isOccluding() && !(cell.getBlockData() instanceof Waterlogged wet && wet.isWaterlogged()))
                replace(cast, cell, false, debris);
        }
        var decision312 = BloodGate.DaggerTerrain_blast_decision1.observe(CastChecks.active(cast));
        if (decision312.probe == 2) decision312 = decision312.observe(Wilds.flag(cast, "place-fire", BloodTuning.Wilds_DaggerTerrain_PlaceFire));
        if (decision312.accept()) return;
        for (int i = split; i < cells[0]; i += 3) {
            Block cell = at.getBlock().getRelative(cells[i], cells[i + 1], cells[i + 2]);
            var effectGate69 = BloodGate.DaggerTerrain_blast_effect1.observe(within(cast, at, cell, radius));
            if (effectGate69.probe == 2) effectGate69 = effectGate69.observe(supported(cast, cell));
            if (effectGate69.accept()) replace(cast, cell, true, debris);
        }
    }

    private static boolean within(DaggerThrow cast, Location at, Block cell, double radius) {
        Location center = cell.getLocation().add(.5, .5, .5);
        var gate455 = BloodGate.DaggerTerrain_within_gate1.observe(center.distanceSquared(at) > radius * radius);
        if (gate455.probe == 2) gate455 = gate455.observe(PermanentTerrain.available(cast, cell));
        if (gate455.accept()) return false;
        var delta = center.toVector().subtract(at.toVector());
        if (!AirMovementRoute.permitted(cast, at, delta)) return false;
        if (delta.lengthSquared() < .0001) return true;
        var hit = at.getWorld().rayTraceBlocks(at, delta.clone().normalize(), delta.length(), FluidCollisionMode.NEVER, true);
        var decision313 = BloodGate.DaggerTerrain_within_decision1.observe(hit == null);
        if (decision313.probe == 2) decision313 = decision313.observe(cell.equals(hit.getHitBlock()));
        return decision313.accept();
    }

    private static boolean supported(DaggerThrow cast, Block cell) {
        Block below = cell.getRelative(BlockFace.DOWN);
        var decision314 = BloodGate.DaggerTerrain_supported_decision1.observe(cell.getType().isAir());
        if (decision314.probe == 2) decision314 = decision314.observe(PermanentTerrain.available(cast, below));
        if (decision314.probe == 3) decision314 = decision314.observe(below.getType().isSolid());
        if (decision314.probe == 4) decision314 = decision314.observe(below.getType().isOccluding());
        if (decision314.probe == 5) decision314 = decision314.observe(below.getType().isFlammable());
        return decision314.accept();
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
        var gate456 = BloodGate.DaggerTerrain_replace_gate1.observe(CastChecks.active(cast));
        if (gate456.probe == 2) gate456 = gate456.observe(TempBlock.loaded(cell));
        if (gate456.probe == 3) gate456 = gate456.observe(before.equals(cell.getBlockData()));
        if (gate456.accept()) return;
        var change = new EntityChangeBlockEvent(cast.getPlayer(), cell, replacement.clone());
        Bukkit.getPluginManager().callEvent(change);
        var gate457 = BloodGate.DaggerTerrain_replace_gate2.observe(change.isCancelled());
        if (gate457.probe == 2) gate457 = gate457.observe(replacement.equals(change.getBlockData()));
        if (gate457.probe == 3) gate457 = gate457.observe(CastChecks.active(cast));
        if (gate457.probe == 4) gate457 = gate457.observe(PermanentTerrain.available(cast, cell));
        if (gate457.probe == 5) gate457 = gate457.observe(light);
        if (gate457.probe == 6) gate457 = gate457.observe(supported(cast, cell));
        if (gate457.probe == 7) gate457 = gate457.observe(before.equals(cell.getBlockData()));
        if (gate457.accept()) return;
        long lifetime = light ? Math.clamp(Wilds.ticks(cast, "revert-duration", BloodTuning.Wilds_DaggerTerrain_RevertDuration), BloodTuning.Rule_DaggerTerrain_Bounds_revert_duration_Min, BloodTuning.Rule_DaggerTerrain_Bounds_revert_duration_Max) * 50L
                : TempBlock.terrainRecoveryTime();
        var layer = new TempBlock(cell, replacement, lifetime, cast);
        if (!layer.isExposed()) return;
        if (light) layer.surface(ElementalPart.FLAME, null);
        else debris.changed(cell, before);
    }
}
