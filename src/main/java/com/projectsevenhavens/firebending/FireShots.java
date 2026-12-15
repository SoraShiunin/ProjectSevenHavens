package com.projectsevenhavens.firebending;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.TerrainReactions;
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
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/** Five prepared, aim-following fireballs; launched bolts have their own bounded lifetime. */
public final class FireShots extends FireAbility {
    private static final String CONFIG = "Abilities.Fire.FireShots.";
    private static final double STEP = 2.0;
    private static final double SWEEP = 0.2;
    private static final long MAX_VOLLEY_TICKS = 2400;
    private final World castingWorld;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    private final double radius;
    private final int fireDuration;
    private final long preparationTicks;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private boolean main = true;
    private boolean committed;
    private boolean started;
    private boolean recovered;
    private final List<Shot> flying = new ArrayList<>();
    private int remaining;
    private Location location;

    public FireShots(final Player player) {
        super(player);
        this.castingWorld = player == null ? null : player.getWorld();
        this.remaining = Math.clamp(getConfig().getInt(CONFIG + "Shots", 5), 1, 32);
        this.range = getConfig().getDouble(CONFIG + "Range", 35);
        this.damage = Math.max(0, getConfig().getDouble(CONFIG + "Damage", 1.5));
        this.radius = Math.clamp(getConfig().getDouble(CONFIG + "Radius", .5), .05, 8);
        this.fireDuration = Math.clamp(getConfig().getInt(CONFIG + "FireDurationTicks", 80), 0, 1200);
        this.preparationTicks = Math.clamp(getConfig().getLong(CONFIG + "PreparationTicks", MAX_VOLLEY_TICKS), 1, MAX_VOLLEY_TICKS);
        this.cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 1400));
        if (player != null && this.bPlayer != null && this.bPlayer.canBend(this)
                && this.bPlayer.canCurrentlyBendWithWeapons() && this.allowed(player.getLocation())
                && preparing(player) == null && getAbilities(FireShots.class).size() < 128) {
            this.location = this.hand();
            this.start(false);
            this.started = isStarted() && !isRemoved();
        }
    }

    private static FireShots preparing(Player player) {
        for (FireShots volley : CoreAbility.getAbilities(player, FireShots.class)) {
            if (!volley.isRemoved() && volley.remaining > 0) return volley;
        }
        return null;
    }

    public static void sneak(final Player player) {
        final FireShots loaded = preparing(player);
        if (loaded == null) {
            new FireShots(player);
        } else if (loaded.canPrepare()) {
            loaded.main = !loaded.main;
        }
    }

    public static void punch(final Player player) {
        final FireShots loaded = preparing(player);
        if (loaded != null) {
            loaded.fire();
        }
    }

    public static void slotChanged(final Player player, final int newSlot) {
        final FireShots loaded = preparing(player);
        if (loaded != null && !loaded.isFireShotsSlot(newSlot)) {
            loaded.dismiss();
        }
    }

    private boolean isFireShotsSlot(final int slot) {
        return this.getName().equalsIgnoreCase(this.bPlayer.getAbilities().get(slot + 1));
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
        final Location at = GeneralMethods.getBendingPosition(this.player);
        at.setPitch(0);
        final Vector flat = at.getDirection();
        final double sign = (this.player.getMainHand() == MainHand.LEFT ? -1 : 1) * (this.main ? 1 : -1);
        return at.add(flat.crossProduct(new Vector(0, 1, 0)).multiply(.55 * sign)).add(0, 1.2, 0);
    }

    @Override
    public void progress() {
        if (player.getWorld() != castingWorld
                || !player.isOnline() || player.isDead() || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || !allowed(player.getLocation())) {
            remove();
            return;
        }
        if (remaining > 0 && !canPrepare()) dismiss();
        // Dismiss only the unused ammunition. Fired bolts steer until contact or expiry.
        for (Shot shot : List.copyOf(flying)) {
            if (isRemoved()) return;
            shot.advance();
        }
        if (isRemoved()) return;
        if (remaining <= 0) {
            if (flying.isEmpty()) remove();
            return;
        }

        final Location hold = this.hand().add(GeneralMethods.getBendingPosition(this.player).getDirection().multiply(.8));
        if (!this.allowed(hold)) {
            // A blocked hand ends preparation. Existing bolts still check their own swept paths.
            this.dismiss();
            return;
        }
        this.location = hold;
        this.playFirebendingParticles(hold, 3, 0, 0, 0);
        hold.getWorld().spawnParticle(Particle.SMOKE, hold, 3, 0, 0, 0, .01);
    }

    private void fire() {
        if (!this.canPrepare()) {
            this.dismiss();
            return;
        }
        final Location from = this.hand();
        if (!this.allowed(from) || (this.committed
                ? !Stamina.spendForAction(this, "AdditionalShot")
                : !Stamina.spend(this, false))) {
            return;
        }

        if (isRemoved() || !canPrepare() || !allowed(from)) return;
        this.committed = true;
        this.remaining--;
        final double limit = Math.floor(Math.clamp(range, 1, 128)) - 1;
        if (limit > 0) {
            flying.add(new Shot(from, limit, damage));
        }
        if (this.remaining <= 0) dismiss();
    }

    private void dismiss() {
        remaining = 0;
        recover();
        if (!isRemoved() && flying.isEmpty()) remove();
    }

    public static void bindingChanged(Player player, int slot, String replacement) {
        if (slot != player.getInventory().getHeldItemSlot() + 1 || "FireShots".equalsIgnoreCase(replacement)) return;
        FireShots loaded = preparing(player);
        if (loaded != null) loaded.dismiss();
    }

    private void recover() {
        if (this.started && this.committed && !this.recovered) {
            this.recovered = true;
            this.bPlayer.addCooldown(this);
        }
    }

    @Override
    public void remove() {
        if (isRemoved()) return;
        remaining = 0;
        flying.clear();
        recover();
        if (!isRemoved()) super.remove();
    }

    private void visual(final Location at) {
        this.playFirebendingParticles(at, 5, 0, 0, 0, .02);
        at.getWorld().spawnParticle(Particle.SMOKE, at, 2, 0, 0, 0, .01);
    }

    private final class Shot {
        private final double limit;
        private final double impactDamage;
        private Location point;
        private double traveled;

        private Shot(final Location from, double limit, double impactDamage) {
            this.point = from;
            this.limit = limit;
            this.impactDamage = impactDamage;
        }

        private void cancel() {
            flying.remove(this);
        }

        private void advance() {
            if (player.getWorld() != castingWorld || !allowed(this.point)) {
                cancel();
                return;
            }
            final World world = this.point.getWorld();
            final Vector direction = GeneralMethods.getBendingPosition(player).getDirection().normalize();
            final double step = Math.min(STEP, limit - this.traveled);
            final int samples = Math.max(1, (int) Math.ceil(step / SWEEP));
            Location end = point.clone().add(direction.clone().multiply(step));
            final var candidates = world.getNearbyEntities(BoundingBox.of(point, end).expand(radius)).stream()
                    .filter(entity -> entity instanceof LivingEntity living && !player.equals(living) && !allied(living))
                    .map(entity -> (LivingEntity) entity).toList();
            Location previous = this.point;
            for (int i = 1; i <= samples; i++) {
                final Location sample = this.point.clone().add(direction.clone().multiply(step * i / samples));
                if (!FireBlast.hasLoadedPath(previous, sample) || !allowed(sample) || AirShield.blocksAttack(FireShots.this, previous, sample)
                        || FireShield.isWithinShield(sample, player)) {
                    this.cancel();
                    return;
                }
                var wall = world.rayTraceBlocks(previous, direction, sample.distance(previous), FluidCollisionMode.NEVER, true);
                if (wall != null) {
                    var block = wall.getHitBlock();
                    boolean thawed = block != null && TerrainReactions.thaw(FireShots.this, block);
                    visual(sample);
                    this.cancel();
                    if (block != null && !thawed) FireBlast.wallImpact(FireShots.this, block, previous, sample);
                    return;
                }
                if (FireShots.this.reactAt(sample, direction)) { this.cancel(); return; }
                previous = sample;

                LivingEntity target = null;
                double best = Double.POSITIVE_INFINITY;
                for (LivingEntity candidate : candidates) {
                    if (!candidate.isValid() || candidate.isDead() || candidate.getWorld() != world
                            || !allowed(candidate.getLocation()) || !canAffectTarget(FireShots.this, candidate)) continue;
                    BoundingBox box = candidate.getBoundingBox();
                    double x = sample.getX(), y = sample.getY(), z = sample.getZ();
                    double dx = x - Math.clamp(x, box.getMinX(), box.getMaxX());
                    double dy = y - Math.clamp(y, box.getMinY(), box.getMaxY());
                    double dz = z - Math.clamp(z, box.getMinZ(), box.getMaxZ());
                    if (dx * dx + dy * dy + dz * dz > radius * radius) continue;
                    double distance = box.getCenter().distanceSquared(sample.toVector());
                    if (distance < best) {
                        best = distance;
                        target = candidate;
                    }
                }
                if (target != null) {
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
                    if (!allowed(target.getLocation()) || target.isInvulnerable() || !canAffectTarget(FireShots.this, target)
                            || !FireBlast.hasLoadedPath(sample, sample.clone().add(delta))
                            || target instanceof Player targetPlayer && (!world.getPVP()
                            || targetPlayer.getGameMode() == GameMode.CREATIVE
                            || targetPlayer.getGameMode() == GameMode.SPECTATOR)
                            || distanceSquared > 1e-8 && world.rayTraceBlocks(sample, delta.normalize(),
                            Math.sqrt(distanceSquared), FluidCollisionMode.NEVER, true) != null) {
                        return;
                    }

                    if (FireShots.this.reactAt(target.getBoundingBox().getCenter().toLocation(world), direction)) { cancel(); return; }
                    final Location struckAt = target.getLocation();
                    final double health = target.getHealth();
                    final double absorption = target.getAbsorptionAmount();
                    if (impactDamage > 0) {
                        DamageHandler.damageEntity(target, impactDamage, FireShots.this);
                        if (target.getHealth() + target.getAbsorptionAmount() >= health + absorption) {
                            return;
                        }
                    }
                    if (isRemoved() || player.getWorld() != world || !allowed(sample)
                            || !allowed(target.getLocation()) || target.getLocation().distanceSquared(struckAt) > .000001
                            || !canAffectTarget(FireShots.this, target)) return;
                    visual(sample);
                    if (fireDuration > 0 && !target.isDead()) {
                        FireDamageTimer.ignite(FireShots.this, target, fireDuration);
                    }
                    return;
                }
            }

            for (double d = 1; d <= step + 1e-9; d++) {
                visual(this.point.clone().add(direction.clone().multiply(d)));
            }
            this.point = previous;
            this.traveled += step;
            if (this.traveled >= limit) {
                this.cancel();
            }
        }
    }

    private boolean allied(final LivingEntity target) {
        if (!(target instanceof Player other)) {
            return false;
        }
        return BendingBoardManager.blocksFriendlyFire(this.player, other);
    }

    @Override public boolean isCollidable() { return flying != null && !isRemoved() && !flying.isEmpty(); }
    @Override public double getCollisionRadius() { return radius; }

    @Override
    public List<Location> getLocations() {
        if (!isCollidable()) return List.of();
        List<Location> points = new ArrayList<>(flying.size());
        for (Shot shot : flying) points.add(shot.point.clone());
        return points;
    }

    @Override
    public void handleCollision(com.projectsevenhavens.ability.util.Collision collision) {
        Location contact = collision.getLocationFirst();
        if (!collision.isRemovingFirst() || contact == null || contact.getWorld() != castingWorld) return;
        for (Shot shot : List.copyOf(flying)) {
            if (shot.point.distanceSquared(contact) > 1e-8) continue;
            shot.cancel();
            if (remaining == 0 && flying.isEmpty()) remove();
            return;
        }
    }

    @Override public String getName() { return "FireShots"; }
    @Override public Location getLocation() {
        return flying == null || flying.isEmpty() ? location : flying.getFirst().point.clone();
    }
    @Override public long getCooldown() { return this.cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return isCollidable() ? ElementalPart.FIRE_SHOT : ElementalPart.NONE;
    }
}
