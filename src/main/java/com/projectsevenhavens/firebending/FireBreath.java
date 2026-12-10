package com.projectsevenhavens.firebending;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.ice.PhaseChange;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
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
    private static final double STEP = 0.4;
    private static final long HIT_INTERVAL = 10;
    private static final int FIRE_TICKS = 20;
    private final Map<UUID, Long> hits = new HashMap<>();

    private final double range;
    private final double damage;
    private final double mobDamage;
    private final long durationTicks;
    private final long meltInterval;
    private final long cooldown;
    private Location location;

    public FireBreath(final Player player) {
        super(player);
        this.range = Math.clamp(getConfig().getDouble(CONFIG + "Range", 9.0), 0.0, 20.0);
        this.damage = Math.max(0, getConfig().getDouble(CONFIG + "Damage", 1.0));
        this.mobDamage = Math.max(0, getConfig().getDouble(CONFIG + "MobDamage", 2.0));
        this.durationTicks = Math.clamp(getConfig().getLong(CONFIG + "DurationTicks", 40), 1, 1200);
        this.meltInterval = Math.clamp(getConfig().getLong(CONFIG + "MeltIntervalTicks", 3), 1, 100);
        this.cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 3000));
        if (player == null || this.bPlayer == null || !this.bPlayer.canBend(this)
                || RegionProtection.isRegionProtected(this, player.getEyeLocation())
                || CoreAbility.hasAbility(player, FireBreath.class)) {
            return;
        }

        this.location = player.getEyeLocation();
        this.start();
        if (CoreAbility.getAbility(player, FireBreath.class) == this) {
            this.bPlayer.addCooldown(this);
        }
    }

    @Override
    public void progress() {
        final long tick = CoreAbility.getCurrentTick();
        final long age = tick - this.getStartTick();
        if (!this.player.isSneaking() || !this.player.isOnline() || this.player.isDead()
                || !this.bPlayer.canBendIgnoreCooldowns(this) || !this.bPlayer.canCurrentlyBendWithWeapons()
                || age > this.durationTicks) {
            this.remove();
            return;
        }

        final Location origin = this.player.getEyeLocation();
        this.location = origin;
        if (RegionProtection.isRegionProtected(this, origin)) {
            this.remove();
            return;
        }
        final World world = this.player.getWorld();
        if (age % 8 == 0) {
            world.playSound(origin, Sound.BLOCK_FIRE_AMBIENT, 0.55f, 1.1f);
        }

        final Vector direction = origin.getDirection().normalize();
        final Set<Block> sampled = new HashSet<>();
        final boolean canMelt = age % this.meltInterval == 0;
        this.hits.values().removeIf(previous -> tick - previous >= HIT_INTERVAL);
        Location previous = origin;
        for (double distance = STEP; distance < this.range; distance += STEP) {
            final Location point = origin.clone().add(direction.clone().multiply(distance));
            if (RegionProtection.isRegionProtected(this, point)
                    || AirShield.blocksAttack(this, point) || FireShield.isWithinShield(point, this.player)) {
                break;
            }

            RayTraceResult contact = trace(world, previous, point);
            final Block cell = point.getBlock();
            if (canMelt && sampled.size() < 32 && sampled.add(cell)
                    && (contact == null || cell.equals(contact.getHitBlock())) && this.meltPhaseIce(cell)) {
                world.spawnParticle(Particle.SMOKE, cell.getLocation().add(.5, .5, .5), 2, .1, .1, .1, 0);
                contact = trace(world, previous, point);
            }
            if (contact != null) {
                break;
            }
            previous = point;
            this.location = point;

            if (age % 2 == 0) {
                final double flameSpread = .08 + distance * .035;
                this.playFirebendingParticles(point, 2, flameSpread, flameSpread, flameSpread);
                if (age % 4 == 0) {
                    final double smokeSpread = .06 + distance * .025;
                    world.spawnParticle(Particle.SMOKE, point, 1, smokeSpread, smokeSpread, smokeSpread, 0);
                }
            }

            final double query = .5 + distance * .04;
            final double reach = .8 + distance * .04;
            for (final var entity : world.getNearbyEntities(point, query, query, query)) {
                if (!(entity instanceof LivingEntity target) || target.equals(this.player) || target.isDead()
                        || target.isInvulnerable() || this.hits.containsKey(target.getUniqueId())) {
                    continue;
                }
                final Location center = target.getBoundingBox().getCenter().toLocation(world);
                if (center.distanceSquared(point) >= reach * reach
                        || RegionProtection.isRegionProtected(this, target.getLocation())
                        || RegionProtection.isRegionProtected(this, center)
                        || target instanceof Player targetPlayer && (!world.getPVP() || targetPlayer.getGameMode() == GameMode.CREATIVE || targetPlayer.getGameMode() == GameMode.SPECTATOR)
                        || trace(world, point, center) != null) {
                    continue;
                }

                final double contactDamage = target instanceof Player ? this.damage : this.mobDamage;
                if (contactDamage <= 0) {
                    continue;
                }
                final double health = target.getHealth();
                final double absorption = target.getAbsorptionAmount();
                DamageHandler.damageEntity(target, contactDamage, this);
                if (target.getHealth() >= health && target.getAbsorptionAmount() >= absorption) {
                    continue;
                }
                this.hits.put(target.getUniqueId(), tick);
                if (!target.isDead()) {
                    target.setFireTicks(Math.max(target.getFireTicks(), FIRE_TICKS));
                    new FireDamageTimer(target, this.player, this);
                }
            }
        }
    }

    private boolean meltPhaseIce(final Block cell) {
        if (!isIce(cell) || RegionProtection.isRegionProtected(this, cell.getLocation())) {
            return false;
        }
        final TempBlock active = TempBlock.get(cell);
        if (active == null || !PhaseChange.getFrozenBlocksMap().containsKey(active)) {
            return false;
        }
        final BlockState state = cell.getState();
        return !(state instanceof Container) && PhaseChange.thaw(active);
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
}
