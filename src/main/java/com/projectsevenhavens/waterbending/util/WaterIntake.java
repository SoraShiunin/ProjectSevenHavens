package com.projectsevenhavens.waterbending.util;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.WaterSpout;

/**
 * An unpaid draw travels from the selected cell to the cast. The caller owns selection,
 * payment and handoff. This class owns only the advancing water and its two trailing cells.
 */
public final class WaterIntake implements ContactFields.Receiver {
    public enum Status { MOVING, ARRIVED, BLOCKED }

    private static final Map<CoreAbility, WaterIntake> LIVE = new IdentityHashMap<>();
    private static final double STEP = .5;
    private static final BlockData[] LEVELS = { Material.WATER.createBlockData(),
            GeneralMethods.getWaterData(7), GeneralMethods.getWaterData(6) };

    // Preserve gaps through natural water or vegetation so an old tail cannot be left behind.
    private record Cell(Block block, TempBlock layer) {}
    private final List<Cell> wake = new ArrayList<>(4);
    private final CoreAbility owner;
    private final Block source;
    private final long created = CoreAbility.getCurrentTick();
    private long updated = created;
    private long moved = Long.MIN_VALUE;
    private Location position;

    private WaterIntake(CoreAbility owner, Block source, Location start) {
        this.owner = owner;
        this.source = source;
        this.position = start.clone();
    }

    public static Location head(CoreAbility cast) {
        WaterIntake stream = LIVE.get(cast);
        return stream == null ? null : stream.position.clone();
    }

    /** The paid portion returning to a bottle already occupies a cell at the start. */
    static boolean returnFrom(WaterReturn cast, TempBlock first) {
        if (!CastChecks.active(cast) || !first.isExposed() || first.getAbility().orElse(null) != cast
                || LIVE.containsKey(cast)) return false;
        Block origin = first.getBlock();
        WaterIntake stream = new WaterIntake(cast, origin, center(origin));
        LIVE.put(cast, stream);
        stream.wake.add(new Cell(origin, stream.prepare(first)));
        stream.publish();
        return true;
    }

    static TempBlock headLayer(CoreAbility cast) {
        WaterIntake stream = LIVE.get(cast);
        return stream == null || stream.wake.isEmpty() ? null : stream.wake.getFirst().layer;
    }

    public static Status step(CoreAbility cast, Block source, Location destination) {
        return step(cast, source, destination, true);
    }

    /** Keep the water at an intermediate waypoint when finish is false. */
    public static Status step(CoreAbility cast, Block source, Location destination, boolean finish) {
        return step(cast, source, source == null ? null : source.getLocation().add(.5, .92, .5), destination, finish);
    }

    public static Status step(CoreAbility cast, Block source, Location start, Location destination, boolean finish) {
        if (source == null || !CastChecks.active(cast) || !CastChecks.permitted(cast, source.getLocation())
                || !CastChecks.permitted(cast, destination)) return blocked(cast);
        WaterIntake stream = LIVE.get(cast);
        if (stream == null) {
            Location surface = source.getLocation().add(.5, .92, .5);
            if (!CastChecks.permitted(cast, start) || start.distanceSquared(surface) > 1
                    || !WaterSpout.clearProjectilePath(surface, start.clone().subtract(surface).toVector(), .025, source::equals)
                    || !CastChecks.active(cast)) return blocked(cast);
            stream = new WaterIntake(cast, source, start);
            LIVE.put(cast, stream);
        }
        if (!stream.source.equals(source) || !stream.intact()) return blocked(cast);
        // A click can open this stream between two ability passes. The ability counter
        // has already advanced then, so use the world's tick to deduplicate movement.
        long now = source.getWorld().getGameTime();
        if (stream.moved == now) return Status.MOVING;
        stream.moved = now;
        stream.updated = CoreAbility.getCurrentTick();
        return stream.advance(destination, finish);
    }

    private Status advance(Location destination, boolean finish) {
        double remaining = STEP;
        // Emerge before crossing the lip of a shallow pond, even on a long, flat pull.
        double lip = source.getY() + 1.06;
        if (position.getBlock().equals(source) && position.getY() < lip && destination.getY() >= lip) {
            double up = Math.min(remaining, lip - position.getY());
            if (!move(new Vector(0, up, 0))) return blocked(owner);
            remaining -= up;
        }
        Vector delta = destination.toVector().subtract(position.toVector());
        double distance = delta.length();
        if (!Double.isFinite(distance) || distance > 128) return blocked(owner);
        boolean reached = distance <= remaining + 1e-8;
        if (distance > 1e-8 && remaining > 1e-8 && !move(reached ? delta : delta.multiply(remaining / distance)))
            return blocked(owner);
        if (reached && finish) {
            release(owner);
            return CastChecks.active(owner) ? Status.ARRIVED : Status.BLOCKED;
        }
        if (!occupy(position.getBlock()) || !intact()) return blocked(owner);
        return reached ? Status.ARRIVED : Status.MOVING;
    }

