package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.wilds.Wilds;

/** Common ownership for prepared stone moves. An active flight need not occupy the next ready input. */
abstract class StoneCast extends EarthAbility {
    private record Opening(UUID player, Class<?> type) {}
    private static final Set<Opening> OPENING = new HashSet<>();
    private static int models;
    private final List<BlockDisplay> displays = new ArrayList<>();
    final int slot;
    Location origin;
    boolean committed;
    private boolean busy;

    StoneCast(Player player) {
        super(player);
        slot = player == null ? -1 : player.getInventory().getHeldItemSlot();
    }

    /** Guard synchronous ability events as well as a second press during setup. */
    final void open(BooleanSupplier prepare) {
        if (bPlayer == null || getAbilities(getClass()).size() >= 128) return;
        var active = getAbilities(player, getClass());
        if (active.size() >= 6 || active.stream().anyMatch(cast -> !cast.committed && !cast.isRemoved())) return;
        var opening = new Opening(player.getUniqueId(), getClass());
        if (!OPENING.add(opening)) return;
        try {
            input(() -> {
                if (mayBegin() && !isRemoved() && !prepare.getAsBoolean() && isStarted()) remove();
            });
        } finally {
            OPENING.remove(opening);
        }
    }

    final void input(Runnable gesture) {
        if (busy || isRemoved()) return;
        busy = true;
        try {
            gesture.run();
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally {
            busy = false;
        }
    }

    private boolean mayBegin() {
        return bPlayer.canCurrentlyBendWithWeapons() && (this instanceof ComboAbility
                ? bPlayer.canBendIgnoreBinds(this) : bPlayer.canBend(this));
    }

    final boolean selected() {
        return CastChecks.maintain(this, true) && player.getInventory().getHeldItemSlot() == slot
                && bPlayer.canCurrentlyBendWithWeapons() && CastChecks.bound(this, slot + 1);
    }

    final boolean pay() {
        if (committed || !CastChecks.active(this) || !mayBegin() || !CastChecks.active(this)
                || !Stamina.spend(this, false) || !CastChecks.active(this)) return false;
        committed = true;
        ChatUtil.castStarted(this);
        return !isRemoved();
    }

    final Block choose(double reach, Predicate<Block> eligible) {
        Block block = EarthAim.resolve(this, reach, 48, eligible);
        return block != null && eligible.test(block) && !isRemoved() ? block : null;
    }

    final boolean available(Block cell) {
        return EarthPatch.canSelect(player, getName(), cell) && CastChecks.permitted(this, cell.getLocation())
                && (cell.getType().isSolid() || isLavabendable(cell));
    }

    /** Sample the footprint center and edges for a solid collision surface touching the feet. */
    final Block contact(LivingEntity target) {
        var box = target.getBoundingBox();
        if (target.isInsideVehicle() || target.isGliding() || target instanceof Player p && p.isFlying()) return null;
        var feet = target.getLocation();
        double edge = Math.min(2, target.getWidth() * .4);
        for (double dx : new double[] {0, -edge, edge}) for (double dz : new double[] {0, -edge, edge}) {
            Location at = feet.clone().add(dx, -.06, dz);
            if (!CastChecks.permitted(this, at)) continue;
            Block surface = at.getBlock();
            Block floor = surface;
            if (surface.getType() == Material.SNOW) {
                if (!EarthLayers.openSurface(this, surface)) continue;
                floor = surface.getRelative(BlockFace.DOWN);
            }
            if (!EarthColumnGuard.canReadDryCell(this, floor) || !floor.getType().isSolid()
                    || !EarthColumnGuard.unclaimed(floor) && !EarthLayers.settledSource(floor)) continue;
            for (var shape : surface.getCollisionShape().getBoundingBoxes()) {
                var part = shape.clone().shift(surface.getX(), surface.getY(), surface.getZ());
                if (Math.abs(part.getMaxY() - box.getMinY()) <= .08 && part.overlaps(box.clone().expand(0, .081, 0))) return floor;
            }
        }
        return null;
    }

    final boolean unobstructed(Location from, Location to) {
        return from.getWorld() == to.getWorld() && CastChecks.permitted(this, from)
                && AirMovementRoute.clear(this, from, to.toVector().subtract(from.toVector()), .01)
                && !isRemoved();
    }

    final boolean impulse(LivingEntity target, Location before, Vector velocity) {
        return Wilds.hostile(this, target) && target.getWorld() == before.getWorld()
                && target.getLocation().distanceSquared(before) < 1e-6 && CastChecks.canMove(this, target, velocity)
                && GeneralMethods.trySetVelocity(this, target, velocity, (actual, adjusted) ->
                        actual == target && CastChecks.active(this) && Wilds.hostile(this, target)
                                && target.getWorld() == before.getWorld() && target.getLocation().distanceSquared(before) < 1e-6
                                && CastChecks.canMove(this, target, adjusted));
    }

    /** Do not render a half slab, thin plate or fluid for a full cube hitbox. */
    static BlockData model(BlockData original) {
        Material material = original.getMaterial();
        if (material == Material.LAVA) return Material.MAGMA_BLOCK.createBlockData();
        if (original instanceof Slab slab) {
            var full = (Slab) slab.clone();
            full.setWaterlogged(false);
            full.setType(Slab.Type.DOUBLE);
            return full;
        }
        if (material.isOccluding()) return original;
        return (isMetal(material) ? Material.IRON_BLOCK : isSand(material) ? Material.SANDSTONE : Material.STONE).createBlockData();
    }

    final boolean roomForModel() { return models < 256 && CastChecks.active(this); }

    final BlockDisplay show(Location at, BlockData data, float side) {
        if (!roomForModel()) return null;
        BlockDisplay display = MovingBlock.spawn(this, at, model(data), side);
        if (display == null) return null;
        displays.add(display);
        models++;
        Block air = at.getBlock();
        display.setBrightness(new Display.Brightness(isLava(data.getMaterial()) ? 15 : Math.max(9, air.getLightFromBlocks()),
                Math.max(8, air.getLightFromSky())));
        return display;
    }

    final void hide(BlockDisplay display) {
        if (display != null && displays.remove(display)) {
            models--;
            display.remove();
        }
    }

    final void sound(Location at, Sound sound, float volume, float pitch) {
        if (getConfig().getBoolean("Properties.Earth.PlaySound", true) && CastChecks.permitted(this, at))
            at.getWorld().playSound(at, sound, volume, pitch);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); }
        finally { while (!displays.isEmpty()) hide(displays.getLast()); }
    }

    @Override public Location getLocation() { return origin == null ? null : origin.clone(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return true; }
}
