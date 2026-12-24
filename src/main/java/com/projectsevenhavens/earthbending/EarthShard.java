package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.wilds.Wilds;

/** Each tap lifts one real source. Only ready shards with a clear exit join the paid volley. */
public final class EarthShard extends StoneVolley {
    private static final double RADIUS = .35;
    private static final double SPEED = .9;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute("MetalDamage") private double metalDamage;
    private final int limit;
    private int drawn;

    public EarthShard(Player player) {
        super(player);
        cooldown = Wilds.cooldown(this, 700);
        range = Wilds.number(this, "range", 30);
        damage = Wilds.number(this, "damage", .5);
        metalDamage = Wilds.number(this, "metal-damage", 2.5);
        limit = Math.clamp(Wilds.ticks(this, "shards", 9), 1, 9);
        open(() -> draw(true));
    }

    void addSource() {
        input(() -> {
            if (!committed && selected() && drawn < limit && bPlayer.canBend(this)) draw(false);
        });
    }

    void returnShard() {
        input(() -> {
            if (committed || !selected() || getRunningTicks() >= 400) return;
            Location eye = GeneralMethods.getBendingEye(player);
            Vector look = eye.getDirection();
            Piece chosen = null;
            double nearest = 6;
            for (Piece shard : List.copyOf(pieces)) {
                if (shard.velocity != null || !shard.display.isValid() || shard.display.getWorld() != eye.getWorld()) continue;
                // The rising display samples less often than the simulation. Aim at its published, rotated cube.
                Location center = shard.display.getLocation();
                var spin = shard.display.getTransformation().getLeftRotation();
                double inverseYaw = -2 * Math.atan2(spin.y(), spin.w());
                Vector from = eye.toVector().subtract(center.toVector()).rotateAroundY(inverseYaw);
                var hit = BoundingBox.of(new Vector(), RADIUS, RADIUS, RADIUS)
                        .rayTrace(from, look.clone().rotateAroundY(inverseYaw), nearest);
                if (hit == null) continue;
                nearest = hit.getHitPosition().distance(from);
                chosen = shard;
            }
            if (chosen == null || !BlockSource.clearAim(eye, look, nearest, null)
                    || !AirMovementRoute.permitted(this, eye, look.clone().multiply(nearest))
                    || !intact(chosen) || !selected() || committed || !pieces.contains(chosen)) return;
            Location at = chosen.display.getLocation();
            if (!CastChecks.permitted(this, at) || !chosen.display.isValid() || !pieces.contains(chosen)) return;
            var data = chosen.display.getBlock();
            retire(chosen);
            if (CastChecks.permitted(this, at)) {
                at.getWorld().spawnParticle(Particle.BLOCK, at, 7, .12, .12, .12, .02, data);
                sound(at, Sound.BLOCK_STONE_PLACE, .45f, .85f);
            }
            if (pieces.isEmpty()) remove();
        });
    }

    private boolean clearLift(Block block) {
        if (!available(block) || pieces.stream().anyMatch(p -> p.source.getX() == block.getX()
                && p.source.getZ() == block.getZ())) return false;
        var cover = EarthLayers.snowOver(this, block);
        if (cover == null) return false;
        Location center = block.getLocation().add(.5, .5, .5);
        double rise = GeneralMethods.getBendingEye(player).getY() - center.getY();
        if (!AirMovementRoute.permitted(this, center, new Vector(0, rise, 0))) return false;
        int steps = Math.max(1, (int) Math.ceil(Math.abs(rise) / .18));
        for (int i = 1; i <= steps; i++) {
            Vector at = center.toVector().setY(center.getY() + rise * i / steps);
            if (!GeneralMethods.projectileClear(center.getWorld(), at, RADIUS,
                    cell -> cell.equals(block) || cover.before() != null && cell.equals(cover.cell()))) return false;
        }
        return !isRemoved();
    }

    private boolean draw(boolean first) {
        Block block = choose(8, this::clearLift);
        if (block == null) return false;
        var snapshot = new EarthLayers.Source(block);
        var cover = EarthLayers.snowOver(this, block);
        if (cover == null) return false;
        if (first) {
            origin = block.getLocation().add(.5, .5, .5);
            start(false);
            if (!selected() || !block.equals(choose(8, this::clearLift))) return false;
        }
        if (!snapshot.matches(block)) return false;
        Piece shard = piece(block, block.getLocation().add(.5, .5, .5));
        if (shard == null) return false;
        boolean accepted = false;
        try {
            shard.height = GeneralMethods.getBendingEye(player).getY();
            Location high = shard.at.clone();
            high.setY(shard.height);
            if (!selected() || !shard.display.isValid() || !cover.borrow(this, shard.layers)
                    || !snapshot.take(this, block, shard.layers) || !SourceExit.clear(this, shard.at, high, RADIUS)) return false;
            accepted = true;
            drawn++;
            return true;
        } finally {
            if (!accepted) retire(shard);
        }
    }

