package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;

/** A single set of displays and terrain leases, transferable without a second excavation. */
final class EarthPatch {
    static final double RADIUS = .38;
    private static final Map<UUID, EarthPatch> HELD = new HashMap<>();

    private final DisplayMotion motion = new DisplayMotion();
    private final Player player;
    private final double selectRange;
    private final int maxBlocks;
    private final Vector direction;
    private EarthAbility owner;
    private final List<TempBlock> changes = new ArrayList<>();
    final List<Stone> stones = new ArrayList<>();
    private BlockFace entry;
    double lift;
    boolean ready;
    private boolean thrown;

    EarthPatch(EarthAbility owner, Location eye, double range, int maxBlocks) {
        this.owner = owner;
        this.player = owner.getPlayer();
        this.selectRange = range;
        this.maxBlocks = maxBlocks;
        this.direction = eye.getDirection();
    }

    static EarthPatch held(Player player) { return HELD.get(player.getUniqueId()); }

    boolean hold() {
        return HELD.putIfAbsent(player.getUniqueId(), this) == null;
    }

    boolean intact() {
        return CastChecks.active(owner) && !stones.isEmpty()
                && changes.stream().allMatch(layer -> layer.isExposed() && CastChecks.permitted(owner, layer.getBlock().getLocation()))
                && stones.stream().allMatch(s -> s.display != null && s.display.isValid() && CastChecks.permitted(owner, s.center));
    }

    boolean transferable(EarthAbility consumer, int capacity) {
        if (!ready || !Reaction.EARTH_REUSE.enabled() || held(player) != this || player != consumer.getPlayer()
                || stones.size() > capacity || !intact()) return false;
        for (Stone stone : stones) {
            var profile = consumer.getBendingPlayer();
            Material type = stone.data.getMaterial();
            if (EarthAbility.isMetal(type) && !profile.canMetalbend() || EarthAbility.isSand(type) && !profile.canSandbend()
                    || EarthAbility.isLava(type) && !profile.canLavabend() || !CastChecks.permitted(consumer, stone.center)
                    || !CastChecks.permitted(consumer, stone.block.getLocation())) return false;
        }
        return !consumer.isRemoved() && !owner.isRemoved() && held(player) == this;
    }

    void transfer(EarthAbility consumer) {
        EarthAbility prior = owner;
        HELD.remove(player.getUniqueId(), this);
        owner = consumer;
        prior.remove();
    }

    boolean extract() {
        for (Stone stone : List.copyOf(stones)) if (!stone.extract()) return false;
        return !owner.isRemoved() && !stones.isEmpty();
    }

    boolean show() {
        for (Stone stone : List.copyOf(stones)) if (!stone.show()) return false;
        return intact();
    }

    List<Block> sources() { return stones.stream().map(stone -> stone.block).toList(); }
    Location location() { return stones.isEmpty() ? null : stones.getFirst().center.clone(); }
    List<Location> locations() { return stones.stream().map(stone -> stone.center.clone()).toList(); }

    void close(EarthAbility caller) {
        if (caller != owner) return;
        HELD.remove(player.getUniqueId(), this);
        try {
            for (Stone stone : stones) if (stone.display != null) stone.display.remove();
            stones.clear();
        } finally {
            if (thrown) EarthLayers.recoverSources(changes);
            else EarthLayers.rollback(changes);
        }
    }

    /** Also used by the mining listener so a punch cannot both throw and harvest a source. */
    static boolean canSelect(Player player, String action, Block block) {
        if (block == null || block.getWorld() != player.getWorld() || !EarthAim.loaded(block.getLocation())
                || !EarthAbility.isEarthbendable(player, action, block) || EarthAbility.isWater(block.getBlockData())
                || block.isLiquid() && !EarthAbility.isLavabendable(player, block) || block.getState() instanceof TileState) return false;
        TempBlock layer = TempBlock.get(block);
        if (layer == null) return EarthColumnGuard.unclaimed(block);
        if (layer.surface().canSupplyEarth()) return Reaction.EARTH_REUSE.enabled();
        return EarthAbility.isBendableEarthTempBlock(layer, true, true, true, true);
    }

    void remember() {
        thrown = owner instanceof Push;
        if (!stones.isEmpty()) DynamicSources.remember(owner, stones.getFirst().block, stones.getFirst().data.getMaterial());
    }

