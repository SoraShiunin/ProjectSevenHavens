package com.projectsevenhavens.spirit.utilities;

import java.util.Set;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

/** Shared target and geometry rules for the selected Wilds stationary fields. */
public final class SpiritFieldTargets {
    private SpiritFieldTargets() {}
    private static final Set<String> HOSTILES = Set.of("ZOMBIE","ZOMBIE_VILLAGER","HUSK","DROWNED",
            "SKELETON","STRAY","BOGGED","WITHER_SKELETON","CREEPER","SPIDER","CAVE_SPIDER","ENDERMAN",
            "ENDERMITE","SILVERFISH","SLIME","MAGMA_CUBE","WITCH","BLAZE","BREEZE","GHAST","PHANTOM",
            "PILLAGER","VINDICATOR","EVOKER","VEX","RAVAGER","PIGLIN_BRUTE","HOGLIN","ZOGLIN","GUARDIAN",
            "ELDER_GUARDIAN","SHULKER","WITHER","ENDER_DRAGON","WARDEN","CREAKING");

    public static boolean monster(LivingEntity target) { return HOSTILES.contains(target.getType().name()); }

    public static boolean within(CoreAbility source, Location center, double radius, LivingEntity target, boolean self) {
        if (!target.isValid() || target.isDead() || target.getWorld() != center.getWorld()
                || target instanceof Player p && (!p.isOnline() || p.hasMetadata("NPC")
                    || p.getGameMode() == org.bukkit.GameMode.SPECTATOR)) return false;
        BoundingBox box = target.getBoundingBox();
        if (box.getMaxX() < center.getX()-radius || box.getMinX() > center.getX()+radius
                || box.getMaxY() < center.getY()-radius || box.getMinY() > center.getY()+radius
                || box.getMaxZ() < center.getZ()-radius || box.getMinZ() > center.getZ()+radius) return false;
        Location point = box.getCenter().toLocation(center.getWorld());
        if (GeneralMethods.isRegionProtectedFromBuild(source, point)
                || GeneralMethods.isRegionProtectedFromBuild(source, target.getLocation())) return false;
        Location eye = center.clone().add(0, 1, 0);
        var ray = point.toVector().subtract(eye.toVector());
        return self || ray.lengthSquared() < .000001 || center.getWorld().rayTraceBlocks(eye, ray, ray.length(),
                FluidCollisionMode.NEVER, true) == null;
    }
}