package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
import com.projectsevenhavens.waterbending.util.ParcelBottle;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterReturn;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;

/** Carry a single existing drop. Never remove the drop, copy its stack or put it in an inventory. */
public final class TideParcel extends WaterAbility implements ContactFields.Receiver {
    private static final NamespacedKey GRAVITY = new NamespacedKey("projectsevenhavens", "parcel_gravity");
    private static final Map<UUID, TideParcel> HELD = new HashMap<>();
    private record Mark(WaterSourceVolume.Selection selected, int slot, long until) {}
    private static final Map<UUID, Mark> MARKS = new HashMap<>();
    private static final int DRAW = WaterSourceVolume.finiteUnits(2);
    // Let a moving drop lead the stream briefly, but never chase it indefinitely.
    private static final int MAX_GATHER_TICKS = BloodTuning.Constant_TideParcel_MAX_GATHER_TICKS;
    private World world;
    private Item item;
    private Block source;
    private WaterSourceVolume.Selection selected;
    private ParcelBottle bottle;
    private Location intake;
    private long heldSince;
    private double select, grabRange, controlSquared, motionLimit, reach, speed, launch, streamSpeed, travelled;
    private final double[] step = new double[6];
    private int search, duration, points, capacity, markTicks, sourceBudget, pickupDelay;
    private boolean animation, paid, steering, closing;

    public TideParcel(Player player) {
        super(player);
        CastChecks.open(this, this::acquire);
    }

    private void acquire() {
        world = player.getWorld();
        double[] stats = {Wilds.number(this, "select-range", BloodTuning.Wilds_TideParcel_SelectRange), Wilds.number(this, "control-range", BloodTuning.Wilds_TideParcel_ControlRange),
                Wilds.number(this, "hold-distance", BloodTuning.Wilds_TideParcel_HoldDistance), Wilds.number(this, "speed", BloodTuning.Wilds_TideParcel_Speed),
                Wilds.number(this, "launch-speed", BloodTuning.Wilds_TideParcel_LaunchSpeed), Wilds.number(this, "stream-speed", BloodTuning.Wilds_TideParcel_StreamSpeed), 0, 0, 0};
        int[] counts = {Wilds.ticks(this, "water-search", BloodTuning.Wilds_TideParcel_WaterSearch), Wilds.ticks(this, "duration", BloodTuning.Wilds_TideParcel_Duration),
                Wilds.ticks(this, "trail-points", BloodTuning.Wilds_TideParcel_TrailPoints), 0, 0, 0, 0};
        BloodRules.harvest_parcel(stats, counts);
        select = stats[0];
        grabRange = stats[6];
        controlSquared = stats[7];
        motionLimit = stats[8];
        capacity = counts[3];
        markTicks = counts[4];
        sourceBudget = counts[5];
        pickupDelay = counts[6];
        reach = stats[2];
        speed = stats[3];
        launch = stats[4];
        streamSpeed = stats[5];
        search = counts[0];
        duration = counts[1];
        points = counts[2];
        animation = Wilds.flag(this, "water-animation", BloodTuning.Wilds_TideParcel_WaterAnimation);

        Mark previous = MARKS.remove(player.getUniqueId());
        if (previous != null) com.projectsevenhavens.util.SourceFocus.forget(player);
        if (HELD.size() >= capacity) return;
        item = aimed(true);
        if (item == null) {
            mark();
            return;
        }
        if (!visible()) return;
        recover(item);
        if (item.getPersistentDataContainer().has(GRAVITY)) return;
        source = supply(previous);
        if (source == null) {
            var decision1196 = BloodGate.TideParcel_acquire_decision1.observe(Wilds.flag(this, "allow-bottles", BloodTuning.Wilds_TideParcel_AllowBottles));
            if (decision1196.probe == 2) decision1196 = decision1196.observe(WaterReturn.hasWaterBottle(player));
            if (decision1196.accept()) {
                WaterSourceVolume.missingSource(this, select);
                return;
            }
            bottle = new ParcelBottle(player);
            intake = hand();
            intake.setY(Math.max(intake.getY(), intake.getBlockY() + .3));
        } else {
            selected = WaterSourceVolume.Selection.capture(source);
            intake = startPoint(source);
        }
        start(false);
        var gate2503 = BloodGate.TideParcel_acquire_gate1.observe(CastChecks.active(this));
        if (gate2503.probe == 2) gate2503 = gate2503.observe(available());
        if (gate2503.probe == 3) gate2503 = gate2503.observe(stillSelected());
        if (gate2503.probe == 4) gate2503 = gate2503.observe(source != null);
        if (gate2503.probe == 5) gate2503 = gate2503.observe(selected.matches(source));
        if (gate2503.probe == 6) gate2503 = gate2503.observe(canGather(source));
        if (gate2503.accept()) {
            remove();
            return;
        }
    }

