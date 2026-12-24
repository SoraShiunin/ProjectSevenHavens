package com.projectsevenhavens.waterbending.plant;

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
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.wilds.Wilds;

/** Permanent surface work. A queued site never grants permission to replace a later edit. */
public final class Reshape extends PlantAbility implements MultiAbility {
    private enum Mode {
        FERTILE("Fertile", 0, 20), PATH("Path", 0, 20), BOOST("Boost", 20, 40),
        REGROW("Regrow", 0, 20), PRUNE("Prune", 0, 20), BLOOM("Bloom", 30, 60), EXIT("Exit", 0, 0);

        final String label;
        final int click, hold;

        Mode(String label, int click, int hold) {
            this.label = label;
            this.click = click;
            this.hold = hold;
        }

        boolean watered() { return this == BOOST || this == BLOOM; }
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
    private final WaterPace.Cadence cadence = new WaterPace.Cadence();
    private Object overlay;
    private int slot, radius, maximum, height, budget, maxFlowers, successes;
    private long interval, next, generation;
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
            if (player.hasMetadata("NPC") || !bPlayer.canPlantbend() || MultiAbilityManager.hasMultiAbilityBound(player)) return;
            slot = bPlayer.getCurrentSlot() + 1;
            previous = player.getLocation();
            reach = Math.clamp(Wilds.number(this, "range", 12), 1, 24);
            price = Math.clamp(Wilds.number(this, "cell-stamina", .75), 0, 10);
            budget = Math.clamp(Wilds.ticks(this, "blocks-per-tick", 3), 1, 8);
            interval = WaterPace.UTILITY.ticks(Math.clamp(Wilds.ticks(this, "expansion-interval", 12), 1, 1200));
            height = Math.clamp(Wilds.ticks(this, "height-difference", 2), 0, 6);
            maxFlowers = Math.clamp(Wilds.ticks(this, "max-flowers", 4), 1, 128);
            irrigation = new Irrigation(this);
            start(false);
            if (!CastChecks.active(this)) return;
            if (!CastChecks.maintain(this, true) || !CastChecks.bound(this, slot)
                    || MultiAbilityManager.hasMultiAbilityBound(player)) { remove(); return; }
            MultiAbilityManager.bindMultiAbility(player, getName());
            if (!MultiAbilityManager.hasMultiAbilityBound(player, getName())) { remove(); return; }
            overlay = MultiAbilityManager.getSessionToken(player);
            if (!active() || !Stamina.spend(this, false)) {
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
        return overlay != null && MultiAbilityManager.getSessionToken(player) == overlay
                && CastChecks.maintain(this, false) && CastChecks.bound(this, slot) && bPlayer.canPlantbend()
                && !player.hasMetadata("NPC") && previous.getWorld() == player.getWorld()
                && MultiAbilityManager.getSessionToken(player) == overlay && !isRemoved();
    }

    private Mode selected() {
        int index = bPlayer.getCurrentSlot();
        return index >= 0 && index < Mode.values().length ? Mode.values()[index] : null;
    }

    private boolean allowed(Mode option) {
        if (option == null || option == Mode.EXIT || selected() != option || !bPlayer.canCurrentlyBendWithWeapons()
                || !Wilds.flag(this, option.key() + "enabled", true)) return false;
        String permission = "bending.ability.Reshape." + option.label;
        return !player.isPermissionSet(permission) || player.hasPermission(permission);
    }

    void select(boolean spread) {
        if (busy || !active()) return;
        Mode option = selected();
        if (option == Mode.EXIT) { remove(); return; }
        if (mode != null || option == Mode.PATH || !allowed(option)
                || bPlayer.isOnCooldown(option.recovery(spread))) return;
        Block hit = BlockSource.aimed(player, reach);
        if (hit == null || !PermanentTerrain.available(this, hit)) return;
        if (hit.getBlockData() instanceof Bisected half && half.getHalf() == Bisected.Half.TOP) {
            if (hit.getY() <= hit.getWorld().getMinHeight()) return;
            Block bottom = hit.getRelative(BlockFace.DOWN);
            if (bottom.getType() != hit.getType()) return;
            hit = bottom;
        }
        if (option == Mode.BLOOM && !FLOWERS.contains(hit.getType())) return;
        boolean plant = option == Mode.BLOOM || option == Mode.PRUNE && PRUNABLE.contains(hit.getType())
                || SOFT.contains(hit.getType()) || option == Mode.REGROW && FLOWERS.contains(hit.getType());
        if (plant && hit.getY() <= hit.getWorld().getMinHeight()) return;
        Site site = Site.capture(plant ? hit.getRelative(BlockFace.DOWN) : hit);
        if (!eligible(site, option, true)) return;
        if (option.watered() && !irrigation.select(site.ground, option == Mode.BLOOM)) return;
        if (!active() || !allowed(option)) return;
        mode = option;
        area = spread;
        center = site.ground;
        flower = option == Mode.BLOOM ? site : null;
        maximum = Math.clamp(option.watered() ? Wilds.ticks(this, "growth-radius", 3)
                : Wilds.ticks(this, "radius", 5), 0, 10);
        radius = successes = 0;
        next = getRunningTicks() + interval;
        if (option != Mode.BLOOM) pending.add(site);
        else if (!area) {
            for (int ring = 1; ring <= maximum && pending.isEmpty(); ring++) ring(ring);
            while (pending.size() > 1) pending.removeLast();
            if (pending.isEmpty()) finish();
        }
    }

