package com.projectsevenhavens.spirit.utilities;

import java.util.Set;
import java.util.List;
import java.util.Comparator;
import com.projectsevenhavens.spirit.ability.dark.combo.Infest;
import com.projectsevenhavens.spirit.ability.dark.combo.Pandemonium;
import com.projectsevenhavens.spirit.ability.light.combo.Rejuvenate;
import com.projectsevenhavens.spirit.ability.light.combo.RadiantCorruption;
import com.projectsevenhavens.spirit.ability.light.combo.Awakening;
import com.projectsevenhavens.spirit.ability.light.combo.Sanctuary;
import org.bukkit.Particle;
import org.bukkit.GameMode;
import org.bukkit.entity.ArmorStand;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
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

    private static final List<Class<? extends CoreAbility>> FIELDS = List.of(
            Infest.class, Pandemonium.class, Rejuvenate.class, RadiantCorruption.class);

    private static final Set<java.util.UUID> STARTING = new java.util.HashSet<>();
    private static int pendingWaves, pendingSummons, pendingFields;

    // AbilityStartEvent runs before the live instance is visible in CoreAbility.
    public static boolean begin(CoreAbility cast) {
        Player player = cast.getPlayer();
        if (player == null || !STARTING.add(player.getUniqueId())) return false;
        boolean wave = cast instanceof Sanctuary, summons = cast instanceof Awakening;
        try {
            if (wave) {
                if (CoreAbility.getAbilities(Sanctuary.class).size() + pendingWaves >= 256) return false;
                pendingWaves++;
            } else if (summons) {
                if (CoreAbility.getAbilities(Awakening.class).size() + pendingSummons >= 128) return false;
                pendingSummons++;
            } else {
                if (!available(player, cast instanceof Pandemonium)) return false;
                pendingFields++;
            }
            try {
                cast.start();
                return cast.isStarted() && !cast.isRemoved();
            } finally {
                if (wave) pendingWaves--;
                else if (summons) pendingSummons--;
                else pendingFields--;
            }
        } finally {
            STARTING.remove(player.getUniqueId());
        }
    }

    private static boolean available(Player player, boolean pulling) {
        int global = pendingFields, owned = 0;
        for (var field : FIELDS) {
            global += CoreAbility.getAbilities(field).size();
            if (pulling) owned += CoreAbility.getAbilities(player, field).size();
        }
        return global < 256 && owned < 32;
    }

    private static double horizontalDistanceSquared(Location center, BoundingBox body) {
        double x = center.getX() - Math.clamp(center.getX(), body.getMinX(), body.getMaxX());
        double z = center.getZ() - Math.clamp(center.getZ(), body.getMinZ(), body.getMaxZ());
        return x * x + z * z;
    }

    /** Test the closest edge of the body against a circular field. Each field controls its own height. */
    public static boolean overlapsCircle(Location center, double radius, BoundingBox body) {
        return horizontalDistanceSquared(center, body) <= radius * radius;
    }

    public static boolean overlapsSphere(Location center, double radius, BoundingBox body) {
        double y = center.getY() - Math.clamp(center.getY(), body.getMinY(), body.getMaxY());
        return horizontalDistanceSquared(center, body) + y * y <= radius * radius;
    }

    public static List<LivingEntity> candidates(Location center, double radius, Player owner) {
        var origin = center.toVector();
        return center.getWorld().getNearbyEntities(center, radius, radius, radius).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(e -> e != owner && e.isValid() && !e.isDead() && !(e instanceof ArmorStand)
                        && !(e instanceof Player p && (!p.isOnline() || p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.CREATIVE)))
                .filter(e -> overlapsCircle(center, radius, e.getBoundingBox()))
                .sorted(Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceSquared(origin)))
                .limit(128).toList();
    }

    public static boolean allowed(CoreAbility source, Location point) {
        var world = point.getWorld();
        return !source.isRemoved() && world != null && point.getBlockY() >= world.getMinHeight()
                && point.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                && !GeneralMethods.isRegionProtectedFromBuild(source, point) && !source.isRemoved();
    }

    public static boolean hostile(CoreAbility source, LivingEntity target) {
        return !target.isInvulnerable() && !(target instanceof ArmorStand) && !target.hasMetadata("BendingImmunity")
                && (!(target instanceof Player p) || p.isOnline() && p.getGameMode() != GameMode.CREATIVE
                    && p.getGameMode() != GameMode.SPECTATOR && source.getPlayer().canSee(p))
                && Methods.canTargetOpponent(source.getPlayer(), target, source)
                && allowed(source, target.getBoundingBox().getCenter().toLocation(target.getWorld()));
    }

    private static Location ring(Location center, double angle, double radius, double y) {
        return center.clone().add(radius * Math.cos(angle), y, radius * Math.sin(angle));
    }

    private static void point(CoreAbility source, Location at, Particle particle) {
        if (allowed(source, at)) at.getWorld().spawnParticle(particle, at, 1, 0, 0, 0, 0);
    }

    /** Six advancing spokes per tick, with a second layer over the radiant field. */
    public static void lightRing(CoreAbility source, Location center, double radius, boolean radiant) {
        long age = source.getRunningTicks();
        for (int i = 0; i < 8; i++) point(source, ring(center, i * Math.PI / 4, radius, .2), Particle.ENCHANT);
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians((Math.max(0, age - 1) * 6 + i + 1) % 361 + (radiant ? age * .05 : 0));
            point(source, ring(center, angle, radius, 0), Particle.END_ROD);
            point(source, ring(center, Math.PI / 2 - angle, radius, 0), Particle.END_ROD);
            if (radiant) {
                point(source, ring(center, angle, radius, 3), Particle.END_ROD);
                point(source, ring(center, Math.PI / 2 - angle, radius, 4), Particle.END_ROD);
            }
        }
        double rise = age * Math.PI / 32;
        if (rise < 4 * Math.PI) for (int arm = 0; arm < 3; arm++) {
            var at = ring(center, rise - arm * Math.PI / 1.2, .5 * (4 * Math.PI - rise), .4 * rise);
            if (!allowed(source, at)) continue;
            at.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, new Particle.DustOptions(org.bukkit.Color.fromRGB(0xfffa63), 2));
            at.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, new Particle.DustOptions(org.bukkit.Color.WHITE, 1));
            point(source, at, Particle.ENCHANT);
        }
        var random = java.util.concurrent.ThreadLocalRandom.current();
        for (int i = 0; i < 10; i++) point(source, center.clone().add((random.nextDouble() - .5) * radius,
                random.nextDouble() * .4, (random.nextDouble() - .5) * radius), Particle.ENCHANT);
    }

    public static boolean within(CoreAbility source, Location center, double radius, LivingEntity target, boolean self) {
        if (source.isRemoved() || !target.isValid() || target.isDead() || target.getWorld() != center.getWorld()
                || target instanceof Player p && (!p.isOnline() || p.hasMetadata("NPC")
                    || p.getGameMode() == GameMode.SPECTATOR || !self && p.getGameMode() == GameMode.CREATIVE)) return false;
        BoundingBox box = target.getBoundingBox();
        if (box.getMaxY() < center.getY() - radius || box.getMinY() > center.getY() + radius
                || !overlapsCircle(center, radius, box)) return false;
        Location point = box.getCenter().toLocation(center.getWorld());
        if (!allowed(source, point) || !allowed(source, target.getLocation())) return false;
        Location eye = center.clone().add(0, 1, 0);
        var ray = point.toVector().subtract(eye.toVector());
        return self || ray.lengthSquared() < .000001 || AirMovementRoute.clear(source, eye, ray, .05);
    }
}
