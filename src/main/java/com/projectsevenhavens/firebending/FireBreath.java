package com.projectsevenhavens.firebending;

import com.projectsevenhavens.interaction.EffectTravel;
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
    private static final double STEP = 0.4;
    private static final long HIT_INTERVAL = 10;
    private static final int FIRE_TICKS = 20;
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

    public FireBreath(final Player player) {
        super(player);
        this.range = getConfig().getDouble(CONFIG + "Range", 9.0);
        this.damage = Math.max(0, getConfig().getDouble(CONFIG + "Damage", 1.0));
        this.mobDamage = Math.max(0, getConfig().getDouble(CONFIG + "MobDamage", 2.0));
        this.durationTicks = Math.clamp(getConfig().getLong(CONFIG + "DurationTicks", 40), 1, 1200);
        this.meltInterval = Math.clamp(getConfig().getLong(CONFIG + "MeltIntervalTicks", 3), 1, 100);
        this.cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 3000));
        this.castWorld = player == null ? null : player.getWorld();
        if (player == null || this.bPlayer == null || !this.bPlayer.canBend(this)
                || !this.loaded(player.getEyeLocation()) || RegionProtection.isRegionProtected(this, player.getEyeLocation())
                || CoreAbility.getAbilities(FireBreath.class).size() >= 128 || CoreAbility.hasAbility(player, FireBreath.class)) {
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
        return player.isOnGround() && !player.isFlying() && !player.isInsideVehicle() && !player.isInWater()
                && loaded(floor) && floor.getBlock().getType().isSolid() && !RegionProtection.isRegionProtected(this, floor);
    }

    private Vector aim(Location eye, long age) {
        Vector direction = eye.getDirection().normalize();
        if (brace == null) return direction;
        if (!grounded() || brace.distanceSquared(player.getLocation()) > .25 * .25 || braceAim.dot(direction) < BRACE_COS) {
            brace = null;
            focused = false;
            return direction;
        }
        if (age < 8) {
            double radius = .32 * (1 - age / 8d);
            Vector sideways = new Vector(-direction.getZ(), 0, direction.getX());
            if (sideways.lengthSquared() < .000001) sideways = new Vector(1, 0, 0);
            else sideways.normalize();
            Vector upward = sideways.clone().crossProduct(direction);
            Location spark = eye.clone().add(direction.clone().multiply(.5))
                    .add(sideways.multiply(Math.cos(age * 1.6) * radius))
                    .add(upward.multiply(Math.sin(age * 1.6) * radius));
            if (loaded(spark) && !RegionProtection.isRegionProtected(this, spark))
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
        if (!this.player.isSneaking() || !this.player.isOnline() || this.player.isDead()
                || this.player.getWorld() != this.castWorld || !this.bPlayer.canBendIgnoreBindsCooldowns(this) || !this.bPlayer.canCurrentlyBendWithWeapons()
                || age > this.durationTicks) {
            this.remove();
            return;
        }

        final Location origin = GeneralMethods.getBendingEye(this.player);
        this.location = origin;
        if (!this.loaded(origin) || RegionProtection.isRegionProtected(this, origin)) {
            this.remove();
            return;
        }
        final World world = this.player.getWorld();
        if (age % 8 == 0) {
            world.playSound(origin, Sound.BLOCK_FIRE_AMBIENT, 0.55f, 1.1f);
        }

        final Vector direction = aim(origin, age);
        final double width = focused ? .65 : 1;
        final Set<Block> sampled = new HashSet<>();
        final boolean canMelt = age % this.meltInterval == 0;
        this.hits.values().removeIf(previous -> tick - previous >= HIT_INTERVAL);
        Location previous = origin;
        final double reachLimit = EffectTravel.reach(age, 1.15, Math.clamp(range * (focused ? 1.2 : 1), 0, 20));
        for (double distance = STEP; distance < reachLimit; distance += STEP) {
            final Location point = origin.clone().add(direction.clone().multiply(distance));
            if (!this.loadedAlong(previous, point) || RegionProtection.isRegionProtected(this, point)
                    || AirShield.blocksAttack(this, previous, point) || FireShield.isWithinShield(point, this.player)) {
                break;
            }

            RayTraceResult contact = trace(world, previous, point);
            final Block cell = point.getBlock();
            if (canMelt && sampled.size() < 32 && sampled.add(cell)
                    && (contact == null || cell.equals(contact.getHitBlock())) && this.meltIce(cell)) {
                world.spawnParticle(Particle.SMOKE, cell.getLocation().add(.5, .5, .5), 2, .1, .1, .1, 0);
                contact = trace(world, previous, point);
            }
            if (contact != null || !com.projectsevenhavens.airbending.AirMovementRoute.clear(this, previous,
                    point.toVector().subtract(previous.toVector()), .1)) {
                break;
            }
            previous = point;
            ContactFields.intercept(this, point);
            if (isRemoved()) return;
            this.location = point;

            if (age % 2 == 0) {
                final double flameSpread = (.08 + distance * .035) * width;
                this.playFirebendingParticles(point, 2, flameSpread, flameSpread, flameSpread);
                if (age % 4 == 0) {
                    final double smokeSpread = (.06 + distance * .025) * width;
                    world.spawnParticle(Particle.SMOKE, point, 1, smokeSpread, smokeSpread, smokeSpread, 0);
                }
            }

            final double query = (.5 + distance * .04) * width;
            final double reach = (.8 + distance * .04) * width;
            for (final var entity : world.getNearbyEntities(point, query, query, query)) {
                if (!(entity instanceof LivingEntity target) || target.equals(this.player) || target.isDead()
                        || target.isInvulnerable() || !canAffectTarget(this, target) || this.hits.containsKey(target.getUniqueId())) {
                    continue;
                }
                final Location center = target.getBoundingBox().getCenter().toLocation(world);
                if (center.distanceSquared(point) >= reach * reach || !this.loadedAlong(point, center)
                        || RegionProtection.isRegionProtected(this, target.getLocation())
                        || RegionProtection.isRegionProtected(this, center)
                        || target instanceof Player targetPlayer && (!world.getPVP() || targetPlayer.getGameMode() == GameMode.CREATIVE || targetPlayer.getGameMode() == GameMode.SPECTATOR)
                        || trace(world, point, center) != null
                        || !com.projectsevenhavens.airbending.AirMovementRoute.clear(this, point,
                                center.toVector().subtract(point.toVector()), .1)) {
                    continue;
                }

                final double contactDamage = target instanceof Player ? this.damage : this.mobDamage;
                if (contactDamage <= 0) {
                    continue;
                }
                final double health = target.getHealth();
                final double absorption = target.getAbsorptionAmount();
                DamageHandler.damageEntity(target, contactDamage, this);
                if (this.isRemoved() || player.getWorld() != castWorld || !this.loaded(point)) return;
                if (target.getHealth() + target.getAbsorptionAmount() >= health + absorption
                        || target.getWorld() != castWorld || !canAffectTarget(this, target)
                        || target.getBoundingBox().getCenter().distanceSquared(center.toVector()) > .000001) {
                    continue;
                }
                this.hits.put(target.getUniqueId(), tick);
                if (!target.isDead() && this.loaded(target.getLocation())
                        && !RegionProtection.isRegionProtected(this, target.getLocation())) {
                    FireDamageTimer.ignite(this, target, FIRE_TICKS);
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
        final double edge = .1;
        if (Math.min(from.getY(), to.getY()) - edge < this.castWorld.getMinHeight()
                || Math.max(from.getY(), to.getY()) + edge >= this.castWorld.getMaxHeight()) return false;
        final int minX = Location.locToBlock(Math.min(from.getX(), to.getX()) - edge) >> 4;
        final int maxX = Location.locToBlock(Math.max(from.getX(), to.getX()) + edge) >> 4;
        final int minZ = Location.locToBlock(Math.min(from.getZ(), to.getZ()) - edge) >> 4;
        final int maxZ = Location.locToBlock(Math.max(from.getZ(), to.getZ()) + edge) >> 4;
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
        final double length = displacement.length();
        return length <= 1e-6 ? null : world.rayTraceBlocks(from, displacement.multiply(1 / length),
                length, FluidCollisionMode.NEVER, true);
    }

    @Override public String getName() { return "FireBreath"; }
    @Override public Location getLocation() { return this.location; }
    @Override public long getCooldown() { return this.cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FLAME;
    }
}