    private boolean eligible(Site site, Mode option, boolean anchor) {
        if (site == null || !BlockSource.loaded(site.ground.getLocation())) return false;
        Material soil = site.soil.getMaterial(), cover = site.plant.getMaterial();
        if (option != Mode.PRUNE && (!SOIL.contains(soil) || site.ground.getWorld().getHighestBlockYAt(
                site.ground.getX(), site.ground.getZ(), HeightMap.MOTION_BLOCKING_NO_LEAVES) != site.ground.getY())) return false;
        boolean soft = SOFT.contains(cover);
        boolean valid = switch (option) {
            case FERTILE -> (cover.isAir() || soft || site.plant instanceof Ageable)
                    && (anchor || !(site.soil instanceof Farmland land) || land.getMoisture() < land.getMaximumMoisture());
            case PATH -> soil != Material.DIRT_PATH && (cover.isAir() || soft);
            case BOOST -> cover.isAir() || cover == Material.SHORT_GRASS && site.upper.getMaterial().isAir()
                    || anchor && soft;
            case REGROW -> (anchor || soil != Material.GRASS_BLOCK) && (cover.isAir() || soft || FLOWERS.contains(cover));
            case PRUNE -> PRUNABLE.contains(cover);
            case BLOOM -> anchor ? FLOWERS.contains(cover) : flower != null && cover.isAir()
                    && (!flower.doublePlant() || site.upper.getMaterial().isAir());
            case EXIT -> false;
        };
        if (!valid || !PermanentTerrain.available(this, site.ground)
                || !PermanentTerrain.available(this, site.lower())) return false;
        if (site.plant instanceof Bisected && !site.doublePlant()) return false;
        if (option == Mode.BLOOM && !anchor && !flower.plant.isSupported(site.lower())) return false;
        return !(site.doublePlant() || option == Mode.BOOST && cover == Material.SHORT_GRASS
                || option == Mode.BLOOM && !anchor && flower.doublePlant()) || PermanentTerrain.available(this, site.top());
    }

    private boolean connected(Site site) {
        Location from = center.getLocation().add(.5, 1.12, .5), to = site.surface();
        Location high = from.clone();
        high.setY(Math.max(from.getY(), to.getY()));
        Location across = to.clone();
        across.setY(high.getY());
        return CastChecks.permitted(this, from) && CastChecks.permitted(this, to)
                && AirMovementRoute.clear(this, from, high.toVector().subtract(from.toVector()), .03)
                && AirMovementRoute.clear(this, high, across.toVector().subtract(high.toVector()), .03)
                && AirMovementRoute.clear(this, across, to.toVector().subtract(across.toVector()), .03);
    }

