package com.projectsevenhavens.waterbending.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
    private static final double[] DRAW = new double[7];
    private static final int[] OPENING = new int[1];
    private static final double CONTACT_RADIUS = BloodRules.feeding_channel(DRAW, OPENING);
    private final double[] segment = new double[17];
    private final int[] rotation = new int[2];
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
    private int movement;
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
        var gate3065 = BloodGate.WaterIntake_returnFrom_gate1.observe(CastChecks.active(cast));
        if (gate3065.probe == 2) gate3065 = gate3065.observe(first.isExposed());
        if (gate3065.probe == 3) gate3065 = gate3065.observe(first.getAbility().orElse(null) != cast);
        if (gate3065.probe == 4) gate3065 = gate3065.observe(LIVE.containsKey(cast));
        if (gate3065.accept()) return false;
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
        return step(cast, source, source == null ? null : source.getLocation().add(DRAW[0], DRAW[1], DRAW[0]), destination, finish);
    }

    public static Status step(CoreAbility cast, Block source, Location start, Location destination, boolean finish) {
        var gate3066 = BloodGate.WaterIntake_step_gate1.observe(source == null);
        if (gate3066.probe == 2) gate3066 = gate3066.observe(CastChecks.active(cast));
        if (gate3066.probe == 3) gate3066 = gate3066.observe(CastChecks.permitted(cast, source.getLocation()));
        if (gate3066.probe == 4) gate3066 = gate3066.observe(CastChecks.permitted(cast, destination));
        if (gate3066.accept()) return blocked(cast);
        WaterIntake stream = LIVE.get(cast);
        if (stream == null) {
            Location surface = source.getLocation().add(DRAW[0], DRAW[1], DRAW[0]);
            for (int ops = OPENING[0]; ops != 0; ops >>>= 4) {
                boolean ready = switch (ops & 15) {
                    case BloodRules.FEEDING_OP_START -> CastChecks.permitted(cast, start);
                    case BloodRules.FEEDING_OP_RANGE -> !(start.distanceSquared(surface) > DRAW[6]);
                    case BloodRules.FEEDING_OP_DEPART -> WaterSpout.clearProjectilePath(surface,
                            start.clone().subtract(surface).toVector(), DRAW[2], source::equals);
                    case BloodRules.FEEDING_OP_LIVE -> CastChecks.active(cast);
                    default -> throw new IllegalStateException("Unknown intake departure check");
                };
                if (!ready) return blocked(cast);
            }
            stream = new WaterIntake(cast, source, start);
            LIVE.put(cast, stream);
        }
        // The first click and the next ability pass can share one world tick.
        boolean intact = stream.source.equals(source) && stream.intact();
        long now = intact ? source.getWorld().getGameTime() : 0;
        int route = BloodRules.feeding_step(intact, now, stream.moved);
        if (route < 0) return blocked(cast);
        if (route == 0) return Status.MOVING;
        stream.moved = now;
        stream.movement = route;
        stream.updated = CoreAbility.getCurrentTick();
        return stream.advance(destination, finish);
    }

    private Status advance(Location destination, boolean finish) {
        int status = BloodRules.finalingress_intake(position.getBlock().equals(source), source.getY(),
                position.getX(), position.getY(), position.getZ(), destination.getX(), destination.getY(),
                destination.getZ(), finish, segment);
        for (int i = 0; i < (int) segment[10]; i++) {
            int p = 4 + 3*i;
            if (!move(new Vector(segment[p], segment[p+1], segment[p+2]), p + 7)) return blocked(owner);
        }
        if (status == 0) return blocked(owner);
        if (status == BloodRules.LIQUID_OP_RELEASE) {
            release(owner);
            return CastChecks.active(owner) ? Status.ARRIVED : Status.BLOCKED;
        }
        var gate3067 = BloodGate.WaterIntake_advance_gate1.observe(occupy(position.getBlock()));
        if (gate3067.probe == 2) gate3067 = gate3067.observe(intact());
        if (gate3067.accept()) return blocked(owner);
        return status == BloodRules.LIQUID_OP_ARRIVE ? Status.ARRIVED : Status.MOVING;
    }

    private boolean move(Vector displacement, int headIndex) {
        Location next = position.clone();
        next.setX(segment[headIndex]);
        next.setY(segment[headIndex + 1]);
        next.setZ(segment[headIndex + 2]);
        for (int ops = movement; ops != 0; ops >>>= 4) {
            switch (ops & 15) {
                case BloodRules.FEEDING_OP_PERMITTED -> { if (!CastChecks.permitted(owner, next)) return false; }
                case BloodRules.FEEDING_OP_CORNER -> { if (GeneralMethods.crossesClosedCorner(position, next)) return false; }
                case BloodRules.FEEDING_OP_CLEAR -> {
                    if (!WaterSpout.clearProjectilePath(position, displacement, DRAW[2], source::equals)) return false;
                }
                case BloodRules.FEEDING_OP_SHIELD -> { if (AirShield.blocksAttack(owner, position, next)) return false; }
                case BloodRules.FEEDING_OP_OWNED -> { if (LIVE.get(owner) != this) return false; }
                case BloodRules.FEEDING_OP_HEAT -> {
                    Material type = next.getBlock().getType();
                    var gate3068 = BloodGate.WaterIntake_move_gate1.observe(type == Material.LAVA);
                    if (gate3068.probe == 2) gate3068 = gate3068.observe(type == Material.FIRE);
                    if (gate3068.probe == 3) gate3068 = gate3068.observe(type == Material.SOUL_FIRE);
                    if (gate3068.accept()) return false;
                }
                case BloodRules.FEEDING_OP_PLACE -> { position = next; return true; }
                default -> throw new IllegalStateException("Unknown water intake check");
            }
        }
        return false;
    }

    private boolean intact() {
        var decision1455 = BloodGate.WaterIntake_intact_decision1.observe(BloodRules.liquid_clock(CoreAbility.getCurrentTick(), created, updated, false));
        if (decision1455.probe == 2) decision1455 = decision1455.observe(CastChecks.active(owner));
        if (decision1455.probe == 3) decision1455 = decision1455.observe(CastChecks.permitted(owner, position));
        if (decision1455.accept()) return false;
        for (Cell cell : wake) {
            var gate3069 = BloodGate.WaterIntake_intact_gate1.observe(cell.layer != null);
            if (gate3069.probe == 2) gate3069 = gate3069.observe(cell.layer.isExposed());
            if (gate3069.probe == 3) gate3069 = gate3069.observe(CastChecks.permitted(owner, cell.block.getLocation()));
            // A hook can release the intake, clearing the list underneath the iterator.
            if (gate3069.accept() || LIVE.get(owner) != this) return false;
        }
        // The last permission hook can also cover an earlier cell of this three-cell wake.
        for (Cell cell : wake) if (cell.layer != null && !cell.layer.isExposed()) return false;
        return LIVE.get(owner) == this;
    }

    private TempBlock prepare(TempBlock layer) {
        return layer.setBendableSource(false).setCanSuffocate(false)
                .surface(ElementalPart.WATER_SCREEN, ignored -> owner.remove());
    }

    private boolean occupy(Block block) {
        int index = -1;
        for (int i = 0; i < wake.size(); i++) {
            if (wake.get(i).block.equals(block)) {
                index = i;
                break;
            }
        }
        var decision1456 = BloodGate.WaterIntake_occupy_decision1.observe(index < 0);
        if (decision1456.probe == 2) decision1456 = decision1456.observe(source.equals(block));
        boolean origin = decision1456.accept();
        var decision1457 = BloodGate.WaterIntake_occupy_decision2.observe(index < 0);
        if (decision1457.probe == 2) decision1457 = decision1457.observe(origin);
        if (decision1457.probe == 3) decision1457 = decision1457.observe(block.getType().isAir());
        boolean air = decision1457.accept();
        int action = BloodRules.liquid_wake(index, origin, air,
                air && (TempBlock.isTempBlock(block) || TempBlock.hasRecoveryRecord(block)), wake.size(), LEVELS.length, rotation);
        boolean trim = rotation[0] != 0;
        if (action < 0) return action == -2;
        Cell cell;
        if (action == BloodRules.LIQUID_OP_MOVE) {
            cell = wake.remove(rotation[1]);
        } else {
            TempBlock layer = null;
            if (action == BloodRules.LIQUID_OP_TERRAIN) {
                layer = prepare(new TempBlock(block, LEVELS[0], owner));
                var gate3070 = BloodGate.WaterIntake_occupy_gate1.observe(layer.isExposed());
                if (gate3070.probe == 2) gate3070 = gate3070.observe(LIVE.get(owner) != this);
                if (gate3070.accept()) {
                    WaterSourceVolume.releaseLayer(layer);
                    return false;
                }
            }
            cell = new Cell(block, layer);
        }
        wake.addFirst(cell);
        if (trim) WaterSourceVolume.releaseLayer(wake.removeLast().layer);
        for (int i = 0; i < wake.size(); i++) {
            TempBlock layer = wake.get(i).layer;
            if (layer == null) continue;
            if (!layer.isExposed()) return false;
            layer.setType(LEVELS[i]);
            var gate3071 = BloodGate.WaterIntake_occupy_gate2.observe(layer.isExposed());
            if (gate3071.probe == 2) gate3071 = gate3071.observe(layer.getBlockData().equals(LEVELS[i]));
            if (gate3071.accept()) return false;
        }
        publish();
        return true;
    }

    private static Location center(Block block) {
        return block.getLocation().add(DRAW[0], DRAW[0], DRAW[0]);
    }

    private void publish() {
        ContactFields.forget(owner, this);
        List<Location> points = new ArrayList<>(3);
        for (Cell cell : wake) if (cell.layer != null) points.add(center(cell.block));
        ContactFields.attach(owner, this, points, CONTACT_RADIUS);
    }

    @Override public ElementalPart material(CoreAbility cast, Location point) {
        var gate3072 = BloodGate.WaterIntake_material_gate1.observe(cast == owner);
        if (gate3072.probe == 2) gate3072 = gate3072.observe(LIVE.get(owner) == this);
        if (gate3072.probe == 3) gate3072 = gate3072.observe(BlockSource.loaded(point));
        if (gate3072.accept()) {
            Block block = point.getBlock();
            for (Cell cell : wake) {
                var liveBranch812 = BloodGate.WaterIntake_material_branch1.observe(cell.layer != null);
                if (liveBranch812.probe == 2) liveBranch812 = liveBranch812.observe(cell.block.equals(block));
                if (liveBranch812.accept()) return cell.layer.surface();
            }
        }
        return ElementalPart.NONE;
    }

    @Override public boolean breaksOn(Reaction rule) {
        return BloodRules.liquid_reaction(rule == Reaction.WATER_EXTINGUISHES_FIRE,
                rule == Reaction.COLD_FREEZES_WATER) != 0;
    }

    @Override public boolean accepts(Reaction rule, CoreAbility other, Location point) {
        var policy = BloodGate.WaterIntake_accepts;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> other.getPlayer() != owner.getPlayer();
                case 2 -> breaksOn(rule);
                case 3 -> material(owner, point) == ElementalPart.WATER_SCREEN;
                case 4 -> intact();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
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
            var decision1458 = BloodGate.WaterIntake_tick_decision1.observe(LIVE.get(stream.owner) == stream);
            if (decision1458.probe == 2) decision1458 = decision1458.observe(BloodRules.liquid_clock(now, stream.created, stream.updated, true));
            if (decision1458.probe == 3) decision1458 = decision1458.observe(stream.intact());
            if (decision1458.accept()) {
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
