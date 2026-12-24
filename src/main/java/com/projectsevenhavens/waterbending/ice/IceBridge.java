package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.waterbending.WaterPace;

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
    private static final double INLET = 1.31; // A full cell plus half the player's width.
    private static final Map<UUID, ArrayDeque<List<TempBlock>>> TRAILS = new HashMap<>();
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute("SourceRange") private double radius;
    private int lifetime, maximum, slot, height, surface;
    private ConnectedWater supply;
    private boolean gathering = true;
    private boolean paid;
    private final WaterPace.Cadence cadence = new WaterPace.Cadence();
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
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 2000));
            radius = CastChecks.number(CONFIG + "SourceRange", 16, 1, 24);
            lifetime = CastChecks.ticks(CONFIG + "SectionLifetime", 120000, 12000);
            maximum = Math.clamp(getConfig().getInt(CONFIG + "MaxSections", 256), 1, 512);
            previous = player.getLocation();
            height = Location.locToBlock(previous.getY() - .05);
            if (!supported(previous, height)) {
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
        return player.isSwimming() || player.isInWater() || player.getLocation().getBlock().isLiquid()
                || player.getEyeLocation().getBlock().isLiquid();
    }

    // Only a real surface directly underfoot can reset the one-block allowance.
    // In particular a preview step, another bridge and tall grass can never ratchet it higher.
    private boolean supported(Location feet, int y) {
        if (Location.locToBlock(feet.getY() - .05) != y) return false;
        Location point = new Location(feet.getWorld(), feet.getX(), y, feet.getZ());
        if (!CastChecks.permitted(this, point)) return false;
        Block block = point.getBlock();
        if (TempBlock.isTempBlock(block) || TempBlock.hasRecoveryRecord(block)) return false;
        Material type = block.getType();
        if (type == Material.WATER || type == Material.BUBBLE_COLUMN) return true;
        return type.isSolid() && !block.isPassable() && !BlockSource.groundCover(type)
                && block.getBoundingBox().getMaxY() >= feet.getY() - .06;
    }

    private boolean walking() {
        return !submerged() && !player.isInsideVehicle() && !player.isGliding() && !player.isFlying() && !player.isRiptiding();
    }

    private void feedback() {
        String hint = isStarted() ? "No reusable water or natural ice within " : "Aim at reusable water or natural ice within ";
        ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.WARNING, hint + (int) radius + " blocks"), player);
    }

    private Vector direction(Location feet) {
        Vector facing = CastChecks.horizontal(player);
        Vector motion = feet.toVector().subtract(previous.toVector()).setY(0);
        // Follow strafing and backwards travel as well as a turn before the first step.
        if (motion.lengthSquared() > .001) return motion.normalize();
        return facing;
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, !paid) || !CastChecks.bound(this, slot) || !bPlayer.canIcebend()
                || !walking() || previous.getWorld() != player.getWorld() || previous.distanceSquared(player.getLocation()) > 9) {
            remove();
            return;
        }
        Location feet = player.getLocation();
        if (Math.abs(feet.getY() - height - 1) > 2.25
                || !paid && (bPlayer.getCurrentSlot() + 1 != slot || !supported(feet, height))) { remove(); return; }
        // Never replace the initial mark during its draw. A paid bridge may reconnect.
        if (!supply.connected(radius)) {
            if (paid && gathering) WaterIntake.release(this);
            if (!paid || !supply.connect(radius)) { feedback(); remove(); return; }
            gathering = true;
        }
        if (gathering && !intake(feet)) { previous = feet; return; }
        // Keep supply and dismount checks live even when the next tread waits one tick.
        if (!cadence.due(getRunningTicks(), 50, WaterPace.UTILITY)) return;
        build(feet, direction(feet));
        previous = feet;
    }

    private boolean intake(Location feet) {
        Block source = supply.source();
        Location start = source.getLocation().add(.5, .92, .5);
        double x = start.getX() - feet.getX(), z = start.getZ() - feet.getZ();
        double distance = Math.max(Math.abs(x), Math.abs(z));
        // End on the source side, clear of the player's bounding box even on a diagonal.
        // A supply already underfoot needs no lift through the player's legs.
        boolean atFeet = distance <= INLET && Math.abs(start.getY() - feet.getY()) < .25;
        boolean lift = !atFeet && source.getY() < feet.getBlockY() && WaterIntake.head(this) == null;
        Location end;
        if (atFeet) end = start;
        else if (lift) end = start.add(0, .5, 0); // Rise above the bank before crossing the floor.
        else if (distance < .001) end = feet.clone().add(0, .45, INLET);
        else end = feet.clone().add(x * INLET / distance, .45, z * INLET / distance);
        WaterIntake.Status status = WaterIntake.step(this, source, end, !lift);
        if (status == WaterIntake.Status.BLOCKED) { remove(); return false; }
        if (lift || status == WaterIntake.Status.MOVING) return false;
        if (!CastChecks.active(this) || !supply.connected(radius) || !walking()) { remove(); return false; }
        if (!paid) {
            if (!supported(player.getLocation(), height) || !CastChecks.pay(this)) { remove(); return false; }
            paid = true;
            DynamicSources.remember(this, source, source.getType());
            bPlayer.addCooldown(this);
        }
        gathering = false;
        return !isRemoved();
    }

    private void build(Location feet, Vector forward) {
        int x = feet.getBlockX(), z = feet.getBlockZ();
        int dx = Math.abs(forward.getX()) >= Math.abs(forward.getZ()) ? (int) Math.signum(forward.getX()) : 0;
        int dz = dx != 0 ? 0 : (int) Math.signum(forward.getZ());
        boolean moved = !startedWalking || x != lastX || z != lastZ;
        boolean turned = dx != forwardX || dz != forwardZ;
        boolean advancing = startedWalking && (x - lastX) * dx + (z - lastZ) * dz > 0;
        int floor = Location.locToBlock(feet.getY() - .05);
        if (supported(feet, floor)) surface = floor;
        boolean high = feet.getY() >= height + 1.99 && height < surface + 1;
        if (feet.getY() <= height + 1.05) climbed = false;
        if (moved && startedWalking && high && !climbed) {
            height++;
            climbed = true;
        }
        if (moved && startedWalking && feet.getY() <= height + .16) height--;
        if (moved) descending = advancing && player.isSneaking();
        if (!player.isSneaking()) descending = false;
        // A crouching client cannot walk off a full-block ledge. Lower its new tread after crossing the seam.
        boolean mayLower = descending && feet.getY() >= height + .95 && feet.getY() < height + 1.25;
        boolean ascending = high && !climbed && !player.isSneaking();
        // Reserve both rows together before laying or retiring any tiles. Another source
        // must reach the player first, even when switching to clear the next step.
        if ((moved || turned || mayLower || ascending) && supply.clearTread(radius, x, z, dx, dz,
                mayLower ? height - 1 : height, ascending ? height + 1 : height)) {
            gathering = true;
            return;
        }
        boolean lowered = mayLower && lower(feet, x, z, dx, dz);
        if (lowered) {
            height--;
            descending = false;
        }
        if (moved || turned || lowered || ascending) {
            if (moved || lowered) section(feet, x, z, height, dx, dz);
            if (!isRemoved()) section(feet, x + dx, z + dz, height + (ascending ? 1 : 0), dx, dz);
        }
        lastX = x;
        lastZ = z;
        forwardX = dx;
        forwardZ = dz;
        startedWalking = true;
    }

    private boolean lower(Location feet, int x, int z, int dx, int dz) {
        var world = feet.getWorld();
        double edge = (feet.getX() - x - .5) * dx + (feet.getZ() - z - .5) * dz;
        if (edge < -.19) return false;
        var retire = new ArrayList<TempBlock>(2);
        for (int n = 0; n <= 1; n++) {
            Location pos = new Location(world, x - n * dz, height, z + n * dx);
            if (!CastChecks.permitted(this, pos)) return false;
            Block block = pos.getBlock();
            TempBlock current = TempBlock.get(block);
            if (current == null || !current.isExposed() || current.getAbility().orElse(null) != this
                    || !world.getNearbyEntities(BoundingBox.of(block).expand(0,.15,0), e -> e != player && e instanceof LivingEntity).isEmpty()) return false;
            retire.add(current);
        }
        section(feet, x, z, height - 1, dx, dz);
        for (TempBlock current : retire) {
            Block lower = current.getBlock().getRelative(0,-1,0);
            if (isRemoved() || !current.isExposed() || !lower.getType().isSolid()) return false;
        }
        for (TempBlock current : retire) WaterSourceVolume.releaseLayer(current);
        return true;
    }

    private boolean available(Block block) {
        return CastChecks.permitted(this, block.getLocation()) && !TempBlock.isTempBlock(block)
                && !TempBlock.hasRecoveryRecord(block) && !TempBlock.owns(block);
    }

    private boolean soft(Block block) {
        return BlockSource.groundCover(block.getType()) && block.isPassable() && !block.isLiquid()
                && !isWater(block.getBlockData()) && available(block);
    }

    private TempBlock tread(Block block) {
        if (!available(block) || block.equals(supply.source()) || !supply.connected(radius)) return null;
        Material type = block.getType();
        if (!type.isAir() && type != Material.WATER && !soft(block)) return null;
        var ice = Material.ICE.createBlockData();
        if (TempBlock.occupied(block, ice) || !block.getWorld().getNearbyEntities(
                BoundingBox.of(block).expand(0, 2, 0), e -> e instanceof Player p
                && p.getLocation().getY() < block.getY() && (p.isSwimming() || p.isInWater()
                || p.getLocation().getBlock().isLiquid() || p.getEyeLocation().getBlock().isLiquid())).isEmpty()) return null;

        // Validate both halves before borrowing either. Restoration follows the tile even on early melt.
        TempBlock companion = null;
        if (block.getBlockData() instanceof Bisected half) {
            if (half.getHalf() != Bisected.Half.BOTTOM || block.getY() + 1 >= block.getWorld().getMaxHeight()) return null;
            Block upper = block.getRelative(0, 1, 0);
            if (!soft(upper) || upper.getType() != type || !(upper.getBlockData() instanceof Bisected other)
                    || other.getHalf() != Bisected.Half.TOP) return null;
            companion = new TempBlock(upper, Material.AIR.createBlockData(), this).setBendableSource(false);
            if (!companion.isExposed() || block.getType() != type || !available(block)) {
                WaterSourceVolume.releaseLayer(companion);
                return null;
            }
        }
        TempBlock tile = new TempBlock(block, ice, this)
                .setCanSuffocate(false).setBendableSource(false).surface(ElementalPart.ICE, null);
        if (!tile.isExposed() || isRemoved()) {
            WaterSourceVolume.releaseLayer(tile);
            if (companion != null) WaterSourceVolume.releaseLayer(companion);
            return null;
        }
        if (companion != null) tile.addAttachedBlock(companion);
        return tile;
    }

    private void section(Location feet, int x, int z, int y, int dx, int dz) {
        if (y > surface + 1) return;
        var tiles = new ArrayList<TempBlock>(2);
        UUID id = player.getUniqueId();
        for (int n = 0; n <= 1; n++) {
            Location at = new Location(feet.getWorld(), x - n * dz + .5, y + .5, z + n * dx + .5);
            if (!BlockSource.loaded(at) || !CastChecks.permitted(this, at)) continue;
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
            tile.setRevertTime(50L * lifetime);
            at.getWorld().spawnParticle(Particle.SNOWFLAKE, at.add(0,.55,0), 5, .28,.04,.28,.012);
        }
        if (tiles.isEmpty()) return;
        var trail = TRAILS.computeIfAbsent(id, ignored -> new ArrayDeque<>());
        trail.addLast(tiles);
        while (trail.size() > maximum)
            for (TempBlock tile : List.copyOf(trail.removeFirst())) WaterSourceVolume.releaseLayer(tile);
        if (getRunningTicks() % 3 == 0) playIcebendingSound(feet);
    }

    public Block getSourceBlock() { return supply == null ? null : supply.source(); }
    public int activeSections() { return TRAILS.getOrDefault(player.getUniqueId(), new ArrayDeque<>()).size(); }
    public int ownerSlot() { return slot; }
    @Override public boolean consumesSustainedStamina() { return paid && !gathering; }
    @Override public String getName() { return "IceBridge"; }
    @Override public Location getLocation() { return previous == null ? null : previous.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
