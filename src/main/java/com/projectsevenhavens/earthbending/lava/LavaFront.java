package com.projectsevenhavens.earthbending.lava;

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

    LavaFront(Player player, boolean fissure) {
        super(player);
        this.fissure = fissure;
    }

    final void open() {
        CastChecks.open(this, () -> {
            if (!bPlayer.canLavabend()) return;
            Vector forward = CastChecks.horizontal(player);
            sideX = -(int) Math.round(forward.getZ());
            sideZ = (int) Math.round(forward.getX());
            Location start = player.getLocation().add(2 * sideZ, -1, -2 * sideX);
            if (!BlockSource.loaded(start)) return;
            Source first = source(start.getBlock(), false, fissure, true);
            if (first == null || !visible(first)) return;
            line.add(first);
            int range = ticks("range", fissure ? 12 : 10, 64);
            Location origin = center(first.block());
            for (int step = 1; step < range; step++) {
                Location at = origin.clone().add(forward.clone().multiply(step));
                Block previous = line.getLast().block();
                int dx = at.getBlockX() - previous.getX(), dz = at.getBlockZ() - previous.getZ();
                if (dx == 0 && dz == 0) continue;
                Source next = adjacent(previous, dx, dz);
                if (next == null) break;
                line.add(next);
            }
            front = center(first.block());
            duration = ticks("duration", fissure ? 140 : 80, 1200);
            delay = fissure ? 1 + (int) number("slap-delay", 1, 0, 20) : ticks("step-delay", 1, 20);
            start(false);
            if (!maintain(true) || !first.matches() || !visible(first)) remove();
        });
    }

    private boolean visible(Source first) {
        return DynamicSources.visibleEarth(GeneralMethods.getBendingEye(player), first.block(), 5);
    }

    /** Do not tunnel below a wall or skip a forbidden cell to reach the next patch. */
    final Source adjacent(Block prior, int dx, int dz) {
        Block block = offset(prior, dx, 0, dz);
        if (block == null) return null;
        if (block.getType().isAir() || BlockSource.groundCover(block.getType()) || block.getType() == Material.SNOW) {
            if (!unclaimed(block)) return null;
            block = offset(block, 0, -1, 0);
        } else if (ground(block, false, fissure)) {
            Block above = offset(block, 0, 1, 0);
            if (above != null && above.getType().isSolid() && above.getType() != Material.SNOW) {
                if (!ground(above, false, fissure)) return null;
                block = above;
            }
        }
        Source reached = source(block, false, fissure, true);
        return reached != null && cornerClear(prior, block) ? reached : null;
    }

    private boolean cornerClear(Block from, Block to) {
        int dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        if (dx == 0 || dz == 0) return true;
        int height = Math.max(0, to.getY() - from.getY()) + 1;
        return clearCorner(offset(from, dx, height, 0)) && clearCorner(offset(from, 0, height, dz));
    }

    private boolean clearCorner(Block cell) {
        return cell != null && CastChecks.permitted(this, center(cell))
                && (cell.isPassable() && !cell.isLiquid() || owned(cell));
    }

    final boolean owned(Block block) {
        TempBlock layer = TempBlock.get(block);
        return layer != null && layer.getAbility().orElse(null) == this && layer.isExposed()
                && block.getType() == Material.LAVA;
    }

    final boolean melt(Source selected) {
        if (selected == null || pools.size() >= 1024 || !selected.matches()
                || !selected.equals(source(selected.block(), false, fissure, true))) return false;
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
        if (quenched(lava) || reactAt(at, ElementalPart.LAVA_FIELD)) return false;
        at.getWorld().spawnParticle(Particle.LAVA, at.clone().add(0, .52, 0), 1, .2, .03, .2, 0);
        return !isRemoved() && lava.isExposed();
    }

    final void crest(Source ground, boolean wave, double damage) {
        Block cell = offset(ground.block(), 0, 1, 0);
        if (cell == null || !CastChecks.permitted(this, center(cell))) return;
        Location point = center(cell);
        if (reactAt(point, ElementalPart.LAVA_FIELD) || !owned(ground.block())) return;
        if (wave && ground.cover().isEmpty()) {
            TempBlock crest = wake(cell, delay * 3);
            if (crest == null) return;
            crests.add(crest);
            if (quenched(crest)) return;
        } else {
            point.getWorld().spawnParticle(Particle.FLAME, point, 5, .2, .26, .2, .02);
        }
        for (var target : ProjectileContact.inBlock(this, cell, .5)) {
            if (target instanceof LivingEntity living && owned(ground.block())) contact(living, damage);
        }
    }

    protected abstract void advance(Source row);
    protected void widen() {}
    final boolean formed() { return index == line.size() && remaining > 0 && !closing; }
    final int sideX() { return sideX; }
    final int sideZ() { return sideZ; }

    @Override public final void progress() {
        if (!maintain(!paid()) || front.getWorld() != player.getWorld() || !BlockSource.loaded(front)) {
            remove();
            return;
        }
        while (!crests.isEmpty() && crests.peek().isReverted()) crests.remove();
        if (closing) {
            coolBatch();
            return;
        }
        if (formed()) {
            widen();
            if (--remaining <= 0) closeFront();
            return;
        }
        // Three original movement frames in four ticks. Pool and cooling lifetimes are independent.
        movement += 3;
        if (movement < delay * 4) return;
        movement -= delay * 4;
        Source row = line.get(index);
        if (index == 0 && !visible(row) || index > 0 && (!owned(line.get(index - 1).block())
                || !cornerClear(line.get(index - 1).block(), row.block()))
                || !melt(row)) {
            if (!paid()) remove();
            else if (!isRemoved()) {
                line.subList(index, line.size()).clear();
                remaining = duration;
            }
            return;
        }
        front = center(row.block());
        index++;
        advance(row);
        if (index == line.size()) remaining = duration;
    }

    final void closeFront() {
        if (closing || isRemoved()) return;
        closing = true;
        hiss(front);
        coolBatch();
    }

    private void coolBatch() {
        int budget = fissure ? pools.size() : Math.max(2, (int) Math.ceil(3d * line.size() / ticks("cleanup", 20, 200)));
        while (!pools.isEmpty() && budget-- > 0) cool(pools.removeFirst());
        if (pools.isEmpty()) remove();
    }

    @Override public final ElementalPart elementAt(Location point) {
        return BlockSource.loaded(point) && owned(point.getBlock()) ? ElementalPart.LAVA_FIELD : ElementalPart.NONE;
    }

    @Override public final boolean isCollidable() { return false; }
    @Override public final Location getLocation() { return front == null ? null : front.clone(); }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        while (!crests.isEmpty()) EarthLayers.retire(crests.removeFirst());
        while (!pools.isEmpty()) cool(pools.removeFirst());
        line.clear();
    }
}
