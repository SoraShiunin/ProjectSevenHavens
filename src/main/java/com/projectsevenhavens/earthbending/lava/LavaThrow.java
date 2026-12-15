package com.projectsevenhavens.earthbending.lava;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** One paid salvo. A new punch always borrows its own exposed lava source, never the wake. */
public final class LavaThrow extends LavaCast {
    private static final class Stream {
        final Vector direction;
        final Location point;
        double distance;

        Stream(Location start, Vector direction) {
            this.point = start;
            this.direction = direction;
        }
    }

    private final List<Stream> streams = new ArrayList<>();
    private final Map<Block, TempBlock> wakes = new HashMap<>();
    private Block pool;
    private double selectRange, range;
    private int fired, limit;
    private boolean drawing;

    public LavaThrow(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!bPlayer.canLavabend()) return;
            selectRange = number("select-range", 3, 1, 16) + 3;
            range = number("range", 12, 1, 96);
            limit = ticks("shots", 5, 16);
            Source first = choose();
            if (first == null) return;
            pool = first.block();
            start(false);
            if (!maintain(true) || !launch(first)) remove();
        });
    }

    private Source candidate(Block block) {
        if (block == null || !BlockSource.loaded(block.getLocation()) || !isLavabendable(block)
                || pool != null && (pool.getWorld() != block.getWorld() || center(pool).distanceSquared(center(block)) > 9)
                || !DynamicSources.visible(GeneralMethods.getBendingEye(player), block, selectRange + .875)) return null;
        Source found = source(block, true, false, true);
        if (found == null || !found.cover().isEmpty()) return null;
        Block top = offset(block, 0, 2, 0);
        return unclaimed(top) && top.getType().isAir() ? found : null;
    }

    private Source choose() {
        Block target = BlockSource.aimed(player, selectRange);
        if (target != null && !wakes.containsKey(target)) return candidate(target);
        return candidate(DynamicSources.next(this, selectRange, 32, cell -> candidate(cell) != null));
    }

    void punch() {
        if (drawing || !paid() || fired >= limit || !maintain(true)) return;
        drawing = true;
        try {
            Source next = choose();
            if (next != null) launch(next);
        } finally {
            drawing = false;
        }
    }

    private boolean launch(Source selected) {
        Block block = selected.block();
        if (!selected.equals(candidate(block))) return false;
        Location start = center(block).add(0, 2, 0);
        Location eye = GeneralMethods.getBendingEye(player);
        // Aiming down to designate the pool launches across its surface. On subsequent
        // open-air punches the line from this source converges on the actual crosshair.
        Vector direction = block.equals(BlockSource.aimed(player, selectRange)) ? CastChecks.horizontal(player)
                : eye.clone().add(eye.getDirection().multiply(range + eye.distance(start)))
                        .toVector().subtract(start.toVector());
        if (direction.lengthSquared() < .000001 || !SourceExit.canThrow(this, block, null, 2, direction.normalize(), .44)) return false;
        Block above = offset(block, 0, 1, 0);
        TempBlock lift = wake(above, 4);
        if (lift == null) return false;
        TempBlock head = wake(start.getBlock(), 4);
        if (head == null || !lift.isExposed() || !selected.matches()
                || take(selected, Material.AIR.createBlockData(), true) == null) {
            EarthLayers.retire(lift);
            if (head != null) EarthLayers.retire(head);
            return false;
        }
        wakes.put(above, lift);
        wakes.put(start.getBlock(), head);
        streams.add(new Stream(start, direction));
        fired++;
        start.getWorld().playSound(start, Sound.BLOCK_LAVA_POP, .65f, .8f);
        return true;
    }

    @Override public void progress() {
        if (!maintain(false) || pool.getWorld() != player.getWorld()) { remove(); return; }
        wakes.values().removeIf(TempBlock::isReverted);
        for (Stream stream : List.copyOf(streams)) {
            if (isRemoved()) return;
            if (streams.contains(stream) && !advance(stream)) streams.remove(stream);
        }
        if (streams.isEmpty()) remove();
    }

    private boolean advance(Stream stream) {
        if (!BlockSource.loaded(stream.point)) return false;
        Block previous = stream.point.getBlock();
        TempBlock old = wakes.get(previous);
        if (old == null || !old.isExposed() || quenched(old)) return false;
        for (int step = 0; step < 3; step++) {
            double length = Math.min(.25, range - stream.distance);
            if (length <= 0) return false;
            Vector motion = stream.direction.clone().multiply(length);
            Location next = stream.point.clone().add(motion);
            if (!CastChecks.permitted(this, next) || GeneralMethods.crossesClosedCorner(stream.point, next)) return false;
            Block block = next.getBlock();
            if (reactAt(next, SHOT, motion) || !streams.contains(stream)) return false;
            boolean entered = !block.equals(previous);
            if (entered) {
                if (isWater(block.getBlockData())) { hiss(next); return false; }
                TempBlock lava = wakes.get(block);
                if (lava == null) {
                    lava = wake(block, 4);
                    if (lava == null) return false;
                    wakes.put(block, lava);
                }
                if (!lava.isExposed() || quenched(lava)) return false;
                lava.setRevertTime(200);
                previous = block;
            }
            stream.point.add(motion);
            stream.distance += length;
            if (step == 0 || entered) {
                block.getWorld().spawnParticle(Particle.LAVA, center(block), 1, .2, .15, .2, 0);
                if (hit(block) || isRemoved() || !streams.contains(stream)) return false;
            }
        }
        return stream.distance < range;
    }

    private boolean hit(Block cell) {
        for (var entity : ProjectileContact.inBlock(this, cell, .5)) {
            if (!(entity instanceof LivingEntity living) || !Wilds.hostile(this, living)) continue;
            if (isRemoved()) return true;
            if (DamageHandler.damageEntityConfirmed(living, number("damage", 3.5, 0, 100), this)) {
                if (!isRemoved() && Wilds.hostile(this, living))
                    FireDamageTimer.ignite(this, living, Math.min(1200, Wilds.ticks(this, "fire-ticks", 30)));
                return true;
            }
        }
        return false;
    }

    @Override public void handleCollision(Collision collision) {
        if (!collision.isRemovingFirst() || collision.getLocationFirst() == null) return;
        for (Stream stream : List.copyOf(streams)) {
            if (BlockSource.loaded(stream.point) && center(stream.point.getBlock()).equals(collision.getLocationFirst())) {
                streams.remove(stream);
                if (streams.isEmpty()) remove();
                return;
            }
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        streams.clear();
        // These are independently scheduled four-tick layers. Explicit cancellation
        // also clears any still-visible wake immediately.
        for (TempBlock layer : wakes.values()) EarthLayers.retire(layer);
        wakes.clear();
        if (paid()) bPlayer.addCooldown(this);
    }

    private boolean visible(Stream stream) {
        if (!BlockSource.loaded(stream.point)) return false;
        TempBlock head = wakes.get(stream.point.getBlock());
        return head != null && head.isExposed();
    }

    @Override public boolean isCollidable() { return streams != null && !isRemoved() && streams.stream().anyMatch(this::visible); }
    @Override public double getCollisionRadius() { return .5; }
    @Override public List<Location> getLocations() {
        return streams == null ? List.of() : streams.stream().filter(this::visible).map(s -> center(s.point.getBlock())).toList();
    }
    @Override public Location getLocation() { return getLocations().stream().findFirst().orElse(null); }
    @Override public Block getSourceBlock() { return pool; }
    @Override public ElementalPart elementAt(Location at) { return isCollidable() ? SHOT : ElementalPart.NONE; }
    @Override public String getName() { return "LavaThrow"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 800); }
    @Override public boolean isSneakAbility() { return false; }
}
