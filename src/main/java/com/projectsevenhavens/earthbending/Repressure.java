package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.interaction.PermanentTerrain.Cell;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Break down one exposed rock or a horizontal patch, one natural erosion stage per input. */
public final class Repressure extends EarthAbility {
    private static final Set<String> ROCK = Set.of(
            "STONE", "COBBLESTONE", "MOSSY_COBBLESTONE", "GRANITE", "POLISHED_GRANITE", "DIORITE",
            "POLISHED_DIORITE", "ANDESITE", "POLISHED_ANDESITE", "DEEPSLATE", "COBBLED_DEEPSLATE",
            "POLISHED_DEEPSLATE", "DEEPSLATE_BRICKS", "CRACKED_DEEPSLATE_BRICKS", "DEEPSLATE_TILES",
            "CRACKED_DEEPSLATE_TILES", "CHISELED_DEEPSLATE", "STONE_BRICKS", "MOSSY_STONE_BRICKS",
            "CRACKED_STONE_BRICKS", "CHISELED_STONE_BRICKS", "SMOOTH_STONE", "TUFF", "POLISHED_TUFF",
            "TUFF_BRICKS", "CHISELED_TUFF", "CHISELED_TUFF_BRICKS", "BLACKSTONE", "POLISHED_BLACKSTONE",
            "POLISHED_BLACKSTONE_BRICKS", "CRACKED_POLISHED_BLACKSTONE_BRICKS", "CHISELED_POLISHED_BLACKSTONE",
            "BASALT", "SMOOTH_BASALT", "POLISHED_BASALT", "GRASS_BLOCK", "DIRT", "COARSE_DIRT", "PODZOL",
            "ROOTED_DIRT", "MYCELIUM", "DIRT_PATH", "MUD", "PACKED_MUD");

    private final boolean area;
    private final String timer;
    private Block origin;
    private int slot;
    private EffectTravel.ToBlock approach;
    private final List<Cell> plan = new ArrayList<>(9);
    private double range;

    public Repressure(Player player, boolean area) {
        super(player);
        this.area = area;
        timer = area ? "Repressure Area" : "Repressure Click";
        CastChecks.open(this, this::erode);
    }

    private static Material next(Material type) {
        if (type == Material.GRAVEL) return Material.SAND;
        String name = type.name();
        if (ROCK.contains(name)) return Material.GRAVEL;
        if (name.endsWith("_SLAB") || name.endsWith("_WALL") || name.endsWith("_STAIRS")) {
            String base = name.substring(0, name.lastIndexOf('_'));
            if (ROCK.contains(base) || ROCK.contains(base + "S")) return Material.GRAVEL;
        }
        return null;
    }

    private Cell capture(Block block) {
        if (!TempBlock.loaded(block)) return null;
        var before = block.getBlockData();
        Material result = next(before.getMaterial());
        if (result == null || before instanceof Waterlogged wet && wet.isWaterlogged()
                || !PermanentTerrain.available(this, block) || !before.equals(block.getBlockData())) return null;
        return new Cell(block, before, result.createBlockData());
    }

    private boolean ready(boolean first) {
        return CastChecks.active(this) && player.getWorld() == origin.getWorld()
                && player.getInventory().getHeldItemSlot() == slot && !bPlayer.isOnCooldown(timer)
                && bPlayer.canBend(this) && (!first || origin.equals(BlockSource.aimed(player, range)))
                && ShapePlan.within(this, origin, range + 1);
    }

    private void erode() {
        if (bPlayer.isOnCooldown(timer)) return;
        range = Math.clamp(Wilds.number(this, "range", 4), 1, 32);
        slot = player.getInventory().getHeldItemSlot();
        origin = BlockSource.aimed(player, range);
        Cell center = capture(origin);
        if (center == null) return;
        plan.add(center);
        if (area) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) continue;
                Cell neighbor = capture(origin.getRelative(x, 0, z));
                if (neighbor != null) plan.add(neighbor);
            }
        }
        start(false);
        if (!CastChecks.active(this)) return;
        approach = new EffectTravel.ToBlock(this, origin, 1);
        if (!area) BlockSource.reserveMiningClick(player, origin);
    }

    @Override public void progress() {
        Cell center = plan.getFirst();
        if (!ready(true) || !TempBlock.loaded(origin) || !center.before().equals(origin.getBlockData())
                || !approach.advance(this)) { remove(); return; }
        origin.getWorld().spawnParticle(Particle.BLOCK, approach.head(), 3, .04, .04, .04, 0, center.before());
        if (!approach.arrived()) return;
        var changed = new ArrayList<Cell>();
        try {
            // The aimed cell has to succeed before the surrounding patch is eligible.
            for (Cell edit : plan) {
                boolean first = edit == center;
                boolean placed = PermanentTerrain.erode(this, edit,
                        () -> ready(first), () -> !first || Stamina.spend(this, false));
                if (first && !placed) return;
                if (placed) changed.add(edit);
                if (isRemoved()) break;
            }
        } finally {
            try {
                if (!changed.isEmpty()) {
                    ChatUtil.castStarted(this);
                    bPlayer.addCooldown(timer, Wilds.ticks(this, area ? "area-cooldown" : "click-cooldown", 20) * 50L, true);
                    if (getCooldown() > 0) bPlayer.addCooldown(this);
                    effects(changed);
                }
            } finally {
                remove();
            }
        }
    }

    private void effects(List<Cell> changed) {
        for (Cell edit : changed) {
            if (TempBlock.loaded(edit.block())) edit.block().getWorld().spawnParticle(Particle.BLOCK,
                    edit.block().getLocation().add(.5, .8, .5), 16, .3, .15, .3, 0, edit.before());
        }
        if (!TempBlock.loaded(origin)) return;
        Location center = origin.getLocation().add(.5, .5, .5);
        double radius = area ? 1.1 : .25;
        origin.getWorld().spawnParticle(Particle.CLOUD, center, 12, radius, .15, radius, .02);
        origin.getWorld().playSound(center, Sound.BLOCK_GRAVEL_BREAK, .7f, .8f);
    }

    @Override public String getName() { return "Repressure"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 0); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public Location getLocation() { return origin == null ? null : origin.getLocation().add(.5, .5, .5); }
    @Override public boolean consumesSustainedStamina() { return false; }
}
