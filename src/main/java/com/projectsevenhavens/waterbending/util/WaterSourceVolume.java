package com.projectsevenhavens.waterbending.util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;

/** Plans one physical draw and commits every required finite cell together. */
public final class WaterSourceVolume {
    private static final Set<String> RECOVERED_CONSUMERS = Set.of("HealingWaters", "Surge", "Torrent",
            "OctopusForm", "WaterArms", "IceBullet", "IceSpike", "IceSpikeBlast", "WaterManipulation",
            "IceBlast");
    private record Recovered(Player owner, UUID world, long until) {}
    private static final Map<UUID, Recovered> RECOVERED = new HashMap<>();

    private WaterSourceVolume() {}

    public static boolean canDraw(WaterAbility ability, Block source, int units) {
        return canDraw(ability, source, units, true);
    }

    public static boolean canDraw(WaterAbility ability, Block source, int units, boolean preserveMatching) {
        if (units < 1 || units > 128 || !usable(ability, source)) return false;
        return !isFinite(ability, source, preserveMatching) || plan(ability, source, units).size() == units;
    }

    public static boolean isFinite(WaterAbility ability, Block source) {
        return isFinite(ability, source, true);
    }

    public static boolean isFinite(WaterAbility ability, Block source, boolean preserveMatching) {
        if (source == null || TempBlock.isTempBlock(source)) return false;
        Material type = source.getType();
        if (type == Material.BUBBLE_COLUMN || type == Material.WATER
                && source.getBlockData() instanceof Levelled water && water.getLevel() == 0) return false;
        return !preserveMatching || !(ability.getElement() == Element.ICE && ice(source)
                || ability.getElement() == Element.PLANT && plant(source));
    }

    public static boolean draw(WaterAbility ability, Block source, int units, BooleanSupplier commit) {
        return draw(ability, source, units, true, commit);
    }

    public static boolean draw(WaterAbility ability, Block source, int units, boolean preserveMatching,
            BooleanSupplier commit) {
        if (!Bukkit.isPrimaryThread() || units < 1 || units > 128 || !usable(ability, source)) return false;
        if (!isFinite(ability, source, preserveMatching)) return commit.getAsBoolean();
        List<Block> cells = plan(ability, source, units);
        if (cells.size() != units) {
            source.getWorld().spawnParticle(Particle.FALLING_WATER, source.getLocation().add(.5, .8, .5),
                    6, .28, .04, .28, 0);
            return false;
        }
        // Block snapshots guard against reentrant source changes during protections and activation callbacks.
        List<BlockState> snapshots = cells.stream().map(Block::getState).toList();
        return PlantRegrowth.drainAll(ability, cells, false,
                () -> snapshots.stream().allMatch(old -> old.getBlockData().equals(old.getBlock().getBlockData()))
                        && commit.getAsBoolean());
    }

    private static boolean usable(WaterAbility ability, Block source) {
        Player player = ability.getPlayer();
        if (player == null || source == null || source.getWorld() != player.getWorld()
                || !source.getWorld().isChunkLoaded(source.getX() >> 4, source.getZ() >> 4)
                || source.getState() instanceof TileState
                || RegionProtection.isRegionProtected(ability, source.getLocation())) return false;
        if (TempBlock.isTempBlock(source)) return WaterAbility.isBendableWaterTempBlock(source);
        if (source.getType() == Material.BUBBLE_COLUMN || WaterAbility.isWaterbendable(player, ability.getName(), source))
            return true;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        return profile != null && profile.canPlantbend() && source.getBlockData() instanceof Waterlogged data
                && data.isWaterlogged();
    }

