package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;

/** One vertical mass. Wall siblings share payment and expiry, never authority over each other's cells. */
final class EarthColumnShift {
    enum Result { MOVED, WAIT, STOP }

    static final class Cast {
        private final String lane;
        private final CoreAbility combo;
        private final long cooldown;
        private final List<TempBlock> finished = new ArrayList<>();
        private final java.util.Set<TempBlock> raised = new java.util.HashSet<>();
        // Permanent moves have no TempBlock. Keep their exact move identities only with this cast.
        private final Map<Block, RaisedCell> permanent = new LinkedHashMap<>();
        private record RaisedCell(RaiseEarth column, com.projectsevenhavens.util.Information move,
                                  long time, BlockData data) {}

        RaiseEarth permanentColumn(Block block) {
            RaisedCell cell = permanent.get(block);
            return cell != null && !EarthAbility.isEarthRevertOn() && EarthColumnGuard.unclaimed(block)
                    && EarthAbility.getMovedEarth().get(block) == cell.move && cell.move.getTime() == cell.time
                    && cell.data.equals(block.getBlockData()) && block.getType().isSolid() ? cell.column : null;
        }
        private int columns;
        private boolean paid;
        private boolean paying;

        Cast(String lane, long cooldown, boolean prepaid) {
            this(lane, cooldown, prepaid, null);
        }

        Cast(String lane, long cooldown, boolean prepaid, CoreAbility combo) {
            this.combo = combo;
            this.lane = lane;
            this.cooldown = cooldown;
            this.paid = prepaid;
        }

        private boolean pay(EarthColumnShift shift) {
            int[] hooks = new int[2];
            int debit = BloodRules.pillars_checkout(paying, !paying && shift.active(), paid, lane != null, combo != null, hooks);
            if (debit < 2) return debit == 1;
            paying = true;
            try {
                var owner = shift.owner;
                var profile = shift.profile;
                CoreAbility action = debit == 2 ? owner : combo;
                var gate621 = BloodGate.EarthColumnShift_pay_gate1.observe(hooks[0] != 0);
                if (gate621.probe == 2) gate621 = gate621.observe(profile.canBendIgnoreBinds(action));
                if (gate621.probe == 3) gate621 = gate621.observe(profile.isOnCooldown(lane));
                if (gate621.accept()) return false;
                if (!shift.active()) return false;
                if (debit == 2 ? !Stamina.spend(owner, false) : !Stamina.spendCombo(shift.caster, combo.getName())) return false;
                paid = true;
                if (hooks[0] != 0) profile.addCooldown(lane, cooldown);
                if (!shift.active()) return false;
                if (hooks[1] != 0) ChatUtil.castStarted(owner);
                return true;
            } finally {
                paying = false;
            }
        }

        private void finish(long duration) {
            int[] left = new int[1];
            int action = BloodRules.pillars_finish(columns, duration, left);
            columns = left[0];
            if (action == 0) return;
            // A short wall section stays up while a taller sibling is still moving or waiting for riders.
            if (action == 1) EarthLayers.rollback(finished);
            else {
                for (TempBlock layer : finished) {
                    layer.setRevertTime(duration);
                    // Only material raised into open space is a structure. Never expose the
                    // moving mass or the buried support under the original surface.
                    if (raised.contains(layer)) EarthLayers.settled(layer);
                }
                finished.clear();
            }
            raised.clear();
        }
    }

    private record Change(Block cell, BlockData before, BlockData after, TempBlock previous) {
        boolean matches() {
            return TempBlock.loaded(cell) && before.equals(cell.getBlockData())
                    && (previous == null ? EarthColumnGuard.unclaimed(cell)
                            : previous.isExposed() && previous == TempBlock.get(cell));
        }
    }

    private final EarthAbility owner;
    private final Player caster;
    private final BendingPlayer profile;
    private final Cast cast;
    private final BlockFace direction;
    private final boolean reversible = EarthAbility.isEarthRevertOn();
    private final long duration;
    private final Map<Block, TempBlock> layers = new LinkedHashMap<>();
    private final Map<Block, TempBlock> sources = new LinkedHashMap<>();
    private final BlockData[] mass;
    private final int[] kinds;
    private final int[] rows;
    private final long[] preflight;
    private final double[] impulse = new double[2];
    private final EarthLayers.SnowCover topCover;
    private Block leading;
    private BlockData destination;
    private int waits;
    private int steps;
    private boolean shifting;
    private boolean closed;

