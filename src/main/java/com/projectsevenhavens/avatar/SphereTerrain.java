package com.projectsevenhavens.avatar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.util.BoundingBox;

/** Shared per-sphere terrain budget. Timed edits recover through the normal TempBlock journal. */
final class SphereTerrain {
    private static final int LIMIT = 512;
    private final ElementSphere owner;
    private int changed;

    SphereTerrain(ElementSphere owner) { this.owner = owner; }

    /** Short water trails never act as new sources or overwrite a neighboring layer. */
    TempBlock trail(Block block, boolean water, boolean blue) {
        if (changed >= LIMIT || !block.getType().isAir() || !PermanentTerrain.available(owner, block)) return null;
        if (!water && (block.getY() <= block.getWorld().getMinHeight()
                || !block.getRelative(BlockFace.DOWN).getType().isSolid())) return null;
        if (!block.getWorld().getNearbyEntities(BoundingBox.of(block), entity -> entity instanceof LivingEntity).isEmpty()) return null;
        var data = (water ? Material.WATER : blue ? Material.SOUL_FIRE : Material.FIRE).createBlockData();
        if (data instanceof Levelled level) level.setLevel(1);
        var event = new EntityChangeBlockEvent(owner.getPlayer(), block, data.clone());
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !event.getBlockData().equals(data) || !CastChecks.active(owner)
                || !PermanentTerrain.available(owner, block) || !block.getType().isAir()) return null;
        var layer = new TempBlock(block, data, water ? 100 : 6000, owner).setBendableSource(false)
                .surface(water ? ElementalPart.WATER_SHOT : ElementalPart.FLAME, null);
        if (!layer.isExposed()) return null;
        changed++;
        return layer;
    }

    private boolean editable(Block cell, boolean stream) {
        if (!PermanentTerrain.available(owner, cell)) return false;
        Material type = cell.getType();
        if (!type.isSolid() || cell.isPassable() || type.hasGravity() || type == Material.REINFORCED_DEEPSLATE
                || type == Material.END_PORTAL_FRAME || cell.getBlockData() instanceof Bisected
                || cell.getBlockData() instanceof Bed || cell.getBlockData() instanceof Waterlogged wet && wet.isWaterlogged()
                || !stream && !EarthAbility.isEarthbendable(owner.getPlayer(), owner.getName(), cell)) return false;
        if (cell.getY() + 1 < cell.getWorld().getMaxHeight()) {
            Block cover = cell.getRelative(BlockFace.UP);
            if (cover.getType().hasGravity() || !cover.getType().isAir() && (cover.isPassable() || cover.isLiquid())) return false;
        }
        // Never open the floor supporting a teammate, protected player or immune occupant.
        BoundingBox box = BoundingBox.of(cell).expand(0, 0, 0, 0, 1, 0);
        for (var entity : cell.getWorld().getNearbyEntities(box, entity -> entity instanceof LivingEntity)) {
            if (entity instanceof LivingEntity living && living != owner.getPlayer()
                    && (!Wilds.hostile(owner, living) || !AvatarContact.movable(living))) return false;
        }
        return true;
    }

    /** Excavate outward in sight order. An unbreakable, protected or vetoed cell remains cover. */
    void crater(Location contact, Location surface, int radius, boolean stream, ExplosionDebris debris) {
        if (changed >= LIMIT || radius <= 0 || !CastChecks.permitted(owner, contact)
                || !CastChecks.permitted(owner, surface)) return;
        long lifetime = 50L * Math.clamp(Wilds.ticks(owner,
                stream ? "stream-crater-duration" : "earth-crater-duration", 2400), 1, 12000);
        List<Location> cells = new ArrayList<>();
        Location center = surface.getBlock().getLocation().add(.5, .5, .5);
        for (int x = -radius; x <= radius; x++) for (int y = -radius; y <= radius; y++) for (int z = -radius; z <= radius; z++) {
            if (x*x + y*y + z*z > radius * radius) continue;
            Location point = center.clone().add(x, y, z);
            if (BlockSource.loaded(point) && point.getBlock().getType().isSolid()) cells.add(point);
        }
        cells.sort(Comparator.comparingDouble(contact::distanceSquared));
        for (Location point : cells) {
            if (changed >= LIMIT || !CastChecks.active(owner)) break;
            if (!accessible(contact, point, stream)) continue;
            Block cell = point.getBlock();
            var before = cell.getBlockData();
            var event = new BlockBreakEvent(cell, owner.getPlayer());
            event.setDropItems(false);
            event.setExpToDrop(0);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !CastChecks.active(owner) || !accessible(contact, point, stream)
                    || !before.equals(cell.getBlockData())) continue;
            var hole = new TempBlock(cell, Material.AIR.createBlockData(), lifetime, owner);
            hole.setCanSuffocate(false);
            if (hole.isExposed()) {
                debris.changed(cell, before);
                changed++;
            }
        }
    }

    private boolean accessible(Location contact, Location point, boolean stream) {
        if (!BlockSource.loaded(point) || !editable(point.getBlock(), stream)) return false;
        var ray = point.toVector().subtract(contact.toVector());
        if (!AirMovementRoute.permitted(owner, contact, ray) || GeneralMethods.checkDiagonalWall(contact, ray)
                || AirShield.blocksAttack(owner, contact, point)) return false;
        if (ray.lengthSquared() < .000001) return true;
        var first = point.getWorld().rayTraceBlocks(contact, ray.clone().normalize(), ray.length(), FluidCollisionMode.ALWAYS, true);
        return first == null || point.getBlock().equals(first.getHitBlock());
    }
}
