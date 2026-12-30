package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;

/** Three strips hinge around their far upper edge. Only the settled face becomes shared cover. */
public final class EarthFold extends EarthAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final String CONFIG = "Abilities.Earth.EarthFold.";
    private static final int ROTATION_TICKS = BloodTuning.Constant_EarthFold_ROTATION_TICKS;
    private record Tile(Block from, Block to, BlockData data, TempBlock prior, double arm) {}
    private final List<Tile> tiles = new ArrayList<>(9);
    private final List<BlockDisplay> displays = new ArrayList<>(9);
    private final List<TempBlock> changes = new ArrayList<>(18);
    private final Set<Entity> riders = new LinkedHashSet<>();
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double reach;
    @Attribute(Attribute.KNOCKBACK) private double launch;
    private int duration, frame;
    private final double[] arms = new double[9], offsets = new double[27];
    private final double[] radians = new double[ROTATION_TICKS];
    private Location origin;
    private Vector forward;
    private final int[] probes = new int[3];
    private final double[] axis = new double[7];
    private boolean settled;

    public EarthFold(Player player) {
        super(player);
        if (BloodGate.EarthFold_sneakEdge.observe(player.isSneaking()).accept()) return;
        CastChecks.open(this, () -> {
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_EarthFold_Cooldown));
            duration = CastChecks.ticks(CONFIG + "Duration", BloodTuning.Limit_EarthFold_Duration_Millis, BloodTuning.Limit_EarthFold_Duration_Cap);
            reach = CastChecks.number(CONFIG + "SelectRange", BloodTuning.Limit_EarthFold_SelectRange_Initial, BloodTuning.Limit_EarthFold_SelectRange_Min, BloodTuning.Limit_EarthFold_SelectRange_Max);
            launch = CastChecks.number(CONFIG + "Launch", BloodTuning.Limit_EarthFold_Launch_Initial, BloodTuning.Limit_EarthFold_Launch_Min, BloodTuning.Limit_EarthFold_Launch_Max);
            Block anchor = BlockSource.earthTarget(player, reach);
            if (anchor == null) return;
            long sequence = BloodRules.finaldigging_fold(anchor.getY(), player.getLocation().getBlockY());
            for (; sequence != 0; sequence >>>= 4) {
                switch ((int) (sequence & 15)) {
                    case BloodRules.FINALDIGGING_OP_PLAN -> {
                        forward = CastChecks.horizontal(player);
                        origin = anchor.getLocation().add(.5, .5, .5);
                        if (!plan(anchor)) return;
                    }
                    case BloodRules.FINALDIGGING_OP_START -> {
                        start(false);
                        if (!CastChecks.active(this)) return;
                    }
                    case BloodRules.FINALDIGGING_OP_LIFT -> { if (!prepare(anchor)) { remove(); return; } }
                    case BloodRules.FINALDIGGING_OP_COOL -> bPlayer.addCooldown(this);
                    case BloodRules.FINALDIGGING_OP_SOUND -> { if (!isRemoved()) playEarthbendingSound(origin); }
                    default -> { return; }
                }
            }
        });
    }

    private boolean plan(Block anchor) {
        double[] offsets = new double[9 * 6];
        int used = BloodRules.sphere_hinge(forward.getX(), forward.getZ(), Math.PI, origin.getY(), axis, radians, offsets, probes);
        if (used == 0) return false;
        forward = new Vector(axis[0], 0, axis[1]);
        for (int p = 0; p < used; p += 6) {
            Location from = anchor.getLocation().add(offsets[p], 0, offsets[p + 1]);
            Location to = anchor.getLocation().add(offsets[p + 2], offsets[p + 3], offsets[p + 4]);
            if (!BlockSource.loaded(from) || !BlockSource.loaded(to)) return false;
            Block block = from.getBlock();
            if (!validSource(block)) return false;
            tiles.add(new Tile(block, to.getBlock(), block.getBlockData(), TempBlock.get(block), offsets[p + 5]));
        }
        for (int i = 0; i < tiles.size(); i++) arms[i] = tiles.get(i).arm;
        return room(true);
    }

    private boolean validSource(Block block) {
        var policy = BloodGate.EarthFold_validSource;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> EarthColumnGuard.canReadDryCell(this, block);
                case 2 -> block.getType().isSolid();
                case 3 -> EarthPatch.canSelect(player, getName(), block);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean room(boolean collect) {
        int policy = BloodRules.earthform_room(collect, probes, axis);
        if (policy == 0) return false;
        int checks = policy >>> 12;
        if ((checks & BloodRules.EARTHFORM_OP_RESET) != 0) riders.clear();
        for (Tile tile : tiles) {
            int sweep = policy;
            for (int dy : probes) {
                int sample = sweep & 15;
                sweep >>>= 4;
                Location at = tile.from.getLocation().add(0, dy, 0);
                if (!BlockSource.loaded(at)) return false;
                Block space = at.getBlock();
                var gate638 = BloodGate.EarthFold_room_gate1.observe(EarthColumnGuard.canReadRisingCell(this, space));
                if (gate638.probe == 2) gate638 = gate638.observe(clear(space));
                if (gate638.accept()) return false;
                if (sample == BloodRules.EARTHFORM_OP_COLLECT) {
                    riders.addAll(EarthColumnGuard.occupants(space));
                    if (riders.size() > (int) axis[3]) return false;
                }
            }
        }
        if ((checks & BloodRules.EARTHFORM_OP_VERIFY) != 0) for (Entity rider : riders) {
            var gate639 = BloodGate.EarthFold_room_gate2.observe(Math.abs(rider.getBoundingBox().getMinY() - axis[4]) > axis[5]);
            if (gate639.probe == 2) gate639 = gate639.observe(EarthColumnGuard.canLift(this, rider));
            if (gate639.probe == 3) gate639 = gate639.observe(CastChecks.canMove(this, rider, impulse()));
            if (gate639.accept()) return false;
        }
        return !isRemoved();
    }

    private boolean clear(Block space) {
        Material m = space.getType();
        var decision423 = BloodGate.EarthFold_clear_decision1.observe(m.isAir());
        if (decision423.probe == 2) decision423 = decision423.observe(m == Material.SHORT_GRASS);
        if (decision423.probe == 3) decision423 = decision423.observe(m == Material.FERN);
        if (decision423.probe == 4) decision423 = decision423.observe(m == Material.DEAD_BUSH);
        return decision423.accept();
    }

    private Vector impulse() {
        double[] lift = new double[3];
        BloodRules.shape_lift(forward.getX(), forward.getZ(), launch, lift);
        return new Vector(lift[0], lift[1], lift[2]);
    }

    private boolean prepare(Block anchor) {
        return prepareFold(anchor, null);
    }

    private boolean prepareFold(Block anchor, Set<Entity> occupants) {
        for (int plan = BloodRules.earthform_prepare(occupants != null); plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.EARTHFORM_OP_ACTIVE -> { if (!CastChecks.active(this)) return false; }
                case BloodRules.EARTHFORM_OP_TARGET -> { if (!anchor.equals(BlockSource.earthTarget(player, reach))) return false; }
                case BloodRules.EARTHFORM_OP_SPACE -> { if (!room(true)) return false; }
                case BloodRules.EARTHFORM_OP_DISPLAYS -> {
                    for (Tile tile : tiles) {
                        var gate640 = BloodGate.EarthFold_prepareFold_gate1.observe(validSource(tile.from));
                        if (gate640.probe == 2) gate640 = gate640.observe(tile.data.equals(tile.from.getBlockData()));
                        if (gate640.probe == 3) gate640 = gate640.observe(TempBlock.get(tile.from) != tile.prior);
                        if (gate640.accept()) return false;
                        BlockDisplay display = MovingBlock.spawn(this, tile.from.getLocation().add(.5,.5,.5), tile.data, (float) axis[6]);
                        if (display == null) return false;
                        displays.add(display);
                    }
                }
                case BloodRules.EARTHFORM_OP_LIFT -> {
                    var group = new LinkedHashSet<>(riders);
                    return GeneralMethods.tryLiftGroup(this, group, impulse(),
                            (rider, lift) -> EarthColumnGuard.canLift(this, rider) && CastChecks.canMove(this, rider, lift),
                            () -> prepareFold(anchor, group));
                }
                case BloodRules.EARTHFORM_OP_OCCUPANTS -> {
                    if (!riders.equals(occupants)) return false;
                    riders.clear();
                }
                case BloodRules.EARTHFORM_OP_BORROW -> {
                    for (Tile tile : tiles) {
                        var gate641 = BloodGate.EarthFold_prepareFold_gate2.observe(validSource(tile.from));
                        if (gate641.probe == 2) gate641 = gate641.observe(EarthLayers.borrow(this, tile.from, tile.data, tile.prior, changes));
                        if (gate641.accept()) return false;
                    }
                }
                case BloodRules.EARTHFORM_OP_PAY -> { return CastChecks.pay(this); }
                default -> { return false; }
            }
        }
        return false;
    }

    @Override public void progress() {
        var gate642 = BloodGate.EarthFold_progress_gate1.observe(CastChecks.maintain(this, false));
        if (gate642.probe == 2) gate642 = gate642.observe(CastChecks.permitted(this, origin));
        if (gate642.accept()) { remove(); return; }
        double theta = frame < ROTATION_TICKS ? radians[frame] : 0;
        double[] turn = new double[6];
        int commands = BloodRules.sphere_fold(frame, duration, getRunningTicks(), settled,
                ROTATION_TICKS, forward.getX(), forward.getZ(), Math.cos(theta), Math.sin(theta), arms, offsets, turn);
        for (; commands != 0; commands >>>= 4) {
            switch (commands & 15) {
                case 1 -> remove();
                case 2 -> {
                    var gate643 = BloodGate.EarthFold_progress_gate2.observe(room(false));
                    if (gate643.probe == 2) gate643 = gate643.observe(changes.size() != tiles.size());
                    if (gate643.probe == 3) gate643 = gate643.observe(changes.stream().allMatch(TempBlock::isExposed));
                    if (gate643.accept()) {
                        remove();
                        return;
                    }
                }
                case 3 -> {
                    boolean draw = displayMotion.due();
                    frame += (int) turn[0];
                    var tilt = new Quaternionf().rotationAxis((float) theta, (float) turn[1], 0, (float) turn[2]);
                    float size = (float) axis[6];
                    for (int n = 0; n < tiles.size(); n++) {
                        Tile tile = tiles.get(n);
                        Location center = tile.from.getLocation().add(.5,.5,.5)
                                .add(offsets[3*n], offsets[3*n+1], offsets[3*n+2]);
                        BlockDisplay display = displays.get(n);
                        var decision424 = BloodGate.EarthFold_progress_decision1.observe(draw);
                        if (decision424.probe == 2) decision424 = decision424.observe(displayMotion.pose(n, display, center, size, size, size, tilt));
                        boolean publish = decision424.accept();
                        if (!MovingBlock.move(this, display, center, publish)) { remove(); return; }
                        if (publish) MovingBlock.pose(display, size, size, size, tilt);
                    }
                }
                case 4, 5 -> {
                    for (Tile tile : tiles) {
                        if (!EarthColumnGuard.occupants(tile.to).isEmpty()) {
                            frame += (int) turn[0];
                            if ((commands & 15) == 5) remove();
                            return;
                        }
                    }
                }
                case 6 -> {
                    for (Tile tile : tiles) {
                        var gate644 = BloodGate.EarthFold_progress_gate3.observe(EarthColumnGuard.canReadRisingCell(this, tile.to));
                        if (gate644.probe == 2) gate644 = gate644.observe(clear(tile.to));
                        if (gate644.probe == 3) gate644 = gate644.observe(EarthLayers.place(this, tile.to, tile.data, changes));
                        if (gate644.accept()) { remove(); return; }
                    }
                }
                case 7 -> {
                    for (int i = tiles.size(); i < changes.size(); i++) EarthLayers.settled(changes.get(i));
                }
                case 8 -> {
                    settled = true;
                    retireDisplays();
                }
                case 9 -> {
                    playEarthbendingSound(tiles.getFirst().to.getLocation());
                    for (Tile tile : tiles) origin.getWorld().spawnParticle(Particle.BLOCK, tile.to.getLocation().add(.5,.5,.5),
                            (int) turn[3], turn[4], turn[4], turn[4], turn[5], tile.data);
                }
            }
        }
    }

    private void retireDisplays() {
        for (BlockDisplay display : displays) display.remove();
        displays.clear();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            riders.clear();
            retireDisplays();
            EarthLayers.rollback(changes);
        }
    }

    // The chosen sheet carries its riders, including a player deliberately standing on it.
    @Override public boolean allowsSelfContact() { return com.projectsevenhavens.util.BloodCatalog.EarthFold.allowsSelfContact; }

    public boolean isSettled() {
        var policy = BloodGate.EarthFold_isSettled;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> settled;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public String getName() { return "EarthFold"; }
    @Override public Location getLocation() { return origin == null ? null : origin.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.EarthFold.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.EarthFold.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.EarthFold.isHarmlessAbility; }
}
