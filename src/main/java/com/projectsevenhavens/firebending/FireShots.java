package com.projectsevenhavens.firebending;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.MainHand;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.Comparator;

/** Five prepared, aim-following fireballs; launched bolts have their own bounded lifetime. */
public final class FireShots extends FireAbility {
    private static final String CONFIG = "Abilities.Fire.FireShots.";
    private static final double STEP = 2.0;
    private static final double SWEEP = 0.2;
    private static final long MAX_VOLLEY_TICKS = 2400;
    private final World castingWorld;
    private final double range;
    private final double damage;
    private final double radius;
    private final int fireDuration;
    private final long preparationTicks;
    private final long cooldown;
    private boolean main = true;
    private boolean committed;
    private boolean started;
    private boolean recovered;
    private int remaining;
    private Location location;

    public FireShots(final Player player) {
        super(player);
        this.castingWorld = player == null ? null : player.getWorld();
        this.remaining = Math.clamp(getConfig().getInt(CONFIG + "Shots", 5), 1, 32);
        this.range = Math.floor(Math.clamp(getConfig().getDouble(CONFIG + "Range", 35), 1, 128)) - 1;
        this.damage = Math.max(0, getConfig().getDouble(CONFIG + "Damage", 1.5));
        this.radius = Math.clamp(getConfig().getDouble(CONFIG + "Radius", .5), .05, 8);
        this.fireDuration = Math.clamp(getConfig().getInt(CONFIG + "FireDurationTicks", 80), 0, 1200);
        this.preparationTicks = Math.clamp(getConfig().getLong(CONFIG + "PreparationTicks", MAX_VOLLEY_TICKS), 1, MAX_VOLLEY_TICKS);
        this.cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 1400));
        if (player != null && this.bPlayer != null && this.bPlayer.canBend(this)
                && this.bPlayer.canCurrentlyBendWithWeapons() && this.allowed(player.getLocation())
                && !CoreAbility.hasAbility(player, FireShots.class)) {
            this.location = this.hand();
            this.start(false);
            this.started = CoreAbility.getAbility(player, FireShots.class) == this;
        }
    }

    public static void sneak(final Player player) {
        final FireShots loaded = CoreAbility.getAbility(player, FireShots.class);
        if (loaded == null) {
            new FireShots(player);
        } else if (loaded.canPrepare()) {
            loaded.main = !loaded.main;
        }
    }

    public static void punch(final Player player) {
        final FireShots loaded = CoreAbility.getAbility(player, FireShots.class);
        if (loaded != null) {
            loaded.fire();
        }
    }

    public static void slotChanged(final Player player, final int newSlot) {
        final FireShots loaded = CoreAbility.getAbility(player, FireShots.class);
        if (loaded != null && !loaded.isFireShotsSlot(newSlot)) {
            loaded.remove();
        }
    }

    private boolean isFireShotsSlot(final int slot) {
        return this.getName().equals(this.bPlayer.getAbilities().get(slot + 1));
    }

    private boolean canPrepare() {
        return this.player.isOnline() && !this.player.isDead() && this.remaining > 0
                && this.getRunningTicks() <= this.preparationTicks
                && this.isFireShotsSlot(this.player.getInventory().getHeldItemSlot())
                && this.bPlayer.canBendIgnoreCooldowns(this) && this.bPlayer.canCurrentlyBendWithWeapons()
                && this.allowed(this.player.getLocation());
    }

    private boolean allowed(final Location at) {
        final World world = at.getWorld();
        return world != null && world == this.castingWorld
                && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                && !RegionProtection.isRegionProtected(this, at);
    }

    private Location hand() {
        final Location at = this.player.getLocation();
        final Vector flat = at.getDirection().setY(0);
        if (flat.lengthSquared() > 1e-8) {
            flat.normalize();
        } else {
            flat.zero();
        }
        final double sign = (this.player.getMainHand() == MainHand.LEFT ? -1 : 1) * (this.main ? 1 : -1);
        return at.add(flat.crossProduct(new Vector(0, 1, 0)).multiply(.55 * sign)).add(0, 1.2, 0);
    }

    @Override
    public void progress() {
        if (!this.canPrepare()) {
            this.remove();
            return;
        }

        final Location hold = this.hand().add(this.player.getLocation().getDirection().multiply(.8));
        if (!this.allowed(hold)) {
            this.remove();
            return;
        }
        this.location = hold;
        this.playFirebendingParticles(hold, 3, 0, 0, 0);
        hold.getWorld().spawnParticle(Particle.SMOKE, hold, 3, 0, 0, 0, .01);
    }

    private void fire() {
        if (!this.canPrepare()) {
            this.remove();
            return;
        }
        final Location from = this.hand();
        if (!this.allowed(from) || (this.committed
                ? !Stamina.spendForAction(this, "AdditionalShot")
                : !Stamina.spend(this, false))) {
            return;
        }

        this.committed = true;
        this.remaining--;
        if (this.range > 0) {
            new Shot(from).runTaskTimer(ProjectSevenHavens.plugin, 1L, 1L);
        }
        if (this.remaining <= 0) {
            this.remove();
        }
    }

    @Override
    public void remove() {
        if (this.started && this.committed && !this.recovered) {
            this.recovered = true;
            this.bPlayer.addCooldown(this);
        }
        super.remove();
    }

    private void visual(final Location at) {
        this.playFirebendingParticles(at, 5, 0, 0, 0);
        at.getWorld().spawnParticle(Particle.SMOKE, at, 2, 0, 0, 0, .01);
    }

    private class Shot extends BukkitRunnable {
        private Location point;
        private double traveled;

        private Shot(final Location from) {
            this.point = from;
        }

        @Override
        public void run() {
            if (FireShots.this.getRunningTicks() > MAX_VOLLEY_TICKS
                    || !player.isOnline() || player.isDead() || !player.getWorld().equals(this.point.getWorld())
                    || !bPlayer.canBendIgnoreBindsCooldowns(FireShots.this) || !allowed(player.getLocation())
                    || !allowed(this.point)) {
                this.cancel();
                return;
            }

            final World world = this.point.getWorld();
            final Vector direction = player.getLocation().getDirection().normalize();
            final double step = Math.min(STEP, range - this.traveled);
            final int samples = Math.max(1, (int) Math.ceil(step / SWEEP));
            Location previous = this.point;
            for (int i = 1; i <= samples; i++) {
                final Location sample = this.point.clone().add(direction.clone().multiply(step * i / samples));
                if (!allowed(sample) || AirShield.blocksAttack(FireShots.this, sample)
                        || FireShield.isWithinShield(sample, player)) {
                    this.cancel();
                    return;
                }
                if (world.rayTraceBlocks(previous, direction, sample.distance(previous),
                        FluidCollisionMode.NEVER, true) != null) {
                    visual(sample);
                    this.cancel();
                    return;
                }
                previous = sample;

                final var candidates = world.getNearbyEntities(sample, radius + 3, radius + 3, radius + 3).stream()
                        .filter(entity -> entity instanceof LivingEntity living && !living.isDead()
                                && !player.equals(living) && !allied(living))
                        .map(entity -> (LivingEntity) entity)
                        .sorted(Comparator.comparingDouble(entity -> entity.getBoundingBox().getCenter()
                                .distanceSquared(sample.toVector())))
                        .toList();
                for (LivingEntity target : candidates) {
                    final BoundingBox box = target.getBoundingBox();
                    final Vector nearest = new Vector(Math.clamp(sample.getX(), box.getMinX(), box.getMaxX()),
                            Math.clamp(sample.getY(), box.getMinY(), box.getMaxY()),
                            Math.clamp(sample.getZ(), box.getMinZ(), box.getMaxZ()));
                    final Vector delta = nearest.subtract(sample.toVector());
                    final double distanceSquared = delta.lengthSquared();
                    if (distanceSquared > radius * radius) {
                        continue;
                    }
                    this.cancel();
                    if (!allowed(target.getLocation()) || target.isInvulnerable()
                            || target instanceof Player targetPlayer && (!world.getPVP()
                            || targetPlayer.getGameMode() == GameMode.CREATIVE
                            || targetPlayer.getGameMode() == GameMode.SPECTATOR)
                            || distanceSquared > 1e-8 && world.rayTraceBlocks(sample, delta.normalize(),
                            Math.sqrt(distanceSquared), FluidCollisionMode.NEVER, true) != null) {
                        return;
                    }

                    final double health = target.getHealth();
                    final double absorption = target.getAbsorptionAmount();
                    if (damage > 0) {
                        DamageHandler.damageEntity(target, damage, FireShots.this);
                        if (target.getHealth() >= health && target.getAbsorptionAmount() >= absorption) {
                            return;
                        }
                    }
                    visual(sample);
                    if (fireDuration > 0 && !target.isDead()) {
                        target.setFireTicks(Math.max(target.getFireTicks(), fireDuration));
                        new FireDamageTimer(target, player, FireShots.this);
                    }
                    return;
                }
            }

            for (double d = 1; d <= step + 1e-9; d++) {
                visual(this.point.clone().add(direction.clone().multiply(d)));
            }
            this.point = previous;
            this.traveled += step;
            if (this.traveled >= range) {
                this.cancel();
            }
        }
    }

    private boolean allied(final LivingEntity target) {
        if (!(target instanceof Player other)) {
            return false;
        }
        final Team team = this.player.getScoreboard().getEntryTeam(this.player.getName());
        return team != null && !team.allowFriendlyFire() && team.hasEntry(other.getName());
    }

    @Override public String getName() { return "FireShots"; }
    @Override public Location getLocation() { return this.location; }
    @Override public long getCooldown() { return this.cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }
}
