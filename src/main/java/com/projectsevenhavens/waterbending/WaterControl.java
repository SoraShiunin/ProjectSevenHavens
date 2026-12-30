package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.earthbending.Catapult;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Momentum;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.ice.PhaseChange;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;

/** A steerable river. Each exposed cell remembers where its section of the current flows. */
public final class WaterControl extends RiverCast implements ComboAbility {
    private static final BlockData ICE = Material.ICE.createBlockData();
    private record Cell(TempBlock layer, Vector destination, long meltAt) {}

    private final LinkedHashMap<Block, Cell> channel = new LinkedHashMap<>();
    private boolean frozen, freezing, ride, interrupt, stayNear, plants;
    private double distance, minimum, maximum, radius, speed, tether;
    private final double[] steering = new double[9];
    private final int[] limits = new int[6];
    private final int[] spans = new int[4 * 11 * 11];
    private final int[] crossSection = new int[3 * 11 * 11 * 11];
    private long cooldown, frozenAt = -1;
    private int duration, length, meltDelay, blocked;

    public WaterControl(Player player) {
        super(player);
        plants = Wilds.flag(this, "plant-source", BloodTuning.Wilds_WaterControl_PlantSource);
        begin(WaterSourceVolume.LARGE_DRAW_UNITS, BloodRules.harvest_control(Wilds.number(this, "source-range", BloodTuning.Wilds_WaterControl_SourceRange), limits),
                plants, Wilds.flag(this, "bottle-source", BloodTuning.Wilds_WaterControl_BottleSource));
    }

    @Override boolean suitable(Block source) {
        if (!isSource(player, source)) return false;
        boolean plant = isPlantSource(source.getType());
        TempBlock layer = plant ? null : TempBlock.get(source);
        int[] probes = new int[12];
        switch (BloodRules.surgebank_source(plant, plants, layer != null, limits[0], probes)) {
            case BloodRules.SURGEBANK_OP_PLANT -> { return bPlayer.canPlantbend(); }
            case BloodRules.SURGEBANK_OP_ICE -> {
                var decision1218 = BloodGate.WaterControl_suitable_decision1.observe(PhaseChange.getFrozenBlocksMap().containsKey(layer));
                if (decision1218.probe == 2) decision1218 = decision1218.observe(layer.isExposed());
                return decision1218.accept();
            }
            case BloodRules.SURGEBANK_OP_POOL -> {
                int count = 0;
                for (int i = 0; i < 8; i += 2) {
                    Location next = source.getLocation().add(probes[i], 0, probes[i+1]);
                    if (!CastChecks.permitted(this, next)) continue;
                    Block neighbor = next.getBlock();
                    var liveBranch820 = BloodGate.WaterControl_suitable_branch1.observe(still(neighbor));
                    if (liveBranch820.probe == 2) liveBranch820 = liveBranch820.observe(isIce(neighbor));
                    if (liveBranch820.probe == 3) liveBranch820 = liveBranch820.observe(TempBlock.isTempBlock(neighbor));
                    if (liveBranch820.probe == 4) liveBranch820 = liveBranch820.observe(TempBlock.hasRecoveryRecord(neighbor));
                    if (liveBranch820.probe == 5) liveBranch820 = liveBranch820.observe(probes[8 + count++] != 0);
                    if (liveBranch820.accept()) return true;
                }
            }
        }
        return false;
    }

    private static boolean still(Block cell) {
        return cell.getType() == Material.WATER && cell.getBlockData() instanceof Levelled level && level.getLevel() == 0;
    }

