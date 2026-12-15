package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A steerable chain of excavations. Each eruption produces a local shock and falling debris. */
public final class EarthLine extends StoneVolley {
    private record Step(Block block, Location cursor, int stride) {}
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute("PrepareCooldown") private int prepareCooldown;
    @Attribute(Attribute.DURATION) private int duration;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.KNOCKBACK) private double push;
    @Attribute(Attribute.KNOCKUP) private double lift;
    private final Set<UUID> hit = new HashSet<>();
    private final Set<Block> visited = new HashSet<>();
    private final double selectRange, keepRange;
    private final int interval, trailTicks;
    private Block source;
    private EarthLayers.Source snapshot;
    private EarthLayers.SnowCover cover;
    private Vector direction;
    private Location cursor;
    private long launched;
    private double next;
    private int distance;
    private boolean finished;

    public EarthLine(Player player) {
        super(player);
        cooldown = Wilds.cooldown(this, 800);
        prepareCooldown = Wilds.ticks(this, "prepare-cooldown", 10);
        duration = Wilds.ticks(this, "duration", 160);
        selectRange = Math.clamp(Wilds.number(this, "select-range", 6), 1, 32);
        keepRange = Math.clamp(Wilds.number(this, "source-keep-range", 6), 1, 64);
        interval = Math.clamp(Wilds.ticks(this, "step-interval", 2), 1, 200);
        trailTicks = Math.clamp(Wilds.ticks(this, "trail-revert", 2400), 0, 12000);
        range = Wilds.number(this, "range", 18);
        radius = Wilds.number(this, "radius", 2);
        damage = Wilds.number(this, "damage", 3.5);
        push = Wilds.number(this, "push", 1.2);
        lift = Wilds.number(this, "lift", .35);
        open(this::prepare);
    }

    private boolean floor(Block block) {
        if (!available(block) || block.getY() + 1 >= block.getWorld().getMaxHeight()) return false;
        Block above = block.getRelative(BlockFace.UP);
        return CastChecks.permitted(this, above.getLocation()) && !above.isLiquid() && EarthLayers.openSurface(this, above);
    }

    private boolean reachable(Block block) {
        return floor(block) && player.getLocation().distanceSquared(block.getLocation().add(.5, .5, .5)) <= keepRange * keepRange;
    }

    private boolean prepare() {
        if (bPlayer.isOnCooldown(getName() + ":source")) return false;
        source = choose(selectRange, this::reachable);
        if (source == null) return false;
        snapshot = new EarthLayers.Source(source);
        cover = EarthLayers.snowOver(this, source);
        if (cover == null) return false;
        origin = source.getLocation().add(.5, .5, .5);
        cursor = origin.clone();
        start(false);
        if (!ready() || !source.equals(choose(selectRange, this::reachable))) return false;
        SourceFocus.earth(player, source, source.getType());
        bPlayer.addCooldown(getName() + ":source", Math.clamp(prepareCooldown, 0, 12000) * 50L);
        return !isRemoved();
    }

    private boolean ready() {
        return selected() && getRunningTicks() < 12000 && reachable(source)
                && snapshot.matches(source) && cover.matches(this);
    }

    private Vector heading() {
        Location aim = BlockSource.projectileAim(player, Math.clamp(range, 1, 128), .85, t -> Wilds.hostile(this, t));
        if (aim == null) return null;
        Vector flat = aim.toVector().subtract(cursor.toVector()).setY(0);
        return flat.lengthSquared() < .001 ? null : flat.normalize();
    }

    void release() {
        input(() -> {
            if (committed) return;
            if (!ready() || !DynamicSources.visibleEarth(GeneralMethods.getBendingEye(player), source, keepRange + 2)) {
                remove();
                return;
            }
            direction = heading();
            if (direction == null || nextStep() == null || !roomForModel()) { remove(); return; }
            List<TempBlock> changes = new ArrayList<>();
            try {
                if (!ready() || !cover.borrow(this, changes) || !snapshot.take(this, source, changes) || !pay()) {
                    remove();
                    return;
                }
                visited.add(source);
                launched = getCurrentTick();
                DynamicSources.remember(this, source, snapshot.data().getMaterial());
                EarthLayers.recoverSources(changes);
                bPlayer.addCooldown(this);
            } finally { EarthLayers.rollback(changes); }
        });
    }

    /** Follow the surface one block up or three down. Never look below an obstruction for another floor. */
    private Step nextStep() {
        Location at = cursor.clone().add(direction);
        int stride = 1;
        if (at.getBlockX() == cursor.getBlockX() && at.getBlockZ() == cursor.getBlockZ()) {
            at.add(direction);
            stride++;
        }
        if (distance + stride > Math.clamp(range, 1, 128)) return null;
        for (int dy = 1; dy >= -3; dy--) {
            at.setY(cursor.getY() + dy);
            if (!CastChecks.permitted(this, at)) return null;
            Block block = at.getBlock();
            if (visited.contains(block)) return null;
            if (block.isPassable() && !block.isLiquid()) continue;
            if (!floor(block)) return null;
            Location from = cursor.getBlock().getLocation().add(.5, 1.12, .5);
            Location to = block.getLocation().add(.5, 1.12, .5);
            Location turn = (dy > 0 ? from : to).clone();
            turn.setY(Math.max(from.getY(), to.getY()));
            if (!unobstructed(from, turn) || !unobstructed(turn, to)) return null;
            return new Step(block, at, stride);
        }
        return null;
    }

    private void strike(Location center) {
        double reach = Math.clamp(radius, 1, 8);
        for (var body : center.getWorld().getNearbyEntities(center, reach, reach, reach)) {
            if (isRemoved()) return;
            if (!(body instanceof LivingEntity target) || hit.contains(target.getUniqueId()) || !Wilds.hostile(this, target)
                    || !ProjectileContact.overlapsSphere(center, reach, target.getBoundingBox())) continue;
            Location before = target.getLocation();
            if (AirShield.blocksAttack(this, before)
                    || !unobstructed(center.clone().add(0, .35, 0), before.clone().add(0, target.getHeight() * .55, 0))) continue;
            if (DamageHandler.damageEntityConfirmed(target, Math.clamp(damage, 0, 100), this)) {
                hit.add(target.getUniqueId());
                if (!isRemoved()) impulse(target, before, direction.clone().multiply(Math.clamp(push, 0, 4))
                        .setY(Math.clamp(lift, 0, 2)));
            }
        }
    }

    private boolean erupt(Step step) {
        Block block = step.block;
        var layer = new EarthLayers.Source(block);
        var snow = EarthLayers.snowOver(this, block);
        if (snow == null) return false;
        Piece piece = piece(block, block.getLocation().add(.5, .5, .5));
        if (piece == null) return false;
        if (!floor(block) || !piece.display.isValid() || !snow.borrow(this, piece.layers)
                || !layer.take(this, block, piece.layers)) {
            retire(piece);
            return false;
        }
        while (!piece.layers.isEmpty()) {
            var change = piece.layers.removeLast();
            if (trailTicks == 0 || !change.isExposed()) EarthLayers.retire(change);
            else change.setRevertTime(trailTicks * 50L);
        }
        visited.add(block);
        cursor = step.cursor;
        distance += step.stride;
        piece.velocity = new Vector(0, .35, 0);
        sound(piece.at, Sound.BLOCK_STONE_BREAK, .65f, .8f);
        Location impact = piece.at.clone().add(0, .3, 0);
        if (AirShield.blocksAttack(this, impact) || reactAt(impact, piece.shot, direction) || !pieces.contains(piece)) {
            retire(piece);
            return false;
        }
        debris(piece, 6);
        ExplosionDebris.burst(this, impact, piece.display.getBlock().getMaterial());
        strike(impact);
        return true;
    }

    @Override public void progress() {
        if (!committed) {
            if (!ready()) remove();
            else if (getRunningTicks() % 5 == 0) SourceFocus.earth(player, source, source.getType());
            return;
        }
        if (!CastChecks.maintain(this, false)) { remove(); return; }
        for (Piece piece : List.copyOf(pieces)) {
            if (isRemoved()) return;
            if (!fall(piece, 0)) retire(piece);
        }
        long age = getCurrentTick() - launched;
        if (!finished && duration > 0 && age >= duration) finished = true;
        if (!finished && age >= next) {
            if (player.isSneaking() && selected()) {
                Vector steer = heading();
                if (steer != null) direction = steer;
            }
            Step step = nextStep();
            if (step == null || !erupt(step)) finished = true;
            else next += interval * step.stride / PACE;
        }
        if (finished && pieces.isEmpty()) remove();
    }

    @Override boolean continues() { return !finished; }
    @Override public String getName() { return "EarthLine"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public double getCollisionRadius() { return .5; }
}
