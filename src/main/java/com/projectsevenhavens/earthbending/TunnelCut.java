package com.projectsevenhavens.earthbending;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** One excavation step. A refused start, impulse or relocation returns only this step's layers. */
final class TunnelCut implements AutoCloseable {
    private static final BlockFace[] NEIGHBORS = { BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH,
            BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST };
    private final EarthAbility owner;
    private final List<TempBlock> changes = new ArrayList<>();
    private int count;

    TunnelCut(EarthAbility owner) { this.owner = owner; }

    static boolean mobile(EarthAbility cast) {
        Player player = cast.getPlayer();
        return player != null && !player.isInsideVehicle() && player.getPassengers().isEmpty()
                && !player.isFlying() && !player.isGliding() && !player.isRiptiding() && !player.isInWater()
                && !player.hasMetadata("BendingMovementImmunity") && !MovementHandler.isStopped(player);
    }

    static boolean dry(EarthAbility cast, Block block) {
        return block != null && TempBlock.loaded(block) && block.isPassable() && !block.isLiquid()
                && !EarthAbility.isWater(block.getBlockData()) && !EarthAbility.isLava(block)
                && block.getType() != Material.FIRE && block.getType() != Material.SOUL_FIRE
                && block.getType() != Material.POWDER_SNOW && CastChecks.permitted(cast, block.getLocation());
    }

    /** Do not undermine a teammate, protected player or movement-immune occupant. */
    private static boolean canOpen(EarthAbility cast, Block block) {
        if (block.getY() + 1 >= block.getWorld().getMaxHeight()) return true;
        Block above = block.getRelative(BlockFace.UP);
        for (var entity : EarthColumnGuard.occupants(above)) {
            if (!(entity instanceof LivingEntity living) || living == cast.getPlayer()) continue;
            if (living.getBoundingBox().getMinY() > block.getY() + 1.99) continue;
            if (living.hasMetadata("BendingMovementImmunity") || MovementHandler.isStopped(living)
                    || living.isInsideVehicle() || !Wilds.hostile(cast, living)
                    || living instanceof Player other && RegionProtection.isRegionProtected(other, block.getLocation(), cast))
                return false;
        }
        return true;
    }

    static boolean earth(EarthAbility cast, Block block) {
        if (block == null || !TempBlock.loaded(block)) return false;
        Material type = block.getType();
        if (!type.isSolid() || type.getHardness() < 0 || type.name().endsWith("_ORE")
                || type == Material.ANCIENT_DEBRIS || type == Material.GILDED_BLACKSTONE
                || block.isPassable() || EarthAbility.isLava(block)) return false;
        return EarthColumnGuard.canCaptureDrySource(cast, block) && canOpen(cast, block)
                && !cast.isRemoved() && TempBlock.loaded(block) && block.getType() == type;
    }

    private record Cover(Block block, BlockData data) {
        boolean matches(EarthAbility cast) {
            return EarthColumnGuard.canReadRisingCell(cast, block) && data.equals(block.getBlockData());
        }
    }

    record Source(Block block, EarthLayers.Source before, EarthLayers.SnowCover snow, List<Cover> plants) {
        boolean matches(EarthAbility cast) {
            if (!earth(cast, block) || !snow.matches(cast)) return false;
            Block top = snow.cell();
            if (plants.isEmpty() && top != null && snow.before() == null
                    && !top.getType().isAir() && top.isPassable()) return false;
            return plants.stream().allMatch(c -> c.matches(cast)) && before.matches(block);
        }
    }

    /** The upper half must disappear first and return last. Crops and mechanisms are not ground cover. */
    static Source select(EarthAbility cast, Block block) {
        if (!earth(cast, block)) return null;
        var before = new EarthLayers.Source(block);
        var snow = EarthLayers.snowOver(cast, block);
        if (snow == null) return null;
        List<Cover> plants = List.of();
        Block top = snow.cell();
        if (top != null && snow.before() == null && !top.getType().isAir() && top.isPassable()) {
            if (!BlockSource.groundCover(top.getType()) || !EarthColumnGuard.canReadRisingCell(cast, top)) return null;
            var stem = new Cover(top, top.getBlockData());
            if (stem.data instanceof Bisected lower) {
                if (lower.getHalf() != Bisected.Half.BOTTOM) return null;
                Block upper = top.getRelative(BlockFace.UP);
                if (!EarthColumnGuard.canReadRisingCell(cast, upper) || upper.getType() != top.getType()
                        || !(upper.getBlockData() instanceof Bisected half) || half.getHalf() != Bisected.Half.TOP) return null;
                plants = List.of(new Cover(upper, upper.getBlockData()), stem);
            } else plants = List.of(stem);
        }
        return new Source(block, before, snow, plants);
    }

    boolean open(Source source) {
        if (source == null || !source.matches(owner) || !snowAndPlants(source)
                || !source.before.take(owner, source.block, changes)) return false;
        count++;
        return true;
    }

    private boolean snowAndPlants(Source source) {
        if (!source.snow.borrow(owner, changes)) return false;
        for (Cover cover : source.plants)
            if (!cover.matches(owner) || !EarthLayers.place(owner, cover.block, Material.AIR.createBlockData(), changes))
                return false;
        return true;
    }

    /** Traverse only connected cells. The far side of a non-bendable or protected wall stays intact. */
    boolean sphere(Location center, double radius, int budget) {
        if (!CastChecks.permitted(owner, center)) return false;
        var queue = new ArrayDeque<Block>();
        Set<Block> seen = new HashSet<>();
        queue.add(center.getBlock());
        while (!queue.isEmpty() && count < budget) {
            Block cell = queue.removeFirst();
            if (!seen.add(cell) || !TempBlock.loaded(cell)) continue;
            if (!dry(owner, cell)) {
                Source source = select(owner, cell);
                if (source == null) {
                    if (cell.equals(center.getBlock())) return false;
                    continue;
                }
                if (!open(source)) return false;
            }
            for (BlockFace face : NEIGHBORS) {
                Block next = cell.getRelative(face);
                if (!seen.contains(next) && next.getLocation().add(.5, .5, .5).distanceSquared(center) <= radius * radius)
                    queue.addLast(next);
            }
        }
        return intact();
    }

    int count() { return count; }

    boolean intact() {
        return CastChecks.active(owner) && changes.stream().allMatch(TempBlock::isExposed);
    }

    void commit() { commit(null); }

    void commit(Collection<TempBlock> receipt) {
        long delay = TempBlock.terrainRecoveryTime();
        for (TempBlock layer : changes) layer.setRevertTime(delay);
        if (receipt != null) {
            for (TempBlock layer : changes) {
                receipt.add(layer);
                layer.setRevertTask((Runnable) () -> receipt.remove(layer));
            }
        }
        int shown = 0;
        for (TempBlock layer : changes) {
            if (shown >= 4) break;
            var data = layer.getState().getBlockData();
            if (data.getMaterial().isSolid() && layer.isExposed()) {
                var point = layer.getLocation().add(.5, .5, .5);
                point.getWorld().spawnParticle(Particle.BLOCK, point, 3, .25, .25, .25, .02, data);
                shown++;
            }
        }
        changes.clear();
    }

    @Override public void close() { EarthLayers.rollback(changes); }
}
