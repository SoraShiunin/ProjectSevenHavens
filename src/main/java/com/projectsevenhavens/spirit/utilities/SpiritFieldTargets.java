package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        var liveBranch628 = BloodGate.SpiritFieldTargets_begin_branch1.observe(player == null);
        if (liveBranch628.probe == 2) liveBranch628 = liveBranch628.observe(STARTING.add(player.getUniqueId()));
        if (liveBranch628.accept()) return false;
        boolean wave = cast instanceof Sanctuary, summons = cast instanceof Awakening;
        try {
            if (wave) {
                if (!BloodRules.soul_field_room(CoreAbility.getAbilities(Sanctuary.class).size() + pendingWaves, 0, false)) return false;
                pendingWaves++;
            } else if (summons) {
                if (!BloodRules.soul_field_room(CoreAbility.getAbilities(Awakening.class).size() + pendingSummons, 0, true)) return false;
                pendingSummons++;
            } else {
                if (!available(player, cast instanceof Pandemonium)) return false;
                pendingFields++;
            }
            try {
                cast.start();
                var decision1016 = BloodGate.SpiritFieldTargets_begin_decision1.observe(cast.isStarted());
                if (decision1016.probe == 2) decision1016 = decision1016.observe(cast.isRemoved());
                return decision1016.accept();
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
        return BloodRules.soul_field_room(global, owned, false);
    }

    private static boolean overlaps(Location center, double radius, BoundingBox body, int shape) {
        return BloodRules.soul_field_overlap(shape, radius, center.getX(), center.getY(), center.getZ(),
                body.getMinX(), body.getMinY(), body.getMinZ(), body.getMaxX(), body.getMaxY(), body.getMaxZ());
    }

    /** Test the closest edge of the body against a circular field. Each field controls its own height. */
    public static boolean overlapsCircle(Location center, double radius, BoundingBox body) {
        return overlaps(center, radius, body, 0);
    }

    public static boolean overlapsSphere(Location center, double radius, BoundingBox body) {
        return overlaps(center, radius, body, 1);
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
        var decision1017 = BloodGate.SpiritFieldTargets_allowed_decision1.observe(source.isRemoved());
        if (decision1017.probe == 2) decision1017 = decision1017.observe(world != null);
        if (decision1017.probe == 3) decision1017 = decision1017.observe(point.getBlockY() >= world.getMinHeight());
        if (decision1017.probe == 4) decision1017 = decision1017.observe(point.getBlockY() < world.getMaxHeight());
        if (decision1017.probe == 5) decision1017 = decision1017.observe(world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
        if (decision1017.probe == 6) decision1017 = decision1017.observe(GeneralMethods.isRegionProtectedFromBuild(source, point));
        if (decision1017.probe == 7) decision1017 = decision1017.observe(source.isRemoved());
        return decision1017.accept();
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
        double[] frame = new double[11];
        boolean spiral = BloodRules.soul_light_ring(source.getRunningTicks(), radiant, frame);
        for (int i = 0; i < 8; i++) point(source, ring(center, i * Math.PI / 4, radius, .2), Particle.ENCHANT);
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(frame[i]);
            point(source, ring(center, angle, radius, 0), Particle.END_ROD);
            point(source, ring(center, Math.PI / 2 - angle, radius, 0), Particle.END_ROD);
            if (radiant) {
                point(source, ring(center, angle, radius, 3), Particle.END_ROD);
                point(source, ring(center, Math.PI / 2 - angle, radius, 4), Particle.END_ROD);
            }
        }
        if (spiral) for (int arm = 0; arm < 3; arm++) {
            var at = ring(center, frame[6 + arm], frame[9], frame[10]);
            if (!allowed(source, at)) continue;
            at.getWorld().spawnParticle(SpiritPalette.LIGHT.particle, at, 1, 0, 0, 0, 0);
            at.getWorld().spawnParticle(Particle.WAX_OFF, at, 1, 0, 0, 0, 0);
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
        if (!overlaps(center, radius, box, 2)) return false;
        Location point = box.getCenter().toLocation(center.getWorld());
        var gate2162 = BloodGate.SpiritFieldTargets_within_gate1.observe(allowed(source, point));
        if (gate2162.probe == 2) gate2162 = gate2162.observe(allowed(source, target.getLocation()));
        if (gate2162.accept()) return false;
        Location eye = center.clone().add(0, 1, 0);
        var ray = point.toVector().subtract(eye.toVector());
        var decision1018 = BloodGate.SpiritFieldTargets_within_decision1.observe(self);
        if (decision1018.probe == 2) decision1018 = decision1018.observe(ray.lengthSquared() < .000001);
        if (decision1018.probe == 3) decision1018 = decision1018.observe(AirMovementRoute.clear(source, eye, ray, .05));
        return decision1018.accept();
    }
}
