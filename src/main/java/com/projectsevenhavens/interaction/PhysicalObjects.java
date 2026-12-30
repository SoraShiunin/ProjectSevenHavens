package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;

import com.projectsevenhavens.chiblocking.Smokescreen;
import com.projectsevenhavens.earthbending.lava.LavaSurge;
import com.projectsevenhavens.util.TempFallingBlock;

/** Physical entities only. The existing managed projectile and falling-block registries own their trajectories. */
public final class PhysicalObjects {
    private PhysicalObjects() {}

    private static final java.util.Set<Entity> MANAGED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** Reserve an otherwise ordinary entity only while a cast owns its trajectory. */
    public static void manage(Entity entity) { MANAGED.add(entity); }
    public static void release(Entity entity) { MANAGED.remove(entity); }

    public static boolean free(Entity object) {
        var policy = BloodGate.PhysicalObjects_free;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> object != null;
                case 2 -> object.isValid();
                case 3 -> object.isDead();
                case 4 -> object.isInsideVehicle();
                case 5 -> object.getPassengers().isEmpty();
                case 6 -> object.hasMetadata("BendingImmunity");
                case 7 -> object.hasMetadata("BendingMovementImmunity");
                case 8 -> MANAGED.contains(object);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean missile(Entity object) {
        return eligible(object, false);
    }

    public static boolean loose(Entity object) {
        return eligible(object, true);
    }

    private static boolean eligible(Entity object, boolean loose) {
        boolean projectile = object instanceof Projectile;
        boolean hook = object instanceof FishHook;
        boolean embedded = projectile && !hook && object instanceof AbstractArrow arrow && (arrow.isInBlock() || arrow.isOnGround());
        var decision812 = BloodGate.PhysicalObjects_eligible_decision1.observe(projectile);
        if (decision812.probe == 2) decision812 = decision812.observe(hook);
        if (decision812.probe == 3) decision812 = decision812.observe(embedded);
        if (decision812.probe == 4) decision812 = decision812.observe(Smokescreen.getSnowballs().containsKey(object.getEntityId()));
        boolean smoke = decision812.accept();
        FallingBlock falling = loose && object instanceof FallingBlock block ? block : null;
        var decision813 = BloodGate.PhysicalObjects_eligible_decision2.observe(falling != null);
        if (decision813.probe == 2) decision813 = decision813.observe(TempFallingBlock.get(falling) != null);
        boolean leased = decision813.accept();
        var decision814 = BloodGate.PhysicalObjects_eligible_decision3.observe(falling != null);
        if (decision814.probe == 2) decision814 = decision814.observe(leased);
        if (decision814.probe == 3) decision814 = decision814.observe(LavaSurge.getAllFallingBlocks().contains(falling));
        boolean lava = decision814.accept();
        return BloodRules.impact_object(loose, projectile, hook, embedded, smoke, object instanceof Item,
                object instanceof TNTPrimed, object instanceof Minecart, object instanceof Boat,
                falling != null, leased, lava) && free(object);
    }
}
