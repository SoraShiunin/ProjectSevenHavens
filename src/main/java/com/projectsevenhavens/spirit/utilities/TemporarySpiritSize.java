package com.projectsevenhavens.spirit.utilities;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.Predicate;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.util.BoundingBox;

/**
 * Owns only a single transient SCALE modifier. Caller must retain an unsuccessful restoration
 * until it succeeds or the entity is destroyed. Never persist a modifier or mutate the base scale.
 */
public final class TemporarySpiritSize {
    private static final double EPS = 1e-6;
    private static final int MAX_BLOCKS = 4096;
    private final LivingEntity entity;
    private final AttributeInstance scale;
    private final Predicate<Location> permit;
    private final NamespacedKey key = new NamespacedKey("projectsevenhavens", "spirit_scale_" + UUID.randomUUID());
    private AttributeModifier modifier;
    private Location lastSafe;
    private double factor = 1;

    private TemporarySpiritSize(LivingEntity entity, AttributeInstance scale, Predicate<Location> permit) {
        this.entity = entity;
        this.scale = scale;
        this.permit = permit;
    }

    /** Returns null if the entity cannot be leased or has no rollback point at its current size. */
    public static TemporarySpiritSize acquire(LivingEntity entity, Predicate<Location> permit) {
        if (!Bukkit.isPrimaryThread() || entity == null || permit == null || !entity.isValid()
                || entity.isDead() || entity.isInsideVehicle() || !entity.getPassengers().isEmpty()) return null;
        var attribute = entity.getAttribute(Attribute.SCALE);
        if (attribute == null || !Double.isFinite(attribute.getValue()) || attribute.getValue() <= 0) return null;
        var lease = new TemporarySpiritSize(entity, attribute, permit);
        try {
            // Validate native method availability before any mutation.
            adapter(attribute);
            lease.rememberSafePosition();
            return lease.lastSafe == null ? null : lease;
        } catch (ReflectiveOperationException | RuntimeException unsupported) {
            return null;
        }
    }

    public double factor() { return factor; }

    /** The last place vetted for a normal-sized body. Keep it private to the lease owner. */
    Location safeReturn() { return lastSafe == null ? null : lastSafe.clone(); }

    /** Checks a restored body without moving it or writing an attribute. */
    boolean normalFits(Location at) {
        return Bukkit.isPrimaryThread() && usable() && fitsBody(at, 1);
    }

    /** After a reconnect there is no transient modifier, so current dimensions are native. */
    static boolean clearAtNormalSize(LivingEntity entity, Location at) {
        if (!Bukkit.isPrimaryThread() || at.getWorld() == null || entity.getWorld() != at.getWorld()) return false;
        BoundingBox box = Clearance.project(entity.getBoundingBox(), entity.getLocation(), at, 1);
        var border = at.getWorld().getWorldBorder();
        return border.isInside(new Location(at.getWorld(), box.getMinX(), at.getY(), box.getMinZ()))
                && border.isInside(new Location(at.getWorld(), box.getMaxX(), at.getY(), box.getMaxZ()))
                && Clearance.clear(at.getWorld(), box);
    }

    /** May only be used after death or after the temporary native entity is being discarded. */
    void discardOwnedModifier() {
        if (Bukkit.isPrimaryThread()) clearOwned();
    }

    /** Positive/negative growth use tested shape clearance. Refresh the last normal-sized escape point. */
    public boolean resize(double requestedFactor) {
        if (!Bukkit.isPrimaryThread() || !usable() || !Double.isFinite(requestedFactor)) return false;
        var location = entity.getLocation();
        if (Math.abs(requestedFactor - 1) < EPS) return restore();
        double next = Math.clamp(requestedFactor, 1d / 7, 7);
        rememberSafePosition();
        if (lastSafe == null || !fits(location, next)) return false;
        return install(next);
    }

    /** Call on each active tick or after an authorized move, not just when size changes. */
    public void rememberSafePosition() {
        if (!Bukkit.isPrimaryThread() || !usable()) return;
        var at = entity.getLocation();
        if (fits(at, 1)) lastSafe = at;
    }

    /**
     * Restore at the current position when possible, else at a verified same-world retreat.
     * Returns false if collision or a plugin veto prevents restoration; keep the lease and retry.
     */
    public boolean restore() {
        if (!Bukkit.isPrimaryThread()) return false;
        if (modifier == null) return true;
        if (entity.isDead()) {
            clearOwned();
            return true;
        }
        // Unloaded/offline is not proof of death. Do not remove and assume the location is safe.
        if (!usable()) return false;
        var at = entity.getLocation();
        if (normalFits(at)) return install(1);
        Location destination = lastSafe != null && lastSafe.getWorld() == at.getWorld() && fits(lastSafe, 1)
                ? lastSafe.clone().setDirection(at.getDirection()) : null;
        for (int dy = 1; dy <= 8 && destination == null; dy++) {
            var trial = at.clone().add(0, dy, 0);
            if (fits(trial, 1)) destination = trial;
        }
        if (destination == null || !entity.teleport(destination, PlayerTeleportEvent.TeleportCause.PLUGIN)) return false;
        // Teleport handlers may redirect the entity. Re-read geometry and protection before expanding.
        return usable() && fits(entity.getLocation(), 1) && install(1);
    }

