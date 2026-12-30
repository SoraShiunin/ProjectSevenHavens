package com.projectsevenhavens.waterbending.plant;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.MultiAbility;
import com.projectsevenhavens.ability.PlantAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager.MultiAbilityInfoSub;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.interaction.PermanentTerrain.Cell;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.wilds.Wilds;

/** Permanent surface work. A queued site never grants permission to replace a later edit. */
public final class Reshape extends PlantAbility implements MultiAbility {
    private enum Mode {
        FERTILE("Fertile"), PATH("Path"), BOOST("Boost"),
        REGROW("Regrow"), PRUNE("Prune"), BLOOM("Bloom"), EXIT("Exit");

        final String label;
        final int click, hold;
        final boolean wet, walking, donor, soilRequired, selectable;

        Mode(String label) {
            this.label = label;
            int[] policy = new int[7];
            if (!BloodRules.reeds_mode(ordinal(), policy)) throw new IllegalStateException("Unknown Reshape mode");
            click = policy[0];
            hold = policy[1];
            wet = policy[2] != 0;
            walking = policy[3] != 0;
            donor = policy[4] != 0;
            soilRequired = policy[5] != 0;
            selectable = policy[6] != 0;
        }

        boolean watered() { return wet; }
        String key() { return "mode-" + ordinal() + "-"; }
        String recovery(boolean area) { return "Reshape " + label + (area ? " Spread" : ""); }
    }

    private static final Set<Material> SOIL = EnumSet.of(Material.GRASS_BLOCK, Material.DIRT, Material.COARSE_DIRT,
            Material.ROOTED_DIRT, Material.DIRT_PATH, Material.PODZOL, Material.MYCELIUM, Material.FARMLAND);
    private static final Set<Material> SOFT = EnumSet.of(Material.SHORT_GRASS, Material.TALL_GRASS,
            Material.FERN, Material.LARGE_FERN, Material.DEAD_BUSH, Material.LEAF_LITTER);
    private static final Set<Material> PRUNABLE = EnumSet.of(Material.SHORT_GRASS, Material.TALL_GRASS,
            Material.FERN, Material.LARGE_FERN, Material.DEAD_BUSH, Material.LEAF_LITTER, Material.VINE,
            Material.HANGING_ROOTS, Material.GLOW_LICHEN, Material.MOSS_CARPET, Material.PALE_MOSS_CARPET);
    private static final Set<Material> FLOWERS = EnumSet.of(Material.DANDELION, Material.POPPY,
            Material.BLUE_ORCHID, Material.ALLIUM, Material.AZURE_BLUET, Material.RED_TULIP, Material.ORANGE_TULIP,
            Material.WHITE_TULIP, Material.PINK_TULIP, Material.OXEYE_DAISY, Material.CORNFLOWER,
            Material.LILY_OF_THE_VALLEY, Material.WITHER_ROSE, Material.TORCHFLOWER, Material.SUNFLOWER,
            Material.LILAC, Material.ROSE_BUSH, Material.PEONY, Material.PITCHER_PLANT);

    private record Site(Block ground, BlockData soil, BlockData plant, BlockData upper) {
        static Site capture(Block ground) {
            if (!BlockSource.loaded(ground.getLocation()) || ground.getY() + 2 >= ground.getWorld().getMaxHeight())
                return null;
            return new Site(ground, ground.getBlockData(), ground.getRelative(BlockFace.UP).getBlockData(),
                    ground.getRelative(BlockFace.UP, 2).getBlockData());
        }

        Block lower() { return ground.getRelative(BlockFace.UP); }
        Block top() { return ground.getRelative(BlockFace.UP, 2); }

        boolean doublePlant() {
            return plant instanceof Bisected lower && lower.getHalf() == Bisected.Half.BOTTOM
                    && upper.getMaterial() == plant.getMaterial() && upper instanceof Bisected high
                    && high.getHalf() == Bisected.Half.TOP;
        }

        Location surface() { return ground.getLocation().add(.5, 1.12, .5); }
    }

