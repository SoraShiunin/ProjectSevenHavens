package com.projectsevenhavens.earthbending;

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
            if (paying || !shift.active()) return false;
            if (paid) return true;
            paying = true;
            try {
                var owner = shift.owner;
                var profile = shift.profile;
                CoreAbility action = combo == null ? owner : combo;
                if (lane != null && (!profile.canBendIgnoreBinds(action) || profile.isOnCooldown(lane))) return false;
                if (!shift.active()) return false;
                if (combo == null ? !Stamina.spend(owner, false) : !Stamina.spendCombo(shift.caster, combo.getName())) return false;
                paid = true;
                if (lane != null) profile.addCooldown(lane, cooldown);
                if (!shift.active()) return false;
                if (combo == null) ChatUtil.castStarted(owner);
                return true;
            } finally {
                paying = false;
            }
        }

        private void finish(long duration) {
            if (--columns != 0) return;
            // A short wall section stays up while a taller sibling is still moving or waiting for riders.
            if (duration <= 0) EarthLayers.rollback(finished);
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
        for (int i = 0; i < depth; i++) {
            Block cell = leading.getRelative(direction.getOppositeFace(), i);
            mass[i] = cell.getBlockData();
            if (reversible && EarthLayers.settledSource(cell)) sources.put(cell, TempBlock.get(cell));
        }
        destination = leading.getRelative(direction).getBlockData();
        topCover = direction == BlockFace.DOWN
                ? EarthLayers.snowOver(owner, leading.getRelative(BlockFace.UP, depth - 1)) : null;
        cast.columns++;
    }

    boolean paid() { return cast.paid; }
    boolean complete() { return steps >= mass.length; }

    private boolean active() {
        return !closed && !owner.isRemoved() && owner.isStarted() && owner.getPlayer() == caster
                && caster.isOnline() && !caster.isDead() && profile != null && !profile.isPermaRemoved()
                && profile == owner.getBendingPlayer() && profile == BendingPlayer.getBendingPlayer(caster)
                && caster.getWorld() == leading.getWorld() && reversible == EarthAbility.isEarthRevertOn();
    }

    private List<Change> prepare(Block front) {
        var plan = new ArrayList<Change>(mass.length + 1);
        for (int i = 0; i <= mass.length; i++) {
            Block cell = front.getRelative(direction.getOppositeFace(), i);
            if (!EarthColumnGuard.canReadDryCell(owner, cell)) return null;
            if (i == 0) {
                if (direction == BlockFace.UP && steps == 0 ? !EarthLayers.openSurface(owner, cell) : !cell.isPassable()) return null;
                if (destination == null) destination = cell.getBlockData();
            } else if (!owner.isEarthbendable(cell)) return null;
            BlockData before = i == 0 ? destination : mass[i - 1];
            BlockData after = i == mass.length ? Material.AIR.createBlockData() : harden(mass[i]);
            TempBlock prior = steps == 0 ? sources.get(cell) : layers.get(cell);
            if (steps == 0 && prior != null && !EarthLayers.settledSource(cell)) return null;
            Change change = new Change(cell, before, after, prior);
            if (!change.matches() || i != 0 && !before.equals(after) && TempBlock.occupied(cell, after)) return null;
            plan.add(change);
        }
        if (direction == BlockFace.DOWN && steps == 0) {
            if (topCover == null || !topCover.matches(owner)) return null;
            if (topCover.before() != null)
                plan.add(new Change(topCover.cell(), topCover.before(), Material.AIR.createBlockData(), null));
        }
        return active() && plan.stream().allMatch(Change::matches) ? plan : null;
    }

    Result advance() {
        if (shifting) return Result.WAIT;
        if (!active() || complete()) return Result.STOP;
        shifting = true;
        try {
            Block front = leading.getRelative(direction);
            List<Change> plan = prepare(front);
            if (plan == null || !reversible && !EarthColumnGuard.canShift(owner, leading, direction, mass.length)) return Result.STOP;
            var occupants = EarthColumnGuard.occupants(front);
            if (!occupants.isEmpty()) {
                if (direction == BlockFace.DOWN || ++waits > 20 || occupants.size() > 128
                        || occupants.stream().anyMatch(entity -> !EarthColumnGuard.canLift(owner, entity))
                        || !cast.pay(this)) return Result.STOP;
                for (Entity rider : occupants) {
                    if (!active() || !plan.stream().allMatch(Change::matches) || !push(rider, front, true)) return Result.STOP;
                }
                return Result.WAIT;
            }
            boolean opening = !cast.paid;
            if (!cast.pay(this) || !active()) return Result.STOP;
            // Stamina/cooldown and protection hooks may synchronously remove a cast or replace its terrain.
            if (opening && prepare(front) == null || !plan.stream().allMatch(Change::matches)
                    || !EarthColumnGuard.occupants(front).isEmpty()) return Result.STOP;
            if (reversible) {
                if (!install(plan)) return Result.STOP;
            } else if (!EarthColumnGuard.canShift(owner, leading, direction, mass.length) || !active()
                    || !plan.stream().allMatch(Change::matches) || !movePermanently(plan)) return Result.STOP;
            if (opening && steps == 0 && reversible && cast.combo == null && cast.lane != null
                    && switch (cast.lane) {
                        case "RaiseEarthPillar", "CollapsePillar", "RaiseEarthWall", "CollapseWall" -> true;
                        default -> false;
                    })
                com.projectsevenhavens.util.DynamicSources.remember(owner, leading, mass[0].getMaterial());
            for (int i = 0; i < mass.length; i++) mass[i] = plan.get(i).after();
            leading = front;
            destination = null;
            steps++;
            if (!reversible && owner instanceof RaiseEarth column) {
                for (int i = 0; i < steps; i++) {
                    Block block = front.getRelative(BlockFace.DOWN, i);
                    var move = EarthAbility.getMovedEarth().get(block);
                    if (move != null && mass[i].equals(block.getBlockData()))
                        cast.permanent.put(block, new Cast.RaisedCell(column, move, move.getTime(), mass[i]));
                }
            }
            if (reversible && owner.getRunningTicks() % (2L + owner.getNoiseReduction()) == 0)
                EarthAbility.playEarthbendingSound(front.getLocation());
            for (Entity entity : front.getWorld().getNearbyEntities(BoundingBox.of(front.getLocation(), 1.75, 1.75, 1.75),
                    e -> e instanceof LivingEntity).stream().limit(128).toList()) {
                if (!active()) break;
                if (aligned(entity, front) && EarthColumnGuard.canMove(owner, entity, direction == BlockFace.UP))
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
            moved = cell.getType().isAir() && active() && owner.moveEarth(leading, direction.getDirection(), mass.length, false);
            return moved;
        } finally {
            if (!moved && TempBlock.loaded(cell) && cell.getType().isAir() && EarthColumnGuard.unclaimed(cell)
                    && plan.stream().allMatch(change -> change == cover || change.matches()))
                cell.setBlockData(cover.before(), false);
        }
    }

    private boolean aligned(Entity entity, Block front) {
        var at = entity.getLocation();
        return at.getWorld() == front.getWorld() && at.getBlockX() == front.getX() && at.getBlockZ() == front.getZ()
                && entity.getBoundingBox().overlaps(BoundingBox.of(front.getLocation(), 1.75, 1.75, 1.75));
    }

    private boolean push(Entity rider, Block front, boolean lifting) {
        int sign = direction.getModY();
        var before = rider.getLocation();
        return GeneralMethods.trySetVelocity(owner, rider, new Vector(0, .75 * sign, 0), (affected, velocity) ->
                affected == rider && active() && rider.getWorld() == before.getWorld()
                && rider.getLocation().distanceSquared(before) < 1e-6 && velocity.getX() == 0 && velocity.getZ() == 0
                && velocity.getY() * sign > 0 && velocity.getY() * sign <= .75
                && (lifting ? rider.getBoundingBox().overlaps(BoundingBox.of(front)) : aligned(rider, front))
                && EarthColumnGuard.canMove(owner, rider, sign > 0) && active());
    }

    private boolean install(List<Change> plan) {
        List<TempBlock> staged = new ArrayList<>(plan.size());
        boolean committed = false;
        try {
            for (Change change : plan) {
                if (!active() || !change.matches()) return false;
                if (layers.containsKey(change.cell()) && change.before().equals(change.after())) continue;
                if (!EarthLayers.shift(owner, change.cell(), change.after(), staged, change.previous())) return false;
            }
            if (!active() || staged.stream().anyMatch(layer -> !layer.isExposed())) return false;
            for (Change change : plan) {
                if (layers.containsKey(change.cell()) && change.before().equals(change.after()) && !change.matches()) return false;
            }
            // Retire covered handles only after the entire shift succeeded. TempBlock retains the
            // original state and persistent proof, so expiry never reveals an intermediate mass.
            List<TempBlock> covered = new ArrayList<>();
            for (TempBlock layer : staged) {
                TempBlock previous = layers.put(layer.getBlock(), layer);
                if (previous != null) covered.add(previous);
            }
            committed = true;
            EarthLayers.rollback(covered);
            return true;
        } finally {
            if (!committed) EarthLayers.rollback(staged);
        }
    }

    void close() {
        if (closed) return;
        closed = true;
        if (direction == BlockFace.UP) {
            int baseY = leading.getY() - steps;
            for (TempBlock layer : layers.values())
                if (layer.getBlock().getY() > baseY && layer.getBlockData().getMaterial().isSolid()) cast.raised.add(layer);
        }
        cast.finished.addAll(layers.values());
        layers.clear();
        cast.finish(duration);
    }

    private static BlockData harden(BlockData source) {
        return switch (source.getMaterial()) {
            case SAND -> Material.SANDSTONE.createBlockData();
            case RED_SAND -> Material.RED_SANDSTONE.createBlockData();
            case GRAVEL -> Material.STONE.createBlockData();
            default -> {
                String name = source.getMaterial().name();
                Material concrete = name.endsWith("_CONCRETE_POWDER") ? Material.getMaterial(name.replace("_POWDER", "")) : null;
                yield concrete == null ? source : concrete.createBlockData();
            }
        };
    }
}
