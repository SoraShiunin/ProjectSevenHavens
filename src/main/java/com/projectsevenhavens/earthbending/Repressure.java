package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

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
    private static final ConcurrentHashMap<Material, Integer> EROSION = new ConcurrentHashMap<>();

    private final boolean area;
    private final String timer;
    private Block origin;
    private int slot;
    private EffectTravel.ToBlock approach;
    private final List<Cell> plan = new ArrayList<>(9);
    private double range;
    private final double[] limits = new double[3];

    public Repressure(Player player, boolean area) {
        super(player);
        this.area = area;
        timer = area ? "Repressure Area" : "Repressure Click";
        CastChecks.open(this, this::erode);
    }

    private static Material next(Material type) {
        return switch (EROSION.computeIfAbsent(type, m -> BloodRules.cliffs_erosion(m.name().chars().toArray()))) {
            case 1 -> Material.GRAVEL;
            case 2 -> Material.SAND;
            default -> null;
        };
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
        var policy = BloodGate.Repressure_ready;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.active(this);
                case 2 -> player.getWorld() == origin.getWorld();
                case 3 -> player.getInventory().getHeldItemSlot() == slot;
                case 4 -> bPlayer.isOnCooldown(timer);
                case 5 -> bPlayer.canBend(this);
                case 6 -> first;
                case 7 -> origin.equals(BlockSource.aimed(player, range));
                case 8 -> ShapePlan.within(this, origin, limits[1]);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void erode() {
        if (bPlayer.isOnCooldown(timer)) return;
        int[] offsets = new int[8 * 3];
        int used = BloodRules.flyrock_erosion(area, Wilds.number(this, "range", BloodTuning.Wilds_Repressure_Range), offsets, limits);
        range = limits[0];
        slot = player.getInventory().getHeldItemSlot();
        origin = BlockSource.aimed(player, range);
        Cell center = capture(origin);
        if (center == null) return;
        plan.add(center);
        for (int i = 0; i < used; i += 3) {
            Cell neighbor = capture(origin.getRelative(offsets[i], offsets[i + 1], offsets[i + 2]));
            if (neighbor != null) plan.add(neighbor);
        }
        start(false);
        if (!CastChecks.active(this)) return;
        approach = new EffectTravel.ToBlock(this, origin, 1);
        if (!area) BlockSource.reserveMiningClick(player, origin);
    }

    @Override public void progress() {
        Cell center = plan.getFirst();
        var gate854 = BloodGate.Repressure_progress_gate1.observe(ready(true));
        if (gate854.probe == 2) gate854 = gate854.observe(TempBlock.loaded(origin));
        if (gate854.probe == 3) gate854 = gate854.observe(center.before().equals(origin.getBlockData()));
        if (gate854.probe == 4) gate854 = gate854.observe(approach.advance(this));
        if (gate854.accept()) { remove(); return; }
        origin.getWorld().spawnParticle(Particle.BLOCK, approach.head(), 3, .04, .04, .04, 0, center.before());
        if (!approach.arrived()) return;
        var changed = new ArrayList<Cell>();
        try {
            // The aimed cell has to succeed before the surrounding patch is eligible.
            for (Cell edit : plan) {
                boolean first = edit == center;
                boolean placed = PermanentTerrain.erode(this, edit,
                        () -> ready(first), () -> !first || Stamina.spend(this, false));
                int result = BloodRules.flyrock_erode(first, placed, isRemoved());
                if (result < 0) return;
                if ((result & 1) != 0) changed.add(edit);
                if ((result & 2) != 0) break;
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
        double radius = limits[2];
        origin.getWorld().spawnParticle(Particle.CLOUD, center, 12, radius, .15, radius, .02);
        origin.getWorld().playSound(center, Sound.BLOCK_GRAVEL_BREAK, .7f, .8f);
    }

    @Override public String getName() { return "Repressure"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.Repressure.getCooldown); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Repressure.isCollidable; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Repressure.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Repressure.isSneakAbility; }
    @Override public Location getLocation() { return origin == null ? null : origin.getLocation().add(.5, .5, .5); }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Repressure.consumesSustainedStamina; }
}
