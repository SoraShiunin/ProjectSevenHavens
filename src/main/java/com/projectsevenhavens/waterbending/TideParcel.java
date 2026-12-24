package com.projectsevenhavens.waterbending;

import java.util.ArrayList;
import java.util.Comparator;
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
    private static final int MAX_GATHER_TICKS = 80;
    private World world;
    private Item item;
    private Block source;
    private WaterSourceVolume.Selection selected;
    private ParcelBottle bottle;
    private Location intake;
    private long heldSince;
    private double select, control, reach, speed, launch, streamSpeed, travelled;
    private int search, duration, points;
    private boolean animation, paid, steering, closing;

    public TideParcel(Player player) {
        super(player);
        CastChecks.open(this, this::acquire);
    }

    private void acquire() {
        world = player.getWorld();
        select = Math.clamp(Wilds.number(this, "select-range", 8), 1, 20);
        control = Math.clamp(Wilds.number(this, "control-range", 12), 2, 24);
        reach = Math.clamp(Wilds.number(this, "hold-distance", 2.5), 1, 6);
        speed = WaterPace.UTILITY.scale(Math.clamp(Wilds.number(this, "speed", .4), .05, 1));
        launch = WaterPace.UTILITY.scale(Math.clamp(Wilds.number(this, "launch-speed", .8), .1, 2));
        streamSpeed = WaterPace.UTILITY.scale(Math.clamp(Wilds.number(this, "stream-speed", .7), .15, 2));
        search = Math.clamp(Wilds.ticks(this, "water-search", 2), 1, 5);
        duration = Math.clamp(Wilds.ticks(this, "duration", 120), 1, 1200);
        points = Math.clamp(Wilds.ticks(this, "trail-points", 6), 3, 10);
        animation = Wilds.flag(this, "water-animation", true);

        Mark previous = MARKS.remove(player.getUniqueId());
        if (previous != null) com.projectsevenhavens.util.SourceFocus.forget(player);
        if (HELD.size() >= 256) return;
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
            if (!Wilds.flag(this, "allow-bottles", true) || !WaterReturn.hasWaterBottle(player)) {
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
        if (!CastChecks.active(this) || !available() || !stillSelected()
                || source != null && (!selected.matches(source) || !canGather(source))) {
            remove();
            return;
        }
    }

    /** A moving intake has no claim on the drop. It can still fall, merge or be picked up. */
    private boolean available() {
        return PhysicalObjects.loose(item) && !item.getPersistentDataContainer().has(GRAVITY)
                && visible() && CastChecks.permitted(this, item.getLocation());
    }

    private void take() {
        try {
            if (!available() || arc(hand(), tip()) == null
                    || source != null && (!selected.matches(source) || !canGather(source))
                    || !CastChecks.active(this) || HELD.size() >= 256 || !PhysicalObjects.loose(item)
                    || HELD.putIfAbsent(item.getUniqueId(), this) != null) return;
            PhysicalObjects.manage(item);
            if (!suspend()) return;
            paid = source == null ? bottle.draw(this::commit)
                    : WaterSourceVolume.draw(this, source, DRAW, this::commit);
            if (paid) {
                heldSince = getCurrentTick();
                if (source != null && getCooldown() > 0) bPlayer.addCooldown(this);
            }
        } finally {
            if (!paid || isRemoved()) remove();
        }
    }

    private Item aimed(boolean eligibleOnly) {
        Location eye = GeneralMethods.getBendingEye(player);
        double distance = BlockSource.openReach(eye, eye.getDirection(), eligibleOnly ? Math.min(select, control) : select);
        if (distance <= 0) return null;
        var hit = world.rayTraceEntities(eye, eye.getDirection(), distance, .35,
                entity -> entity instanceof Item drop && (!eligibleOnly || PhysicalObjects.loose(drop) && eligible(drop)));
        return hit != null && hit.getHitEntity() instanceof Item drop ? drop : null;
    }

    /** A separate tap marks finite terrain. Even an unavailable drop occludes the ground behind it. */
    private void mark() {
        Block cell = BlockSource.aimed(player, select);
        if (cell == null || MARKS.size() >= 256 || !WaterSourceVolume.isFinite(this, cell)
                || TempBlock.owns(cell) || aimed(false) != null || !CastChecks.permitted(this, cell.getLocation())
                || !WaterSourceVolume.canSelect(this, cell, DRAW)) return;
        MARKS.put(player.getUniqueId(), new Mark(WaterSourceVolume.Selection.capture(cell),
                player.getInventory().getHeldItemSlot(), getCurrentTick() + 60));
        com.projectsevenhavens.util.SourceFocus.water(player, cell, cell.getType(), 60);
        ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.POSITIVE,
                "Source marked for 3s. Release, then hold Sneak on a drop."), player);
    }

    static void forgetMark(Player player) { MARKS.remove(player.getUniqueId()); }
    static void clearMarks() { MARKS.clear(); }
    static void expireMarks() {
        if (!MARKS.isEmpty()) MARKS.values().removeIf(mark -> getCurrentTick() >= mark.until());
    }

    private boolean stillSelected() {
        Location eye = GeneralMethods.getBendingEye(player);
        double distance = BlockSource.openReach(eye, eye.getDirection(), Math.min(select, control));
        return distance > 0 && item.getBoundingBox().expand(.35)
                .rayTrace(eye.toVector(), eye.getDirection(), distance) != null;
    }

    private boolean eligible(Item drop) {
        return drop.isValid() && !drop.isDead() && drop.getWorld() == world && player.getWorld() == world
                && (drop.getOwner() == null || drop.getOwner().equals(player.getUniqueId()))
                && !drop.hasMetadata("BendingImmunity") && !drop.hasMetadata("BendingMovementImmunity")
                && !drop.isInsideVehicle() && drop.getPassengers().isEmpty() && player.canSee(drop)
                && drop.getLocation().distanceSquared(player.getLocation()) <= control * control;
    }

    private boolean visible() {
        return eligible(item) && SourceExit.clear(this, GeneralMethods.getBendingEye(player),
                item.getLocation().add(0, .24, 0), .15);
    }

    private boolean valid() {
        return HELD.get(item.getUniqueId()) == this && eligible(item) && CastChecks.permitted(this, item.getLocation());
    }

    private boolean commit() {
        return valid() && visible() && !item.hasGravity() && CastChecks.pay(this) && CastChecks.active(this);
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
        if (flag == null || flag != 0 && flag != 1) return;
        if (!drop.hasGravity() && flag == 1) drop.setGravity(true);
        if (flag == 0 || drop.hasGravity()) data.remove(GRAVITY);
    }

    private boolean near(Block cell, Location point) {
        return Math.abs(cell.getX() - point.getBlockX()) <= search && Math.abs(cell.getY() - point.getBlockY()) <= search
                && Math.abs(cell.getZ() - point.getBlockZ()) <= search;
    }

    private Location startPoint(Block cell) {
        // Emerge above the bank before crossing dry ground. Submerged drops can draw underwater.
        return cell.isPassable() && (item == null || tip().getY() < cell.getY() + 1)
                ? cell.getLocation().add(.5, .92, .5) : SourceExit.outside(cell, BlockFace.UP, .04);
    }

    private boolean canGather(Block cell) {
        return !isRemoved() && (near(cell, item.getLocation()) || near(cell, player.getLocation()))
                && CastChecks.permitted(this, cell.getLocation()) && !TempBlock.owns(cell)
                && WaterSourceVolume.canDraw(this, cell, DRAW) && SourceExit.clear(this, startPoint(cell), tip(), .04);
    }

    private Block supply(Mark previous) {
        // The aimed item selects nearby reusable water. Never dry a player's lawn merely for standing on it.
        for (Location point : List.of(item.getLocation(), player.getLocation())) {
            List<Block> candidates = new ArrayList<>();
            for (int x = -search; x <= search; x++) for (int z = -search; z <= search; z++) {
                int bx = point.getBlockX() + x, bz = point.getBlockZ() + z;
                if (!world.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                for (int dy = -search; dy <= search; dy++) {
                    int y = point.getBlockY() + dy;
                    if (y < world.getMinHeight() || y >= world.getMaxHeight()) continue;
                    Block cell = world.getBlockAt(bx, y, bz);
                    if ((cell.getType() == Material.WATER || cell.getType() == Material.BUBBLE_COLUMN
                            || WaterSourceVolume.isIceMaterial(cell.getType())) && !WaterSourceVolume.isFinite(this, cell))
                        candidates.add(cell);
                }
            }
            candidates.sort(Comparator.comparingDouble(b -> b.getLocation().add(.5, .8, .5).distanceSquared(point)));
            for (Block candidate : candidates) if (canGather(candidate)) return candidate;
        }
        // The current sneak ray selects the drop, never the block under or beyond it.
        if (previous != null && previous.slot() == player.getInventory().getHeldItemSlot()
                && getCurrentTick() < previous.until()) {
            Block cell = previous.selected().source();
            if (cell.getWorld() == world && previous.selected().matches(cell)
                    && DynamicSources.visible(GeneralMethods.getBendingEye(player), cell, select)
                    && canGather(cell)) return cell;
        }
        return DynamicSources.next(this, select, 12, this::canGather);
    }

    private Location tip() { return item.getLocation().add(0, .15, 0); }
    private Location hand() { return GeneralMethods.getBendingEye(player).subtract(0, .35, 0); }

    private record Stream(Location origin, Vector delta, double length, double rise) {
        Location point(double fraction) {
            return origin.clone().add(delta.clone().multiply(fraction)).add(0, Math.sin(Math.PI * fraction) * rise, 0);
        }
    }

    /** Test exactly the curved route that is about to be drawn. Under a low roof use a straight stream. */
    private Stream arc(Location start, Location end) {
        if (start.getWorld() != world || end.getWorld() != world || !CastChecks.permitted(this, start)
                || !CastChecks.permitted(this, end)) return null;
        Vector delta = end.toVector().subtract(start.toVector());
        double length = delta.length();
        if (!Double.isFinite(length) || length > 36) return null;
        Stream stream = new Stream(start, delta, length, Math.min(1, .35 + length * .035));
        int samples = Math.max(1, (int) Math.ceil((length + 2 * stream.rise()) / .15));
        for (int i = 0; i <= samples; i++) {
            Location at = stream.point(i / (double) samples);
            if (!CastChecks.permitted(this, at) || !GeneralMethods.projectileClear(world, at.toVector(), .04)) {
                return SourceExit.clear(this, start, end, .04) ? new Stream(start, delta, length, 0) : null;
            }
        }
        return stream;
    }

    @Override public boolean consumesSustainedStamina() { return paid; }

    private void gather() {
        if (getRunningTicks() > MAX_GATHER_TICKS || !Stamina.canAffordActivation(player, this)
                || !available() || source != null && (!selected.matches(source) || !CastChecks.permitted(this, source.getLocation()))) {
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
        if (!player.isSneaking() || !CastChecks.maintain(this, true)) {
            remove();
            return;
        }
        if (!paid) {
            if (getRunningTicks() > 0) gather();
            return;
        }
        if (getCurrentTick() - heldSince > duration || !valid() || item.hasGravity() || !visible()) {
            remove();
            return;
        }
        Stream stream = arc(hand(), tip());
        if (stream == null) { remove(); return; }
        animate(stream);
        if (isRemoved() || !valid()) return;
        Location eye = GeneralMethods.getBendingEye(player);
        Location goal = eye.clone().add(eye.getDirection().multiply(reach));
        Vector motion = goal.toVector().subtract(item.getLocation().toVector());
        if (motion.lengthSquared() > speed * speed) motion.normalize().multiply(speed);
        if (!CastChecks.permitted(this, goal) || !route(motion)) motion.zero();
        if (!move(motion)) remove();
    }

    private void animate(Stream stream) {
        ContactFields.forget(this);
        if (!animation || stream.length() < .05) return;
        travelled = Math.min(stream.length(), travelled + streamSpeed);
        for (int i = 0; i < points && !isRemoved(); i++) {
            double distance = travelled - i * .16;
            if (distance < 0) break;
            Location at = stream.point(distance / stream.length());
            if (!CastChecks.permitted(this, at)) continue;
            if (i == 0) {
                if (reactAt(at, ElementalPart.HELD_WATER)) { remove(); return; }
                ContactFields.publish(this, List.of(at), .1);
                if (isRemoved()) return;
            }
            world.spawnParticle(Particle.FALLING_WATER, at, 1, .025, .025, .025, 0);
            if (getRunningTicks() % 2 == 0) world.spawnParticle(Particle.SPLASH, at, i == 0 ? 3 : 1, .04, .035, .04, 0);
        }
        if (travelled >= stream.length()) travelled = 0;
    }

    /** A cold hit on the actual thread lets the original item fall. The drop is never turned into ice. */
    @Override public boolean accepts(Reaction reaction, CoreAbility other, Location at) {
        return reaction == Reaction.COLD_FREEZES_WATER && paid && !closing && valid();
    }

    @Override public boolean receive(Reaction reaction, CoreAbility other, Location at) {
        if (!accepts(reaction, other, at)) return false;
        world.spawnParticle(Particle.SNOWFLAKE, at, 4, .08, .08, .08, .02);
        remove();
        return true;
    }

    private boolean route(Vector motion) {
        return valid() && motion.lengthSquared() <= 4 && item.getLocation().add(motion)
                .distanceSquared(player.getLocation()) <= control * control && CastChecks.canMove(this, item, motion);
    }

    private boolean move(Vector motion) {
        if (steering || !route(motion)) return false;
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
        if (!paid || steering || isRemoved() || PlantRegrowth.drying(this)) return;
        if (player.isSneaking() && CastChecks.maintain(this, true) && valid() && visible()
                && move(GeneralMethods.getBendingEye(player).getDirection().multiply(launch)))
            item.setPickupDelay(Math.max(10, item.getPickupDelay()));
        remove();
    }

    @Override public void remove() {
        if (player == null || closing || isRemoved()) return;
        closing = true;
        try {
            if (item != null && HELD.remove(item.getUniqueId(), this)) {
                PhysicalObjects.release(item);
                recover(item);
            }
            if (bottle != null) bottle.release();
            if (paid && bottle != null && getCooldown() > 0) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
    }

    @Override public String getName() { return "TideParcel"; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isCollidable() { return false; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 0); }
    @Override public Block getSourceBlock() { return source; }
    @Override public Location getLocation() {
        if (paid || intake == null) return item == null ? null : item.getLocation();
        Location head = WaterIntake.head(this);
        return head != null ? head : intake.clone();
    }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.HELD_WATER; }
}