    private boolean nearby(Block block, Location eye) {
        if (!canSelect(player, owner.getName(), block)) return false;
        Vector offset = block.getLocation().add(.5,.5,.5).toVector().subtract(eye.toVector());
        if (offset.dot(direction.clone().setY(0)) < .1) return false;
        var cover = EarthLayers.snowOver(owner, block);
        if (cover == null) return false;
        Block borrowed = cover.before() == null ? null : cover.cell();
        if (owner instanceof Push) {
            double rise = block.getY() < player.getLocation().getBlockY() ? groundLift(eye, block) : 0;
            return SourceExit.canThrow(owner, block, borrowed, rise, direction, RADIUS);
        }
        return SourceExit.lift(owner, block, borrowed, eye, RADIUS, RADIUS) != null;
    }

    private static double groundLift(Location eye, Block block) {
        return Math.clamp(eye.getY() - block.getY() - .5, 1, 2);
    }

    boolean select(Location eye) {
        Block first = BlockSource.aimed(player, selectRange);
        Block anchor;
        if (first != null) {
            // A refused face or protected cover must never turn into a different excavation.
            anchor = BlockSource.earthGround(player, first, selectRange);
        } else {
            // Sneak can mark a row before the punch sets its (usually level) launch direction.
            anchor = BlockSource.getEarthSourceBlock(player, selectRange, ClickType.SHIFT_DOWN, false);
            if (anchor != null && DynamicSources.armed(player, owner.getName())
                    && (DynamicSources.lastSource(player, anchor) || !DynamicSources.visibleEarth(eye, anchor, selectRange)
                        || !nearby(anchor, eye))) anchor = null;
            if (anchor != null && !DynamicSources.visibleEarth(eye, anchor, selectRange)) return false;
            if (anchor == null) anchor = DynamicSources.next(owner, selectRange, block -> nearby(block, eye));
        }
        if (anchor == null || !include(eye, anchor.getLocation(), true)) return false;
        var strike = BoundingBox.of(anchor).rayTrace(eye.toVector(), direction, selectRange);
        entry = strike == null ? null : strike.getHitBlockFace();
        boolean ground = anchor.getY() < player.getLocation().getBlockY() || entry == BlockFace.UP
                || first != null && !first.equals(anchor) && first.getY() > anchor.getY();
        if (ground) lift = groundLift(eye, anchor);
        boolean alongZ = Math.abs(direction.getZ()) >= Math.abs(direction.getX());
        // Prefer a vertical slice of a pillar. On level ground, take a row across the aim.
        for (int step = 1; step <= 2 && stones.size() < maxBlocks; step++) {
            if (!ground) {
                append(eye, anchor, 0, step, 0);
                append(eye, anchor, 0, -step, 0);
            }
            append(eye, anchor, alongZ ? -step : 0, 0, alongZ ? 0 : -step);
            append(eye, anchor, alongZ ? step : 0, 0, alongZ ? 0 : step);
        }
        return true;
    }

    /** Discard a failed outer piece without retiring a usable center or touching another owner's terrain. */
    void returnStone(Stone stone) {
        if (!stones.remove(stone)) return;
        if (stone.display != null) stone.display.remove();
        for (int i = changes.size() - 1; i >= 0; i--) {
            TempBlock layer = changes.get(i);
            if (layer.getBlock().equals(stone.block)
                    || stone.cover.before() != null && layer.getBlock().equals(stone.cover.cell())) {
                changes.remove(i);
                EarthLayers.retire(layer);
            }
        }
    }

    private void append(Location eye, Block anchor, int x, int y, int z) {
        if (stones.size() >= maxBlocks) return;
        Location cell = anchor.getLocation().add(x, y, z);
        if (stones.stream().anyMatch(s -> s.block.getLocation().distanceSquared(cell) == 1)) include(eye, cell, false);
    }

    private boolean include(Location eye, Location cell, boolean aimed) {
        if (!EarthAim.loaded(cell)) return false;
        Block block = cell.getBlock();
        if (!aimed) {
            // A ray to the center of a distant floor block enters its neighbor first.
            // Test the exposed top for ground rows, retaining the line-of-sight test on upright faces.
            double height = block.getY() < player.getLocation().getBlockY() ? .999 : .5;
            Vector ray = cell.clone().add(.5, height, .5).toVector().subtract(eye.toVector());
            if (ray.lengthSquared() < .01 || ray.dot(direction) <= 0) return false;
            ray.normalize();
            var face = BoundingBox.of(block).rayTrace(eye.toVector(), ray, selectRange);
            if (face == null || !BlockSource.clearAim(eye, ray, Math.max(0, face.getHitPosition().distance(eye.toVector()) - .001), null))
                return false;
        }
        if (!canSelect(player, owner.getName(), block)) return false;
        var cover = EarthLayers.snowOver(owner, block);
        if (cover == null) return false;
        stones.add(new Stone(block, cover));
        return true;
    }