    EarthColumnShift(EarthAbility owner, Block leading, BlockFace direction, int depth, Cast cast) {
        this.owner = owner;
        caster = owner.getPlayer();
        profile = owner.getBendingPlayer();
        this.leading = leading;
        this.direction = direction;
        this.cast = cast;
        String settings = cast.combo == null ? owner.getName() : cast.lane;
        duration = CoreAbility.getConfig().getLong("Abilities.Earth." + settings + ".Duration", 120000L);
        mass = new BlockData[depth];
        kinds = new int[depth];
        rows = new int[4 + 5 * (depth + 1)];
        preflight = new long[depth + 2];
        for (int i = 0; i < depth; i++) {
            Block cell = leading.getRelative(direction.getOppositeFace(), i);
            mass[i] = cell.getBlockData();
            kinds[i] = RaiseEarth.pillarMaterial(mass[i].getMaterial());
            var effectGate100 = BloodGate.EarthColumnShift_matches_effect1.observe(reversible);
            if (effectGate100.probe == 2) effectGate100 = effectGate100.observe(EarthLayers.settledSource(cell));
            if (effectGate100.accept()) sources.put(cell, TempBlock.get(cell));
        }
        destination = leading.getRelative(direction).getBlockData();
        topCover = direction == BlockFace.DOWN
                ? EarthLayers.snowOver(owner, leading.getRelative(BlockFace.UP, depth - 1)) : null;
        cast.columns++;
    }

    boolean paid() { return cast.paid; }
    boolean complete() { return steps >= mass.length; }