    private void ring(int outer) {
        Mode option = mode;
        long turn = generation;
        int inner = (outer - 1) * (outer - 1);
        for (int x = -outer; x <= outer; x++) for (int z = -outer; z <= outer; z++) {
            if (mode == null || pending.size() >= 384 || isRemoved()) return;
            int square = x * x + z * z;
            if (square <= inner || square > outer * outer) continue;
            for (int y = height; y >= -height; y--) {
                Location at = center.getLocation().add(x, y, z);
                if (!BlockSource.loaded(at)) continue;
                Site site = Site.capture(at.getBlock());
                if (eligible(site, option, false) && generation == turn && connected(site)
                        && (!option.watered() || irrigation.canReach(site.ground)) && generation == turn) {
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
        if (option == null || !active() || !allowed(option) || area && !player.isSneaking()
                || !PermanentTerrain.available(this, anchor) || generation != turn) return false;
        double limit = reach + maximum + 1;
        Location eye = GeneralMethods.getBendingEye(player);
        Location surface = anchor.getLocation().add(.5, 1.12, .5);
        Vector sight = surface.toVector().subtract(eye.toVector());
        double d = sight.length();
        if (d > limit || d > .001 && !BlockSource.clearAim(eye, sight.normalize(), d, null)) return false;
        if (option.watered() && !irrigation.supplies(anchor)) return false;
        return generation == turn && (option != Mode.BLOOM || flower != null
                && flower.equals(Site.capture(anchor)) && eligible(flower, option, true)) && generation == turn;
    }

    @Override public void progress() {
        if (!active() || !cultivated && getRunningTicks() >= 2400) { remove(); return; }
        irrigation.clearFrame();
        Location at = player.getLocation();
        if (mode != null && !continuing()) finish();
        if (mode == null && allowed(Mode.PATH) && walking(at) && !bPlayer.isOnCooldown(Mode.PATH.recovery(false))) {
            Block floor = at.clone().subtract(0, .1, 0).getBlock();
            Site site = Site.capture(floor);
            if (eligible(site, Mode.PATH, false)) apply(site, Mode.PATH);
        }
        previous = at;
        if (mode != null) {
            if (area && radius < maximum && getRunningTicks() >= next) {
                ring(++radius);
                next = getRunningTicks() + interval;
            }
            int count = cadence.budget(budget, WaterPace.UTILITY);
            if (mode != null && mode.watered()) irrigate(count);
            else while (count-- > 0 && mode != null && !pending.isEmpty()) {
                if (apply(pending.removeFirst(), mode)) changed = true;
            }
            if (flowing == null && pending.isEmpty() && (!area || radius >= maximum)) finish();
        }
        if (!isRemoved()) animate();
    }

    private boolean walking(Location at) {
        double dx = at.getX() - previous.getX(), dz = at.getZ() - previous.getZ();
        return dx * dx + dz * dz > .000001 && at.distanceSquared(previous) < 4
                && player.isOnGround() && !player.isFlying() && !player.isGliding() && !player.isInsideVehicle();
    }

    void teleported(Location destination) {
        if (destination.getWorld() != previous.getWorld()) { remove(); return; }
        if (destination.distanceSquared(previous) < .000001) return;
        previous = destination.clone();
        finish();
    }

    private void irrigate(int count) {
        while (flowing == null && count-- > 0 && !pending.isEmpty()) {
            Site site = pending.removeFirst();
            if (site.equals(Site.capture(site.ground)) && eligible(site, mode, false)) flowing = site;
        }
        if (flowing == null) return;
        Site site = flowing;
        Irrigation.Result result = site.equals(Site.capture(site.ground)) && eligible(site, mode, false) && connected(site)
                ? irrigation.advance(site.ground) : Irrigation.Result.BLOCKED;
        if (result == Irrigation.Result.MOVING) return;
        irrigation.reset();
        flowing = null;
        if (result == Irrigation.Result.ARRIVED && mode != null && apply(site, mode)) {
            changed = true;
            if (mode == Mode.BLOOM && ++successes >= (area ? maxFlowers : 1)) finish();
        }
    }

    private boolean current(Site site, Mode option, long turn) {
        if (generation != turn || !active() || !allowed(option) || !site.equals(Site.capture(site.ground))
                || !eligible(site, option, false)) return false;
        if (option == Mode.PATH) return walking(player.getLocation())
                && player.getLocation().subtract(0, .1, 0).getBlock().equals(site.ground);
        return mode == option && continuing() && connected(site) && (!option.watered() || irrigation.canReach(site.ground))
                && generation == turn;
    }

    private boolean apply(Site site, Mode option) {
        long turn = generation;
        if (busy || !current(site, option, turn)) return false;
        busy = true;
        try {
            var edits = plan(site, option);
            if (edits.isEmpty() || !growthAllowed(edits, option)) return false;
            if (!PermanentTerrain.commit(this, edits, () -> current(site, option, turn),
                    () -> Stamina.spendAmount(this, price))) return false;
            cultivated = true;
            if (option == Mode.PATH) recovery(option, false);
            if (growth.size() < 12) growth.addLast(new Growth(site.surface(), getRunningTicks()));
            if (getRunningTicks() % 3 == 0) site.ground.getWorld().playSound(site.surface(),
                    option.watered() ? Sound.ITEM_BONE_MEAL_USE : Sound.BLOCK_GRASS_STEP, .42f, 1.2f);
            return true;
        } finally { busy = false; }
    }

    private List<Cell> plan(Site site, Mode option) {
        var edits = new ArrayList<Cell>(3);
        if (option == Mode.PRUNE || (option == Mode.FERTILE || option == Mode.PATH)
                && SOFT.contains(site.plant.getMaterial())) {
            if (site.doublePlant()) edits.add(new Cell(site.top(), site.upper, Material.AIR.createBlockData()));
            edits.add(new Cell(site.lower(), site.plant, Material.AIR.createBlockData()));
        }
        switch (option) {
            case FERTILE -> {
                Farmland tilled = (Farmland) Material.FARMLAND.createBlockData();
                tilled.setMoisture(tilled.getMaximumMoisture());
                edits.add(new Cell(site.ground, site.soil, tilled));
            }
            case PATH -> edits.add(new Cell(site.ground, site.soil, Material.DIRT_PATH.createBlockData()));
            case REGROW -> edits.add(new Cell(site.ground, site.soil, Material.GRASS_BLOCK.createBlockData()));
            case BOOST -> {
                if (site.plant.getMaterial() == Material.SHORT_GRASS) {
                    Bisected grass = (Bisected) Material.TALL_GRASS.createBlockData();
                    grass.setHalf(Bisected.Half.BOTTOM);
                    edits.add(new Cell(site.lower(), site.plant, grass));
                    grass.setHalf(Bisected.Half.TOP);
                    edits.add(new Cell(site.top(), site.upper, grass));
                } else edits.add(new Cell(site.lower(), site.plant, Material.SHORT_GRASS.createBlockData()));
            }
            case BLOOM -> {
                edits.add(new Cell(site.lower(), site.plant, flower.plant));
                if (flower.doublePlant()) edits.add(new Cell(site.top(), site.upper, flower.upper));
            }
            default -> { }
        }
        return edits;
    }

    // Let cultivation and protection plugins veto the entire change, including either half of a flower.
    private boolean growthAllowed(List<Cell> edits, Mode option) {
        for (Cell edit : edits) {
            if (!CastChecks.active(this) || !PermanentTerrain.available(this, edit.block())
                    || option == Mode.BLOOM && flower == null || !edit.before().equals(edit.block().getBlockData())) return false;
            BlockData next = edit.after();
            if (option.watered() && !(next instanceof Bisected half && half.getHalf() == Bisected.Half.TOP)
                    && !next.isSupported(edit.block())) return false;
            var proposed = edit.block().getState();
            proposed.setBlockData(next.clone());
            BlockGrowEvent event = option == Mode.BLOOM ? new BlockSpreadEvent(edit.block(), flower.lower(), proposed)
                    : new BlockGrowEvent(edit.block(), proposed);
            Bukkit.getPluginManager().callEvent(event);
            if (isRemoved() || option != Mode.PATH && mode != option || event.isCancelled()
                    || !next.equals(event.getNewState().getBlockData())) return false;
        }
        return true;
    }

    private void animate() {
        long now = getRunningTicks();
        growth.removeIf(g -> now - g.born >= 10);
        for (Growth item : List.copyOf(growth)) {
            double t = (now - item.born + 1) / 11d;
            if (!CastChecks.permitted(this, item.at)) continue;
            for (int i = 0; i < 4; i++) {
                double angle = i * Math.PI / 2 + t * .55;
                var axis = new Vector(Math.cos(angle), 1.6 - t * 1.75, Math.sin(angle));
                visuals.leaf(item.at, axis, .54 * Math.sin(Math.PI * t), .075, .35,
                        i % 2 == 0 ? Material.AZALEA_LEAVES : Material.FLOWERING_AZALEA_LEAVES);
            }
            if (now == item.born) item.at.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, item.at, 3, .24, .12, .24, 0);
        }
        visuals.endFrame();
    }

    void release() { if (area) finish(); }

    void finish() {
        generation++;
        Mode ended = mode;
        boolean spent = changed, held = area;
        mode = null;
        pending.clear();
        flower = flowing = null;
        center = null;
        area = changed = false;
        if (irrigation != null) irrigation.reset();
        if (spent && ended != null) recovery(ended, held);
    }

    private void recovery(Mode option, boolean held) {
        long ticks = Wilds.ticks(this, option.key() + (held ? "shift" : "click") + "-cooldown",
                held ? option.hold : option.click);
        if (ticks > 0) bPlayer.addCooldown(option.recovery(held), ticks * 50L);
    }

    private void closeOverlay() {
        if (overlay != null && MultiAbilityManager.getSessionToken(player) == overlay)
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
    @Override public long getCooldown() { return Wilds.cooldown(this, 0); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
