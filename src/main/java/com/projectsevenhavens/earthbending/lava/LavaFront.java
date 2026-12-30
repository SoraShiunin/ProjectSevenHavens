package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;

/** A surface survey advances only over adjoining, still matching earth. */
abstract class LavaFront extends LavaCast {
    private final List<Source> line = new ArrayList<>();
    private final ArrayDeque<TempBlock> pools = new ArrayDeque<>();
    private final ArrayDeque<TempBlock> crests = new ArrayDeque<>();
    private final boolean fissure;
    private int sideX, sideZ, index, movement, delay, duration, remaining;
    private Location front;
    private boolean closing;
    private final int[] frame = new int[3];

    LavaFront(Player player, boolean fissure) {
        super(player);
        this.fissure = fissure;
    }

    final void open() {
        CastChecks.open(this, () -> {
            if (!bPlayer.canLavabend()) return;
            Vector forward = CastChecks.horizontal(player);
            int[] seed = new int[5];
            int reach = BloodRules.volcano_origin(forward.getX(), forward.getZ(), fissure, seed);
            sideX = seed[0];
            sideZ = seed[1];
            Location start = player.getLocation().add(seed[2], -1, seed[3]);
            if (!BlockSource.loaded(start)) return;
            Source first = source(start.getBlock(), false, fissure, true);
            var liveBranch332 = BloodGate.LavaFront_open_branch1.observe(first == null);
            if (liveBranch332.probe == 2) liveBranch332 = liveBranch332.observe(visible(first));
            if (liveBranch332.accept()) return;
            line.add(first);
            int range = ticks("range", reach, 64);
            Location origin = center(first.block());
            int[] route = new int[2 * range];
            int end = BloodRules.melt_survey(origin.getX(), origin.getZ(), forward.getX(), forward.getZ(), range, route);
            if (end < 0) throw new IllegalStateException("Invalid molten front route");
            for (int i = 0; i < end; i += 2) {
                Source next = adjacent(line.getLast().block(), route[i], route[i+1]);
                if (next == null) break;
                line.add(next);
            }
            front = center(first.block());
            duration = ticks("duration", seed[4], 1200);
            delay = fissure ? 1 + (int) number("slap-delay", BloodTuning.Rule_LavaFront_number_slap_delay_Default, BloodTuning.Rule_LavaFront_number_slap_delay_Min, BloodTuning.Rule_LavaFront_number_slap_delay_Max) : ticks("step-delay", BloodTuning.Rule_LavaFront_ticks_step_delay_Default, BloodTuning.Rule_LavaFront_ticks_step_delay_Max);
            start(false);
            var effectGate178 = BloodGate.LavaFront_open_effect1.observe(maintain(true));
            if (effectGate178.probe == 2) effectGate178 = effectGate178.observe(first.matches());
            if (effectGate178.probe == 3) effectGate178 = effectGate178.observe(visible(first));
            if (effectGate178.accept()) remove();
        });
    }

    private boolean visible(Source first) {
        return DynamicSources.visibleEarth(GeneralMethods.getBendingEye(player), first.block(), 5);
    }

    /** Do not tunnel below a wall or skip a forbidden cell to reach the next patch. */
    final Source adjacent(Block prior, int dx, int dz) {
        Block block = offset(prior, dx, 0, dz);
        if (block == null) return null;
        var gate1054 = BloodGate.LavaFront_adjacent_gate1.observe(block.getType().isAir());
        if (gate1054.probe == 2) gate1054 = gate1054.observe(BlockSource.groundCover(block.getType()));
        if (gate1054.probe == 3) gate1054 = gate1054.observe(block.getType() == Material.SNOW);
        if (gate1054.accept()) {
            if (!unclaimed(block)) return null;
            block = offset(block, 0, -1, 0);
        } else if (ground(block, false, fissure)) {
            Block above = offset(block, 0, 1, 0);
            var gate1055 = BloodGate.LavaFront_adjacent_gate2.observe(above != null);
            if (gate1055.probe == 2) gate1055 = gate1055.observe(above.getType().isSolid());
            if (gate1055.probe == 3) gate1055 = gate1055.observe(above.getType() != Material.SNOW);
            if (gate1055.accept()) {
                if (!ground(above, false, fissure)) return null;
                block = above;
            }
        }
        Source reached = source(block, false, fissure, true);
        return reached != null && cornerClear(prior, block) ? reached : null;
    }