    @Override void configure(Material source) {
        boolean night = isNight(player.getWorld());
        double factor = night ? Wilds.number(this, "night-factor", BloodTuning.Wilds_WaterControl_NightFactor) : 1;
        var decision1219 = BloodGate.WaterControl_configure_decision1.observe(getSourceBlock() != null);
        if (decision1219.probe == 2) decision1219 = decision1219.observe(night);
        if (decision1219.probe == 3) decision1219 = decision1219.observe(isFullMoon(player.getWorld()));
        if (decision1219.probe == 4) decision1219 = decision1219.observe(Wilds.flag(this, "full-moon", BloodTuning.Wilds_WaterControl_FullMoon));
        boolean moon = decision1219.accept();
        double size = Wilds.number(this, "size", BloodTuning.Wilds_WaterControl_Size);
        double reach = Wilds.number(this, "range", BloodTuning.Wilds_WaterControl_Range);
        int volume = moon && source == Material.WATER ? poolSize() : -1;
        double small = volume > limits[1] ? Wilds.number(this, "moon-small", BloodTuning.Wilds_WaterControl_MoonSmall) : 0;
        double large = volume > limits[2] ? Wilds.number(this, "moon-large", BloodTuning.Wilds_WaterControl_MoonLarge) : 0;
        double recovery = volume >= 0 ? Wilds.number(this, "moon-cooldown", BloodTuning.Wilds_WaterControl_MoonCooldown) : 1;
        long baseCooldown = Wilds.cooldown(this, BloodTuning.Wilds_WaterControl_Cooldown);
        double[] stats = {factor, size, reach, small, large, recovery, Wilds.number(this, "min-range", BloodTuning.Wilds_WaterControl_MinRange),
                Wilds.number(this, "speed", BloodTuning.Wilds_WaterControl_Speed), Wilds.ticks(this, "duration", BloodTuning.Wilds_WaterControl_Duration),
                moon ? Wilds.number(this, "moon-duration", BloodTuning.Wilds_WaterControl_MoonDuration) : 1, Wilds.number(this, "trail", BloodTuning.Wilds_WaterControl_Trail),
                Wilds.ticks(this, "melt-delay", BloodTuning.Wilds_WaterControl_MeltDelay), Wilds.number(this, "source-distance", BloodTuning.Wilds_WaterControl_SourceDistance)};
        cooldown = Math.round(BloodRules.sea_channel(moon, volume, baseCooldown, stats));
        radius = stats[0];
        distance = maximum = stats[1];
        minimum = stats[2];
        speed = WaterPace.UTILITY.scale(stats[3]);
        duration = (int) stats[4];
        length = (int) stats[5];
        meltDelay = (int) stats[6];
        tether = stats[7];
        ride = Wilds.flag(this, "ride-own", BloodTuning.Wilds_WaterControl_RideOwn);
        interrupt = Wilds.flag(this, "remove-any-damage", BloodTuning.Wilds_WaterControl_RemoveAnyDamage);
        stayNear = Wilds.flag(this, "stay-source", BloodTuning.Wilds_WaterControl_StaySource);
    }

    private int poolSize() {
        int count = 0;
        int[] columns = new int[4 * 25];
        int size = BloodRules.tidepool_columns(0, 0, 0, 2, 1, 0, -1, 1, columns);
        for (int i = 0; i < size; i += 4) for (int y = columns[i+2]; y <= columns[i+3]; y++) {
            Location at = origin.clone().add(columns[i], y, columns[i+1]);
            var liveBranch821 = BloodGate.WaterControl_poolSize_branch1.observe(CastChecks.permitted(this, at));
            if (liveBranch821.probe == 2) liveBranch821 = liveBranch821.observe(still(at.getBlock()));
            if (liveBranch821.probe == 3) liveBranch821 = liveBranch821.observe(TempBlock.isTempBlock(at.getBlock()));
            if (liveBranch821.probe == 4) liveBranch821 = liveBranch821.observe(TempBlock.hasRecoveryRecord(at.getBlock()));
            if (liveBranch821.accept()) count++;
        }
        return count;
    }

