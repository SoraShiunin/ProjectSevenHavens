package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.airbending.AirMovementRoute;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;

/** A stationary Wilds gravity well, not an instantaneous velocity reset. */
public class Vortex extends SpiritAbility {
    private static final String CONFIG = "Abilities.Spirits.Neutral.Vortex.";
    private Location origin;
    private long cooldown;
    private int durationTicks;
    private double radius, fullRadius;
    private double pull;
    private int effectLevel;
    private int pulseSlowTicks;
    private final double[] rings = new double[97];

    public Vortex(Player player) {
        super(player);
        var decision966 = BloodGate.Vortex_Vortex_decision1.observe(bPlayer == null);
        if (decision966.probe == 2) decision966 = decision966.observe(player.isSneaking());
        if (decision966.probe == 3) decision966 = decision966.observe(bPlayer.canBendIgnoreBinds(this));
        if (decision966.probe == 4) decision966 = decision966.observe(BloodTuning.Quota_VortexCasts.admit(getAbilities(Vortex.class).size()));
        if (decision966.probe == 5) decision966 = decision966.observe(hasAbility(player, Vortex.class));
        if (decision966.accept()) return;
        Location center = player.getLocation();
        if (!permits(center)) return;
        var cfg = SpiritModule.getConfig();
        double[] plan = new double[4];
        long[] clock = new long[1];
        int stockOrCustomTicks = BloodRules.cyclones_vortex(
                cfg.getLong(CONFIG + "Cooldown", BloodTuning.Read_Vortex_Cooldown),
                cfg.getLong(CONFIG + "Duration", BloodTuning.Read_Vortex_Duration),
                cfg.getDouble(CONFIG + "Radius", BloodTuning.Read_Vortex_Radius),
                cfg.getDouble(CONFIG + "Pull", BloodTuning.Read_Vortex_Pull),
                cfg.getInt(CONFIG + "EffectAmplifier", BloodTuning.Read_Vortex_EffectAmplifier),
                cfg.getLong(CONFIG + "EffectDuration", BloodTuning.Read_Vortex_EffectDuration), plan, clock);
        cooldown = clock[0];
        durationTicks = (int) plan[0];
        radius = plan[1];
        pull = plan[2];
        effectLevel = (int) plan[3];
        pulseSlowTicks = BloodRules.cyclones_pulse(radius, pull, cfg.getInt(CONFIG + "PulseSlowTicks", stockOrCustomTicks));
        if (pulseSlowTicks == 0) return;
        fullRadius = radius;
        origin = center;
        if (!beginSelection()) return;
        var gate2060 = BloodGate.Vortex_Vortex_gate1.observe(selectedAtOrigin(center.getWorld()));
        if (gate2060.probe == 2) gate2060 = gate2060.observe(player.isSneaking());
        if (gate2060.probe == 3) gate2060 = gate2060.observe(bPlayer.canBend(this));
        if (gate2060.probe == 4) gate2060 = gate2060.observe(permits(center));
        if (gate2060.probe == 5) gate2060 = gate2060.observe(isRemoved());
        if (gate2060.probe == 6) gate2060 = gate2060.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
        if (gate2060.accept()) {
            remove();
            return;
        }
        committed = true;
        origin.getWorld().playSound(origin, Sound.BLOCK_BELL_RESONATE, .6f, 2f);
    }

