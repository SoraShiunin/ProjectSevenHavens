package com.projectsevenhavens.interaction;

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
        return object != null && object.isValid() && !object.isDead() && !object.isInsideVehicle()
                && object.getPassengers().isEmpty() && !object.hasMetadata("BendingImmunity")
                && !object.hasMetadata("BendingMovementImmunity") && !MANAGED.contains(object);
    }

    public static boolean missile(Entity object) {
        return object instanceof Projectile && !(object instanceof FishHook)
                && !(object instanceof AbstractArrow arrow && (arrow.isInBlock() || arrow.isOnGround()))
                && !Smokescreen.getSnowballs().containsKey(object.getEntityId()) && free(object);
    }

    public static boolean loose(Entity object) {
        return missile(object) || (object instanceof Item || object instanceof TNTPrimed
                || object instanceof Minecart || object instanceof Boat || object instanceof FallingBlock falling
                && TempFallingBlock.get(falling) == null && !LavaSurge.getAllFallingBlocks().contains(falling)) && free(object);
    }
}
