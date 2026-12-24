package com.projectsevenhavens.firebending;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Common cast, exposed heat and dry-ground checks for the returning fire attacks. */
abstract class FlameCast extends FireAbility {
    private record Opening(UUID player, Class<?> type) {}
    private static final Set<Opening> OPENING = new HashSet<>();
    enum Step { OPEN, SOLID, WET, DENIED }

    Location at;
    boolean paid;
    private boolean paying;

    FlameCast(Player player) {
        super(player);
        if (this.player != null) at = player.getLocation();
    }

    private boolean eligible() {
        return bPlayer != null && bPlayer.canCurrentlyBendWithWeapons()
                && (this instanceof ComboAbility ? bPlayer.canBendIgnoreBinds(this) : bPlayer.canBend(this));
    }

    /** Recheck the real site after the start event. Preparations defer their debit until commitment. */
    final boolean begin(boolean deferred, BooleanSupplier valid) {
        if (bPlayer == null || hasAbility(player, getClass()) || getAbilities(getClass()).size() >= 128) return false;
        Opening key = new Opening(player.getUniqueId(), getClass());
        if (!OPENING.add(key)) return false;
        try {
            if (!eligible() || !valid.getAsBoolean() || isRemoved()) return false;
            start(false);
            if (!CastChecks.active(this) || !eligible() || !valid.getAsBoolean() || !CastChecks.active(this)
                    || !deferred && !pay()) {
                remove();
                return false;
            }
            return true;
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally {
            OPENING.remove(key);
        }
    }

    final boolean pay() {
        if (paid) return CastChecks.active(this);
        if (paying || !CastChecks.active(this)) return false;
        paying = true;
        try {
            if (!eligible() || !CastChecks.active(this) || !Stamina.spend(this, false) || !CastChecks.active(this)) return false;
            paid = true;
            ChatUtil.castStarted(this);
            return !isRemoved();
        } finally {
            paying = false;
        }
    }

    final double number(String key, double fallback, double min, double max) {
        return Math.clamp(Wilds.number(this, key, fallback), min, max);
    }

    final boolean permitted(Location point) {
        return CastChecks.permitted(this, point) && !AirShield.blocksAttack(this, point)
                && !FireShield.isWithinShield(point, player) && !isRemoved();
    }

    static boolean wet(Block cell) {
        return cell.isLiquid() ? BlockSource.liquidStopsFire(cell) : isWater(cell.getBlockData());
    }

    final boolean open(Location point) {
        return permitted(point) && point.getBlock().isPassable() && !wet(point.getBlock());
    }

    private boolean loadedBetween(Location from, Location to) {
        if (from.getWorld() != to.getWorld() || !BlockSource.loaded(from) || !BlockSource.loaded(to)) return false;
        int x0 = from.getBlockX() >> 4, z0 = from.getBlockZ() >> 4;
        int x1 = to.getBlockX() >> 4, z1 = to.getBlockZ() >> 4;
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
                if (!from.getWorld().isChunkLoaded(x, z)) return false;
        return true;
    }

    /** A sight line cannot skip thin obstacles, protected cells or the edge of a shield. */
    final boolean clear(Location from, Location to) {
        if (!permitted(to) || !loadedBetween(from, to)) return false;
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length < .00001) return true;
        Vector direction = delta.multiply(1 / length);
        if (BlockSource.fireObstacle(from, direction, length) != null) return false;
        for (double d = .4; d < length; d += .4)
            if (!permitted(from.clone().add(direction.clone().multiply(d)))) return false;
        return true;
    }

    final boolean reachable(Location from, LivingEntity target) {
        return target != player && !(target instanceof ArmorStand) && !isRemoved() && Wilds.hostile(this, target)
                && clear(from, target.getBoundingBox().getCenter().toLocation(target.getWorld()));
    }

    /** Resolve each short, loaded step before applying damage. A guard spends only the intercepted part. */
    final Step step(Location from, Location to, ElementalPart part) {
        if (!permitted(to) || !loadedBetween(from, to)) return Step.DENIED;
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        Block cell = length < .00001 ? null : BlockSource.fireObstacle(from, delta.clone().normalize(), length);
        if (cell == null) cell = to.getBlock();
        if (!cell.equals(to.getBlock()) && !permitted(cell.getLocation().add(.5, .5, .5))) return Step.DENIED;
        if (wet(cell)) {
            if (isWater(cell.getBlockData()) && Reaction.WATER_EXTINGUISHES_FIRE.enabled())
                to.getWorld().spawnParticle(Particle.CLOUD, to, 5, .15, .16, .15, .02);
            return Step.WET;
        }
        if (TerrainReactions.snow(cell.getType())) TerrainReactions.thaw(this, cell);
        if (!cell.isPassable()) {
            if (isIce(cell) && TerrainReactions.thaw(this, cell)) return Step.WET;
            return Step.SOLID;
        }
        if (reactAt(to, part, delta)) return Step.DENIED;
        return open(to) ? Step.OPEN : Step.DENIED;
    }

    static boolean dryFloor(Block floor) {
        return floor.getType().isSolid() && !floor.isPassable() && !wet(floor)
                && !isIce(floor) && !isPlant(floor) && !(floor.getState() instanceof TileState);
    }

    private boolean canLight(Block cell) {
        if (!CastChecks.active(this) || !permitted(cell.getLocation().add(.5, .5, .5))
                || cell.getY() <= cell.getWorld().getMinHeight() || !cell.getType().isAir()
                || TempBlock.isTempBlock(cell) || TempBlock.hasRecoveryRecord(cell)) return false;
        Block floor = cell.getRelative(BlockFace.DOWN);
        return CastChecks.permitted(this, floor.getLocation()) && dryFloor(floor)
                && floor.getBoundingBox().getMaxY() > floor.getY() + .8;
    }

    /** Give protection hooks a veto, then ask the shared fire helper to own and attribute the exact lease. */
    final TempBlock light(Block cell, int ticks) {
        if (!canLight(cell)) return null;
        var before = cell.getBlockData();
        var support = cell.getRelative(BlockFace.DOWN).getBlockData();
        var event = new BlockIgniteEvent(cell, BlockIgniteEvent.IgniteCause.FIREBALL, player);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !canLight(cell) || !before.equals(cell.getBlockData())
                || !support.equals(cell.getRelative(BlockFace.DOWN).getBlockData())) return null;
        createTempFire(cell.getLocation(), ticks * 50L);
        return getFlameSource(cell) == this ? TempBlock.get(cell) : null;
    }

    @Override public Location getLocation() { return at == null ? null : at.clone(); }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean consumesSustainedStamina() { return paid; }
}