    final class Stone {
        final Block block;
        final BlockData data;
        final ElementalPart shot;
        final TempBlock previous;
        final EarthLayers.SnowCover cover;
        Location center, waypoint;
        BlockDisplay display;
        int lane;
        private boolean pendingPosition;
        private final DisplayMotion travel = new DisplayMotion();

        Stone(Block block, EarthLayers.SnowCover cover) {
            this.block = block;
            this.data = block.getBlockData();
            this.shot = ElementalPart.earth(data.getMaterial(), ElementalPart.State.LAUNCHED);
            this.previous = TempBlock.get(block);
            this.cover = cover;
            this.center = block.getLocation().add(.5, .5, .5);
        }

        boolean extract() {
            return !owner.isRemoved() && EarthAim.loaded(center) && cover.borrow(owner, changes)
                    && EarthLayers.borrow(owner, block, data, previous, changes);
        }

        boolean planRetrieval(Location destination) {
            if (lift > 0) {
                Location above = center.clone().add(0, lift, 0);
                if (SourceExit.clear(owner, center, above, RADIUS)
                        && SourceExit.clear(owner, above, destination, RADIUS)) {
                    waypoint = above;
                    return true;
                }
            }
            waypoint = SourceExit.toward(owner, block, destination, RADIUS);
            return waypoint != null || SourceExit.clear(owner, center, destination, RADIUS);
        }

        boolean hasExit(Vector heading, boolean held) {
            Location at = center.clone().add(0, lift, 0);
            if (lift > 0 && !SourceExit.clear(owner, center, at, RADIUS)) return false;
            Location forward = at.clone().add(heading.clone().multiply(.5 + RADIUS));
            if (SourceExit.clear(owner, at, forward, RADIUS)) return true;
            // A glancing shot can graze an unborrowed side block while passing through a one-block wall.
            // Exit squarely through the back face first. A solid backing must still stop the entire cast.
            if (held || lift > 0 || entry == null || entry == BlockFace.DOWN) return false;
            BlockFace outward = entry.getOppositeFace();
            if (outward.getDirection().dot(heading) <= 0) return false;
            Location exit = SourceExit.outside(block, outward, RADIUS);
            if (!SourceExit.clear(owner, at, exit, RADIUS)
                    || !SourceExit.clear(owner, exit, exit.clone().add(heading.clone().multiply(.3)), RADIUS)) return false;
            waypoint = exit;
            return true;
        }

        boolean clear(Location at) {
            return EarthAim.loaded(at) && !GeneralMethods.isRegionProtectedFromBuild(owner, at)
                    && !owner.isRemoved() && GeneralMethods.projectileClear(at.getWorld(), at.toVector(), RADIUS);
        }

        boolean show() {
            if (owner.isRemoved() || !EarthAim.loaded(center)) return false;
            display = DisplaySpawn.block(center, entity -> {
                entity.setPersistent(false);
                entity.setGravity(false);
                entity.setInvulnerable(true);
                entity.setTeleportDuration(DisplayMotion.TICKS);
                entity.setBlock(data.getMaterial() == Material.LAVA ? Material.MAGMA_BLOCK.createBlockData() : data);
                var transform = entity.getTransformation();
                transform.getTranslation().set(-.38f, -.38f, -.38f);
                transform.getScale().set(.76f);
                entity.setTransformation(transform);
            });
            if (owner.isRemoved() || !display.isValid()) { display.remove(); return false; }
            return true;
        }

        void debris(int count) {
            center.getWorld().spawnParticle(Particle.BLOCK, center, count, .22, .22, .22, 0, display.getBlock());
        }

        // Pull and Push can hand off the same stones. Keep their movement on one clock.
        boolean updateDisplay() {
            pendingPosition = !motion.due() || !travel.position(0, display, center);
            return pendingPosition || display.teleport(center);
        }

        boolean approach(Location destination, double speed) {
            if (center.getWorld() != destination.getWorld() || !display.isValid() || !EarthAim.loaded(center)) return false;
            Vector travel = destination.toVector().subtract(center.toVector());
            double distance = travel.length();
            if (distance < .001) return !pendingPosition || updateDisplay();
            double step = Math.min(distance, speed);
            travel.multiply(step / distance);
            int samples = (int) Math.ceil(step / .2);
            for (int i = 1; i <= samples; i++)
                if (!clear(center.clone().add(travel.clone().multiply(i / (double) samples)))) return false;
            center.add(travel);
            return updateDisplay();
        }
    }
}