    private static List<Block> plan(WaterAbility ability, Block selected, int units) {
        Block source = PlantRegrowth.rootOf(selected);
        var cells = new ArrayList<Block>(units);
        var seen = new HashSet<Block>();
        if (!PlantRegrowth.canDrain(ability, source)) return cells;
        var world = source.getWorld();
        for (int distance = 0; distance <= 8 && cells.size() < units; distance++) {
            for (int x = -3; x <= 3 && cells.size() < units; x++) {
                for (int y = -2; y <= 2 && cells.size() < units; y++) {
                    int height = source.getY() + y;
                    if (height < world.getMinHeight() || height >= world.getMaxHeight()) continue;
                    for (int z = -3; z <= 3 && cells.size() < units; z++) {
                        if (Math.abs(x) + Math.abs(y) + Math.abs(z) != distance
                                || !world.isChunkLoaded((source.getX() + x) >> 4, (source.getZ() + z) >> 4)) continue;
                        Block cell = PlantRegrowth.rootOf(source.getRelative(x, y, z));
                        if (!seen.add(cell) || !sameKind(source, cell) || !isFinite(ability, cell, false)
                                || !usable(ability, cell) || !PlantRegrowth.canDrain(ability, cell)) continue;
                        cells.add(cell);
                    }
                }
            }
        }
        return cells;
    }

    private static boolean sameKind(Block source, Block cell) {
        if (plant(source)) return plant(cell);
        if (ice(source)) return ice(cell);
        return source.getType() == cell.getType();
    }

    private static boolean plant(Block block) {
        return WaterAbility.isPlant(block.getType());
    }

    private static boolean ice(Block block) {
        return WaterAbility.isIce(block.getType()) || WaterAbility.isSnow(block.getType());
    }

    public static boolean hasRecovered(WaterAbility ability) {
        if (!RECOVERED_CONSUMERS.contains(ability.getName())) return false;
        Player player = ability.getPlayer();
        return allowed(ability, player) && hasRecovered(player);
    }

    public static boolean useRecovered(WaterAbility ability, BooleanSupplier commit) {
        if (!Bukkit.isPrimaryThread() || !hasRecovered(ability)) return false;
        Player player = ability.getPlayer();
        Recovered volume = RECOVERED.remove(player.getUniqueId());
        return commit.getAsBoolean() && allowed(ability, player) && valid(player, volume);
    }

    /** The caller surrenders a surviving previously bottled draw exactly once. */
    public static boolean recover(WaterAbility ability, BooleanSupplier surviving) {
        Player player = ability.getPlayer();
        if (!Bukkit.isPrimaryThread() || !allowed(ability, player)) return false;
        if (!offerRecovered(player, surviving)) return false;
        player.sendMessage("Water recovered for your next water ability (10 seconds).");
        return true;
    }

    static boolean offerRecovered(Player player, BooleanSupplier surviving) {
        if (!Bukkit.isPrimaryThread() || player.isDead() || !player.isOnline()) return false;
        RECOVERED.entrySet().removeIf(entry -> !valid(entry.getValue().owner(), entry.getValue()));
        if (RECOVERED.size() >= 512 || RECOVERED.containsKey(player.getUniqueId()) || !surviving.getAsBoolean()) return false;
        RECOVERED.put(player.getUniqueId(), new Recovered(player, player.getWorld().getUID(),
                CoreAbility.getCurrentTick() + 200));
        return true;
    }

    static boolean hasRecovered(Player player) {
        Recovered volume = RECOVERED.get(player.getUniqueId());
        if (valid(player, volume)) return true;
        if (volume != null) RECOVERED.remove(player.getUniqueId(), volume);
        return false;
    }

    public static void discardRecovered(Player player) {
        RECOVERED.remove(player.getUniqueId());
    }

    public static void clearRecovered() {
        RECOVERED.clear();
    }
    private static boolean allowed(WaterAbility ability, Player player) {
        return player != null && player.isOnline() && !player.isDead()
                && !RegionProtection.isRegionProtected(ability, player.getLocation());
    }

    private static boolean valid(Player player, Recovered volume) {
        return volume != null && volume.owner() == player && player.isOnline() && !player.isDead()
                && volume.world().equals(player.getWorld().getUID()) && volume.until() > CoreAbility.getCurrentTick();
    }
}