package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;


import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.Bisected;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.ConnectedWater;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** Each tread has its own recovery timer. The source connection controls new construction only. */
public final class IceBridge extends IceAbility {
    private static final String CONFIG = "Abilities.Water.IceBridge.";
    private static final Map<UUID, ArrayDeque<List<TempBlock>>> TRAILS = new HashMap<>();
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute("SourceRange") private double radius;
    private int lifetime, maximum, slot, height, surface;
    private ConnectedWater supply;
    private boolean gathering = true;
    private boolean paid;
    private final long[] cadence = new long[3];
    private Location previous;
    private int lastX, lastZ;
    private int forwardX, forwardZ;
    private boolean startedWalking;
    private boolean climbed;
    private boolean descending;

    public static void punch(Player player) {
        IceBridge bridge = getAbility(player, IceBridge.class);
        if (bridge == null) new IceBridge(player);
        else bridge.remove();
    }

    public IceBridge(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!bPlayer.canIcebend()) return;
            if (submerged()) {
                ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.WARNING, "Climb out of the water before building"), player);
                return;
            }
            if (!walking()) return;
            slot = bPlayer.getCurrentSlot() + 1;
            long configured = getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_IceBridge_Cooldown);
            radius = CastChecks.number(CONFIG + "SourceRange", BloodTuning.Limit_IceBridge_SourceRange_Initial, BloodTuning.Limit_IceBridge_SourceRange_Min, BloodTuning.Limit_IceBridge_SourceRange_Max);
            lifetime = CastChecks.ticks(CONFIG + "SectionLifetime", BloodTuning.Limit_IceBridge_SectionLifetime_Millis, BloodTuning.Limit_IceBridge_SectionLifetime_Cap);
            maximum = BloodRules.skate_start(configured,
                    getConfig().getInt(CONFIG + "MaxSections", BloodTuning.Read_IceBridge_MaxSections), cadence);
            cooldown = cadence[2];
            previous = player.getLocation();
            double[] support = new double[1];
            height = BloodRules.skate_support(previous.getY(), support);
            if (!supported(previous, height, support[0])) {
                ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.WARNING, "Start on solid ground or the water surface"), player);
                return;
            }
            surface = height;
            supply = new ConnectedWater(this);
            if (!supply.connect(radius)) { feedback(); return; }
            start(false);
        });
    }

    private boolean submerged() {
        var policy = BloodGate.IceBridge_submerged;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.isSwimming();
                case 2 -> player.isInWater();
                case 3 -> player.getLocation().getBlock().isLiquid();
                case 4 -> player.getEyeLocation().getBlock().isLiquid();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    // Only a real surface directly underfoot can reset the one-block allowance.
    // In particular a preview step, another bridge and tall grass can never ratchet it higher.
    private boolean supported(Location feet, int y) {
        double[] bounds = new double[1];
        var decision1338 = BloodGate.IceBridge_supported_decision1.observe(BloodRules.skate_support(feet.getY(), bounds) == y);
        if (decision1338.probe == 2) decision1338 = decision1338.observe(supported(feet, y, bounds[0]));
        return decision1338.accept();
    }

    private boolean supported(Location feet, int y, double minimum) {
        Location point = new Location(feet.getWorld(), feet.getX(), y, feet.getZ());
        if (!CastChecks.permitted(this, point)) return false;
        Block block = point.getBlock();
        var gate2806 = BloodGate.IceBridge_supported_gate1.observe(TempBlock.isTempBlock(block));
        if (gate2806.probe == 2) gate2806 = gate2806.observe(TempBlock.hasRecoveryRecord(block));
        if (gate2806.accept()) return false;
        Material type = block.getType();
        var gate2807 = BloodGate.IceBridge_supported_gate2.observe(type == Material.WATER);
        if (gate2807.probe == 2) gate2807 = gate2807.observe(type == Material.BUBBLE_COLUMN);
        if (gate2807.accept()) return true;
        var decision1339 = BloodGate.IceBridge_supported_decision2.observe(type.isSolid());
        if (decision1339.probe == 2) decision1339 = decision1339.observe(block.isPassable());
        if (decision1339.probe == 3) decision1339 = decision1339.observe(BlockSource.groundCover(type));
        if (decision1339.probe == 4) decision1339 = decision1339.observe(block.getBoundingBox().getMaxY() >= minimum);
        return decision1339.accept();
    }

    private boolean walking() {
        var policy = BloodGate.IceBridge_walking;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> submerged();
                case 2 -> player.isInsideVehicle();
                case 3 -> player.isGliding();
                case 4 -> player.isFlying();
                case 5 -> player.isRiptiding();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void feedback() {
        String hint = isStarted() ? "No reusable water or natural ice within " : "Aim at reusable water or natural ice within ";
        ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.WARNING, hint + (int) radius + " blocks"), player);
    }

    @Override public void progress() {
        var gate2808 = BloodGate.IceBridge_progress_gate1.observe(CastChecks.maintain(this, !paid));
        if (gate2808.probe == 2) gate2808 = gate2808.observe(CastChecks.bound(this, slot));
        if (gate2808.probe == 3) gate2808 = gate2808.observe(bPlayer.canIcebend());
        if (gate2808.probe == 4) gate2808 = gate2808.observe(walking());
        if (gate2808.probe == 5) gate2808 = gate2808.observe(previous.getWorld() != player.getWorld());
        if (gate2808.accept()) {
            remove();
            return;
        }
        double distance = previous.distanceSquared(player.getLocation());
        Location feet = player.getLocation();
        int stride = BloodRules.skating_stride(distance, feet.getY(), height, paid);
        var gate2809 = BloodGate.IceBridge_progress_gate2.observe(stride < 0);
        if (gate2809.probe == 2) gate2809 = gate2809.observe(stride == 0);
        if (gate2809.probe == 3) gate2809 = gate2809.observe(bPlayer.getCurrentSlot() + 1 != slot);
        if (gate2809.probe == 4) gate2809 = gate2809.observe(supported(feet, height));
        if (gate2809.accept()) {
            remove();
            return;
        }
        int action = BloodRules.skating_bridge(supply.connected(radius), paid, gathering, getRunningTicks(), cadence);
        if (action < 0) { feedback(); remove(); return; }
        if (action >= 3) {
            if (action == 4) WaterIntake.release(this);
            if (!supply.connect(radius)) { feedback(); remove(); return; }
            gathering = true;
            action = 2;
        }
        if (action == 2) {
            if (!intake(feet)) { previous = feet; return; }
            action = BloodRules.skating_bridge(true, paid, gathering, getRunningTicks(), cadence);
        }
        if (action != 1) return;
        build(feet, CastChecks.horizontal(player));
        previous = feet;
    }

    private boolean intake(Location feet) {
        Block source = supply.source();
        Location start = source.getLocation();
        int floor = feet.getBlockY();
        double[] target = new double[4];
        int pose = BloodRules.skate_draw(feet.getX(), feet.getY(), feet.getZ(), source.getX(),
                source.getY(), source.getZ(), floor, source.getY() < floor && WaterIntake.head(this) == null, target);
        boolean lift = target[3] == 0;
        Location end = pose == 1 ? feet.clone() : start;
        end.setX(target[0]);
        end.setY(target[1]);
        end.setZ(target[2]);
        WaterIntake.Status status = WaterIntake.step(this, source, end, !lift);
        boolean blocked = status == WaterIntake.Status.BLOCKED;
        boolean moving = status == WaterIntake.Status.MOVING;
        var decision1340 = BloodGate.IceBridge_intake_decision1.observe(blocked);
        if (decision1340.probe == 2) decision1340 = decision1340.observe(moving);
        if (decision1340.probe == 3) decision1340 = decision1340.observe(lift);
        if (decision1340.probe == 4) decision1340 = decision1340.observe(CastChecks.active(this));
        if (decision1340.probe == 5) decision1340 = decision1340.observe(supply.connected(radius));
        if (decision1340.probe == 6) decision1340 = decision1340.observe(walking());
        boolean connected = decision1340.accept();
        int action = BloodRules.skate_arrival(blocked, moving, lift, connected, paid);
        if (action < 0) remove();
        if (action <= 0) return false;
        if (action == 2) {
            var gate2810 = BloodGate.IceBridge_intake_gate1.observe(supported(player.getLocation(), height));
            if (gate2810.probe == 2) gate2810 = gate2810.observe(CastChecks.pay(this));
            if (gate2810.accept()) { remove(); return false; }
            paid = true;
            DynamicSources.remember(this, source, source.getType());
            bPlayer.addCooldown(this);
        }
        gathering = false;
        return !isRemoved();
    }

    private void build(Location feet, Vector forward) {
        double xPos = feet.getX(), priorX = previous.getX(), zPos = feet.getZ(), priorZ = previous.getZ();
        int x = feet.getBlockX(), z = feet.getBlockZ();
        double[] support = new double[1];
        int floor = BloodRules.skate_support(feet.getY(), support);
        if (supported(feet, floor, support[0])) surface = floor;
        int[] plan = new int[18];
        boolean reserve = BloodRules.skate_tread(
                new int[]{x, z, lastX, lastZ, forwardX, forwardZ, height, surface},
                forward.getX(), forward.getZ(), priorX, priorZ, xPos, feet.getY(), zPos,
                startedWalking, player.isSneaking(), climbed, descending, plan);
        int dx = plan[0], dz = plan[1];
        height = plan[2];
        climbed = plan[3] != 0;
        descending = plan[4] != 0;
        // Reserve both rows together before laying or retiring any tiles. Another source
        // must reach the player first, even when switching to clear the next step.
        var liveBranch728 = BloodGate.IceBridge_build_branch1.observe(reserve);
        if (liveBranch728.probe == 2) liveBranch728 = liveBranch728.observe(supply.clearTread(radius, x, z, dx, dz, plan[9], plan[10]));
        if (liveBranch728.accept()) {
            gathering = true;
            return;
        }
        var gate2811 = BloodGate.IceBridge_build_gate1.observe(plan[11] != 0);
        if (gate2811.probe == 2) gate2811 = gate2811.observe(lower(feet, x, z, dx, dz));
        if (gate2811.accept()) {
            height = BloodRules.skate_descent(height, plan);
            descending = plan[4] != 0;
        }
        if (plan[12] != 0) section(feet, x, z, height, dx, dz);
        var effectGate536 = BloodGate.IceBridge_build_effect1.observe(plan[13] != 0);
        if (effectGate536.probe == 2) effectGate536 = effectGate536.observe(isRemoved());
        if (effectGate536.accept()) section(feet, plan[15], plan[16], height + plan[14], dx, dz);
        lastX = x;
        lastZ = z;
        forwardX = dx;
        forwardZ = dz;
        startedWalking = true;
    }

    private boolean lower(Location feet, int x, int z, int dx, int dz) {
        var world = feet.getWorld();
        var retire = new ArrayList<TempBlock>(2);
        long[] row = new long[7];
        double[] positions = new double[6];
        int count = BloodRules.skate_section(x, z, height, dx, dz, surface, true, lifetime, getRunningTicks(), row, positions);
        for (int n = 0; n < count; n++) {
            Location pos = new Location(world, positions[2 * n], height, positions[2 * n + 1]);
            if (!CastChecks.permitted(this, pos)) return false;
            Block block = pos.getBlock();
            TempBlock current = TempBlock.get(block);
            if (current == null || !current.isExposed() || current.getAbility().orElse(null) != this
                    || !world.getNearbyEntities(BoundingBox.of(block).expand(0, positions[5], 0), e -> e != player && e instanceof LivingEntity).isEmpty()) return false;
            retire.add(current);
        }
        section(feet, x, z, height + (int) row[6], dx, dz);
        for (TempBlock current : retire) {
            Block lower = current.getBlock().getRelative(0, (int) row[6], 0);
            var gate2812 = BloodGate.IceBridge_lower_gate1.observe(isRemoved());
            if (gate2812.probe == 2) gate2812 = gate2812.observe(current.isExposed());
            if (gate2812.probe == 3) gate2812 = gate2812.observe(lower.getType().isSolid());
            if (gate2812.accept()) return false;
        }
        for (TempBlock current : retire) WaterSourceVolume.releaseLayer(current);
        return true;
    }

    private boolean available(Block block) {
        var policy = BloodGate.IceBridge_available;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.permitted(this, block.getLocation());
                case 2 -> TempBlock.isTempBlock(block);
                case 3 -> TempBlock.hasRecoveryRecord(block);
                case 4 -> TempBlock.owns(block);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean soft(Block block) {
        var policy = BloodGate.IceBridge_soft;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> BlockSource.groundCover(block.getType());
                case 2 -> block.isPassable();
                case 3 -> block.isLiquid();
                case 4 -> isWater(block.getBlockData());
                case 5 -> available(block);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private TempBlock tread(Block block) {
        var gate2813 = BloodGate.IceBridge_tread_gate1.observe(available(block));
        if (gate2813.probe == 2) gate2813 = gate2813.observe(block.equals(supply.source()));
        if (gate2813.probe == 3) gate2813 = gate2813.observe(supply.connected(radius));
        if (gate2813.accept()) return null;
        Material type = block.getType();
        int[] offsets = new int[2];
        int route = BloodRules.icefloor_tread(type.isAir(), type == Material.WATER, offsets);
        TempBlock companion = null, tile = null;
        org.bukkit.block.data.BlockData ice = null;
        for (; route != 0; route >>>= 4) {
            switch (route & 15) {
                case BloodRules.ICEFLOOR_OP_SOFT -> { if (!soft(block)) return null; }
                case BloodRules.ICEFLOOR_OP_SPACE -> {
                    ice = Material.ICE.createBlockData();
                    if (TempBlock.occupied(block, ice)) return null;
                }
                case BloodRules.ICEFLOOR_OP_SWIMMER -> {
                    if (!block.getWorld().getNearbyEntities(BoundingBox.of(block).expand(0, offsets[0], 0),
                            e -> e instanceof Player p && p.getLocation().getY() < block.getY()
                            && (p.isSwimming() || p.isInWater() || p.getLocation().getBlock().isLiquid()
                            || p.getEyeLocation().getBlock().isLiquid())).isEmpty()) return null;
                }
                case BloodRules.ICEFLOOR_OP_PAIR -> {
                    if (!(block.getBlockData() instanceof Bisected half)) continue;
                    var gate2814 = BloodGate.IceBridge_tread_gate2.observe(half.getHalf() != Bisected.Half.BOTTOM);
                    if (gate2814.probe == 2) gate2814 = gate2814.observe(block.getY() + offsets[1] >= block.getWorld().getMaxHeight());
                    if (gate2814.accept()) return null;
                    Block upper = block.getRelative(0, offsets[1], 0);
                    if (!soft(upper) || upper.getType() != type || !(upper.getBlockData() instanceof Bisected other)
                            || other.getHalf() != Bisected.Half.TOP) return null;
                    companion = new TempBlock(upper, Material.AIR.createBlockData(), this).setBendableSource(false);
                    var gate2815 = BloodGate.IceBridge_tread_gate3.observe(companion.isExposed());
                    if (gate2815.probe == 2) gate2815 = gate2815.observe(block.getType() != type);
                    if (gate2815.probe == 3) gate2815 = gate2815.observe(available(block));
                    if (gate2815.accept()) {
                        WaterSourceVolume.releaseLayer(companion);
                        return null;
                    }
                }
                case BloodRules.ICEFLOOR_OP_TILE -> {
                    tile = new TempBlock(block, ice, this)
                            .setCanSuffocate(false).setBendableSource(false).surface(ElementalPart.ICE, null);
                    var gate2816 = BloodGate.IceBridge_tread_gate4.observe(tile.isExposed());
                    if (gate2816.probe == 2) gate2816 = gate2816.observe(isRemoved());
                    if (gate2816.accept()) {
                        WaterSourceVolume.releaseLayer(tile);
                        if (companion != null) WaterSourceVolume.releaseLayer(companion);
                        return null;
                    }
                }
                case BloodRules.ICEFLOOR_OP_ATTACH -> { if (companion != null) tile.addAttachedBlock(companion); }
            }
        }
        return tile;
    }

    private void section(Location feet, int x, int z, int y, int dx, int dz) {
        long[] row = new long[7];
        double[] positions = new double[6];
        int count = BloodRules.skate_section(x, z, y, dx, dz, surface, false, lifetime, getRunningTicks(), row, positions);
        if (count == 0) return;
        var tiles = new ArrayList<TempBlock>(2);
        UUID id = player.getUniqueId();
        for (int n = 0; n < count; n++) {
            Location at = new Location(feet.getWorld(), positions[2 * n], positions[4], positions[2 * n + 1]);
            var gate2817 = BloodGate.IceBridge_section_gate1.observe(BlockSource.loaded(at));
            if (gate2817.probe == 2) gate2817 = gate2817.observe(CastChecks.permitted(this, at));
            if (gate2817.accept()) continue;
            TempBlock tile = tread(at.getBlock());
            if (tile == null) continue;
            tiles.add(tile);
            tile.setRevertTask(() -> {
                tiles.remove(tile);
                var trail = TRAILS.get(id);
                if (trail != null && tiles.isEmpty()) {
                    trail.removeIf(tread -> tread == tiles);
                    if (trail.isEmpty()) TRAILS.remove(id, trail);
                }
            });
            tile.setRevertTime(row[4]);
            at.getWorld().spawnParticle(Particle.SNOWFLAKE, at.add(0, positions[5], 0), 5, .28,.04,.28,.012);
        }
        if (tiles.isEmpty()) return;
        var trail = TRAILS.computeIfAbsent(id, ignored -> new ArrayDeque<>());
        trail.addLast(tiles);
        while (trail.size() > maximum)
            for (TempBlock tile : List.copyOf(trail.removeFirst())) WaterSourceVolume.releaseLayer(tile);
        if (row[5] != 0) playIcebendingSound(feet);
    }

    public Block getSourceBlock() { return supply == null ? null : supply.source(); }
    public int activeSections() { return TRAILS.getOrDefault(player.getUniqueId(), new ArrayDeque<>()).size(); }
    public int ownerSlot() { return slot; }
    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.IceBridge_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> paid;
                case 2 -> gathering;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public String getName() { return "IceBridge"; }
    @Override public Location getLocation() { return previous == null ? null : previous.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.IceBridge.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.IceBridge.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.IceBridge.isHarmlessAbility; }
}