    private boolean active() {
        var policy = BloodGate.EarthColumnShift_active;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closed;
                case 2 -> owner.isRemoved();
                case 3 -> owner.isStarted();
                case 4 -> owner.getPlayer() == caster;
                case 5 -> caster.isOnline();
                case 6 -> caster.isDead();
                case 7 -> profile != null;
                case 8 -> profile.isPermaRemoved();
                case 9 -> profile == owner.getBendingPlayer();
                case 10 -> profile == BendingPlayer.getBendingPlayer(caster);
                case 11 -> caster.getWorld() == leading.getWorld();
                case 12 -> reversible == EarthAbility.isEarthRevertOn();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private List<Change> prepare(Block front) {
        int count = BloodRules.terraincut_prepare(rows, preflight);
        if (count == 0) return null;
        var plan = new ArrayList<Change>(rows[3]);
        for (int i = 0, p = 4; i < count; i++, p += 5) {
            Block cell = null;
            BlockData before = null, after = null;
            TempBlock prior = null;
            Change change = null;
            for (long order = preflight[i]; order != 0; order >>>= 4) {
                switch ((int) (order & 15)) {
                    case BloodRules.TERRAINCUT_OP_CELL -> {
                        cell = front.getRelative(direction.getOppositeFace(), rows[p]);
                        if (!EarthColumnGuard.canReadDryCell(owner, cell)) return null;
                    }
                    case BloodRules.TERRAINCUT_OP_EARTH -> {
                        if (!owner.isEarthbendable(cell)) return null;
                    }
                    case BloodRules.TERRAINCUT_OP_SURFACE -> {
                        if (!EarthLayers.openSurface(owner, cell)) return null;
                    }
                    case BloodRules.TERRAINCUT_OP_PASSABLE -> {
                        if (!cell.isPassable()) return null;
                    }
                    case BloodRules.TERRAINCUT_OP_CAPTURE -> {
                        if (destination == null) destination = cell.getBlockData();
                    }
                    case BloodRules.TERRAINCUT_OP_DESTINATION -> before = destination;
                    case BloodRules.TERRAINCUT_OP_ORIGINAL -> before = mass[rows[p + 2]];
                    case BloodRules.TERRAINCUT_OP_AIR -> after = Material.AIR.createBlockData();
                    case BloodRules.TERRAINCUT_OP_HARDEN -> after = harden(mass[rows[p + 3]], rows[p + 4]);
                    case BloodRules.TERRAINCUT_OP_SOURCE -> {
                        prior = sources.get(cell);
                        var gate622 = BloodGate.EarthColumnShift_prepare_gate1.observe(prior != null);
                        if (gate622.probe == 2) gate622 = gate622.observe(EarthLayers.settledSource(cell));
                        if (gate622.accept()) return null;
                    }
                    case BloodRules.TERRAINCUT_OP_LAYER -> prior = layers.get(cell);
                    case BloodRules.TERRAINCUT_OP_CHANGE -> {
                        change = new Change(cell, before, after, prior);
                        if (!change.matches()) return null;
                    }
                    case BloodRules.TERRAINCUT_OP_CLEARANCE -> {
                        var gate623 = BloodGate.EarthColumnShift_prepare_gate2.observe(before.equals(after));
                        if (gate623.probe == 2) gate623 = gate623.observe(TempBlock.occupied(cell, after));
                        if (gate623.accept()) return null;
                    }
                    case BloodRules.TERRAINCUT_OP_COVER -> {
                        var liveBranch298 = BloodGate.EarthColumnShift_prepare_branch1.observe(topCover == null);
                        if (liveBranch298.probe == 2) liveBranch298 = liveBranch298.observe(topCover.matches(owner));
                        if (liveBranch298.accept()) return null;
                        if (topCover.before() != null)
                            plan.add(new Change(topCover.cell(), topCover.before(), Material.AIR.createBlockData(), null));
                    }
                    case BloodRules.TERRAINCUT_OP_RECHECK -> {
                        return active() && plan.stream().allMatch(Change::matches) ? plan : null;
                    }
                    default -> throw new IllegalStateException("Unknown column probe");
                }
            }
            plan.add(change);
        }
        throw new IllegalStateException("Incomplete column preflight");
    }

    Result advance() {
        int status = BloodRules.pillars_prepare(shifting, !shifting && active(), steps, mass.length,
                direction == BlockFace.UP, reversible, kinds, rows);
        if (status == 0) return Result.WAIT;
        if (status < 0) return Result.STOP;
        shifting = true;
        try {
            Block front = leading.getRelative(direction);
            List<Change> plan = prepare(front);
            var gate624 = BloodGate.EarthColumnShift_advance_gate1.observe(plan == null);
            if (gate624.probe == 2) gate624 = gate624.observe(rows[2] != 0);
            if (gate624.probe == 3) gate624 = gate624.observe(EarthColumnGuard.canShift(owner, leading, direction, mass.length));
            if (gate624.accept()) return Result.STOP;
            var occupants = EarthColumnGuard.occupants(front);
            boolean sourceLane = cast.lane != null && switch (cast.lane) {
                case "RaiseEarthPillar", "CollapsePillar", "RaiseEarthWall", "CollapseWall" -> true;
                default -> false;
            };
            int[] state = new int[6];
            int action = BloodRules.pillars_advance(direction == BlockFace.UP, occupants.size(), waits, cast.paid,
                    reversible, steps, cast.combo != null, sourceLane, owner instanceof RaiseEarth, state, impulse);
            waits = state[0];
            if (action == 0) return Result.STOP;
            if (action == 1) {
                if (occupants.stream().anyMatch(entity -> !EarthColumnGuard.canLift(owner, entity))
                        || !cast.pay(this)) return Result.STOP;
                for (Entity rider : occupants) {
                    var gate625 = BloodGate.EarthColumnShift_advance_gate2.observe(active());
                    if (gate625.probe == 2) gate625 = gate625.observe(plan.stream().allMatch(Change::matches));
                    if (gate625.probe == 3) gate625 = gate625.observe(push(rider, front, true));
                    if (gate625.accept()) return Result.STOP;
                }
                return Result.WAIT;
            }
            boolean opening = state[1] != 0;
            var gate626 = BloodGate.EarthColumnShift_advance_gate3.observe(cast.pay(this));
            if (gate626.probe == 2) gate626 = gate626.observe(active());
            if (gate626.accept()) return Result.STOP;
            // Stamina/cooldown and protection hooks may synchronously remove a cast or replace its terrain.
            var liveBranch299 = BloodGate.EarthColumnShift_advance_branch1.observe(opening);
            if (liveBranch299.probe == 2) liveBranch299 = liveBranch299.observe(prepare(front) == null);
            if (liveBranch299.probe == 3) liveBranch299 = liveBranch299.observe(plan.stream().allMatch(Change::matches));
            if (liveBranch299.probe == 4) liveBranch299 = liveBranch299.observe(EarthColumnGuard.occupants(front).isEmpty());
            if (liveBranch299.accept()) return Result.STOP;
            if (action == 2) {
                if (!install(plan)) return Result.STOP;
            } else {
                var liveBranch300 = BloodGate.EarthColumnShift_advance_branch2.observe(EarthColumnGuard.canShift(owner, leading, direction, mass.length));
                if (liveBranch300.probe == 2) liveBranch300 = liveBranch300.observe(active());
                if (liveBranch300.probe == 3) liveBranch300 = liveBranch300.observe(plan.stream().allMatch(Change::matches));
                if (liveBranch300.probe == 4) liveBranch300 = liveBranch300.observe(movePermanently(plan));
                if (liveBranch300.accept()) return Result.STOP;
            }
            if (state[2] != 0)
                com.projectsevenhavens.util.DynamicSources.remember(owner, leading, mass[0].getMaterial());
            for (int i = 0; i < mass.length; i++) {
                mass[i] = plan.get(i).after();
                kinds[i] = RaiseEarth.pillarMaterial(mass[i].getMaterial());
            }
            leading = front;
            destination = null;
            steps = state[3];
            if (state[4] > 0) {
                RaiseEarth column = (RaiseEarth) owner;
                for (int i = 0; i < state[4]; i++) {
                    Block block = front.getRelative(BlockFace.DOWN, i);
                    var move = EarthAbility.getMovedEarth().get(block);
                    var effectGate101 = BloodGate.EarthColumnShift_advance_effect1.observe(move != null);
                    if (effectGate101.probe == 2) effectGate101 = effectGate101.observe(mass[i].equals(block.getBlockData()));
                    if (effectGate101.accept())
                        cast.permanent.put(block, new Cast.RaisedCell(column, move, move.getTime(), mass[i]));
                }
            }
            if (reversible) {
                int sound = BloodRules.pillars_sound(owner.getRunningTicks(), owner.getNoiseReduction());
                if (sound < 0) throw new ArithmeticException("/ by zero");
                if (sound > 0) EarthAbility.playEarthbendingSound(front.getLocation());
            }
            double radius = impulse[1];
            for (Entity entity : front.getWorld().getNearbyEntities(BoundingBox.of(front.getLocation(), radius, radius, radius),
                    e -> e instanceof LivingEntity).stream().limit(state[5]).toList()) {
                if (!active()) break;
                var effectGate102 = BloodGate.EarthColumnShift_advance_effect2.observe(aligned(entity, front));
                if (effectGate102.probe == 2) effectGate102 = effectGate102.observe(EarthColumnGuard.canMove(owner, entity, direction == BlockFace.UP));
                if (effectGate102.accept())
                    push(entity, front, false);
            }
            return Result.MOVED;
        } finally {
            shifting = false;
        }
    }

    private boolean movePermanently(List<Change> plan) {
        Change cover = direction == BlockFace.UP ? plan.getFirst() : plan.getLast();
        if (cover.before().getMaterial() != Material.SNOW)
            return owner.moveEarth(leading, direction.getDirection(), mass.length, false);
        // The legacy mover can drop or carry a plant. Displace only the validated snow, without physics.
        Block cell = cover.cell();
        cell.setType(Material.AIR, false);
        boolean moved = false;
        try {
            var decision418 = BloodGate.EarthColumnShift_movePermanently_decision1.observe(cell.getType().isAir());
            if (decision418.probe == 2) decision418 = decision418.observe(active());
            if (decision418.probe == 3) decision418 = decision418.observe(owner.moveEarth(leading, direction.getDirection(), mass.length, false));
            moved = decision418.accept();
            return moved;
        } finally {
            if (!moved && TempBlock.loaded(cell) && cell.getType().isAir() && EarthColumnGuard.unclaimed(cell)
                    && plan.stream().allMatch(change -> change == cover || change.matches()))
                cell.setBlockData(cover.before(), false);
        }
    }

    private boolean aligned(Entity entity, Block front) {
        var at = entity.getLocation();
        var gate627 = BloodGate.EarthColumnShift_aligned_gate1.observe(at.getWorld() != front.getWorld());
        if (gate627.probe == 2) gate627 = gate627.observe(at.getBlockX() != front.getX());
        if (gate627.probe == 3) gate627 = gate627.observe(at.getBlockZ() != front.getZ());
        if (gate627.accept()) return false;
        BoundingBox box = entity.getBoundingBox();
        return BloodRules.pillars_aligned(front.getX(), front.getY(), front.getZ(), impulse[1],
                box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ());
    }

    private boolean push(Entity rider, Block front, boolean lifting) {
        int sign = direction.getModY();
        var before = rider.getLocation();
        return GeneralMethods.trySetVelocity(owner, rider, new Vector(0, impulse[0], 0), (affected, velocity) ->
                affected == rider && active() && rider.getWorld() == before.getWorld()
                && com.projectsevenhavens.util.BloodRules.stone_lift(velocity.getX(), velocity.getY(), velocity.getZ(), sign,
                        rider.getLocation().distanceSquared(before))
                && (lifting ? rider.getBoundingBox().overlaps(BoundingBox.of(front)) : aligned(rider, front))
                && EarthColumnGuard.canMove(owner, rider, sign > 0) && active());
    }

    private static final int[] LAYER_POLICY = new int[3];
    private static final long INSTALL_ORDER = BloodRules.terraincut_install(LAYER_POLICY);

    private int layerAction(Change change) {
        if (!layers.containsKey(change.cell())) return LAYER_POLICY[0];
        return LAYER_POLICY[change.before().equals(change.after()) ? 2 : 1];
    }

    private boolean install(List<Change> plan) {
        List<TempBlock> staged = new ArrayList<>(plan.size());
        List<TempBlock> covered = new ArrayList<>();
        boolean committed = false;
        try {
            for (long order = INSTALL_ORDER; order != 0; order >>>= 4) {
                int phase = (int) (order & 15);
                switch (phase) {
                    case BloodRules.TERRAINCUT_OP_STAGE -> {
                        for (Change change : plan) {
                            var gate628 = BloodGate.EarthColumnShift_install_gate1.observe(active());
                            if (gate628.probe == 2) gate628 = gate628.observe(change.matches());
                            if (gate628.accept()) return false;
                            var gate629 = BloodGate.EarthColumnShift_install_gate2.observe(layerAction(change) == phase);
                            if (gate629.probe == 2) gate629 = gate629.observe(EarthLayers.shift(owner, change.cell(), change.after(), staged, change.previous()));
                            if (gate629.accept()) return false;
                        }
                    }
                    case BloodRules.TERRAINCUT_OP_EXPOSED -> {
                        if (!active() || staged.stream().anyMatch(layer -> !layer.isExposed())) return false;
                    }
                    case BloodRules.TERRAINCUT_OP_RETAINED -> {
                        for (Change change : plan)
                            {
                                var liveBranch301 = BloodGate.EarthColumnShift_install_branch1.observe(layerAction(change) == phase);
                                if (liveBranch301.probe == 2) liveBranch301 = liveBranch301.observe(change.matches());
                                if (liveBranch301.accept()) return false;
                            }
                    }
                    case BloodRules.TERRAINCUT_OP_PUBLISH -> {
                        for (TempBlock layer : staged) {
                            TempBlock previous = layers.put(layer.getBlock(), layer);
                            if (previous != null) covered.add(previous);
                        }
                    }
                    case BloodRules.TERRAINCUT_OP_COMMIT -> committed = true;
                    case BloodRules.TERRAINCUT_OP_RETIRE -> EarthLayers.rollback(covered);
                    default -> throw new IllegalStateException("Unknown column transaction phase");
                }
            }
            return committed;
        } finally {
            if (!committed) EarthLayers.rollback(staged);
        }
    }

    void close() {
        if (closed) return;
        closed = true;
        var gate630 = BloodGate.EarthColumnShift_close_gate1.observe(direction == BlockFace.UP);
        if (gate630.probe == 2) gate630 = gate630.observe(layers.isEmpty());
        if (gate630.accept()) {
            int[] heights = new int[layers.size()];
            int pos = 0;
            for (TempBlock layer : layers.values()) heights[pos++] = layer.getBlock().getY();
            BloodRules.pillars_raised(leading.getY(), steps, heights);
            pos = 0;
            for (TempBlock layer : layers.values())
                {
                    var liveBranch302 = BloodGate.EarthColumnShift_close_branch1.observe(heights[pos++] != 0);
                    if (liveBranch302.probe == 2) liveBranch302 = liveBranch302.observe(layer.getBlockData().getMaterial().isSolid());
                    if (liveBranch302.accept()) cast.raised.add(layer);
                }
        }
        cast.finished.addAll(layers.values());
        layers.clear();
        cast.finish(duration);
    }

    private static BlockData harden(BlockData source, int kind) {
        return switch (kind) {
            case 1 -> Material.SANDSTONE.createBlockData();
            case 2 -> Material.RED_SANDSTONE.createBlockData();
            case 3 -> Material.STONE.createBlockData();
            case 4 -> {
                String name = source.getMaterial().name();
                Material concrete = name.endsWith("_CONCRETE_POWDER") ? Material.getMaterial(name.replace("_POWDER", "")) : null;
                yield concrete == null ? source : concrete.createBlockData();
            }
            default -> source;
        };
    }
}