    boolean controlling() {
        var policy = BloodGate.WaterControl_controlling;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> paid;
                case 2 -> frozen;
                case 3 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    boolean justFrozen() {
        var policy = BloodGate.WaterControl_justFrozen;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> frozen;
                case 2 -> frozenAt == getCurrentTick();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    void hurt() {
        var effectGate483 = BloodGate.WaterControl_hurt_effect1.observe(interrupt);
        if (effectGate483.probe == 2) effectGate483 = effectGate483.observe(controlling());
        if (effectGate483.accept()) remove();
    }

    @Override public void progress() {
        var gate2565 = BloodGate.WaterControl_progress_gate1.observe(leaveSource());
        if (gate2565.probe == 2) gate2565 = gate2565.observe(maintain());
        if (gate2565.accept()) { remove(); return; }
        double health = player.getHealth();
        int guard = BloodRules.tidepool_health(health, initialHealth, stayNear,
                !(health < initialHealth) && stayNear ? origin.distanceSquared(player.getLocation()) : 0, tether, interrupt);
        if (guard < 0) { remove(); return; }
        if (guard > 0) initialHealth = player.getHealth();
        retire();
        if (isRemoved()) return;
        int phase = BloodRules.sea_current(frozen, channel.isEmpty(), getRunningTicks(), duration,
                !frozen && player.isSneaking(), distance, minimum, maximum, steering);
        if (phase < 0) { remove(); return; }
        if (phase == 0) return;
        if (phase == 1) {
            for (Cell cell : channel.values()) {
                var liveBranch822 = BloodGate.WaterControl_progress_branch1.observe(cell.meltAt() == 0);
                if (liveBranch822.probe == 2) liveBranch822 = liveBranch822.observe(cell.layer().isExposed());
                if (liveBranch822.accept()) {
                recall(cell.layer());
                break;
            }
            }
            remove();
            return;
        }
        Location eye = GeneralMethods.getBendingEye(player);
        distance = steering[0];
        Vector look = eye.getDirection();
        double reach = BlockSource.openReach(eye, look, distance);
        int steps = BloodRules.harvest_steer(eye.getX(), eye.getY(), eye.getZ(), head.getX(), head.getY(), head.getZ(),
                look.getX(), look.getY(), look.getZ(), reach, speed, getRunningTicks(), steering);
        Vector step = new Vector(steering[0], steering[1], steering[2]);
        boolean resting = steering[3] != 0;
        Vector offset = new Vector(steering[4], steering[5], steering[6]);
        for (int i = 0; i < steps; i++) {
            Location next = head.clone().add(step);
            var gate2566 = BloodGate.WaterControl_progress_gate2.observe(AirShield.blocksAttack(this, head, next));
            if (gate2566.probe == 2) gate2566 = gate2566.observe(CastChecks.permitted(this, next));
            if (gate2566.accept()) { remove(); return; }
            var gate2567 = BloodGate.WaterControl_progress_gate3.observe(clearStep(head, next, null));
            if (gate2567.probe == 2) gate2567 = gate2567.observe(canReach(next.getBlock()));
            if (gate2567.accept()) {
                // A short obstruction can be steered around. Never seed the far side of the wall.
                int nextCount = BloodRules.tidepool_obstruction(distance, channel.isEmpty(), blocked, steering);
                distance = steering[0];
                if (nextCount < 0) remove();
                else blocked = nextCount;
                return;
            }
            blocked = 0;
            head = next;
            var gate2568 = BloodGate.WaterControl_progress_gate4.observe(resting);
            if (gate2568.probe == 2) gate2568 = gate2568.observe(channel.containsKey(head.getBlock()));
            if (gate2568.accept()) break;
            if (!append(offset)) { remove(); return; }
        }
        carry();
        if (!controlling()) return;
        head.getWorld().spawnParticle(Particle.SPLASH, head, 5, .45, .35, .45, .04);
        if (steering[7] != 0) playWaterbendingSound(head);
    }

    private boolean canReach(Block block) {
        Cell old = channel.get(block);
        if (old != null) return old.meltAt() == 0 && old.layer().isExposed();
        var decision1220 = BloodGate.WaterControl_canReach_decision1.observe(isFire(block));
        if (decision1220.probe == 2) decision1220 = decision1220.observe(block.getType() == Material.LAVA);
        if (decision1220.probe == 3) decision1220 = decision1220.observe(open(block.getLocation()));
        return decision1220.accept();
    }

    private boolean append(Vector step) {
        double[] goal = {step.getX(), step.getY(), step.getZ()};
        Block middle = head.getBlock();
        int count = BloodRules.tidepool_channel(head.getX(), head.getY(), head.getZ(),
                middle.getX(), middle.getY(), middle.getZ(), radius, spans, crossSection, goal);
        Vector destination = new Vector(goal[0], goal[1], goal[2]);
        for (int i = 0; i < count; i += 3) {
            Location at = new Location(middle.getWorld(), crossSection[i] + .5, crossSection[i+1] + .5, crossSection[i+2] + .5);
            var gate2569 = BloodGate.WaterControl_append_gate1.observe(CastChecks.permitted(this, at));
            if (gate2569.probe == 2) gate2569 = gate2569.observe(canReach(at.getBlock()));
            if (gate2569.accept()) continue;
            Vector outward = at.toVector().subtract(head.toVector());
            var gate2570 = BloodGate.WaterControl_append_gate2.observe(AirShield.blocksAttack(this, head, at));
            if (gate2570.probe == 2) gate2570 = gate2570.observe(GeneralMethods.checkDiagonalWall(head, outward));
            if (gate2570.probe == 3) gate2570 = gate2570.observe(AirMovementRoute.permitted(this, head, outward));
            if (gate2570.probe == 4) gate2570 = gate2570.observe(BlockSource.clearAim(head, outward.clone().normalize(), outward.length(), null));
            if (gate2570.accept()) continue;
            place(at.getBlock(), destination);
            if (!controlling()) return false;
        }
        // Refresh the center last so even a short configured trail retains the head.
        if (!place(middle, destination)) return false;
        while (channel.size() > length) WaterSourceVolume.releaseLayer(channel.pollFirstEntry().getValue().layer());
        return controlling();
    }

    private final long[] placement = new long[6];

    private boolean place(Block block, Vector destination) {
        Cell old = channel.get(block);
        if (placement[0] == 0) BloodRules.surgebank_cells(placement);
        long plan = placement[old == null ? 2 : old.meltAt() == 0 ? 3 : 4];
        TempBlock layer = old == null ? null : old.layer();
        for (; plan != 0; plan >>>= 4) {
            switch ((int) plan & 15) {
                case BloodRules.SURGEBANK_OP_EXPOSED -> { if (!layer.isExposed()) return false; }
                case BloodRules.SURGEBANK_OP_REFRESH -> {
                    channel.putLast(block, new Cell(layer, destination, 0));
                    return true;
                }
                case BloodRules.SURGEBANK_OP_CONTACT -> { if (!contactWater(block)) return false; }
                case BloodRules.SURGEBANK_OP_OPEN -> { if (!open(block.getLocation())) return false; }
                case BloodRules.SURGEBANK_OP_ACTIVE -> { if (!controlling()) return false; }
                case BloodRules.SURGEBANK_OP_CREATE -> layer = new TempBlock(block, WATER, this)
                        .surface(ElementalPart.HELD_WATER, this::freezeCell);
                case BloodRules.SURGEBANK_OP_CONFIRM -> {
                    var gate2571 = BloodGate.WaterControl_place_gate1.observe(layer.isExposed());
                    if (gate2571.probe == 2) gate2571 = gate2571.observe(controlling());
                    if (gate2571.accept()) {
                        WaterSourceVolume.releaseLayer(layer);
                        return false;
                    }
                }
                case BloodRules.SURGEBANK_OP_STORE -> {
                    channel.put(block, new Cell(layer, destination, 0));
                    return true;
                }
            }
        }
        return false;
    }

    private void retire() {
        retire(false);
    }

    private void retire(boolean afterFreeze) {
        long tick = getRunningTicks();
        var snapshot = List.copyOf(channel.values());
        if (snapshot.isEmpty()) return;
        long[] expiry = new long[snapshot.size()];
        for (int i = 0; i < expiry.length; i++) expiry[i] = snapshot.get(i).meltAt();
        BloodRules.tidepool_retire(tick, afterFreeze, expiry);
        for (int i = 0; i < expiry.length; i++) {
            Cell cell = snapshot.get(i);
            TempBlock layer = cell.layer();
            if (afterFreeze) {
                if (expiry[i] == 0) continue;
                channel.remove(layer.getBlock());
            } else {
                var gate2572 = BloodGate.WaterControl_retire_gate1.observe(expiry[i] == 0);
                if (gate2572.probe == 2) gate2572 = gate2572.observe(layer.isExposed());
                if (gate2572.probe == 3) gate2572 = gate2572.observe(CastChecks.permitted(this, layer.getLocation()));
                if (gate2572.accept()) continue;
                channel.remove(layer.getBlock(), cell);
            }
            WaterSourceVolume.releaseLayer(layer);
        }
    }

    private void carry() {
        if (channel.isEmpty()) return;
        BoundingBox bounds = BoundingBox.of(channel.firstEntry().getKey());
        for (Block block : channel.keySet()) bounds.union(BoundingBox.of(block));
        int budget = limits[3];
        var eligible = GeneralMethods.getEntityFilter();
        for (var entity : head.getWorld().getNearbyEntities(bounds, object -> object instanceof LivingEntity && eligible.test(object))) {
            var liveBranch823 = BloodGate.WaterControl_carry_branch1.observe(--budget < 0);
            if (liveBranch823.probe == 2) liveBranch823 = liveBranch823.observe(controlling());
            if (liveBranch823.accept()) return;
            LivingEntity target = (LivingEntity) entity;
            if (!mayCarry(target)) continue;
            Location feet = target.getLocation();
            var body = target.getBoundingBox();
            var candidates = new ArrayList<Cell>();
            for (var entry : channel.entrySet()) {
                Cell cell = entry.getValue();
                var gate2573 = BloodGate.WaterControl_carry_gate1.observe(cell.meltAt() != 0);
                if (gate2573.probe == 2) gate2573 = gate2573.observe(body.overlaps(BoundingBox.of(entry.getKey())));
                if (gate2573.probe == 3) gate2573 = gate2573.observe(cell.layer().isExposed());
                if (gate2573.accept()) continue;
                candidates.add(cell);
            }
            if (candidates.isEmpty()) continue;
            double[] cells = new double[candidates.size() * 6];
            for (int i = 0; i < candidates.size(); i++) {
                Cell cell = candidates.get(i);
                int at = 6 * i;
                Block block = cell.layer().getBlock();
                cells[at] = block.getX() + .5;
                cells[at + 1] = block.getY() + .5;
                cells[at + 2] = block.getZ() + .5;
                cells[at + 3] = cell.destination().getX();
                cells[at + 4] = cell.destination().getY();
                cells[at + 5] = cell.destination().getZ();
            }
            double[] push = new double[3];
            int choice = BloodRules.sea_carry(feet.getX(), feet.getY(), feet.getZ(), speed, candidates.size(), cells, push);
            if (choice < 0) continue;
            Cell current = candidates.get(choice);
            Vector motion = new Vector(push[0], push[1], push[2]);
            if (CastChecks.canMove(this, target, motion) && GeneralMethods.tryDirectMotion(this, target, motion,
                    (affected, actual) -> affected == target && actual.lengthSquared() > steering[8] && controlling()
                    && current.layer().surface() == ElementalPart.HELD_WATER && mayCarry(target)
                    && target.getLocation().equals(feet) && CastChecks.canMove(this, target, actual))) {
                target.setFallDistance(0);
                if (target == player) Momentum.carry(player, player.getVelocity());
            }
        }
    }

    private boolean mayCarry(LivingEntity target) {
        int plan = BloodRules.harvest_rider(target == player, ride, target instanceof Player);
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.HARVEST_OP_RIDE -> { return true; }
                case BloodRules.HARVEST_OP_AIR -> { if (hasAbility((Player) target, AirSpout.class)) return false; }
                case BloodRules.HARVEST_OP_WATER -> { if (hasAbility((Player) target, WaterSpout.class)) return false; }
                case BloodRules.HARVEST_OP_CATAPULT -> {
                    if (getAbilities((Player) target, Catapult.class).stream().anyMatch(Catapult::isCollidable)) return false;
                }
                case BloodRules.HARVEST_OP_HOSTILE -> { return Wilds.hostile(this, target); }
            }
        }
        return false;
    }