    /** A moving intake has no claim on the drop. It can still fall, merge or be picked up. */
    private boolean available() {
        var policy = BloodGate.TideParcel_available;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> PhysicalObjects.loose(item);
                case 2 -> item.getPersistentDataContainer().has(GRAVITY);
                case 3 -> visible();
                case 4 -> CastChecks.permitted(this, item.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void take() {
        try {
            for (long plan = BloodRules.harvest_claim(source != null); plan != 0; plan >>>= 4) {
                switch ((int) plan & 15) {
                    case BloodRules.HARVEST_OP_AVAILABLE -> { if (!available()) return; }
                    case BloodRules.HARVEST_OP_ARC -> { if (arc(hand(), tip()) == null) return; }
                    case BloodRules.HARVEST_OP_MATCH -> { var liveBranch798 = BloodGate.TideParcel_take_branch1.observe(selected.matches(source));
                    if (liveBranch798.probe == 2) liveBranch798 = liveBranch798.observe(canGather(source));
                    if (liveBranch798.accept()) return; }
                    case BloodRules.HARVEST_OP_ACTIVE -> { if (!CastChecks.active(this)) return; }
                    case BloodRules.HARVEST_OP_CLAIM -> {
                        var gate2504 = BloodGate.TideParcel_take_gate1.observe(HELD.size() >= capacity);
                        if (gate2504.probe == 2) gate2504 = gate2504.observe(PhysicalObjects.loose(item));
                        if (gate2504.probe == 3) gate2504 = gate2504.observe(HELD.putIfAbsent(item.getUniqueId(), this) != null);
                        if (gate2504.accept()) return;
                        PhysicalObjects.manage(item);
                    }
                    case BloodRules.HARVEST_OP_SUSPEND -> { if (!suspend()) return; }
                    case BloodRules.HARVEST_OP_BOTTLE -> paid = bottle.draw(this::commit);
                    case BloodRules.HARVEST_OP_DRAW -> paid = WaterSourceVolume.draw(this, source, DRAW, this::commit);
                    case BloodRules.HARVEST_OP_HOLD -> {
                        if (!paid) return;
                        heldSince = getCurrentTick();
                    }
                    case BloodRules.HARVEST_OP_COOLDOWN -> { if (getCooldown() > 0) bPlayer.addCooldown(this); }
                }
            }
        } finally {
            var effectGate474 = BloodGate.TideParcel_take_effect1.observe(paid);
            if (effectGate474.probe == 2) effectGate474 = effectGate474.observe(isRemoved());
            if (effectGate474.accept()) remove();
        }
    }

    private Item aimed(boolean eligibleOnly) {
        Location eye = GeneralMethods.getBendingEye(player);
        double distance = BlockSource.openReach(eye, eye.getDirection(), eligibleOnly ? grabRange : select);
        if (distance <= 0) return null;
        var hit = world.rayTraceEntities(eye, eye.getDirection(), distance, .35,
                entity -> entity instanceof Item drop && (!eligibleOnly || PhysicalObjects.loose(drop) && eligible(drop)));
        return hit != null && hit.getHitEntity() instanceof Item drop ? drop : null;
    }

    /** A separate tap marks finite terrain. Even an unavailable drop occludes the ground behind it. */
    private void mark() {
        Block cell = BlockSource.aimed(player, select);
        var gate2505 = BloodGate.TideParcel_mark_gate1.observe(cell == null);
        if (gate2505.probe == 2) gate2505 = gate2505.observe(MARKS.size() >= capacity);
        if (gate2505.probe == 3) gate2505 = gate2505.observe(WaterSourceVolume.isFinite(this, cell));
        if (gate2505.probe == 4) gate2505 = gate2505.observe(TempBlock.owns(cell));
        if (gate2505.probe == 5) gate2505 = gate2505.observe(aimed(false) != null);
        if (gate2505.probe == 6) gate2505 = gate2505.observe(CastChecks.permitted(this, cell.getLocation()));
        if (gate2505.probe == 7) gate2505 = gate2505.observe(WaterSourceVolume.canSelect(this, cell, DRAW));
        if (gate2505.accept()) return;
        MARKS.put(player.getUniqueId(), new Mark(WaterSourceVolume.Selection.capture(cell),
                player.getInventory().getHeldItemSlot(), BloodRules.finalnetting_mark(true, getCurrentTick(), markTicks, 0, 0, 0, 0)));
        com.projectsevenhavens.util.SourceFocus.water(player, cell, cell.getType(), markTicks);
        ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.POSITIVE,
                "Source marked for 3s. Release, then hold Sneak on a drop."), player);
    }

