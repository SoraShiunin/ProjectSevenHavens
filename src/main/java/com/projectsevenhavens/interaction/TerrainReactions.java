package com.projectsevenhavens.interaction;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.event.block.BlockBreakEvent;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.interaction.ElementalPart.Effect;
import com.projectsevenhavens.interaction.ElementalPart.Matter;
import com.projectsevenhavens.interaction.ElementalPart.State;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;

/** Physical contact at one verified block. No neighborhood search, chunk loads or cast-pair dispatch. */
public final class TerrainReactions {
    private TerrainReactions() {}
    private static final Set<TempBlock> TRANSIENT = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<Block> EXTINGUISHING = new java.util.HashSet<>();

    public static boolean touch(CoreAbility cast, Location point) {
        return touch(cast, point, cast.elementAt(point));
    }

    public static boolean touch(CoreAbility cast, Location point, ElementalPart part) {
        if (part == ElementalPart.NONE || !BlockSource.loaded(point)) return false;
        Block block = point.getBlock();
        Material type = block.getType();
        if (type.isAir()) return false;
        if (ElementalAbility.isFire(type)) {
            Reaction rule = part.has(Effect.WET) ? Reaction.WATER_EXTINGUISHES_FIRE
                    : part.has(Effect.GUST) ? Reaction.AIR_EXTINGUISHES_FIRE
                    : part.has(Effect.ABSORB) ? Reaction.FIRE_ABSORPTION : null;
            return rule != null && consumeFlame(cast, block, rule);
        }
        if (type == Material.LAVA && part.has(Effect.WET)) return cool(cast, block, TempBlock.terrainRecoveryTime());
        if ((part.has(Effect.HEAT) || part.has(Effect.THAW)) && frozen(type)) return thaw(cast, block);
        if (part.has(Effect.COLD) && type == Material.WATER && TempBlock.isTempBlock(block))
            return freezeHeld(cast, block, () -> true);
        if (part.has(Effect.COLD) && type == Material.WATER && Reaction.COLD_FREEZES_WATER.enabled()
                && pristine(block) && block.getBlockData() instanceof Levelled level && level.getLevel() == 0)
            return temporary(cast, block, Material.ICE, ElementalPart.ICE, TempBlock.terrainRecoveryTime());
        return false;
    }

    public static boolean consumeFlame(CoreAbility cast, Block block, Reaction rule) {
        if (!rule.enabled() || !BlockSource.loaded(block.getLocation()) || !ElementalAbility.isFire(block)
                || !EXTINGUISHING.add(block)) return false;
        try {
            var layer = TempBlock.get(block);
            var data = block.getBlockData();
            if (!CastChecks.permitted(cast, block.getLocation()) || TempBlock.get(block) != layer
                    || !data.equals(block.getBlockData()) || !rule.enabled()) return false;
            if (layer != null) {
                if (!TempBlock.extinguishFire(block)) return false;
            } else {
                if (!pristine(block)) return false;
                var before = cast.getPlayer().getLocation();
                var event = new BlockBreakEvent(block, cast.getPlayer());
                event.setDropItems(false);
                event.setExpToDrop(0);
                Bukkit.getPluginManager().callEvent(event);
                if (event.isCancelled() || !cast.getPlayer().isOnline() || !CastChecks.permitted(cast, block.getLocation())
                        || before.getWorld() != cast.getPlayer().getWorld() || before.distanceSquared(cast.getPlayer().getLocation()) > .000001
                        || !pristine(block) || !data.equals(block.getBlockData()) || !rule.enabled()) return false;
                block.setType(Material.AIR, false);
            }
            if (rule == Reaction.WATER_EXTINGUISHES_FIRE) steam(block);
            return true;
        } finally {
            EXTINGUISHING.remove(block);
        }
    }