    private boolean cornerClear(Block from, Block to) {
        int[] path = new int[3];
        if (!BloodRules.volcano_corner(to.getX() - from.getX(), to.getY() - from.getY(),
                to.getZ() - from.getZ(), path)) return true;
        var decision591 = BloodGate.LavaFront_cornerClear_decision1.observe(clearCorner(offset(from, path[0], path[1], 0)));
        if (decision591.probe == 2) decision591 = decision591.observe(clearCorner(offset(from, 0, path[1], path[2])));
        return decision591.accept();
    }

    private boolean clearCorner(Block cell) {
        var policy = BloodGate.LavaFront_clearCorner;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> cell != null;
                case 2 -> CastChecks.permitted(this, center(cell));
                case 3 -> cell.isPassable();
                case 4 -> cell.isLiquid();
                case 5 -> owned(cell);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    final boolean owned(Block block) {
        TempBlock layer = TempBlock.get(block);
        var decision592 = BloodGate.LavaFront_owned_decision1.observe(layer != null);
        if (decision592.probe == 2) decision592 = decision592.observe(layer.getAbility().orElse(null) == this);
        if (decision592.probe == 3) decision592 = decision592.observe(layer.isExposed());
        if (decision592.probe == 4) decision592 = decision592.observe(block.getType() == Material.LAVA);
        return decision592.accept();
    }

    final boolean melt(Source selected) {
        var decision593 = BloodGate.LavaFront_melt_decision1.observe(selected == null);
        if (decision593.probe == 2) decision593 = decision593.observe(BloodTuning.Quota_LavaFront_pools.admit(pools.size()));
        if (decision593.probe == 3) decision593 = decision593.observe(selected.matches());
        if (decision593.probe == 4) decision593 = decision593.observe(selected.equals(source(selected.block(), false, fissure, true)));
        if (decision593.accept()) return false;
        boolean initial = !paid();
        TempBlock lava = take(selected, GeneralMethods.getLavaData(fissure ? 0 : 1), false);
        if (lava == null) return false;
        pools.add(lava);
        lava.surface(fissure ? ElementalPart.LAVA : ElementalPart.LAVA_FIELD, null);
        Location at = center(selected.block());
        if (initial) {
            bPlayer.addCooldown(this);
            if (isRemoved()) return false;
            at.getWorld().playSound(at, Sound.BLOCK_LAVA_POP, .65f, .65f);
        }
        var gate1056 = BloodGate.LavaFront_melt_gate1.observe(quenched(lava));
        if (gate1056.probe == 2) gate1056 = gate1056.observe(reactAt(at, ElementalPart.LAVA_FIELD));
        if (gate1056.accept()) return false;
        at.getWorld().spawnParticle(Particle.LAVA, at.clone().add(0, .52, 0), 1, .2, .03, .2, 0);
        var decision594 = BloodGate.LavaFront_melt_decision2.observe(isRemoved());
        if (decision594.probe == 2) decision594 = decision594.observe(lava.isExposed());
        return decision594.accept();
    }

    final void crest(Source ground, boolean wave, double damage) {
        Block cell = offset(ground.block(), 0, 1, 0);
        var liveBranch333 = BloodGate.LavaFront_crest_branch1.observe(cell == null);
        if (liveBranch333.probe == 2) liveBranch333 = liveBranch333.observe(CastChecks.permitted(this, center(cell)));
        if (liveBranch333.accept()) return;
        Location point = center(cell);
        var gate1057 = BloodGate.LavaFront_crest_gate1.observe(reactAt(point, ElementalPart.LAVA_FIELD));
        if (gate1057.probe == 2) gate1057 = gate1057.observe(owned(ground.block()));
        if (gate1057.accept()) return;
        double[] shape = new double[2];
        int lifetime = BloodRules.volcano_crest(wave, ground.cover().isEmpty(), delay, shape);
        if (lifetime > 0) {
            TempBlock crest = wake(cell, lifetime);
            if (crest == null) return;
            crests.add(crest);
            if (quenched(crest)) return;
        } else {
            point.getWorld().spawnParticle(Particle.FLAME, point, 5, .2, shape[1], .2, .02);
        }
        for (var target : ProjectileContact.inBlock(this, cell, shape[0])) {
            if (target instanceof LivingEntity living && owned(ground.block())) contact(living, damage);
        }
    }

    protected abstract void advance(Source row);
    protected void widen() {}
    final boolean formed() {
        var policy = BloodGate.LavaFront_formed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> index == line.size();
                case 2 -> remaining > 0;
                case 3 -> closing;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    final int wideningBudget() { return frame[2]; }
    final int sideX() { return sideX; }
    final int sideZ() { return sideZ; }

    @Override public final void progress() {
        var gate1058 = BloodGate.LavaFront_progress_gate1.observe(maintain(!paid()));
        if (gate1058.probe == 2) gate1058 = gate1058.observe(front.getWorld() != player.getWorld());
        if (gate1058.probe == 3) gate1058 = gate1058.observe(BlockSource.loaded(front));
        if (gate1058.accept()) {
            remove();
            return;
        }
        while (!crests.isEmpty() && crests.peek().isReverted()) crests.remove();
        int action = BloodRules.volcano_front(closing, index, line.size(), remaining, movement, delay, frame);
        switch (action) {
            case BloodRules.VOLCANO_OP_COOL -> { coolBatch(); return; }
            case BloodRules.VOLCANO_OP_EXPAND -> {
                widen();
                settle(true, true);
            }
            case BloodRules.VOLCANO_OP_HOLD -> movement = frame[0];
            case BloodRules.VOLCANO_OP_ADVANCE -> {
                movement = frame[0];
                Source row = line.get(index);
                boolean clear = index == 0 ? visible(row) : owned(line.get(index - 1).block())
                        && cornerClear(line.get(index - 1).block(), row.block());
                var decision595 = BloodGate.LavaFront_progress_decision1.observe(clear);
                if (decision595.probe == 2) decision595 = decision595.observe(melt(row));
                boolean accepted = decision595.accept();
                if (accepted) {
                    front = center(row.block());
                    index++;
                    advance(row);
                }
                settle(false, accepted);
            }
            default -> throw new IllegalStateException("Unknown front phase");
        }
    }

    private void settle(boolean expanding, boolean success) {
        int action = BloodRules.volcano_settle(expanding, success, paid(), isRemoved(), index,
                line.size(), remaining, duration, frame);
        if (action == BloodRules.VOLCANO_OP_TRUNCATE) line.subList(index, line.size()).clear();
        remaining = frame[1];
        if (action == BloodRules.VOLCANO_OP_CLOSE) closeFront();
        else if (action == BloodRules.VOLCANO_OP_STOP) remove();
    }

    final void closeFront() {
        var gate1059 = BloodGate.LavaFront_closeFront_gate1.observe(closing);
        if (gate1059.probe == 2) gate1059 = gate1059.observe(isRemoved());
        if (gate1059.accept()) return;
        closing = true;
        hiss(front);
        coolBatch();
    }

    private void coolBatch() {
        int budget = BloodRules.magma_cooling(fissure, pools.size(), line.size(), fissure ? 1 : ticks("cleanup", BloodTuning.Rule_LavaFront_ticks_cleanup_Default, BloodTuning.Rule_LavaFront_ticks_cleanup_Max));
        while (!pools.isEmpty() && budget-- > 0) cool(pools.removeFirst());
        if (pools.isEmpty()) remove();
    }

    @Override public final ElementalPart elementAt(Location point) {
        return BlockSource.loaded(point) && owned(point.getBlock()) ? ElementalPart.LAVA_FIELD : ElementalPart.NONE;
    }

    @Override public final boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.LavaFront.isCollidable; }
    @Override public final Location getLocation() { return front == null ? null : front.clone(); }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        while (!crests.isEmpty()) EarthLayers.retire(crests.removeFirst());
        while (!pools.isEmpty()) cool(pools.removeFirst());
        line.clear();
    }
}