    void freeze() {
        int plan = BloodRules.harvest_freeze(controlling(), freezing, false);
        boolean acquired = false;
        try {
            while (plan != 0) {
                int operation = plan & 15;
                plan >>>= 4;
                switch (operation) {
                    case BloodRules.HARVEST_OP_MAINTAIN -> { if (!maintain()) return; }
                    case BloodRules.HARVEST_OP_ICE -> { if (!bPlayer.canIcebend()) return; }
                    case BloodRules.HARVEST_OP_PERMISSION -> { if (!bPlayer.hasSubElementPermission(Element.ICE)) return; }
                    case BloodRules.HARVEST_OP_TOGGLE -> { if (!bPlayer.isElementToggled(Element.ICE)) return; }
                    case BloodRules.HARVEST_OP_CONVERT -> {
                        freezing = acquired = true;
                        boolean changed = false;
                        for (Cell cell : List.copyOf(channel.values())) {
                            if (!controlling()) return;
                            if (freezeCell(cell.layer())) changed = true;
                        }
                        plan = BloodRules.harvest_freeze(changed && controlling(), freezing, changed);
                    }
                    case BloodRules.HARVEST_OP_FROZEN -> {
                        frozen = true;
                        frozenAt = getCurrentTick();
                    }
                    case BloodRules.HARVEST_OP_COOLDOWN -> cooldown();
                    case BloodRules.HARVEST_OP_SOUND -> { if (!isRemoved()) playIcebendingSound(head); }
                    case BloodRules.HARVEST_OP_RETIRE -> retire(true);
                }
            }
        } finally {
            if (acquired) freezing = false;
        }
    }