    private record Growth(Location at, long born) {}
    private final ArrayDeque<Site> pending = new ArrayDeque<>();
    private final ArrayDeque<Growth> growth = new ArrayDeque<>();
    private final PlantVisuals visuals = new PlantVisuals(this, 48);
    private final long[] timing = {19, -1, 0}; // cadence credit, last cadence tick, next ring
    // Maximum ring, offset capacity, queue bound, level count, descending Y offsets.
    private final int[] scan = new int[17];
    private Object overlay;
    private int slot, radius, maximum, height, budget, maxFlowers, successes;
    private long interval, generation;
    private double reach, price;
    private Location previous;
    private Mode mode;
    private boolean area, changed, busy, cultivated;
    private Block center;
    private Site flower, flowing;
    private Irrigation irrigation;

    public Reshape(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            var gate3025 = BloodGate.Reshape_Reshape_gate1.observe(player.hasMetadata("NPC"));
            if (gate3025.probe == 2) gate3025 = gate3025.observe(bPlayer.canPlantbend());
            if (gate3025.probe == 3) gate3025 = gate3025.observe(MultiAbilityManager.hasMultiAbilityBound(player));
            if (gate3025.accept()) return;
            slot = bPlayer.getCurrentSlot() + 1;
            previous = player.getLocation();
            double[] settings = { Wilds.number(this, "range", BloodTuning.Wilds_Reshape_Range), Wilds.number(this, "cell-stamina", BloodTuning.Wilds_Reshape_CellStamina) };
            int[] limits = { Wilds.ticks(this, "blocks-per-tick", BloodTuning.Wilds_Reshape_BlocksPerTick), Wilds.ticks(this, "expansion-interval", BloodTuning.Wilds_Reshape_ExpansionInterval),
                    Wilds.ticks(this, "height-difference", BloodTuning.Wilds_Reshape_HeightDifference), Wilds.ticks(this, "max-flowers", BloodTuning.Wilds_Reshape_MaxFlowers) };
            if (!BloodRules.roots_settings(settings, limits)) throw new IllegalStateException("Missing cultivation limits");
            reach = settings[0];
            price = settings[1];
            budget = limits[0];
            interval = limits[1];
            height = limits[2];
            maxFlowers = limits[3];
            irrigation = new Irrigation(this);
            start(false);
            if (!CastChecks.active(this)) return;
            var gate3026 = BloodGate.Reshape_Reshape_gate2.observe(CastChecks.maintain(this, true));
            if (gate3026.probe == 2) gate3026 = gate3026.observe(CastChecks.bound(this, slot));
            if (gate3026.probe == 3) gate3026 = gate3026.observe(MultiAbilityManager.hasMultiAbilityBound(player));
            if (gate3026.accept()) { remove(); return; }
            MultiAbilityManager.bindMultiAbility(player, getName());
            if (!MultiAbilityManager.hasMultiAbilityBound(player, getName())) { remove(); return; }
            overlay = MultiAbilityManager.getSessionToken(player);
            var gate3027 = BloodGate.Reshape_Reshape_gate3.observe(active());
            if (gate3027.probe == 2) gate3027 = gate3027.observe(Stamina.spend(this, false));
            if (gate3027.accept()) {
                if (isRemoved()) closeOverlay();
                else remove();
                return;
            }
            ChatUtil.castStarted(this);
        });
    }

    @Override public ArrayList<MultiAbilityInfoSub> getMultiAbilities() {
        var modes = new ArrayList<MultiAbilityInfoSub>();
        for (Mode option : Mode.values()) modes.add(new MultiAbilityInfoSub(option.label, Element.PLANT));
        return modes;
    }

    private boolean active() {
        var policy = BloodGate.Reshape_active;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> overlay != null;
                case 2 -> MultiAbilityManager.getSessionToken(player) == overlay;
                case 3 -> CastChecks.maintain(this, false);
                case 4 -> CastChecks.bound(this, slot);
                case 5 -> bPlayer.canPlantbend();
                case 6 -> player.hasMetadata("NPC");
                case 7 -> previous.getWorld() == player.getWorld();
                case 8 -> MultiAbilityManager.getSessionToken(player) == overlay;
                case 9 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private Mode selected() {
        int index = bPlayer.getCurrentSlot();
        return index >= 0 && index < Mode.values().length ? Mode.values()[index] : null;
    }

    private boolean allowed(Mode option) {
        var gate3028 = BloodGate.Reshape_allowed_gate1.observe(option == null);
        if (gate3028.probe == 2) gate3028 = gate3028.observe(option.selectable);
        if (gate3028.probe == 3) gate3028 = gate3028.observe(selected() != option);
        if (gate3028.probe == 4) gate3028 = gate3028.observe(bPlayer.canCurrentlyBendWithWeapons());
        if (gate3028.probe == 5) gate3028 = gate3028.observe(Wilds.flag(this, option.key() + "enabled", true));
        if (gate3028.accept()) return false;
        String permission = "bending.ability.Reshape." + option.label;
        var decision1435 = BloodGate.Reshape_allowed_decision1.observe(player.isPermissionSet(permission));
        if (decision1435.probe == 2) decision1435 = decision1435.observe(player.hasPermission(permission));
        return decision1435.accept();
    }

    void select(boolean spread) {
        var gate3029 = BloodGate.Reshape_select_gate1.observe(busy);
        if (gate3029.probe == 2) gate3029 = gate3029.observe(active());
        if (gate3029.accept()) return;
        Mode option = selected();
        int gesture = BloodRules.grove_mode(option == null ? -1 : option.ordinal(), mode != null);
        if (gesture < 0) { remove(); return; }
        var gate3030 = BloodGate.Reshape_select_gate2.observe(gesture == 0);
        if (gate3030.probe == 2) gate3030 = gate3030.observe(allowed(option));
        if (gate3030.probe == 3) gate3030 = gate3030.observe(bPlayer.isOnCooldown(option.recovery(spread)));
        if (gate3030.accept()) return;
        Block hit = BlockSource.aimed(player, reach);
        var gate3031 = BloodGate.Reshape_select_gate3.observe(hit == null);
        if (gate3031.probe == 2) gate3031 = gate3031.observe(PermanentTerrain.available(this, hit));
        if (gate3031.accept()) return;
        if (hit.getBlockData() instanceof Bisected half && half.getHalf() == Bisected.Half.TOP) {
            if (hit.getY() <= hit.getWorld().getMinHeight()) return;
            Block bottom = hit.getRelative(BlockFace.DOWN);
            if (bottom.getType() != hit.getType()) return;
            hit = bottom;
        }
        Material material = hit.getType();
        int down = BloodRules.roots_target(option.ordinal(), FLOWERS.contains(material), PRUNABLE.contains(material),
                SOFT.contains(material), hit.getY(), hit.getWorld().getMinHeight());
        if (down < 0) return;
        Site site = Site.capture(down == 0 ? hit : hit.getRelative(BlockFace.DOWN));
        if (!eligible(site, option, true)) return;
        var gate3032 = BloodGate.Reshape_select_gate4.observe(gesture >= 2);
        if (gate3032.probe == 2) gate3032 = gate3032.observe(!irrigation.select(site.ground, gesture == 3));
        if (gate3032.accept()) return;
        var gate3033 = BloodGate.Reshape_select_gate5.observe(active());
        if (gate3033.probe == 2) gate3033 = gate3033.observe(allowed(option));
        if (gate3033.accept()) return;
        mode = option;
        area = spread;
        center = site.ground;
        flower = option.donor ? site : null;
        int configured = option.watered() ? Wilds.ticks(this, "growth-radius", BloodTuning.Wilds_Reshape_GrowthRadius)
                : Wilds.ticks(this, "radius", BloodTuning.Wilds_Reshape_Radius);
        radius = successes = 0;
        int opening = BloodRules.reeds_start(option.ordinal(), area, configured, height, getRunningTicks(), interval, timing, scan);
        if (opening < 0) throw new IllegalStateException("Invalid cultivation scan");
        maximum = scan[0];
        if (opening == 0) pending.add(site);
        else if (opening == 2) {
            for (int ring = 1; ring <= maximum && pending.isEmpty(); ring++) ring(ring);
            while (pending.size() > 1) pending.removeLast();
            if (pending.isEmpty()) finish();
        }
    }

    private boolean eligible(Site site, Mode option, boolean anchor) {
        if (site == null || !BlockSource.loaded(site.ground.getLocation())) return false;
        Material soil = site.soil.getMaterial(), cover = site.plant.getMaterial();
        var gate3034 = BloodGate.Reshape_eligible_gate1.observe(option.soilRequired);
        if (gate3034.probe == 2) gate3034 = gate3034.observe(SOIL.contains(soil));
        if (gate3034.probe == 3) gate3034 = gate3034.observe(site.ground.getWorld().getHighestBlockYAt( site.ground.getX(), site.ground.getZ(), HeightMap.MOTION_BLOCKING_NO_LEAVES) != site.ground.getY());
        if (gate3034.accept()) return false;
        int check = BloodRules.grove_site(option.ordinal(), anchor, cover.isAir(), SOFT.contains(cover),
                site.plant instanceof Ageable, site.soil instanceof Farmland land && land.getMoisture() >= land.getMaximumMoisture(),
                soil == Material.DIRT_PATH, soil == Material.GRASS_BLOCK, cover == Material.SHORT_GRASS,
                site.upper.getMaterial().isAir(), FLOWERS.contains(cover), PRUNABLE.contains(cover),
                flower != null, flower != null && flower.doublePlant(), site.plant instanceof Bisected, site.doublePlant());
        var gate3035 = BloodGate.Reshape_eligible_gate2.observe(check == 0);
        if (gate3035.probe == 2) gate3035 = gate3035.observe(PermanentTerrain.available(this, site.ground));
        if (gate3035.probe == 3) gate3035 = gate3035.observe(PermanentTerrain.available(this, site.lower()));
        if (gate3035.probe == 4) gate3035 = gate3035.observe(check == 5);
        if (gate3035.accept()) return false;
        var gate3036 = BloodGate.Reshape_eligible_gate3.observe(check == 3);
        if (gate3036.probe == 2) gate3036 = gate3036.observe(check == 4);
        if (gate3036.probe == 3) gate3036 = gate3036.observe(flower.plant.isSupported(site.lower()));
        if (gate3036.accept()) return false;
        var decision1436 = BloodGate.Reshape_eligible_decision1.observe(check != 2);
        if (decision1436.probe == 2) decision1436 = decision1436.observe(check != 4);
        if (decision1436.probe == 3) decision1436 = decision1436.observe(PermanentTerrain.available(this, site.top()));
        return decision1436.accept();
    }

    private boolean connected(Site site) {
        Location from = center.getLocation().add(.5, 1.12, .5), to = site.surface();
        double[] route = new double[6];
        if (!BloodRules.reeds_bridge(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), route))
            return false;
        Location high = from.clone();
        high.setY(route[0]);
        Location across = to.clone();
        across.setY(route[0]);
        var decision1437 = BloodGate.Reshape_connected_decision1.observe(CastChecks.permitted(this, from));
        if (decision1437.probe == 2) decision1437 = decision1437.observe(CastChecks.permitted(this, to));
        if (decision1437.probe == 3) decision1437 = decision1437.observe(AirMovementRoute.clear(this, from, new Vector(0, route[1], 0), route[5]));
        if (decision1437.probe == 4) decision1437 = decision1437.observe(AirMovementRoute.clear(this, high, new Vector(route[2], 0, route[3]), route[5]));
        if (decision1437.probe == 5) decision1437 = decision1437.observe(AirMovementRoute.clear(this, across, new Vector(0, route[4], 0), route[5]));
        return decision1437.accept();
    }

    private void ring(int outer) {
        Mode option = mode;
        long turn = generation;
        int[] offsets = new int[scan[1]];
        int used = BloodRules.vine_ring(outer, offsets);
        if (used < 0) throw new IllegalStateException("Invalid growth ring");
        for (int i = 0; i < used; i += 2) {
            var gate3037 = BloodGate.Reshape_ring_gate1.observe(mode == null);
            if (gate3037.probe == 2) gate3037 = gate3037.observe(pending.size() >= scan[2]);
            if (gate3037.probe == 3) gate3037 = gate3037.observe(isRemoved());
            if (gate3037.accept()) return;
            int x = offsets[i], z = offsets[i+1];
            for (int level = 0; level < scan[3]; level++) {
                int y = scan[level+4];
                Location at = center.getLocation().add(x, y, z);
                if (!BlockSource.loaded(at)) continue;
                Site site = Site.capture(at.getBlock());
                var gate3038 = BloodGate.Reshape_ring_gate2.observe(eligible(site, option, false));
                if (gate3038.probe == 2) gate3038 = gate3038.observe(generation == turn);
                if (gate3038.probe == 3) gate3038 = gate3038.observe(connected(site));
                if (gate3038.probe == 4) gate3038 = gate3038.observe(option.watered());
                if (gate3038.probe == 5) gate3038 = gate3038.observe(irrigation.canReach(site.ground));
                if (gate3038.probe == 6) gate3038 = gate3038.observe(generation == turn);
                if (gate3038.accept()) {
                    pending.add(site);
                    break;
                }
                if (generation != turn) return;
            }
        }
    }

    private boolean continuing() {
        Mode option = mode;
        Block anchor = center;
        long turn = generation;
        var gate3039 = BloodGate.Reshape_continuing_gate1.observe(option == null);
        if (gate3039.probe == 2) gate3039 = gate3039.observe(active());
        if (gate3039.probe == 3) gate3039 = gate3039.observe(allowed(option));
        if (gate3039.probe == 4) gate3039 = gate3039.observe(area);
        if (gate3039.probe == 5) gate3039 = gate3039.observe(player.isSneaking());
        if (gate3039.probe == 6) gate3039 = gate3039.observe(PermanentTerrain.available(this, anchor));
        if (gate3039.probe == 7) gate3039 = gate3039.observe(generation != turn);
        if (gate3039.accept()) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        Location surface = anchor.getLocation().add(.5, 1.12, .5);
        double[] sight = {surface.getX()-eye.getX(), surface.getY()-eye.getY(), surface.getZ()-eye.getZ()};
        double d = BloodRules.grove_sight(reach, maximum, sight);
        var gate3040 = BloodGate.Reshape_continuing_gate2.observe(d < 0);
        if (gate3040.probe == 2) gate3040 = gate3040.observe(d > 0);
        if (gate3040.probe == 3) gate3040 = gate3040.observe(BlockSource.clearAim(eye, new Vector(sight[0], sight[1], sight[2]), d, null));
        if (gate3040.accept()) return false;
        var gate3041 = BloodGate.Reshape_continuing_gate3.observe(option.watered());
        if (gate3041.probe == 2) gate3041 = gate3041.observe(irrigation.supplies(anchor));
        if (gate3041.accept()) return false;
        var decision1438 = BloodGate.Reshape_continuing_decision1.observe(generation == turn);
        if (decision1438.probe == 2) decision1438 = decision1438.observe(option.donor);
        if (decision1438.probe == 3) decision1438 = decision1438.observe(flower != null);
        if (decision1438.probe == 4) decision1438 = decision1438.observe(flower.equals(Site.capture(anchor)));
        if (decision1438.probe == 5) decision1438 = decision1438.observe(eligible(flower, option, true));
        if (decision1438.probe == 6) decision1438 = decision1438.observe(generation == turn);
        return decision1438.accept();
    }

    private int frame(int stage, boolean live) {
        return BloodRules.growvine_frame(stage, mode == null ? -1 : mode.ordinal(), live, cultivated, getRunningTicks(),
                area, radius, maximum, pending.size(), flowing != null, budget, interval, timing);
    }

    @Override public void progress() {
        Location at = null;
        int stage = 0;
        for (;;) {
            int command = frame(stage, stage != 0 || active());
            int count = command >>> 4;
            switch (command & 15) {
                case BloodRules.GROWVINE_OP_CLOSE -> { remove(); return; }
                case BloodRules.GROWVINE_OP_CLEAR -> {
                    irrigation.clearFrame();
                    at = player.getLocation();
                    stage = 5;
                }
                case BloodRules.GROWVINE_OP_CONTINUE -> {
                    if (!continuing()) finish();
                    stage = 6;
                }
                case BloodRules.GROWVINE_OP_WALK, BloodRules.GROWVINE_OP_REMEMBER -> {
                    var decision1439 = BloodGate.Reshape_progress_decision1.observe((command & 15) == BloodRules.GROWVINE_OP_WALK);
                    if (decision1439.probe == 2) decision1439 = decision1439.observe(allowed(Mode.PATH));
                    if (decision1439.probe == 3) decision1439 = decision1439.observe(walking(at));
                    if (decision1439.probe == 4) decision1439 = decision1439.observe(bPlayer.isOnCooldown(Mode.PATH.recovery(false)));
                    if (decision1439.accept()) {
                        Block floor = at.clone().subtract(0, .1, 0).getBlock();
                        Site site = Site.capture(floor);
                        if (eligible(site, Mode.PATH, false)) apply(site, Mode.PATH);
                    }
                    previous = at;
                    stage = 1;
                }
                case BloodRules.GROWVINE_OP_EXPAND -> {
                    radius = count;
                    ring(radius);
                    stage = 4;
                }
                case BloodRules.GROWVINE_OP_METER -> stage = 2;
                case BloodRules.GROWVINE_OP_WATER -> {
                    irrigate(count);
                    stage = 3;
                }
                case BloodRules.GROWVINE_OP_EDIT -> {
                    while (count-- > 0 && mode != null && !pending.isEmpty()) {
                        if (apply(pending.removeFirst(), mode)) changed = true;
                    }
                    stage = 3;
                }
                case BloodRules.GROWVINE_OP_FINISH, BloodRules.GROWVINE_OP_DISPLAY -> {
                    if ((command & 15) == BloodRules.GROWVINE_OP_FINISH) finish();
                    if (!isRemoved()) animate();
                    return;
                }
                default -> throw new IllegalStateException("Unknown cultivation frame");
            }
        }
    }

    private boolean walking(Location at) {
        return BloodRules.roots_walking(at.getX() - previous.getX(), at.getY() - previous.getY(),
                at.getZ() - previous.getZ(), player.isOnGround(), player.isFlying(), player.isGliding(), player.isInsideVehicle());
    }

    void teleported(Location destination) {
        boolean same = destination.getWorld() == previous.getWorld();
        int action = BloodRules.reeds_teleport(same, same ? destination.distanceSquared(previous) : 0);
        if (action < 0) { remove(); return; }
        if (action == 0) return;
        previous = destination.clone();
        finish();
    }

    private void irrigate(int count) {
        while (flowing == null && count-- > 0 && !pending.isEmpty()) {
            Site site = pending.removeFirst();
            var effectGate572 = BloodGate.Reshape_irrigate_effect1.observe(site.equals(Site.capture(site.ground)));
            if (effectGate572.probe == 2) effectGate572 = effectGate572.observe(eligible(site, mode, false));
            if (effectGate572.accept()) flowing = site;
        }
        if (flowing == null) return;
        Site site = flowing;
        Irrigation.Result result = site.equals(Site.capture(site.ground)) && eligible(site, mode, false) && connected(site)
                ? irrigation.advance(site.ground) : Irrigation.Result.BLOCKED;
        int action = BloodRules.reeds_flow(result.ordinal(), false, mode == null ? -1 : mode.ordinal(), area, successes, maxFlowers);
        if (action == 0) return;
        irrigation.reset();
        flowing = null;
        var gate3042 = BloodGate.Reshape_irrigate_gate1.observe(action == 2);
        if (gate3042.probe == 2) gate3042 = gate3042.observe(mode != null);
        if (gate3042.probe == 3) gate3042 = gate3042.observe(apply(site, mode));
        if (gate3042.accept()) {
            changed = true;
            int resultCount = BloodRules.reeds_flow(result.ordinal(), true, mode == null ? -1 : mode.ordinal(), area, successes, maxFlowers);
            successes = Math.abs(resultCount);
            if (resultCount < 0) finish();
        }
    }

    private boolean current(Site site, Mode option, long turn) {
        var gate3043 = BloodGate.Reshape_current_gate1.observe(generation != turn);
        if (gate3043.probe == 2) gate3043 = gate3043.observe(active());
        if (gate3043.probe == 3) gate3043 = gate3043.observe(allowed(option));
        if (gate3043.probe == 4) gate3043 = gate3043.observe(site.equals(Site.capture(site.ground)));
        if (gate3043.probe == 5) gate3043 = gate3043.observe(eligible(site, option, false));
        if (gate3043.accept()) return false;
        if (option.walking) return walking(player.getLocation())
                && player.getLocation().subtract(0, .1, 0).getBlock().equals(site.ground);
        var decision1440 = BloodGate.Reshape_current_decision1.observe(mode == option);
        if (decision1440.probe == 2) decision1440 = decision1440.observe(continuing());
        if (decision1440.probe == 3) decision1440 = decision1440.observe(connected(site));
        if (decision1440.probe == 4) decision1440 = decision1440.observe(option.watered());
        if (decision1440.probe == 5) decision1440 = decision1440.observe(irrigation.canReach(site.ground));
        if (decision1440.probe == 6) decision1440 = decision1440.observe(generation == turn);
        return decision1440.accept();
    }

    private boolean apply(Site site, Mode option) {
        long turn = generation;
        var gate3044 = BloodGate.Reshape_apply_gate1.observe(busy);
        if (gate3044.probe == 2) gate3044 = gate3044.observe(current(site, option, turn));
        if (gate3044.accept()) return false;
        busy = true;
        try {
            var edits = plan(site, option);
            var gate3045 = BloodGate.Reshape_apply_gate2.observe(edits.isEmpty());
            if (gate3045.probe == 2) gate3045 = gate3045.observe(growthAllowed(edits, option));
            if (gate3045.accept()) return false;
            if (!PermanentTerrain.commit(this, edits, () -> current(site, option, turn),
                    () -> Stamina.spendAmount(this, price))) return false;
            cultivated = true;
            if (option.walking) recovery(option, false);
            int cue = BloodRules.reeds_growth(option.ordinal(), growth.size(), getRunningTicks());
            if ((cue & 1) != 0) growth.addLast(new Growth(site.surface(), getRunningTicks()));
            if ((cue & 6) != 0) site.ground.getWorld().playSound(site.surface(),
                    (cue & 4) != 0 ? Sound.ITEM_BONE_MEAL_USE : Sound.BLOCK_GRASS_STEP, .42f, 1.2f);
            return true;
        } finally { busy = false; }
    }

    private List<Cell> plan(Site site, Mode option) {
        int[] actions = new int[3];
        int count = BloodRules.roots_edits(option.ordinal(), SOFT.contains(site.plant.getMaterial()), site.doublePlant(),
                site.plant.getMaterial() == Material.SHORT_GRASS, flower != null && flower.doublePlant(), actions);
        if (count < 0) throw new IllegalStateException("Incomplete cultivation plan");
        var edits = new ArrayList<Cell>(count);
        for (int i = 0; i < count; i++) {
            edits.add(switch (actions[i]) {
                case 1 -> new Cell(site.top(), site.upper, Material.AIR.createBlockData());
                case 2 -> new Cell(site.lower(), site.plant, Material.AIR.createBlockData());
                case 3 -> {
                    Farmland tilled = (Farmland) Material.FARMLAND.createBlockData();
                    tilled.setMoisture(tilled.getMaximumMoisture());
                    yield new Cell(site.ground, site.soil, tilled);
                }
                case 4 -> new Cell(site.ground, site.soil, Material.DIRT_PATH.createBlockData());
                case 5 -> new Cell(site.ground, site.soil, Material.GRASS_BLOCK.createBlockData());
                case 6 -> new Cell(site.lower(), site.plant, Material.SHORT_GRASS.createBlockData());
                case 7, 8 -> {
                    boolean upper = actions[i] == 8;
                    Bisected grass = (Bisected) Material.TALL_GRASS.createBlockData();
                    grass.setHalf(upper ? Bisected.Half.TOP : Bisected.Half.BOTTOM);
                    yield upper ? new Cell(site.top(), site.upper, grass) : new Cell(site.lower(), site.plant, grass);
                }
                case 9 -> new Cell(site.lower(), site.plant, flower.plant);
                case 10 -> new Cell(site.top(), site.upper, flower.upper);
                default -> throw new IllegalStateException("Unknown cultivation edit");
            });
        }
        return edits;
    }

    // Let cultivation and protection plugins veto the entire change, including either half of a flower.
    private boolean growthAllowed(List<Cell> edits, Mode option) {
        int plan = BloodRules.growvine_growth(option.donor, option.watered(), option.walking);
        for (Cell edit : edits) {
            var gate3046 = BloodGate.Reshape_growthAllowed_gate1.observe(CastChecks.active(this));
            if (gate3046.probe == 2) gate3046 = gate3046.observe(PermanentTerrain.available(this, edit.block()));
            if (gate3046.accept()) return false;
            BlockData next = null;
            BlockGrowEvent event = null;
            for (int steps = plan; steps != 0; steps >>>= 4) {
                switch (steps & 15) {
                    case BloodRules.GROWVINE_OP_DONOR -> { if (flower == null) return false; }
                    case BloodRules.GROWVINE_OP_MATCHES -> {
                        if (!edit.before().equals(edit.block().getBlockData())) return false;
                        next = edit.after();
                    }
                    case BloodRules.GROWVINE_OP_SUPPORT -> {
                        if (!(next instanceof Bisected half && half.getHalf() == Bisected.Half.TOP)
                                && !next.isSupported(edit.block())) return false;
                    }
                    case BloodRules.GROWVINE_OP_SPREAD, BloodRules.GROWVINE_OP_GROW -> {
                        var proposed = edit.block().getState();
                        proposed.setBlockData(next.clone());
                        event = (steps & 15) == BloodRules.GROWVINE_OP_SPREAD
                                ? new BlockSpreadEvent(edit.block(), flower.lower(), proposed)
                                : new BlockGrowEvent(edit.block(), proposed);
                        Bukkit.getPluginManager().callEvent(event);
                        if (isRemoved()) return false;
                    }
                    case BloodRules.GROWVINE_OP_MODE -> { if (mode != option) return false; }
                    case BloodRules.GROWVINE_OP_ACCEPT -> {
                        var gate3047 = BloodGate.Reshape_growthAllowed_gate2.observe(event.isCancelled());
                        if (gate3047.probe == 2) gate3047 = gate3047.observe(next.equals(event.getNewState().getBlockData()));
                        if (gate3047.accept()) return false;
                    }
                    default -> throw new IllegalStateException("Unknown cultivation proposal");
                }
            }
        }
        return true;
    }

    private void animate() {
        long now = getRunningTicks();
        var visible = List.copyOf(growth);
        double[] shape = new double[visible.size()*7];
        var effectGate573 = BloodGate.Reshape_animate_effect1.observe(visible.isEmpty());
        if (effectGate573.probe == 2) effectGate573 = effectGate573.observe(BloodRules.grove_petals(now, visible.stream().mapToLong(Growth::born).toArray(), Math.PI, shape));
        if (effectGate573.accept())
            throw new IllegalStateException("Missing growth frame");
        for (int i = 0; i < visible.size(); i++) {
            if (shape[7*i] == 0) growth.remove(visible.get(i));
            else shape[7*i+6] = Math.sin(shape[7*i+6]);
        }
        double[] profile = new double[6];
        int petals = visible.isEmpty() ? 0 : BloodRules.reeds_petals(shape, profile);
        for (int j = 0; j < visible.size(); j++) {
            Growth item = visible.get(j);
            int k = j * 7;
            var gate3048 = BloodGate.Reshape_animate_gate1.observe(shape[k] == 0);
            if (gate3048.probe == 2) gate3048 = gate3048.observe(CastChecks.permitted(this, item.at));
            if (gate3048.accept()) continue;
            for (int i = 0; i < petals; i++) {
                double angle = shape[k+1+i];
                var axis = new Vector(Math.cos(angle), shape[k+5], Math.sin(angle));
                visuals.leaf(item.at, axis, shape[k+6], profile[0], profile[1],
                        profile[2+i] == 0 ? Material.AZALEA_LEAVES : Material.FLOWERING_AZALEA_LEAVES);
            }
            if (shape[k] == 2) item.at.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, item.at, 3, .24, .12, .24, 0);
        }
        visuals.endFrame();
    }

    void release() { finish(true); }

    void finish() { finish(false); }

    private void finish(boolean release) {
        long[] next = new long[1];
        int action = BloodRules.reeds_finish(release, area, mode == null ? -1 : mode.ordinal(), changed, generation, next);
        if (action < 0) return;
        generation = next[0];
        Mode ended = mode;
        mode = null;
        pending.clear();
        flower = flowing = null;
        center = null;
        area = changed = false;
        if (irrigation != null) irrigation.reset();
        if (action != 0) recovery(ended, action == 2);
    }

    private void recovery(Mode option, boolean held) {
        long ticks = Wilds.ticks(this, option.key() + (held ? "shift" : "click") + "-cooldown",
                held ? option.hold : option.click);
        long millis = BloodRules.reeds_recovery(ticks);
        if (millis > 0) bPlayer.addCooldown(option.recovery(held), millis);
    }

    private void closeOverlay() {
        var effectGate574 = BloodGate.Reshape_closeOverlay_effect1.observe(overlay != null);
        if (effectGate574.probe == 2) effectGate574 = effectGate574.observe(MultiAbilityManager.getSessionToken(player) == overlay);
        if (effectGate574.accept())
            MultiAbilityManager.unbindMultiAbility(player);
        overlay = null;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            try { finish(); } finally {
                growth.clear();
                visuals.close();
                closeOverlay();
            }
        }
    }

    @Override public String getName() { return "Reshape"; }
    @Override public Location getLocation() { return center != null ? center.getLocation() : previous == null ? null : previous.clone(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.Reshape.getCooldown); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Reshape.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Reshape.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Reshape.isHarmlessAbility; }
}
