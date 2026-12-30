package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Wilds' selected swept breath, not the experimental flame cone or the earlier broad breath. */
public final class FireBreath extends FireAbility {
    private static final String CONFIG = "Abilities.Fire.FireBreath.";
    public static final String MOB_DAMAGE = "FireBreathMob" + Attribute.DAMAGE;
    private static final double STEP = BloodTuning.Constant_FireBreath_STEP;
    private static final long HIT_INTERVAL = BloodTuning.Constant_FireBreath_HIT_INTERVAL;
    private static final int FIRE_TICKS = BloodTuning.Constant_FireBreath_FIRE_TICKS;
    private final Map<UUID, Long> hits = new HashMap<>();

    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(MOB_DAMAGE) private double mobDamage;
    private final long durationTicks;
    private final long meltInterval;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private final World castWorld;
    private Location location;
    private static final double BRACE_COS = Math.cos(Math.toRadians(8));
    private Location brace;
    private Vector braceAim;
    private boolean focused;
    private final double[] cone = new double[51 * 7];
    private final int[] corridor = new int[4];

    public FireBreath(final Player player) {
        super(player);
        this.range = getConfig().getDouble(CONFIG + "Range", BloodTuning.Read_FireBreath_Range);
        double[] amounts = {
            getConfig().getDouble(CONFIG + "Damage", BloodTuning.Read_FireBreath_Damage),
            getConfig().getDouble(CONFIG + "MobDamage", BloodTuning.Read_FireBreath_MobDamage)
        };
        long[] clock = {
            getConfig().getLong(CONFIG + "DurationTicks", BloodTuning.Read_FireBreath_DurationTicks),
            getConfig().getLong(CONFIG + "MeltIntervalTicks", BloodTuning.Read_FireBreath_MeltIntervalTicks),
            getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_FireBreath_Cooldown)
        };
        BloodRules.speed_breath_config(clock, amounts);
        this.damage = amounts[0];
        this.mobDamage = amounts[1];
        this.durationTicks = clock[0];
        this.meltInterval = clock[1];
        this.cooldown = clock[2];
        this.castWorld = player == null ? null : player.getWorld();
        var decision663 = BloodGate.FireBreath_FireBreath_decision1.observe(player == null);
        if (decision663.probe == 2) decision663 = decision663.observe(this.bPlayer == null);
        if (decision663.probe == 3) decision663 = decision663.observe(this.bPlayer.canBend(this));
        if (decision663.probe == 4) decision663 = decision663.observe(this.loaded(player.getEyeLocation()));
        if (decision663.probe == 5) decision663 = decision663.observe(RegionProtection.isRegionProtected(this, player.getEyeLocation()));
        if (decision663.probe == 6) decision663 = decision663.observe(BloodTuning.Quota_FireBreathCasts.admit(CoreAbility.getAbilities(FireBreath.class).size()));
        if (decision663.probe == 7) decision663 = decision663.observe(CoreAbility.hasAbility(player, FireBreath.class));
        if (decision663.accept()) {
            return;
        }

