package com.projectsevenhavens.earthbending.lava;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.ability.LavaAbility;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Common ownership rules for molten terrain, source holes and their plant cover. */
abstract class LavaCast extends LavaAbility {
    static final ElementalPart SHOT = ElementalPart.earth(Material.LAVA, ElementalPart.State.LAUNCHED);
    private final Map<UUID, Long> heated = new HashMap<>();
    private boolean paid;

    LavaCast(Player player) { super(player); }

    final double number(String key, double fallback, double min, double max) {
        return Math.clamp(Wilds.number(this, key, fallback), min, max);
    }

    final int ticks(String key, int fallback, int cap) {
        return Math.clamp(Wilds.ticks(this, key, fallback), 1, cap);
    }

    final boolean maintain(boolean bound) {
        return CastChecks.maintain(this, bound) && bPlayer.canLavabend() && !isRemoved();
    }

    final boolean paid() { return paid; }

    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return true; }
    @Override public boolean consumesSustainedStamina() { return false; }

    static Location center(Block block) { return block.getLocation().add(.5, .5, .5); }

    static Block offset(Block base, int x, int y, int z) {
        Location at = base.getLocation().add(x, y, z);
        return BlockSource.loaded(at) ? at.getBlock() : null;
    }

    final boolean accessible(Block block) {
        return block != null && CastChecks.permitted(this, center(block))
                && !getMovedEarth().containsKey(block) && !getPreventEarthbendingBlocks().contains(block)
                && !(block.getState() instanceof TileState) && !isWater(block.getBlockData());
    }

    final boolean unclaimed(Block block) {
        return accessible(block) && !TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block);
    }

    /** A later cast may borrow settled terrain, never a flowing crest, wake or other moving layer. */
    final boolean ground(Block block, boolean lava, boolean metal) {
        if (!accessible(block) || !isEarthbendable(block) || !metal && isMetal(block)) return false;
        if (block.isLiquid() ? !lava || !isLavabendable(block) : !block.getType().isSolid()) return false;
        TempBlock prior = TempBlock.get(block);
        if (prior == null) return !TempBlock.hasRecoveryRecord(block);
        return isEarthRevertOn() && Reaction.EARTH_REUSE.enabled()
                && prior.surface().state() == ElementalPart.State.SETTLED && prior.surface().canSupplyEarth();
    }

    record Cell(Block block, BlockData data, TempBlock prior) {
        Cell(Block block) { this(block, block.getBlockData(), TempBlock.get(block)); }
        boolean matches() {
            return BlockSource.loaded(block.getLocation()) && TempBlock.get(block) == prior
                    && data.equals(block.getBlockData()) && (prior == null ? !TempBlock.hasRecoveryRecord(block) : prior.isExposed());
        }
    }

    record Source(Cell floor, List<Cell> cover) {
        Block block() { return floor.block; }
        boolean matches() { return floor.matches() && cover.stream().allMatch(Cell::matches); }
    }

    /** A harmless native contact is insufficient protection if the cast removes the floor as well. */
    private boolean mayOpen(Block floor) {
        var support = BoundingBox.of(floor).expand(0, .05, 0);
        for (var body : floor.getWorld().getNearbyEntities(support, entity -> entity instanceof LivingEntity)) {
            if (body != player && !Wilds.hostile(this, (LivingEntity) body)) return false;
        }
        return !isRemoved();
    }

    /** Capture the whole cover before the start event. Never silently displace crops or tile data. */
    final Source source(Block floor, boolean lava, boolean metal, boolean requireSurface) {
        if (!ground(floor, lava, metal)) return null;
        Cell cell = new Cell(floor);
        Block top = offset(floor, 0, 1, 0);
        if (top == null) return null;
        if (top.getType().isAir()) return unclaimed(top) ? new Source(cell, List.of()) : null;
        if (!BlockSource.groundCover(top.getType()) && top.getType() != Material.SNOW) {
            return !requireSurface && top.getType().isSolid() && !top.getType().hasGravity()
                    && accessible(top) ? new Source(cell, List.of()) : null;
        }
        if (!unclaimed(top) || !top.isPassable() && top.getType() != Material.SNOW) return null;
        Cell lower = new Cell(top);
        if (!(lower.data instanceof Bisected half)) return new Source(cell, List.of(lower));
        Block upper = offset(top, 0, 1, 0);
        if (half.getHalf() != Bisected.Half.BOTTOM || !unclaimed(upper) || !upper.isPassable()
                || upper.getType() != top.getType() || !(upper.getBlockData() instanceof Bisected second)
                || second.getHalf() != Bisected.Half.TOP) return null;
        return new Source(cell, List.of(lower, new Cell(upper)));
    }

    /** Install only the captured layers. Roll back the exact handles on cancellation or failed payment. */
    final TempBlock take(Source source, BlockData material, boolean remember) {
        if (source == null || !source.matches() || !CastChecks.active(this)) return null;
        List<TempBlock> changes = new ArrayList<>(3);
        boolean accepted = false;
        try {
            for (Cell cover : source.cover.reversed()) {
                if (!unclaimed(cover.block) || !cover.matches()
                        || !EarthLayers.place(this, cover.block, Material.AIR.createBlockData(), changes)) return null;
            }
            if (!ground(source.block(), true, this instanceof Fissure)
                    || !material.getMaterial().isSolid() && !mayOpen(source.block()) || !source.floor.matches()) return null;
            TempBlock layer = new TempBlock(source.block(), material, this).setCanSuffocate(false);
            changes.add(layer);
            if (isRemoved() || changes.stream().anyMatch(change -> !change.isExposed())) return null;
            if (!paid) {
                if (!CastChecks.pay(this)) return null;
                paid = true;
            }
            if (!CastChecks.active(this) || changes.stream().anyMatch(change -> !change.isExposed())) return null;
            // Keep the original cells protected after the attack and restore soil before its plants.
            long recovery = TempBlock.terrainRecoveryTime();
            for (TempBlock change : changes.reversed()) {
                change.setRevertTime(recovery);
                recovery += 50;
            }
            accepted = true;
            if (remember) DynamicSources.remember(this, source.block(), source.floor.data.getMaterial());
            return layer;
        } finally {
            if (!accepted) EarthLayers.rollback(changes);
        }
    }

    /** A moving cell has a short independent lifetime. Only air may become a wake. */
    final TempBlock wake(Block cell, int lifetime) {
        if (!unclaimed(cell) || !cell.getType().isAir()) return null;
        TempBlock layer = new TempBlock(cell, com.projectsevenhavens.GeneralMethods.getLavaData(1),
                50L * lifetime, this).setCanSuffocate(false).surface(ElementalPart.LAVA_FIELD, null);
        if (isRemoved() || !layer.isExposed()) {
            EarthLayers.retire(layer);
            return null;
        }
        return layer;
    }

    /** Fluid physics is blocked by TempBlock. Deliberate water contact still uses the shared reaction. */
    final boolean quenched(TempBlock lava) {
        if (!lava.isExposed()) return true;
        if (!Reaction.WATER_COOLS_LAVA.enabled()) return false;
        Block block = lava.getBlock();
        for (BlockFace face : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP)) {
            Block other = offset(block, face.getModX(), face.getModY(), face.getModZ());
            if (other != null && isWater(other.getBlockData()) && CastChecks.permitted(this, center(other))
                    && TerrainReactions.cool(this, block, TempBlock.terrainRecoveryTime())) return true;
        }
        return !lava.isExposed();
    }

    /** Expiring a pool must not bury an occupant or reveal fresh lava under a borrowed stone. */
    static void cool(TempBlock layer) {
        if (!layer.isExposed() || layer.getBlock().getType() != Material.LAVA) {
            EarthLayers.retire(layer);
            return;
        }
        layer.surface(ElementalPart.NONE, null);
        layer.setType(Material.STONE);
        if (layer.isExposed() && layer.getBlock().getType() == Material.STONE) {
            EarthLayers.settled(layer);
        } else if (layer.isExposed()) {
            layer.setType(Material.AIR);
        }
        if (layer.isExposed()) {
            Block cell = layer.getBlock();
            cell.getWorld().spawnParticle(Particle.SMOKE, center(cell).add(0, .6, 0), 1, .1, .04, .1, .01);
        }
    }

    static void hiss(Location at) {
        if (!BlockSource.loaded(at)) return;
        at.getWorld().playSound(at, Sound.BLOCK_LAVA_EXTINGUISH, .45f, 1.15f);
        at.getWorld().spawnParticle(Particle.CLOUD, at, 4, .18, .18, .18, .02);
    }

    /** LavaInputs suppresses vanilla damage, including after this cast stops controlling the cell. */
    final void contact(LivingEntity victim, double damage) {
        long now = getCurrentTick();
        if (damage <= 0 || !CastChecks.active(this) || now - heated.getOrDefault(victim.getUniqueId(), -100L) < 20
                || !Wilds.hostile(this, victim) || isRemoved()) return;
        if (DamageHandler.damageEntityConfirmed(victim, damage, this)) heated.put(victim.getUniqueId(), now);
    }

    double contactDamage(Block block) { return 0; }
}