    private boolean freezeCell(TempBlock layer) {
        var gate2574 = BloodGate.WaterControl_freezeCell_gate1.observe(controlling());
        if (gate2574.probe == 2) gate2574 = gate2574.observe(CastChecks.permitted(this, layer.getLocation()));
        if (gate2574.probe == 3) gate2574 = gate2574.observe(layer.surface() != ElementalPart.HELD_WATER);
        if (gate2574.probe == 4) gate2574 = gate2574.observe(TempBlock.occupied(layer.getBlock(), ICE));
        if (gate2574.accept()) return false;
        Cell cell = channel.get(layer.getBlock());
        var gate2575 = BloodGate.WaterControl_freezeCell_gate2.observe(cell == null);
        if (gate2575.probe == 2) gate2575 = gate2575.observe(cell.layer() != layer);
        if (gate2575.probe == 3) gate2575 = gate2575.observe(cell.meltAt() != 0);
        if (gate2575.accept()) return false;
        layer.setType(ICE);
        var gate2576 = BloodGate.WaterControl_freezeCell_gate3.observe(controlling());
        if (gate2576.probe == 2) gate2576 = gate2576.observe(layer.isExposed());
        if (gate2576.probe == 3) gate2576 = gate2576.observe(layer.getBlock().getType() != Material.ICE);
        if (gate2576.accept()) return false;
        layer.surface(ElementalPart.HELD_ICE, WaterSourceVolume::releaseLayer);
        int jitter = ThreadLocalRandom.current().nextInt(limits[4], limits[5]);
        channel.put(layer.getBlock(), new Cell(layer, cell.destination(), BloodRules.tidepool_melt(getRunningTicks(), meltDelay, jitter)));
        return true;
    }

    @Override void clearCells() {
        for (Cell cell : List.copyOf(channel.values())) WaterSourceVolume.releaseLayer(cell.layer());
        channel.clear();
    }

    @Override public ElementalPart elementAt(Location point) {
        if (channel == null || !BlockSource.loaded(point)) return ElementalPart.NONE;
        Cell cell = channel.get(point.getBlock());
        return cell == null ? ElementalPart.NONE : cell.layer().surface();
    }

    @Override public List<Location> getLocations() {
        if (channel == null) return List.of();
        return channel.values().stream().filter(cell -> cell.layer().isExposed())
                .map(cell -> cell.layer().getLocation().add(.5, .5, .5)).toList();
    }

    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.WaterControl.isCollidable; }
    @Override public String getName() { return "WaterControl"; }
    @Override public long getCooldown() { return player == null ? Wilds.cooldown(this, BloodTuning.Wilds_WaterControl_Cooldown) : cooldown; }
    @Override public WaterControl createNewComboInstance(Player caster) { return new WaterControl(caster); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
}