    private boolean intact(Piece shard) {
        var type = shard.data.getMaterial();
        return (!isMetal(type) || bPlayer.canMetalbend()) && (!isSand(type) || bPlayer.canSandbend())
                && (!isLava(type) || bPlayer.canLavabend()) && shard.display.isValid() && CastChecks.permitted(this, shard.at)
                && shard.layers.stream().allMatch(layer -> layer.isExposed() && CastChecks.permitted(this, layer.getBlock().getLocation()))
                && !shard.layers.isEmpty() && !isRemoved();
    }

    private boolean ready(Piece shard) {
        return Math.abs(shard.at.getY() - shard.height) < .001;
    }

    private boolean raise(Piece shard) {
        if (!intact(shard)) return false;
        double rise = Math.clamp(shard.height - shard.at.getY(), -.25, .25);
        Location next = shard.at.clone().add(0, rise, 0);
        boolean sample = displayMotion.due();
        var spin = sample ? new Quaternionf().rotateY((shard.age + 1) * .025f) : null;
        boolean draw = sample && shard.travel.pose(0, shard.display, next, .7f, .7f, .7f, spin);
        if (!SourceExit.clear(this, shard.at, next, RADIUS) || !MovingBlock.move(this, shard.display, next, draw)) return false;
        shard.at = next;
        shard.age++;
        if (draw) MovingBlock.pose(shard.display, .7f, .7f, .7f, spin);
        return true;
    }

    void release() {
        input(() -> {
            if (committed) return;
            if (!selected() || getRunningTicks() >= 400) { remove(); return; }
            if (pieces.stream().noneMatch(this::ready)) return;
            Location eye = GeneralMethods.getBendingEye(player);
            Vector direction = eye.getDirection().normalize();
            double reach = Math.clamp(range, 1, 64);
            for (Piece shard : List.copyOf(pieces)) {
                if (!ready(shard) || !intact(shard) || eye.getWorld() != shard.at.getWorld()
                        || eye.distanceSquared(shard.at) > reach * reach || !unobstructed(eye, shard.at)
                        || !SourceExit.clear(this, shard.at,
                        shard.at.clone().add(direction.clone().multiply(SPEED * PACE)), RADIUS)) retire(shard);
            }
            if (pieces.isEmpty() || !pay()) { remove(); return; }
            for (Piece shard : List.copyOf(pieces)) {
                if (isRemoved()) return;
                DynamicSources.remember(this, shard.source, shard.data.getMaterial());
                EarthLayers.recoverSources(shard.layers);
                shard.velocity = direction.clone().multiply(SPEED);
                shard.travel.forget(0);
                DisplayMotion.smooth(shard.display);
                MovingBlock.pose(shard.display, .7f, .7f, .7f, new Quaternionf());
                sound(shard.at, isMetal(shard.data.getMaterial()) ? Sound.BLOCK_ANVIL_HIT : Sound.BLOCK_STONE_BREAK, .5f, 1.1f);
            }
            if (!isRemoved()) bPlayer.addCooldown(this);
        });
    }

    private boolean fly(Piece shard) {
        double remaining = Math.clamp(range, 1, 64) - shard.distance;
        double stride = Math.min(remaining, SPEED * PACE);
        if (stride <= 0) return false;
        shard.velocity.setY(shard.velocity.getY() - .035 * PACE);
        Vector motion = shard.velocity.clone().normalize().multiply(stride);
        double hit = isMetal(shard.data.getMaterial()) ? metalDamage : damage;
        shard.distance += stride;
        return advance(shard, motion, Math.clamp(hit, 0, 100), false) && stride < remaining;
    }

    @Override public void progress() {
        if (committed ? !CastChecks.maintain(this, false) : !selected() || getRunningTicks() >= 400) {
            remove();
            return;
        }
        for (Piece shard : List.copyOf(pieces)) {
            if (isRemoved()) return;
            if (!(committed ? fly(shard) : raise(shard))) {
                if (committed) debris(shard, 12);
                retire(shard);
            }
        }
        if (pieces.isEmpty()) remove();
    }

    @Override public String getName() { return "EarthShard"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public double getCollisionRadius() { return RADIUS; }
}