    private static boolean pristine(Block block) {
        return !TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block) && !TempBlock.owns(block);
    }

    public static boolean cool(CoreAbility cast, Block block, long millis) {
        if (!Reaction.WATER_COOLS_LAVA.enabled() || !BlockSource.loaded(block.getLocation())
                || block.getType() != Material.LAVA || !(block.getBlockData() instanceof Levelled level)) return false;
        TempBlock layer = TempBlock.get(block);
        if (layer == null ? !pristine(block) : layer.surface().matter() != Matter.LAVA) return false;
        Material stone = level.getLevel() == 0 ? Material.OBSIDIAN : Material.COBBLESTONE;
        if (!temporary(cast, block, stone, ElementalPart.earth(stone, State.SETTLED), millis)) return false;
        steam(block);
        return true;
    }

    private static void steam(Block block) {
        block.getWorld().spawnParticle(Particle.CLOUD, block.getLocation().add(.5,.8,.5), 6, .2,.2,.2,.035);
        block.getWorld().playSound(block.getLocation(), Sound.BLOCK_LAVA_EXTINGUISH, .25f, 1.4f);
    }

    /** Settled terrain is shared. Only explicitly published held material can change under its caster. */
    public static boolean canChange(org.bukkit.entity.Player actor, TempBlock layer) {
        var part = layer.surface();
        if (part == ElementalPart.NONE) return false;
        if (part.state() != State.HELD) return true;
        var owner = layer.getAbility().orElse(null);
        if (owner == null || !CastChecks.active(owner) || !CastChecks.permitted(owner, layer.getBlock().getLocation())) return false;
        var other = owner.getPlayer();
        return actor == other || actor.getWorld() == other.getWorld() && actor.getWorld().getPVP()
                && !com.projectsevenhavens.board.BendingBoardManager.isTeammate(actor, other)
                && !com.projectsevenhavens.board.BendingBoardManager.isTeammate(other, actor);
    }

    public static boolean freezeHeld(CoreAbility cast, Block block, java.util.function.BooleanSupplier payment) {
        if (!Reaction.COLD_FREEZES_WATER.enabled() || !CastChecks.active(cast)
                || !CastChecks.permitted(cast, block.getLocation())) return false;
        var layer = TempBlock.get(block);
        var ice = Material.ICE.createBlockData();
        return layer != null && layer.surface() == ElementalPart.HELD_WATER && canChange(cast.getPlayer(), layer)
                && !TempBlock.occupied(block, ice) && payment.getAsBoolean() && CastChecks.active(cast)
                && Reaction.COLD_FREEZES_WATER.enabled() && CastChecks.permitted(cast, block.getLocation())
                && canChange(cast.getPlayer(), layer) && !TempBlock.occupied(block, ice)
                && layer.releaseSurface(ElementalPart.HELD_WATER);
    }

    /** Release an explicitly exposed lease through the producer, leaving any lower layers alone. */
    public static boolean releaseIce(TempBlock layer) {
        if (layer == null || !Reaction.HEAT_THAWS_ICE.enabled()) return false;
        ElementalPart surface = layer.surface();
        return surface.matter() == Matter.ICE && layer.releaseSurface(surface);
    }

    public static boolean snow(Material type) {
        return type == Material.SNOW || type == Material.SNOW_BLOCK || type == Material.POWDER_SNOW;
    }

    public static boolean frozen(Material type) {
        return snow(type) || ElementalAbility.isIce(type);
    }

    public static boolean thaw(CoreAbility cast, Block block) {
        if (!Reaction.HEAT_THAWS_ICE.enabled() || !BlockSource.loaded(block.getLocation())
                || !frozen(block.getType()) || !CastChecks.permitted(cast, block.getLocation())) return false;
        TempBlock layer = TempBlock.get(block);
        if (layer != null) {
            boolean coating = snow(block.getType());
            if (!canChange(cast.getPlayer(), layer) || !releaseIce(layer)) return false;
            // FrostBreath may have added a layer over natural snow. Respect any other owner.
            if (!coating || !snow(block.getType()) || !pristine(block)) return true;
        }
        Material type = block.getType();
        if (!pristine(block) || !frozen(type)) return false;
        boolean dry = snow(type) || block.getWorld().getEnvironment() == World.Environment.NETHER;
        return temporary(cast, block, dry ? Material.AIR : Material.WATER,
                dry ? ElementalPart.NONE : ElementalPart.WATER, TempBlock.terrainRecoveryTime());
    }

    private static boolean temporary(CoreAbility cast, Block cell, Material after, ElementalPart part, long millis) {
        if (TRANSIENT.size() >= 2048 || cast.isRemoved() || !CastChecks.active(cast)) return false;
        var before = cell.getBlockData();
        var previous = TempBlock.get(cell);
        if (!CastChecks.permitted(cast, cell.getLocation()) || !before.equals(cell.getBlockData())
                || TempBlock.get(cell) != previous || previous != null && !previous.isExposed()
                || TempBlock.occupied(cell, after.createBlockData())) return false;
        var layer = new TempBlock(cell, after.createBlockData(), cast).setCanSuffocate(false).surface(part, null);
        if (!layer.isExposed() || cast.isRemoved()) {
            if (!layer.isReverted()) layer.revertBlock();
            return false;
        }
        TRANSIENT.add(layer);
        layer.setRevertTask(() -> TRANSIENT.remove(layer));
        layer.setRevertTime(Math.clamp(millis, 50, 300000));
        return true;
    }
}
