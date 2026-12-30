package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    static final double RADIUS = BloodTuning.Constant_EarthPatch_RADIUS;
    private static final Map<UUID, EarthPatch> HELD = new HashMap<>();

    // Cache native branch tables only. Live samples and cursors stay local
    // because protection hooks can synchronously initiate another cast.
    private static final int[] ANCHOR = new int[22];
    private static final int[] SUPPLY = new int[28];
    private static final int[] LOAN = new int[24];
    private static final int[] RIGHTS = new int[18];
    static {
        if (!BloodRules.patchrock_paths(ANCHOR, SUPPLY, LOAN, RIGHTS))
            throw new IllegalStateException("Earth patch table size");
    }

    private static int branch(int[] path, int op, boolean reply) {
        return path[2 * op + (reply ? 1 : 0)];
    }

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
        // A protection callback can retire a stone, close the patch or hand it to Push.
        // Never resume an iterator over a list changed by that callback.
        EarthAbility holder = owner;
        if (!CastChecks.active(holder) || stones.isEmpty()) return false;
        int layers = changes.size(), count = stones.size();
        for (int i = 0; i < layers; i++) {
            TempBlock layer = changes.get(i);
            if (!layer.isExposed() || !CastChecks.permitted(holder, layer.getBlock().getLocation())
                    || owner != holder || changes.size() != layers || stones.size() != count) return false;
        }
        for (int i = 0; i < count; i++) {
            Stone stone = stones.get(i);
            if (stone.display == null || !stone.display.isValid() || !CastChecks.permitted(holder, stone.center)
                    || owner != holder || changes.size() != layers || stones.size() != count) return false;
        }
        return true;
    }

    boolean transferable(EarthAbility consumer, int capacity) {
        int cursor = 0, count = stones.size();
        int op = LOAN[0];
        while (op > 0) {
            boolean result = switch (op) {
                case BloodRules.PATCHROCK_OP_READY -> ready;
                case BloodRules.PATCHROCK_OP_ENABLED -> Reaction.EARTH_REUSE.enabled();
                case BloodRules.PATCHROCK_OP_HELD, BloodRules.PATCHROCK_OP_LEASE -> held(player) == this;
                case BloodRules.PATCHROCK_OP_CASTER -> player == consumer.getPlayer();
                case BloodRules.PATCHROCK_OP_CAPACITY -> stones.size() <= capacity;
                case BloodRules.PATCHROCK_OP_INTACT -> intact();
                case BloodRules.PATCHROCK_OP_STONES -> cursor < count;
                case BloodRules.PATCHROCK_OP_ALLOWED -> allowed(consumer, stones.get(cursor++));
                case BloodRules.PATCHROCK_OP_CONSUMER -> !consumer.isRemoved();
                case BloodRules.PATCHROCK_OP_OWNER -> !owner.isRemoved();
                default -> throw new IllegalStateException("Unknown patch handoff operation");
            };
            if (stones.size() != count) return false;
            op = branch(LOAN, op, result);
        }
        return op == -1;
    }

    private static boolean allowed(EarthAbility consumer, Stone stone) {
        var profile = consumer.getBendingPlayer();
        Material type = stone.data.getMaterial();
        int op = RIGHTS[0];
        while (op > 0) {
            boolean result = switch (op) {
                case BloodRules.PATCHROCK_OP_METAL -> EarthAbility.isMetal(type);
                case BloodRules.PATCHROCK_OP_METALBEND -> profile.canMetalbend();
                case BloodRules.PATCHROCK_OP_SAND -> EarthAbility.isSand(type);
                case BloodRules.PATCHROCK_OP_SANDBEND -> profile.canSandbend();
                case BloodRules.PATCHROCK_OP_LAVA -> EarthAbility.isLava(type);
                case BloodRules.PATCHROCK_OP_LAVABEND -> profile.canLavabend();
                case BloodRules.PATCHROCK_OP_POSITION -> CastChecks.permitted(consumer, stone.center);
                case BloodRules.PATCHROCK_OP_ORIGIN -> CastChecks.permitted(consumer, stone.block.getLocation());
                default -> throw new IllegalStateException("Unknown patch permission");
            };
            op = branch(RIGHTS, op, result);
        }
        return op == -1;
    }

    void transfer(EarthAbility consumer) {
        EarthAbility prior = owner;
        HELD.remove(player.getUniqueId(), this);
        owner = consumer;
        prior.remove();
    }

    boolean extract() {
        for (Stone stone : List.copyOf(stones)) if (!stone.extract()) return false;
        var decision447 = BloodGate.EarthPatch_extract_decision1.observe(owner.isRemoved());
        if (decision447.probe == 2) decision447 = decision447.observe(stones.isEmpty());
        return decision447.accept();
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
        TempBlock layer = null;
        int op = SUPPLY[0];
        while (op > 0) {
            boolean result = switch (op) {
                case BloodRules.PATCHROCK_OP_BLOCK -> block != null;
                case BloodRules.PATCHROCK_OP_WORLD -> block.getWorld() == player.getWorld();
                case BloodRules.PATCHROCK_OP_LOADED -> EarthAim.loaded(block.getLocation());
                case BloodRules.PATCHROCK_OP_EARTH -> EarthAbility.isEarthbendable(player, action, block);
                case BloodRules.PATCHROCK_OP_WATER -> EarthAbility.isWater(block.getBlockData());
                case BloodRules.PATCHROCK_OP_LIQUID -> block.isLiquid();
                case BloodRules.PATCHROCK_OP_MOLTEN -> EarthAbility.isLavabendable(player, block);
                case BloodRules.PATCHROCK_OP_TILE -> block.getState() instanceof TileState;
                case BloodRules.PATCHROCK_OP_LAYER -> (layer = TempBlock.get(block)) != null;
                case BloodRules.PATCHROCK_OP_VACANT -> EarthColumnGuard.unclaimed(block);
                case BloodRules.PATCHROCK_OP_SURFACE -> layer.surface().canSupplyEarth();
                case BloodRules.PATCHROCK_OP_REUSE -> Reaction.EARTH_REUSE.enabled();
                case BloodRules.PATCHROCK_OP_BORROW -> EarthAbility.isBendableEarthTempBlock(layer, true, true, true, true);
                default -> throw new IllegalStateException("Unknown patch source operation");
            };
            op = branch(SUPPLY, op, result);
        }
        return op == -1;
    }

    void remember() {
        thrown = owner instanceof Push;
        if (!stones.isEmpty()) DynamicSources.remember(owner, stones.getFirst().block, stones.getFirst().data.getMaterial());
    }

    private boolean nearby(Block block, Location eye) {
        if (!canSelect(player, owner.getName(), block)) return false;
        double raised = BloodRules.shape_nearby(block.getX(), block.getY(), block.getZ(), eye.getX(), eye.getY(),
                eye.getZ(), direction.getX(), direction.getZ());
        if (raised < 0) return false;
        var cover = EarthLayers.snowOver(owner, block);
        if (cover == null) return false;
        Block borrowed = cover.before() == null ? null : cover.cell();
        if (owner instanceof Push) {
            double rise = block.getY() < player.getLocation().getBlockY() ? raised : 0;
            return SourceExit.canThrow(owner, block, borrowed, rise, direction, RADIUS);
        }
        return SourceExit.lift(owner, block, borrowed, eye, RADIUS, RADIUS) != null;
    }

    boolean select(Location eye) {
        Block first = null;
        Block anchor = null;
        int op = ANCHOR[0];
        while (op > 0) {
            boolean result = switch (op) {
                case BloodRules.PATCHROCK_OP_AIMED -> (first = BlockSource.aimed(player, selectRange)) != null;
                case BloodRules.PATCHROCK_OP_GROUND -> (anchor = BlockSource.earthGround(player, first, selectRange)) != null;
                case BloodRules.PATCHROCK_OP_MARK ->
                        (anchor = BlockSource.getEarthSourceBlock(player, selectRange, ClickType.SHIFT_DOWN, false)) != null;
                case BloodRules.PATCHROCK_OP_ARMED -> DynamicSources.armed(player, owner.getName());
                case BloodRules.PATCHROCK_OP_LAST -> DynamicSources.lastSource(player, anchor);
                case BloodRules.PATCHROCK_OP_SIGHT, BloodRules.PATCHROCK_OP_VISIBLE ->
                        DynamicSources.visibleEarth(eye, anchor, selectRange);
                case BloodRules.PATCHROCK_OP_NEARBY -> nearby(anchor, eye);
                case BloodRules.PATCHROCK_OP_NEXT ->
                        (anchor = DynamicSources.next(owner, selectRange, block -> nearby(block, eye))) != null;
                case BloodRules.PATCHROCK_OP_CENTER -> include(eye, anchor.getLocation(), true);
                default -> throw new IllegalStateException("Unknown patch anchor operation");
            };
            op = branch(ANCHOR, op, result);
        }
        if (op != -1) return false;
        var strike = BoundingBox.of(anchor).rayTrace(eye.toVector(), direction, selectRange);
        entry = strike == null ? null : strike.getHitBlockFace();
        int[] offsets = new int[25];
        lift = BloodRules.ferry_patch(anchor.getY(), player.getLocation().getBlockY(), eye.getY(),
                entry == BlockFace.UP, first != null && !first.equals(anchor) && first.getY() > anchor.getY(),
                direction.getX(), direction.getZ(), offsets);
        int end = offsets[24];
        for (int i = 0; i < end && stones.size() < maxBlocks; i += 3)
            append(eye, anchor, offsets[i], offsets[i + 1], offsets[i + 2]);
        return true;
    }

    /** Discard a failed outer piece without retiring a usable center or touching another owner's terrain. */
    void returnStone(Stone stone) {
        if (!stones.remove(stone)) return;
        if (stone.display != null) stone.display.remove();
        for (int i = changes.size() - 1; i >= 0; i--) {
            TempBlock layer = changes.get(i);
            var gate712 = BloodGate.EarthPatch_returnStone_gate1.observe(layer.getBlock().equals(stone.block));
            if (gate712.probe == 2) gate712 = gate712.observe(stone.cover.before() != null);
            if (gate712.probe == 3) gate712 = gate712.observe(layer.getBlock().equals(stone.cover.cell()));
            if (gate712.accept()) {
                changes.remove(i);
                EarthLayers.retire(layer);
            }
        }
    }

    private void append(Location eye, Block anchor, int x, int y, int z) {
        if (stones.size() >= maxBlocks) return;
        Location cell = anchor.getLocation().add(x, y, z);
        if (stones.stream().anyMatch(s -> s.block.getLocation().distanceSquared(cell) == BloodTuning.Rule_EarthPatch_AdjacentSquared)) include(eye, cell, false);
    }

    private boolean include(Location eye, Location cell, boolean aimed) {
        if (!EarthAim.loaded(cell)) return false;
        Block block = cell.getBlock();
        if (!aimed) {
            // A ray to the center of a distant floor block enters its neighbor first.
            // Test the exposed top for ground rows, retaining the line-of-sight test on upright faces.
            double[] unit = new double[3];
            if (!BloodRules.shape_patch_ray(cell.getX(), cell.getY(), cell.getZ(),
                    block.getY() < player.getLocation().getBlockY(), eye.getX(), eye.getY(), eye.getZ(),
                    direction.getX(), direction.getY(), direction.getZ(), unit)) return false;
            Vector ray = new Vector(unit[0], unit[1], unit[2]);
            var face = BoundingBox.of(block).rayTrace(eye.toVector(), ray, selectRange);
            var effectGate123 = BloodGate.EarthPatch_include_effect1.observe(face == null);
            if (effectGate123.probe == 2) effectGate123 = effectGate123.observe(BlockSource.clearAim(eye, ray, Math.max(0, face.getHitPosition().distance(eye.toVector()) - BloodTuning.Rule_EarthPatch_RayInset), null));
            if (effectGate123.accept())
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
        private double[] probes = new double[16 * 3];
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
            var policy = BloodGate.EarthPatch_extract;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> owner.isRemoved();
                    case 2 -> EarthAim.loaded(center);
                    case 3 -> cover.borrow(owner, changes);
                    case 4 -> EarthLayers.borrow(owner, block, data, previous, changes);
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        boolean planRetrieval(Location destination) {
            for (long plan = BloodRules.ferry_retrieval(lift); plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.FERRY_OP_ABOVE -> {
                        Location above = center.clone().add(0, lift, 0);
                        var gate713 = BloodGate.EarthPatch_planRetrieval_gate1.observe(SourceExit.clear(owner, center, above, RADIUS));
                        if (gate713.probe == 2) gate713 = gate713.observe(SourceExit.clear(owner, above, destination, RADIUS));
                        if (gate713.accept()) {
                            waypoint = above;
                            return true;
                        }
                    }
                    case BloodRules.FERRY_OP_TOWARD -> {
                        waypoint = SourceExit.toward(owner, block, destination, RADIUS);
                        if (waypoint != null) return true;
                    }
                    case BloodRules.FERRY_OP_DIRECT -> { return SourceExit.clear(owner, center, destination, RADIUS); }
                }
            }
            return false;
        }

        boolean hasExit(Vector heading, boolean held) {
            double[] probe = new double[4];
            boolean rising = BloodRules.ferry_exit(lift, RADIUS, heading.getX(), heading.getY(), heading.getZ(), probe);
            Location at = center.clone().add(0, probe[3], 0);
            var gate714 = BloodGate.EarthPatch_hasExit_gate1.observe(rising);
            if (gate714.probe == 2) gate714 = gate714.observe(SourceExit.clear(owner, center, at, RADIUS));
            if (gate714.accept()) return false;
            Location forward = at.clone().add(probe[0], probe[1], probe[2]);
            if (SourceExit.clear(owner, at, forward, RADIUS)) return true;
            // A glancing shot can graze an unborrowed side block while passing through a one-block wall.
            // Exit squarely through the back face first. A solid backing must still stop the entire cast.
            if (entry == null) return false;
            BlockFace outward = entry.getOppositeFace();
            Vector normal = outward.getDirection();
            if (!BloodRules.shape_graze(held, lift, entry == BlockFace.DOWN, normal.getX(), normal.getY(), normal.getZ(),
                    heading.getX(), heading.getY(), heading.getZ(), probe)) return false;
            Location exit = SourceExit.outside(block, outward, RADIUS);
            var gate715 = BloodGate.EarthPatch_hasExit_gate2.observe(SourceExit.clear(owner, at, exit, RADIUS));
            if (gate715.probe == 2) gate715 = gate715.observe(SourceExit.clear(owner, exit, exit.clone().add(probe[0], probe[1], probe[2]), RADIUS));
            if (gate715.accept()) return false;
            waypoint = exit;
            return true;
        }

        boolean clear(Location at) {
            var policy = BloodGate.EarthPatch_clear;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> EarthAim.loaded(at);
                    case 2 -> GeneralMethods.isRegionProtectedFromBuild(owner, at);
                    case 3 -> owner.isRemoved();
                    case 4 -> GeneralMethods.projectileClear(at.getWorld(), at.toVector(), RADIUS);
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        boolean show() {
            var gate716 = BloodGate.EarthPatch_show_gate1.observe(owner.isRemoved());
            if (gate716.probe == 2) gate716 = gate716.observe(EarthAim.loaded(center));
            if (gate716.accept()) return false;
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
            var gate717 = BloodGate.EarthPatch_show_gate2.observe(owner.isRemoved());
            if (gate717.probe == 2) gate717 = gate717.observe(display.isValid());
            if (gate717.accept()) { display.remove(); return false; }
            return true;
        }

        void debris(int count) {
            center.getWorld().spawnParticle(Particle.BLOCK, center, count, .22, .22, .22, 0, display.getBlock());
        }

        // Pull and Push can hand off the same stones. Keep their movement on one clock.
        boolean updateDisplay() {
            var decision448 = BloodGate.EarthPatch_updateDisplay_decision1.observe(motion.due());
            if (decision448.probe == 2) decision448 = decision448.observe(travel.position(0, display, center));
            pendingPosition = decision448.accept();
            var decision449 = BloodGate.EarthPatch_updateDisplay_decision2.observe(pendingPosition);
            if (decision449.probe == 2) decision449 = decision449.observe(display.teleport(center));
            return decision449.accept();
        }

        boolean approach(Location destination, double speed) {
            var gate718 = BloodGate.EarthPatch_approach_gate1.observe(center.getWorld() != destination.getWorld());
            if (gate718.probe == 2) gate718 = gate718.observe(display.isValid());
            if (gate718.probe == 3) gate718 = gate718.observe(EarthAim.loaded(center));
            if (gate718.accept()) return false;
            int end = BloodRules.shape_approach(center.getX(), center.getY(), center.getZ(),
                    destination.getX(), destination.getY(), destination.getZ(), speed, probes);
            if (end < -1) {
                probes = new double[-end];
                end = BloodRules.shape_approach(center.getX(), center.getY(), center.getZ(),
                        destination.getX(), destination.getY(), destination.getZ(), speed, probes);
            }
            if (end < 0) return false;
            if (end == 0) return !pendingPosition || updateDisplay();
            for (int i = 3; i <= end; i += 3)
                if (!clear(center.clone().add(probes[i], probes[i + 1], probes[i + 2]))) return false;
            center.add(probes[0], probes[1], probes[2]);
            return updateDisplay();
        }
    }
}