    private boolean move(Vector displacement) {
        Location next = position.clone().add(displacement);
        if (!CastChecks.permitted(owner, next) || GeneralMethods.crossesClosedCorner(position, next)
                || !WaterSpout.clearProjectilePath(position, displacement, .025, source::equals)
                || AirShield.blocksAttack(owner, position, next) || LIVE.get(owner) != this) return false;
        Material type = next.getBlock().getType();
        if (type == Material.LAVA || type == Material.FIRE || type == Material.SOUL_FIRE) return false;
        position = next;
        return true;
    }

    private boolean intact() {
        if (CoreAbility.getCurrentTick() - created > 260 || !CastChecks.active(owner)
                || !CastChecks.permitted(owner, position)) return false;
        for (Cell cell : wake) {
            if (cell.layer != null && (!cell.layer.isExposed()
                    || !CastChecks.permitted(owner, cell.block.getLocation()))) return false;
        }
        return LIVE.get(owner) == this;
    }

    private TempBlock prepare(TempBlock layer) {
        return layer.setBendableSource(false).setCanSuffocate(false)
                .surface(ElementalPart.WATER_SCREEN, ignored -> owner.remove());
    }

    private boolean occupy(Block block) {
        if (!wake.isEmpty() && wake.getFirst().block.equals(block)) return true;
        Cell cell = null;
        for (int i = 0; i < wake.size(); i++) {
            if (wake.get(i).block.equals(block)) {
                cell = wake.remove(i);
                break;
            }
        }
        if (cell == null) {
            TempBlock layer = null;
            // Do not drain, overwrite or claim the source, somebody else's layer or natural water.
            if (!source.equals(block) && block.getType().isAir()) {
                if (TempBlock.isTempBlock(block) || TempBlock.hasRecoveryRecord(block)) return false;
                layer = prepare(new TempBlock(block, LEVELS[0], owner));
                if (!layer.isExposed() || LIVE.get(owner) != this) {
                    WaterSourceVolume.releaseLayer(layer);
                    return false;
                }
            }
            cell = new Cell(block, layer);
        }
        wake.addFirst(cell);
        if (wake.size() > LEVELS.length) WaterSourceVolume.releaseLayer(wake.removeLast().layer);
        for (int i = 0; i < wake.size(); i++) {
            TempBlock layer = wake.get(i).layer;
            if (layer == null) continue;
            if (!layer.isExposed()) return false;
            layer.setType(LEVELS[i]);
            if (!layer.isExposed() || !layer.getBlockData().equals(LEVELS[i])) return false;
        }
        publish();
        return true;
    }

    private static Location center(Block block) {
        return block.getLocation().add(.5, .5, .5);
    }

    private void publish() {
        ContactFields.forget(owner, this);
        List<Location> points = new ArrayList<>(3);
        for (Cell cell : wake) if (cell.layer != null) points.add(center(cell.block));
        ContactFields.attach(owner, this, points, Math.sqrt(.75));
    }

    @Override public ElementalPart material(CoreAbility cast, Location point) {
        if (cast == owner && LIVE.get(owner) == this && BlockSource.loaded(point)) {
            Block block = point.getBlock();
            for (Cell cell : wake) if (cell.layer != null && cell.block.equals(block)) return cell.layer.surface();
        }
        return ElementalPart.NONE;
    }

    @Override public boolean breaksOn(Reaction rule) {
        return rule == Reaction.WATER_EXTINGUISHES_FIRE || rule == Reaction.COLD_FREEZES_WATER;
    }

    @Override public boolean accepts(Reaction rule, CoreAbility other, Location point) {
        return other.getPlayer() != owner.getPlayer() && breaksOn(rule)
                && material(owner, point) == ElementalPart.WATER_SCREEN && intact();
    }

    @Override public boolean receive(Reaction rule, CoreAbility other, Location point) {
        if (!accepts(rule, other, point)) return false;
        owner.remove();
        point.getWorld().spawnParticle(rule == Reaction.COLD_FREEZES_WATER ? Particle.SNOWFLAKE : Particle.CLOUD,
                point, 7, .18, .18, .18, .035);
        return true;
    }

    /** Discard abandoned draws, including casts paused by an invalid player or a lost chunk. */
    public static void tick() {
        long now = CoreAbility.getCurrentTick();
        for (WaterIntake stream : List.copyOf(LIVE.values())) {
            if (LIVE.get(stream.owner) == stream && (now - stream.updated > 4 || !stream.intact())) {
                release(stream.owner);
                if (!stream.owner.isRemoved()) stream.owner.remove();
            }
        }
    }

    private static Status blocked(CoreAbility cast) {
        release(cast);
        return Status.BLOCKED;
    }

    public static void release(CoreAbility owner) {
        WaterIntake stream = LIVE.remove(owner);
        if (stream == null) return;
        ContactFields.forget(owner, stream);
        for (Cell cell : stream.wake) WaterSourceVolume.releaseLayer(cell.layer);
        stream.wake.clear();
    }

    public static void clear() {
        for (CoreAbility owner : List.copyOf(LIVE.keySet())) release(owner);
    }
}