        this.location = player.getEyeLocation();
        if (grounded()) {
            brace = player.getLocation();
            braceAim = GeneralMethods.getBendingEye(player).getDirection();
        }
        this.start();
    }

    private boolean grounded() {
        Location floor = player.getLocation().subtract(0, .06, 0);
        var decision664 = BloodGate.FireBreath_grounded_decision1.observe(player.isOnGround());
        if (decision664.probe == 2) decision664 = decision664.observe(player.isFlying());
        if (decision664.probe == 3) decision664 = decision664.observe(player.isInsideVehicle());
        if (decision664.probe == 4) decision664 = decision664.observe(player.isInWater());
        if (decision664.probe == 5) decision664 = decision664.observe(loaded(floor));
        if (decision664.probe == 6) decision664 = decision664.observe(floor.getBlock().getType().isSolid());
        if (decision664.probe == 7) decision664 = decision664.observe(RegionProtection.isRegionProtected(this, floor));
        return decision664.accept();
    }

    private Vector aim(Location eye, long age) {
        Vector direction = eye.getDirection().normalize();
        if (brace == null) return direction;
        boolean stable = grounded();
        double[] offset = new double[9];
        int state = BloodRules.torch_focus(age, stable, stable ? brace.distanceSquared(player.getLocation()) : 0,
                stable ? braceAim.dot(direction) : 0, BRACE_COS, direction.getX(), direction.getY(), direction.getZ(),
                Math.cos(age * 1.6), Math.sin(age * 1.6), offset);
        if (state < 0) {
            brace = null;
            focused = false;
            return direction;
        }
        if (state > 0) {
            Location spark = eye.clone().add(offset[0], offset[1], offset[2]).add(offset[3], offset[4], offset[5])
                    .add(offset[6], offset[7], offset[8]);
            var effectGate212 = BloodGate.FireBreath_aim_effect1.observe(loaded(spark));
            if (effectGate212.probe == 2) effectGate212 = effectGate212.observe(RegionProtection.isRegionProtected(this, spark));
            if (effectGate212.accept())
                playFirebendingParticles(spark, 1, 0, 0, 0);
            return direction;
        }
        if (!focused) {
            focused = true;
            braceAim = direction;
            if (getConfig().getBoolean("Properties.Fire.PlaySound"))
                castWorld.playSound(eye, Sound.ENTITY_BLAZE_SHOOT, .3f, 1.7f);
        }
        return braceAim;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (isStarted()) bPlayer.addCooldown(this);
    }

    @Override
    public void progress() {
        final long tick = CoreAbility.getCurrentTick();
        final long age = tick - this.getStartTick();
        final int cadence;
        if (!this.player.isSneaking() || !this.player.isOnline() || this.player.isDead()
                || this.player.getWorld() != this.castWorld || !this.bPlayer.canBendIgnoreBindsCooldowns(this) || !this.bPlayer.canCurrentlyBendWithWeapons()
                || (cadence = BloodRules.torch_cadence(age, durationTicks, meltInterval)) < 0) {
            this.remove();
            return;
        }

        final Location origin = GeneralMethods.getBendingEye(this.player);
        this.location = origin;
        var gate1200 = BloodGate.FireBreath_progress_gate1.observe(this.loaded(origin));
        if (gate1200.probe == 2) gate1200 = gate1200.observe(RegionProtection.isRegionProtected(this, origin));
        if (gate1200.accept()) {
            this.remove();
            return;
        }
        final World world = this.player.getWorld();
        if ((cadence & 1) != 0) {
            world.playSound(origin, Sound.BLOCK_FIRE_AMBIENT, 0.55f, 1.1f);
        }

        final Vector direction = aim(origin, age);
        final Set<Block> sampled = new HashSet<>();
        final int meltBudget = BloodRules.speed_melt_budget(cadence);
        if (!hits.isEmpty()) {
            long[] times = new long[hits.size()];
            int cursor = 0;
            for (long previousHit : hits.values()) times[cursor++] = previousHit;
            if (BloodRules.speed_expire(tick, HIT_INTERVAL, times) != 0) {
                var entries = hits.values().iterator();
                for (long expired : times) {
                    entries.next();
                    if (expired != 0) entries.remove();
                }
            }
        }
        Location previous = origin;
        int count = BloodRules.torch_cone(age, focused, range, STEP,
                direction.getX(), direction.getY(), direction.getZ(), cone);
        for (int i = 0; i < count; i += 7) {
            final Location point = origin.clone().add(cone[i], cone[i+1], cone[i+2]);
            var gate1201 = BloodGate.FireBreath_progress_gate2.observe(this.loadedAlong(previous, point));
            if (gate1201.probe == 2) gate1201 = gate1201.observe(RegionProtection.isRegionProtected(this, point));
            if (gate1201.probe == 3) gate1201 = gate1201.observe(AirShield.blocksAttack(this, previous, point));
            if (gate1201.probe == 4) gate1201 = gate1201.observe(FireShield.isWithinShield(point, this.player));
            if (gate1201.accept()) {
                break;
            }

            RayTraceResult contact = trace(world, previous, point);
            final Block cell = point.getBlock();
            var gate1202 = BloodGate.FireBreath_progress_gate3.observe(sampled.size() < meltBudget);
            if (gate1202.probe == 2) gate1202 = gate1202.observe(sampled.add(cell));
            if (gate1202.probe == 3) gate1202 = gate1202.observe(contact == null);
            if (gate1202.probe == 4) gate1202 = gate1202.observe(cell.equals(contact.getHitBlock()));
            if (gate1202.probe == 5) gate1202 = gate1202.observe(this.meltIce(cell));
            if (gate1202.accept()) {
                world.spawnParticle(Particle.SMOKE, cell.getLocation().add(.5, .5, .5), 2, .1, .1, .1, 0);
                contact = trace(world, previous, point);
            }
            var gate1203 = BloodGate.FireBreath_progress_gate4.observe(contact != null);
            if (gate1203.probe == 2) gate1203 = gate1203.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(this, previous, point.toVector().subtract(previous.toVector()), .1));
            if (gate1203.accept()) {
                break;
            }
            previous = point;
            ContactFields.intercept(this, point);
            if (isRemoved()) return;
            this.location = point;

            if ((cadence & 4) != 0) {
                final double flameSpread = cone[i + 3];
                this.playFirebendingParticles(point, 2, flameSpread, flameSpread, flameSpread);
                if ((cadence & 8) != 0) {
                    final double smokeSpread = cone[i + 4];
                    world.spawnParticle(Particle.SMOKE, point, 1, smokeSpread, smokeSpread, smokeSpread, 0);
                }
            }

            final double query = cone[i + 5];
            final double reach = cone[i + 6];
            targets: for (final var entity : world.getNearbyEntities(point, query, query, query)) {
                if (!(entity instanceof LivingEntity target) || target.equals(this.player) || target.isDead()
                        || target.isInvulnerable() || !canAffectTarget(this, target) || this.hits.containsKey(target.getUniqueId())) {
                    continue;
                }
                final Location center = target.getBoundingBox().getCenter().toLocation(world);
                long contactPlan = BloodRules.finaljetstream_breath(center.distanceSquared(point), reach, target instanceof Player);
                var gate1204 = BloodGate.FireBreath_progress_gate5.observe(contactPlan == 0);
                if (gate1204.probe == 2) gate1204 = gate1204.observe(this.loadedAlong(point, center));
                if (gate1204.probe == 3) gate1204 = gate1204.observe(RegionProtection.isRegionProtected(this, target.getLocation()));
                if (gate1204.probe == 4) gate1204 = gate1204.observe(RegionProtection.isRegionProtected(this, center));
                if (gate1204.accept()) continue;
                double contactDamage = 0;
                for (; contactPlan != 0; contactPlan >>>= 4) {
                    switch ((int) (contactPlan & 15)) {
                        case BloodRules.FINALJETSTREAM_OP_PVP -> { if (!world.getPVP()) continue targets; }
                        case BloodRules.FINALJETSTREAM_OP_CREATIVE -> { if (((Player) target).getGameMode() == GameMode.CREATIVE) continue targets; }
                        case BloodRules.FINALJETSTREAM_OP_SPECTATOR -> { if (((Player) target).getGameMode() == GameMode.SPECTATOR) continue targets; }
                        case BloodRules.FINALJETSTREAM_OP_RAY -> { if (trace(world, point, center) != null) continue targets; }
                        case BloodRules.FINALJETSTREAM_OP_ROUTE -> {
                            if (!com.projectsevenhavens.airbending.AirMovementRoute.clear(this, point,
                                    center.toVector().subtract(point.toVector()), .1)) continue targets;
                        }
                        case BloodRules.FINALJETSTREAM_OP_HUMAN -> contactDamage = this.damage;
                        case BloodRules.FINALJETSTREAM_OP_MOB -> contactDamage = this.mobDamage;
                        default -> throw new IllegalStateException("Unknown breath contact operation");
                    }
                }
                if (contactDamage <= 0) continue targets;
                final double health = target.getHealth();
                final double absorption = target.getAbsorptionAmount();
                boolean confirmed = DamageHandler.damageEntityConfirmed(target, contactDamage, this);
                var gate1205 = BloodGate.FireBreath_progress_gate6.observe(this.isRemoved());
                if (gate1205.probe == 2) gate1205 = gate1205.observe(player.getWorld() != castWorld);
                if (gate1205.probe == 3) gate1205 = gate1205.observe(this.loaded(point));
                if (gate1205.accept()) return;
                if (!confirmed) continue targets;
                long actions = BloodRules.speed_hit(false, health + absorption, target.getHealth(), target.getAbsorptionAmount());
                for (; actions != 0; actions >>>= 4) {
                    switch ((int) (actions & 15)) {
                        case BloodRules.SPEED_OP_VERIFY -> {
                            var decision665 = BloodGate.FireBreath_progress_decision1.observe(target.getWorld() != castWorld);
                            if (decision665.probe == 2) decision665 = decision665.observe(canAffectTarget(this, target));
                            if (decision665.probe == 3) decision665 = decision665.observe(BloodRules.speed_still(false, target.getBoundingBox().getCenter().distanceSquared(center.toVector())));
                            if (decision665.accept()) continue targets;
                        }
                        case BloodRules.SPEED_OP_RECORD -> hits.put(target.getUniqueId(), tick);
                        case BloodRules.SPEED_OP_CHECK_BURN -> {
                            var gate1206 = BloodGate.FireBreath_progress_gate7.observe(target.isDead());
                            if (gate1206.probe == 2) gate1206 = gate1206.observe(loaded(target.getLocation()));
                            if (gate1206.probe == 3) gate1206 = gate1206.observe(RegionProtection.isRegionProtected(this, target.getLocation()));
                            if (gate1206.accept()) continue targets;
                        }
                        case BloodRules.SPEED_OP_IGNITE -> FireDamageTimer.ignite(this, target, FIRE_TICKS);
                        default -> throw new IllegalStateException("Unknown breath contact action");
                    }
                }
            }
        }
    }

    private boolean loaded(final Location at) {
        final World world = at.getWorld();
        return world != null && world == this.castWorld && at.getBlockY() >= world.getMinHeight()
                && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean loadedAlong(final Location from, final Location to) {
        if (!this.loaded(from) || !this.loaded(to)) return false;
        if (!BloodRules.torch_corridor(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(),
                castWorld.getMinHeight(), castWorld.getMaxHeight(), corridor)) return false;
        int minX = corridor[0], maxX = corridor[1], minZ = corridor[2], maxZ = corridor[3];
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) if (!this.castWorld.isChunkLoaded(x, z)) return false;
        }
        return true;
    }

    private boolean meltIce(final Block cell) {
        return TerrainReactions.thaw(this, cell);
    }

    private static RayTraceResult trace(final World world, final Location from, final Location to) {
        final Vector displacement = to.toVector().subtract(from.toVector());
        double[] ray = new double[3];
        double length = BloodRules.finaljetstream_ray(displacement.getX(), displacement.getY(), displacement.getZ(), ray);
        return length == 0 ? null : world.rayTraceBlocks(from, new Vector(ray[0], ray[1], ray[2]),
                length, FluidCollisionMode.NEVER, true);
    }

    @Override public String getName() { return "FireBreath"; }
    @Override public Location getLocation() { return this.location; }
    @Override public long getCooldown() { return this.cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.FireBreath.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.FireBreath.isHarmlessAbility; }

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FLAME;
    }
}