    private boolean committed;

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (committed) bPlayer.addCooldown(this);
    }

    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.Vortex_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> committed;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public void progress() {
        long age = getRunningTicks();
        int[] steps = new int[6];
        int count = BloodRules.skyward_vortex(age, durationTicks, fullRadius, rings, steps);
        for (int i = 0; i < count; i++) {
            switch (steps[i]) {
                case 1 -> {
                    var gate2061 = BloodGate.Vortex_progress_gate1.observe(origin == null);
                    if (gate2061.probe == 2) gate2061 = gate2061.observe(player.isOnline());
                    if (gate2061.probe == 3) gate2061 = gate2061.observe(player.isDead());
                    if (gate2061.probe == 4) gate2061 = gate2061.observe(player.getWorld() != origin.getWorld());
                    if (gate2061.accept()) {
                        remove();
                        return;
                    }
                }
                case 2 -> { remove(); return; }
                case 3 -> {
                    if (!bPlayer.canBendIgnoreBindsCooldowns(this)) { remove(); return; }
                }
                case 4 -> {
                    if (!permits(origin)) { remove(); return; }
                }
                case 5 -> radius = rings[0];
                case 6 -> {
                    if (!GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) pullTargets();
                }
                case 7, 8 -> {
                    var effectGate390 = BloodGate.Vortex_progress_effect1.observe(isRemoved());
                    if (effectGate390.probe == 2) effectGate390 = effectGate390.observe(steps[i] == 8);
                    if (effectGate390.accept()) draw(age);
                }
            }
        }
    }

    private void pullTargets() {
        var world = origin.getWorld();
        if (!permits(origin)) return;
        var from = origin.clone().add(0, 1, 0);
        var nearby = world.getNearbyEntities(origin, radius, radius, radius).stream()
                .filter(this::eligible).toList();
        if (nearby.isEmpty()) return;
        double[] distances = new double[nearby.size()];
        var base = origin.toVector();
        for (int i = 0; i < nearby.size(); ++i)
            distances[i] = nearby.get(i).getBoundingBox().getCenter().distanceSquared(base);
        int[] order = new int[128];
        int count = BloodRules.cyclones_nearest(distances, order);
        double[] ray = new double[4];
        for (int i = 0; i < count; ++i) {
            Entity entity = nearby.get(order[i]);
            var gate2062 = BloodGate.Vortex_pullTargets_gate1.observe(isRemoved());
            if (gate2062.probe == 2) gate2062 = gate2062.observe(player.getWorld() != world);
            if (gate2062.accept()) return;
            if (entity.getWorld() != world) continue;
            var struckAt = entity.getLocation();
            if (!permits(struckAt)) continue;
            var center = entity.getBoundingBox().getCenter().toLocation(world);
            if (!BloodRules.cyclones_ray(center.distanceSquared(origin), radius, center.getX(), center.getY(),
                    center.getZ(), from.getX(), from.getY(), from.getZ(), ray)) continue;
            var direction = new Vector(ray[0], ray[1], ray[2]);
            var gate2063 = BloodGate.Vortex_pullTargets_gate2.observe(permits(center));
            if (gate2063.probe == 2) gate2063 = gate2063.observe(AirMovementRoute.clear(this, from, direction, ray[3]));
            if (gate2063.accept()) continue;
            var proposal = Motion.nextVelocity(entity.getVelocity(), pull);
            var event = new AbilityVelocityAffectEntityEvent(this, entity, proposal);
            player.getServer().getPluginManager().callEvent(event);
            var approved = event.getVelocity();
            var gate2064 = BloodGate.Vortex_pullTargets_gate3.observe(event.isCancelled());
            if (gate2064.probe == 2) gate2064 = gate2064.observe(event.getAffected() != entity);
            if (gate2064.probe == 3) gate2064 = gate2064.observe(approved == null);
            if (gate2064.accept()) continue;
            double[] v = {approved.getX(), approved.getY(), approved.getZ()};
            int action = BloodRules.skyward_pull(entity instanceof LivingEntity, pull, v);
            if (action == 0) continue;
            approved = new Vector(v[0], v[1], v[2]);
            if (!permitsPull(entity, struckAt, approved)) continue;
            entity.setVelocity(approved);
            if (action == 2) ((LivingEntity) entity).addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, pulseSlowTicks, effectLevel));
        }
    }

    private boolean permitsPull(Entity entity, Location struckAt, Vector impulse) {
        final var world = struckAt.getWorld();
        var gate2065 = BloodGate.Vortex_permitsPull_gate1.observe(world == null);
        if (gate2065.probe == 2) gate2065 = gate2065.observe(isRemoved());
        if (gate2065.probe == 3) gate2065 = gate2065.observe(origin == null);
        if (gate2065.probe == 4) gate2065 = gate2065.observe(origin.getWorld() != world);
        if (gate2065.probe == 5) gate2065 = gate2065.observe(player.isOnline());
        if (gate2065.probe == 6) gate2065 = gate2065.observe(player.isDead());
        if (gate2065.probe == 7) gate2065 = gate2065.observe(player.getWorld() != world);
        if (gate2065.probe == 8) gate2065 = gate2065.observe(entity.getWorld() != world);
        if (gate2065.accept()) return false;
        double[] probes = new double[26 * 3];
        int end = BloodRules.skyward_route(entity.getLocation().distanceSquared(struckAt),
                impulse.getX(), impulse.getY(), impulse.getZ(), probes);
        var gate2066 = BloodGate.Vortex_permitsPull_gate2.observe(end < 0);
        if (gate2066.probe == 2) gate2066 = gate2066.observe(permits(origin));
        if (gate2066.probe == 3) gate2066 = gate2066.observe(permits(player.getLocation()));
        if (gate2066.probe == 4) gate2066 = gate2066.observe(permits(struckAt));
        if (gate2066.probe == 5) gate2066 = gate2066.observe(eligible(entity));
        if (gate2066.probe == 6) gate2066 = gate2066.observe(end == 0);
        if (gate2066.accept()) return false;
        for (int k = 0; k < end; k += 3) {
            if (!permits(struckAt.clone().add(probes[k], probes[k+1], probes[k+2]))) return false;
        }
        return true;
    }

    private boolean permits(Location at) {
        final var world = at.getWorld();
        var decision967 = BloodGate.Vortex_permits_decision1.observe(world != null);
        if (decision967.probe == 2) decision967 = decision967.observe(at.getBlockY() >= world.getMinHeight());
        if (decision967.probe == 3) decision967 = decision967.observe(at.getBlockY() < world.getMaxHeight());
        if (decision967.probe == 4) decision967 = decision967.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
        if (decision967.probe == 5) decision967 = decision967.observe(world.getWorldBorder().isInside(at));
        if (decision967.probe == 6) decision967 = decision967.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
        return decision967.accept();
    }

    static final class Motion {
        private Motion() {}
        static Vector nextVelocity(Vector initial, double downward) {
            double[] v = {initial.getX(), initial.getY(), initial.getZ()};
            BloodRules.spirit_vortex(false, downward, v);
            return new Vector(v[0], v[1], v[2]);
        }
    }

    // Cache only the checks applicable to the concrete class. Each probe reads live state.
    private static final ClassValue<int[]> TARGET_CHECKS = new ClassValue<>() {
        @Override protected int[] computeValue(Class<?> kind) {
            int[] checks = new int[13];
            int length = BloodRules.skyward_target(Display.class.isAssignableFrom(kind), ArmorStand.class.isAssignableFrom(kind),
                    LivingEntity.class.isAssignableFrom(kind), Player.class.isAssignableFrom(kind),
                    Tameable.class.isAssignableFrom(kind), Projectile.class.isAssignableFrom(kind), checks);
            return java.util.Arrays.copyOf(checks, length);
        }
    };

    private boolean eligible(Entity entity) {
        int[] checks = TARGET_CHECKS.get(entity.getClass());
        if (checks.length == 0) return false;
        for (int check : checks) {
            boolean allowed = switch (check) {
                case 1 -> !entity.hasMetadata("BendingImmunity");
                case 2 -> !entity.hasMetadata("BendingMovementImmunity");
                case 3 -> !entity.isInvulnerable();
                case 4 -> !GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation());
                case 5 -> ((Player) entity).getGameMode() != GameMode.CREATIVE;
                case 6 -> ((Player) entity).getGameMode() != GameMode.SPECTATOR;
                case 7 -> {
                    var tame = (Tameable) entity;
                    yield tame.getOwner() == null || !tame.getOwner().getUniqueId().equals(player.getUniqueId());
                }
                case 8 -> !(((Projectile) entity).getShooter() instanceof LivingEntity shooter)
                        || Methods.canTargetOpponent(player, shooter, this);
                case 9 -> Methods.canHarm(this, (LivingEntity) entity);
                case 10 -> !entity.equals(player);
                case 11 -> entity.isValid();
                case 12 -> !entity.isDead();
                case 13 -> false;
                default -> false;
            };
            if (!allowed) return false;
        }
        return true;
    }

    private void draw(long age) {
        var world = origin.getWorld();
        for (int i = 1; i < rings.length; i += 3) {
            double angle = rings[i], r = rings[i + 1];
            var point = origin.clone().add(Math.cos(angle) * r, rings[i + 2], Math.sin(angle) * r);
            var gate2067 = BloodGate.Vortex_draw_gate1.observe(!world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
            if (gate2067.probe == 2) gate2067 = gate2067.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
            if (gate2067.accept()) continue;
            world.spawnParticle(Particle.REVERSE_PORTAL, point, 1, 0, 0, 0, 0);
            world.spawnParticle(Particle.ENCHANTED_HIT, point, 1, 0, 0, 0, .015);
            if (point.getBlock().isLiquid()) world.spawnParticle(Particle.CURRENT_DOWN, point, 1);
        }
    }

    @Override public String getName() { return "Vortex"; }
    @Override public Location getLocation() { return origin; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(CONFIG + "Enabled", BloodTuning.Read_Vortex_Enabled); }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Vortex.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Vortex.isHarmlessAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Vortex.isExplosiveAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Vortex.isIgniteAbility; }
}