    static void forgetMark(Player player) { MARKS.remove(player.getUniqueId()); }
    static void clearMarks() { MARKS.clear(); }
    static void expireMarks() {
        if (MARKS.isEmpty()) return;
        long[] deadlines = new long[MARKS.size()];
        int index = 0;
        for (Mark mark : MARKS.values()) deadlines[index++] = mark.until();
        if (BloodRules.finalnetting_marks(getCurrentTick(), deadlines) == 0) return;
        var marks = MARKS.values().iterator();
        for (long expired : deadlines) {
            marks.next();
            if (expired != 0) marks.remove();
        }
    }

    private boolean stillSelected() {
        Location eye = GeneralMethods.getBendingEye(player);
        double distance = BlockSource.openReach(eye, eye.getDirection(), grabRange);
        var decision1197 = BloodGate.TideParcel_stillSelected_decision1.observe(distance > 0);
        if (decision1197.probe == 2) decision1197 = decision1197.observe(item.getBoundingBox().expand(.35) .rayTrace(eye.toVector(), eye.getDirection(), distance) != null);
        return decision1197.accept();
    }

    private boolean eligible(Item drop) {
        var policy = BloodGate.TideParcel_eligible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> drop.isValid();
                case 2 -> drop.isDead();
                case 3 -> drop.getWorld() == world;
                case 4 -> player.getWorld() == world;
                case 5 -> drop.getOwner() == null;
                case 6 -> drop.getOwner().equals(player.getUniqueId());
                case 7 -> drop.hasMetadata("BendingImmunity");
                case 8 -> drop.hasMetadata("BendingMovementImmunity");
                case 9 -> drop.isInsideVehicle();
                case 10 -> drop.getPassengers().isEmpty();
                case 11 -> player.canSee(drop);
                case 12 -> drop.getLocation().distanceSquared(player.getLocation()) <= controlSquared;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean visible() {
        var policy = BloodGate.TideParcel_visible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> eligible(item);
                case 2 -> SourceExit.clear(this, GeneralMethods.getBendingEye(player), item.getLocation().add(0, .24, 0), .15);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean valid() {
        var policy = BloodGate.TideParcel_valid;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> HELD.get(item.getUniqueId()) == this;
                case 2 -> eligible(item);
                case 3 -> CastChecks.permitted(this, item.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean commit() {
        var policy = BloodGate.TideParcel_commit;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> valid();
                case 2 -> visible();
                case 3 -> item.hasGravity();
                case 4 -> CastChecks.pay(this);
                case 5 -> CastChecks.active(this);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean suspend() {
        var data = item.getPersistentDataContainer();
        if (data.has(GRAVITY)) return false;
        data.set(GRAVITY, PersistentDataType.BYTE, (byte) (item.hasGravity() ? 1 : 0));
        item.setGravity(false);
        return !item.hasGravity();
    }

    static TideParcel holder(Item drop) { return HELD.get(drop.getUniqueId()); }

    /** If the server stopped during a hold, the saved item carries only the prior gravity flag. */
    static void recover(Item drop) {
        if (holder(drop) != null) return;
        var data = drop.getPersistentDataContainer();
        if (!data.has(GRAVITY, PersistentDataType.BYTE)) return;
        Byte flag = data.get(GRAVITY, PersistentDataType.BYTE);
        if (flag == null) return;
        for (int ops = BloodRules.feeding_gravity(flag); ops != 0; ops >>>= 4) {
            switch (ops & 15) {
                case BloodRules.FEEDING_OP_OBSERVE -> drop.hasGravity();
                case BloodRules.FEEDING_OP_RESTORE -> { if (!drop.hasGravity()) drop.setGravity(true); }
                case BloodRules.FEEDING_OP_CONFIRM -> { if (!drop.hasGravity()) return; }
                case BloodRules.FEEDING_OP_FORGET -> data.remove(GRAVITY);
                default -> throw new IllegalStateException("Unknown parcel recovery step");
            }
        }
    }

    private boolean near(Block cell, Location point) {
        return BloodRules.tidepool_near(cell.getX(), cell.getY(), cell.getZ(), point.getBlockX(), point.getBlockY(), point.getBlockZ(), search);
    }

    private Location startPoint(Block cell) {
        // Emerge above the bank before crossing dry ground. Submerged drops can draw underwater.
        return cell.isPassable() && (item == null || tip().getY() < cell.getY() + 1)
                ? cell.getLocation().add(.5, .92, .5) : SourceExit.outside(cell, BlockFace.UP, .04);
    }

    private boolean canGather(Block cell) {
        var policy = BloodGate.TideParcel_canGather;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isRemoved();
                case 2 -> near(cell, item.getLocation());
                case 3 -> near(cell, player.getLocation());
                case 4 -> CastChecks.permitted(this, cell.getLocation());
                case 5 -> TempBlock.owns(cell);
                case 6 -> WaterSourceVolume.canDraw(this, cell, DRAW);
                case 7 -> SourceExit.clear(this, startPoint(cell), tip(), .04);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private Block supply(Mark previous) {
        // The aimed item selects nearby reusable water. Never dry a player's lawn merely for standing on it.
        for (Location point : List.of(item.getLocation(), player.getLocation())) {
            List<Block> candidates = new ArrayList<>();
            int[] columns = new int[4 * 11 * 11];
            int end = BloodRules.tidepool_columns(point.getBlockX(), point.getBlockY(), point.getBlockZ(),
                    search, search, search, world.getMinHeight(), world.getMaxHeight(), columns);
            for (int i = 0; i < end; i += 4) {
                int bx = columns[i], bz = columns[i+1];
                if (!world.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                for (int y = columns[i+2]; y <= columns[i+3]; y++) {
                    Block cell = world.getBlockAt(bx, y, bz);
                    var effectGate475 = BloodGate.TideParcel_supply_effect1.observe(cell.getType() == Material.WATER);
                    if (effectGate475.probe == 2) effectGate475 = effectGate475.observe(cell.getType() == Material.BUBBLE_COLUMN);
                    if (effectGate475.probe == 3) effectGate475 = effectGate475.observe(WaterSourceVolume.isIceMaterial(cell.getType()));
                    if (effectGate475.probe == 4) effectGate475 = effectGate475.observe(WaterSourceVolume.isFinite(this, cell));
                    if (effectGate475.accept())
                        candidates.add(cell);
                }
            }
            if (candidates.isEmpty()) continue;
            int[] cells = new int[candidates.size() * 3];
            int[] order = new int[candidates.size()];
            int k = 0;
            for (Block cell : candidates) {
                cells[k++] = cell.getX();
                cells[k++] = cell.getY();
                cells[k++] = cell.getZ();
            }
            int ranked = BloodRules.flood_rank(point.getX(), point.getY(), point.getZ(), cells, order, new double[order.length]);
            for (int i = 0; i < ranked; i++) {
                Block candidate = candidates.get(order[i]);
                if (canGather(candidate)) return candidate;
            }
        }
        // The current sneak ray selects the drop, never the block under or beyond it.
        int budget = sourceBudget;
        if (previous != null) {
            int held = player.getInventory().getHeldItemSlot();
            budget = (int) BloodRules.finalnetting_mark(false, getCurrentTick(), 0, previous.until(), previous.slot(), held, sourceBudget);
        }
        if (budget < 0) {
            budget = -budget;
            Block cell = previous.selected().source();
            var gate2506 = BloodGate.TideParcel_supply_gate1.observe(cell.getWorld() == world);
            if (gate2506.probe == 2) gate2506 = gate2506.observe(previous.selected().matches(cell));
            if (gate2506.probe == 3) gate2506 = gate2506.observe(DynamicSources.visible(GeneralMethods.getBendingEye(player), cell, select));
            if (gate2506.probe == 4) gate2506 = gate2506.observe(canGather(cell));
            if (gate2506.accept()) return cell;
        }
        return DynamicSources.next(this, select, budget, this::canGather);
    }

    private Location tip() { return item.getLocation().add(0, .15, 0); }
    private Location hand() { return GeneralMethods.getBendingEye(player).subtract(0, .35, 0); }

    private record Stream(Location origin, Vector delta, double length, double rise) {
        Location point(double fraction) {
            double[] sample = {fraction, 0, 0};
            plan(sample);
            return point(sample, 0);
        }

        void plan(double[] samples) {
            for (int i = 0; i < samples.length; i += 3) samples[i+1] = Math.sin(Math.PI * samples[i]);
            BloodRules.tidepool_curve(origin.getX(), origin.getY(), origin.getZ(), delta.getX(), delta.getY(),
                    delta.getZ(), rise, samples);
        }

        Location point(double[] samples, int index) {
            Location at = origin.clone();
            at.setX(samples[index]);
            at.setY(samples[index+1]);
            at.setZ(samples[index+2]);
            return at;
        }
    }

    /** Test exactly the curved route that is about to be drawn. Under a low roof use a straight stream. */
    private Stream arc(Location start, Location end) {
        var gate2507 = BloodGate.TideParcel_arc_gate1.observe(start.getWorld() != world);
        if (gate2507.probe == 2) gate2507 = gate2507.observe(end.getWorld() != world);
        if (gate2507.probe == 3) gate2507 = gate2507.observe(CastChecks.permitted(this, start));
        if (gate2507.probe == 4) gate2507 = gate2507.observe(CastChecks.permitted(this, end));
        if (gate2507.accept()) return null;
        Vector delta = end.toVector().subtract(start.toVector());
        double[] arc = new double[2];
        int samples = BloodRules.flood_arc(delta.getX(), delta.getY(), delta.getZ(), arc);
        if (samples < 0) return null;
        double length = arc[0];
        Stream stream = new Stream(start, delta, length, arc[1]);
        double[] path = new double[3 * (samples + 1)];
        for (int i = 0; i <= samples; i++) path[i*3] = i / (double) samples;
        stream.plan(path);
        for (int i = 0; i < path.length; i += 3) {
            Location at = stream.point(path, i);
            var gate2508 = BloodGate.TideParcel_arc_gate2.observe(CastChecks.permitted(this, at));
            if (gate2508.probe == 2) gate2508 = gate2508.observe(GeneralMethods.projectileClear(world, at.toVector(), .04));
            if (gate2508.accept()) {
                return SourceExit.clear(this, start, end, .04) ? new Stream(start, delta, length, 0) : null;
            }
        }
        return stream;
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.TideParcel_consumesSustainedStamina.observe(paid).accept(); }

    private void gather() {
        var gate2509 = BloodGate.TideParcel_gather_gate1.observe(Stamina.canAffordActivation(player, this));
        if (gate2509.probe == 2) gate2509 = gate2509.observe(available());
        if (gate2509.probe == 3) gate2509 = gate2509.observe(source != null);
        if (gate2509.probe == 4) gate2509 = gate2509.observe(selected.matches(source));
        if (gate2509.probe == 5) gate2509 = gate2509.observe(CastChecks.permitted(this, source.getLocation()));
        if (gate2509.accept()) {
            remove();
            return;
        }
        switch (WaterIntake.step(this, source == null ? intake.getBlock() : source, intake, tip(), true)) {
            case MOVING -> { }
            case BLOCKED -> remove();
            case ARRIVED -> take();
        }
    }

    @Override public void progress() {
        var gate2510 = BloodGate.TideParcel_progress_gate1.observe(player.isSneaking());
        if (gate2510.probe == 2) gate2510 = gate2510.observe(CastChecks.maintain(this, true));
        if (gate2510.accept()) {
            remove();
            return;
        }
        int phase = BloodRules.flood_parcel_tick(paid, getRunningTicks(), MAX_GATHER_TICKS,
                getCurrentTick(), heldSince, duration);
        if (phase < 0) { remove(); return; }
        if (phase == 0) return;
        if (phase == 1) { gather(); return; }
        var gate2511 = BloodGate.TideParcel_progress_gate2.observe(valid());
        if (gate2511.probe == 2) gate2511 = gate2511.observe(item.hasGravity());
        if (gate2511.probe == 3) gate2511 = gate2511.observe(visible());
        if (gate2511.accept()) { remove(); return; }
        Stream stream = arc(hand(), tip());
        if (stream == null) { remove(); return; }
        animate(stream);
        var gate2512 = BloodGate.TideParcel_progress_gate3.observe(isRemoved());
        if (gate2512.probe == 2) gate2512 = gate2512.observe(valid());
        if (gate2512.accept()) return;
        Location eye = GeneralMethods.getBendingEye(player);
        Vector ray = eye.getDirection();
        Location drop = item.getLocation();
        BloodRules.tidepool_drop(false, eye.getX(), eye.getY(), eye.getZ(), ray.getX(), ray.getY(), ray.getZ(),
                reach, drop.getX(), drop.getY(), drop.getZ(), speed, step);
        Location goal = eye.clone();
        goal.setX(step[3]);
        goal.setY(step[4]);
        goal.setZ(step[5]);
        Vector motion = new Vector(step[0], step[1], step[2]);
        var effectGate476 = BloodGate.TideParcel_progress_effect1.observe(CastChecks.permitted(this, goal));
        if (effectGate476.probe == 2) effectGate476 = effectGate476.observe(route(motion));
        if (effectGate476.accept()) motion.zero();
        if (!move(motion)) remove();
    }

    private void animate(Stream stream) {
        ContactFields.forget(this);
        double[] trail = new double[points + 2];
        int[] effects = new int[points];
        int count = BloodRules.harvest_thread(animation, stream.length(), travelled, streamSpeed, getRunningTicks(), trail, effects);
        if (count == 0) return;
        travelled = trail[0];
        double[] path = new double[3 * count];
        for (int i = 0; i < count; i++) path[3*i] = trail[i+2];
        stream.plan(path);
        for (int i = 0; i < count && !isRemoved(); i++) {
            Location at = stream.point(path, 3*i);
            if (!CastChecks.permitted(this, at)) continue;
            int splash = effects[i];
            if (splash < 0) {
                splash = -splash - 1;
                if (reactAt(at, ElementalPart.HELD_WATER)) { remove(); return; }
                ContactFields.publish(this, List.of(at), .1);
                if (isRemoved()) return;
            }
            world.spawnParticle(Particle.FALLING_WATER, at, 1, .025, .025, .025, 0);
            if (splash > 0) world.spawnParticle(Particle.SPLASH, at, splash, .04, .035, .04, 0);
        }
        travelled = trail[1];
    }

    /** A cold hit on the actual thread lets the original item fall. The drop is never turned into ice. */
    @Override public boolean accepts(Reaction reaction, CoreAbility other, Location at) {
        var policy = BloodGate.TideParcel_accepts;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> reaction == Reaction.COLD_FREEZES_WATER;
                case 2 -> paid;
                case 3 -> closing;
                case 4 -> valid();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public boolean receive(Reaction reaction, CoreAbility other, Location at) {
        if (!accepts(reaction, other, at)) return false;
        world.spawnParticle(Particle.SNOWFLAKE, at, 4, .08, .08, .08, .02);
        remove();
        return true;
    }

    private boolean route(Vector motion) {
        var policy = BloodGate.TideParcel_route;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> valid();
                case 2 -> motion.lengthSquared() <= motionLimit;
                case 3 -> item.getLocation().add(motion) .distanceSquared(player.getLocation()) <= controlSquared;
                case 4 -> CastChecks.canMove(this, item, motion);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean move(Vector motion) {
        var gate2513 = BloodGate.TideParcel_move_gate1.observe(steering);
        if (gate2513.probe == 2) gate2513 = gate2513.observe(route(motion));
        if (gate2513.accept()) return false;
        Location before = item.getLocation();
        steering = true;
        try {
            return GeneralMethods.trySetVelocity(this, item, motion, (body, actual) ->
                    body == item && CastChecks.active(this) && valid() && item.getLocation().distanceSquared(before) < 1E-6
                            && route(actual));
        } finally {
            steering = false;
        }
    }

    void punch() {
        var decision1198 = BloodGate.TideParcel_punch_decision1.observe(paid);
        if (decision1198.probe == 2) decision1198 = decision1198.observe(steering);
        if (decision1198.probe == 3) decision1198 = decision1198.observe(isRemoved());
        boolean ready = decision1198.accept();
        var decision1199 = BloodGate.TideParcel_punch_decision2.observe(ready);
        if (decision1199.probe == 2) decision1199 = decision1199.observe(PlantRegrowth.drying(this));
        boolean drying = decision1199.accept();
        int plan = BloodRules.finalnetting_punch(paid, steering, !ready, drying, ready && !drying && player.isSneaking());
        boolean allowed = true;
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.FINALNETTING_OP_MAINTAIN -> allowed = CastChecks.maintain(this, true);
                case BloodRules.FINALNETTING_OP_VALID -> allowed = allowed && valid();
                case BloodRules.FINALNETTING_OP_VISIBLE -> allowed = allowed && visible();
                case BloodRules.FINALNETTING_OP_LAUNCH -> {
                    if (!allowed) continue;
                    Vector ray = GeneralMethods.getBendingEye(player).getDirection();
                    BloodRules.tidepool_drop(true, 0, 0, 0, ray.getX(), ray.getY(), ray.getZ(), 0, 0, 0, 0, launch, step);
                    if (move(new Vector(step[0], step[1], step[2]))) item.setPickupDelay(Math.max(pickupDelay, item.getPickupDelay()));
                }
                case BloodRules.FINALNETTING_OP_RELEASE -> remove();
            }
        }
    }

    @Override public void remove() {
        var gate2514 = BloodGate.TideParcel_remove_gate1.observe(player == null);
        if (gate2514.probe == 2) gate2514 = gate2514.observe(closing);
        if (gate2514.probe == 3) gate2514 = gate2514.observe(isRemoved());
        if (gate2514.accept()) return;
        closing = true;
        try {
            for (int plan = BloodRules.harvest_release(item != null, bottle != null, paid); plan != 0; plan >>>= 4) {
                switch (plan & 15) {
                    case BloodRules.HARVEST_OP_RELEASE -> {
                        if (HELD.remove(item.getUniqueId(), this)) {
                            PhysicalObjects.release(item);
                            recover(item);
                        }
                    }
                    case BloodRules.HARVEST_OP_REFUND -> bottle.release();
                    case BloodRules.HARVEST_OP_COOLDOWN -> { if (getCooldown() > 0) bPlayer.addCooldown(this); }
                }
            }
        } finally {
            super.remove();
        }
    }

    @Override public String getName() { return "TideParcel"; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.TideParcel.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.TideParcel.isSneakAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.TideParcel.isCollidable; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.TideParcel.getCooldown); }
    @Override public Block getSourceBlock() { return source; }
    @Override public Location getLocation() {
        var gate2515 = BloodGate.TideParcel_getLocation_gate1.observe(paid);
        if (gate2515.probe == 2) gate2515 = gate2515.observe(intake == null);
        if (gate2515.accept()) return item == null ? null : item.getLocation();
        Location head = WaterIntake.head(this);
        return head != null ? head : intake.clone();
    }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.HELD_WATER; }
}