    private boolean usable() {
        return entity.isValid() && !entity.isDead() && !entity.isInsideVehicle() && entity.getPassengers().isEmpty();
    }

    private boolean fits(Location at, double next) {
        return permit.test(at.clone()) && fitsBody(at, next);
    }

    private boolean fitsBody(Location at, double next) {
        var world = at.getWorld();
        if (world == null || world != entity.getWorld()) return false;
        var nativeBox = entity.getBoundingBox();
        double ratio = next / factor;
        if (!Double.isFinite(ratio) || ratio <= 0) return false;
        var box = Clearance.project(nativeBox, entity.getLocation(), at, ratio);
        if (!world.getWorldBorder().isInside(new Location(world, box.getMinX(), at.getY(), box.getMinZ()))
                || !world.getWorldBorder().isInside(new Location(world, box.getMaxX(), at.getY(), box.getMaxZ()))) return false;
        return Clearance.clear(world, box);
    }

    private boolean install(double next) {
        if (Math.abs(factor - next) < EPS) return true;
        var previous = modifier;
        try {
            if (Math.abs(next - 1) < EPS) {
                clearOwned();
                return true;
            }
            var fresh = new AttributeModifier(key, next - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1,
                    EquipmentSlotGroup.ANY);
            var apply = adapter(scale);
            // Build/resolve the adapter before removing an active modifier.
            if (previous != null) scale.removeModifier(previous);
            try {
                apply.accept(fresh);
            } catch (ReflectiveOperationException | RuntimeException failed) {
                if (previous != null) {
                    // Only this named/owned modifier may be rolled back.
                    try { apply.accept(previous); }
                    catch (ReflectiveOperationException | RuntimeException rollback) { failed.addSuppressed(rollback); }
                }
                return false;
            }
            modifier = fresh;
            factor = next;
            return true;
        } catch (ReflectiveOperationException | RuntimeException unsupported) {
            return false;
        }
    }

    private void clearOwned() {
        if (modifier != null) scale.removeModifier(modifier);
        modifier = null;
        factor = 1;
    }

    @FunctionalInterface
    private interface TransientApply { void accept(AttributeModifier modifier) throws ReflectiveOperationException; }

    /** Same exact CraftBukkit transient entry-point fallback as PSH HuntStance; never addModifier. */
    private static TransientApply adapter(AttributeInstance attribute)
            throws ReflectiveOperationException {
        Class<?> craft = attribute.getClass();
        try {
            Method transientMethod = craft.getMethod("addTransientModifier", AttributeModifier.class);
            return modifier -> transientMethod.invoke(attribute, modifier);
        } catch (NoSuchMethodException absent) {
            var field = craft.getDeclaredField("handle");
            if (!field.trySetAccessible()) throw new IllegalAccessException("CraftAttributeInstance.handle");
            Object handle = field.get(attribute);
            var convert = craft.getMethod("convert", AttributeModifier.class);
            var method = handle.getClass().getMethod("addOrUpdateTransientModifier", convert.getReturnType());
            return modifier -> method.invoke(handle, convert.invoke(null, modifier));
        }
    }

    /** Apply only non-persistent native attributes to a form; a caller holds its own token. */
    static boolean applyTransient(AttributeInstance attribute, AttributeModifier modifier) {
        try {
            adapter(attribute).accept(modifier);
            return true;
        } catch (ReflectiveOperationException | RuntimeException unsupported) {
            return false;
        }
    }

    static final class Clearance {
        static BoundingBox project(BoundingBox origin, Location feet, Location destination, double ratio) {
            return new BoundingBox(destination.getX() + (origin.getMinX() - feet.getX()) * ratio,
                    destination.getY() + (origin.getMinY() - feet.getY()) * ratio,
                    destination.getZ() + (origin.getMinZ() - feet.getZ()) * ratio,
                    destination.getX() + (origin.getMaxX() - feet.getX()) * ratio,
                    destination.getY() + (origin.getMaxY() - feet.getY()) * ratio,
                    destination.getZ() + (origin.getMaxZ() - feet.getZ()) * ratio);
        }
        static boolean clear(World world, BoundingBox box) {
            if (box.getMinY() < world.getMinHeight() || box.getMaxY() > world.getMaxHeight()) return false;
            int checked = 0;
            // Expand by a block for collision shapes such as fences that may overhang their block.
            for (int x = (int) Math.floor(box.getMinX()) - 1; x <= Math.floor(box.getMaxX()) + 1; x++)
                for (int z = (int) Math.floor(box.getMinZ()) - 1; z <= Math.floor(box.getMaxZ()) + 1; z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                    for (int y = Math.max(world.getMinHeight(), (int) Math.floor(box.getMinY()) - 1);
                         y <= Math.min(world.getMaxHeight() - 1, Math.floor(box.getMaxY()) + 1); y++) {
                        if (++checked > MAX_BLOCKS) return false;
                        var shapes = world.getBlockAt(x, y, z).getCollisionShape().getBoundingBoxes();
                        for (var shape : shapes)
                            if (shape.clone().shift(x, y, z).overlaps(box)) return false;
                    }
                }
            return true;
        }
    }
}
