package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private static final double EPS = BloodTuning.Constant_TemporarySpiritSize_EPS;
    private static final int MAX_BLOCKS = BloodTuning.Constant_TemporarySpiritSize_MAX_BLOCKS;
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
        var gate2196 = BloodGate.TemporarySpiritSize_acquire_gate1.observe(Bukkit.isPrimaryThread());
        if (gate2196.probe == 2) gate2196 = gate2196.observe(entity == null);
        if (gate2196.probe == 3) gate2196 = gate2196.observe(permit == null);
        if (gate2196.probe == 4) gate2196 = gate2196.observe(entity.isValid());
        if (gate2196.probe == 5) gate2196 = gate2196.observe(entity.isDead());
        if (gate2196.probe == 6) gate2196 = gate2196.observe(entity.isInsideVehicle());
        if (gate2196.probe == 7) gate2196 = gate2196.observe(entity.getPassengers().isEmpty());
        if (gate2196.accept()) return null;
        var attribute = entity.getAttribute(Attribute.SCALE);
        var gate2197 = BloodGate.TemporarySpiritSize_acquire_gate2.observe(attribute == null);
        if (gate2197.probe == 2) gate2197 = gate2197.observe(Double.isFinite(attribute.getValue()));
        if (gate2197.probe == 3) gate2197 = gate2197.observe(attribute.getValue() <= 0);
        if (gate2197.accept()) return null;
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
        var policy = BloodGate.TemporarySpiritSize_normalFits;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Bukkit.isPrimaryThread();
                case 2 -> usable();
                case 3 -> fitsBody(at, 1);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** After a reconnect there is no transient modifier, so current dimensions are native. */
    static boolean clearAtNormalSize(LivingEntity entity, Location at) {
        var gate2198 = BloodGate.TemporarySpiritSize_clearAtNormalSize_gate1.observe(Bukkit.isPrimaryThread());
        if (gate2198.probe == 2) gate2198 = gate2198.observe(at.getWorld() == null);
        if (gate2198.probe == 3) gate2198 = gate2198.observe(entity.getWorld() != at.getWorld());
        if (gate2198.accept()) return false;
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
        var gate2199 = BloodGate.TemporarySpiritSize_resize_gate1.observe(Bukkit.isPrimaryThread());
        if (gate2199.probe == 2) gate2199 = gate2199.observe(usable());
        if (gate2199.accept()) return false;
        double next = BloodRules.soul_resize(requestedFactor);
        if (next == 0) return false;
        var location = entity.getLocation();
        if (next == 1) return restore();
        rememberSafePosition();
        var liveBranch634 = BloodGate.TemporarySpiritSize_resize_branch1.observe(lastSafe == null);
        if (liveBranch634.probe == 2) liveBranch634 = liveBranch634.observe(fits(location, next));
        if (liveBranch634.accept()) return false;
        return install(next);
    }

    /** Call on each active tick or after an authorized move, not just when size changes. */
    public void rememberSafePosition() {
        var gate2200 = BloodGate.TemporarySpiritSize_rememberSafePosition_gate1.observe(Bukkit.isPrimaryThread());
        if (gate2200.probe == 2) gate2200 = gate2200.observe(usable());
        if (gate2200.accept()) return;
        var at = entity.getLocation();
        if (fits(at, 1)) lastSafe = at;
    }

    /**
     * Restore at the current position when possible, else at a verified same-world retreat.
     * Returns false if collision or a plugin veto prevents restoration; keep the lease and retry.
     */
    public boolean restore() {
        if (!Bukkit.isPrimaryThread()) return false;
        long plan = BloodRules.essence_restore(modifier != null, modifier != null && entity.isDead());
        Location at = null, destination = null;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.ESSENCE_OP_DISCARD -> clearOwned();
                case BloodRules.ESSENCE_OP_USABLE -> { if (!usable()) return false; }
                case BloodRules.ESSENCE_OP_CURRENT -> {
                    at = entity.getLocation();
                    if (normalFits(at)) return install(1);
                }
                case BloodRules.ESSENCE_OP_RETREAT -> {
                    int[] offsets = new int[10];
                    int count = BloodRules.tether_recover(lastSafe != null && lastSafe.getWorld() == at.getWorld(), 0, offsets);
                    for (int i = 0; i < count; i++) {
                        int dy = offsets[i];
                        Location trial = dy == 0 ? lastSafe : at.clone().add(0, dy, 0);
                        if (!fits(trial, 1)) continue;
                        destination = dy == 0 ? lastSafe.clone().setDirection(at.getDirection()) : trial;
                        break;
                    }
                    if (destination == null) return false;
                }
                case BloodRules.ESSENCE_OP_TELEPORT -> {
                    if (!entity.teleport(destination, PlayerTeleportEvent.TeleportCause.PLUGIN)) return false;
                }
                // Teleport handlers can redirect the entity. Re-read geometry and protection.
                case BloodRules.ESSENCE_OP_CONFIRM -> { if (!fits(entity.getLocation(), 1)) return false; }
                case BloodRules.ESSENCE_OP_EXPAND -> { return install(1); }
                default -> throw new IllegalStateException("Unknown scale recovery operation");
            }
        }
        return true;
    }

    private boolean usable() {
        var policy = BloodGate.TemporarySpiritSize_usable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> entity.isValid();
                case 2 -> entity.isDead();
                case 3 -> entity.isInsideVehicle();
                case 4 -> entity.getPassengers().isEmpty();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean fits(Location at, double next) {
        var policy = BloodGate.TemporarySpiritSize_fits;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> permit.test(at.clone());
                case 2 -> fitsBody(at, next);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean fitsBody(Location at, double next) {
        var world = at.getWorld();
        if (world == null || world != entity.getWorld()) return false;
        var nativeBox = entity.getBoundingBox();
        double ratio = next / factor;
        var gate2201 = BloodGate.TemporarySpiritSize_fitsBody_gate1.observe(Double.isFinite(ratio));
        if (gate2201.probe == 2) gate2201 = gate2201.observe(ratio <= 0);
        if (gate2201.accept()) return false;
        var box = Clearance.project(nativeBox, entity.getLocation(), at, ratio);
        var gate2202 = BloodGate.TemporarySpiritSize_fitsBody_gate2.observe(world.getWorldBorder().isInside(new Location(world, box.getMinX(), at.getY(), box.getMinZ())));
        if (gate2202.probe == 2) gate2202 = gate2202.observe(world.getWorldBorder().isInside(new Location(world, box.getMaxX(), at.getY(), box.getMaxZ())));
        if (gate2202.accept()) return false;
        return Clearance.clear(world, box);
    }

    private boolean install(double next) {
        var previous = modifier;
        int action = BloodRules.essence_install(factor, next, EPS, previous != null);
        if (action == BloodRules.ESSENCE_OP_KEEP) return true;
        try {
            if (action == BloodRules.ESSENCE_OP_RESET) {
                clearOwned();
                return true;
            }
            var fresh = new AttributeModifier(key, next - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1,
                    EquipmentSlotGroup.ANY);
            var apply = adapter(scale);
            // Build/resolve the adapter before removing an active modifier.
            if (action == BloodRules.ESSENCE_OP_REPLACE) scale.removeModifier(previous);
            try {
                apply.accept(fresh);
            } catch (ReflectiveOperationException | RuntimeException failed) {
                if (action == BloodRules.ESSENCE_OP_REPLACE) {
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
            double[] box = {origin.getMinX(), origin.getMinY(), origin.getMinZ(),
                    origin.getMaxX(), origin.getMaxY(), origin.getMaxZ()};
            if (!BloodRules.soul_body(feet.getX(), feet.getY(), feet.getZ(), destination.getX(), destination.getY(),
                    destination.getZ(), ratio, box)) throw new IllegalArgumentException("Invalid body projection");
            return new BoundingBox(box[0], box[1], box[2], box[3], box[4], box[5]);
        }
        static boolean clear(World world, BoundingBox box) {
            double[] bounds = {box.getMinX(), box.getMinY(), box.getMinZ(),
                    box.getMaxX(), box.getMaxY(), box.getMaxZ()};
            int low = world.getMinHeight();
            int budget = BloodRules.essence_clear(low, bounds[1] < low ? low : world.getMaxHeight(), MAX_BLOCKS, bounds);
            if (budget < 0) return false;
            for (int x = (int) bounds[0]; x <= bounds[3]; x++)
                for (int z = (int) bounds[2]; z <= bounds[5]; z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                    for (int y = (int) bounds[1]; y <= bounds[4]; y++) {
                        if (budget-- == 0) return false;
                        var shapes = world.getBlockAt(x, y, z).getCollisionShape().getBoundingBoxes();
                        for (var shape : shapes)
                            if (shape.clone().shift(x, y, z).overlaps(box)) return false;
                    }
                }
            return true;
        }
    }
}
