package com.projectsevenhavens.airbending;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.TempBlock;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BrushableBlock;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.type.Candle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootContext;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * @author Manu585
 */
public class AirBreath extends AirAbility {

    private static final String CONFIG_ROOT_PATH = "Abilities.Air.AirBreath.";

    private static final double MOUTH_Y_OFFSET = 0.2;
    private static final double PARTICLE_STEP = 0.5;
    private static final double BASE_CONE_ANGLE_DEGREES = 25.0;
    private static final double CONE_ANGLE_GROWTH_PER_BLOCK = 1.5;

    private static final double MIN_SPLASH_RADIUS = 1.0;
    private static final double LAVA_WAVE_STEP = 0.5;
    private static final int LAVA_WAVE_TICK_PERIOD = 2;
    private static final double BREATH_SOUND_CHANCE = 0.4;

    private enum HitType {
        NONE,
        LAVA,
        SOLID
    }

    private record BreathContext(Location mouthLocation, Vector lookDirection, double reach) {}
    private record ConeBasis(Vector perpendicular1, Vector perpendicular2) {}
    private record BreathTraceResult(double hitDistance, HitType hitType, Location hitLocation) {}

    @Attribute(Attribute.SELF_PUSH) // Maximum velocity the player can reach from self-push recoil
    private double selfPushFactor;
    @Attribute(Attribute.SELF_PUSH) // Per tick recoil acceleration applied when breath hits a surface
    private double selfPushStrength;
    @Attribute(Attribute.KNOCKBACK)
    private double knockback;
    @Attribute(Attribute.RADIUS)
    private double radius;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.DURATION)
    private long duration;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.CHARGE_DURATION)
    private long growTime;
    private int breathTicks;
    private boolean launched;
    private World channelWorld;
    private int preparedSlots;
    private final Set<Block> affectedTerrain = new HashSet<>();
    private boolean closing;
    private long tempBlockRevertTime;
    private double knockBackFallOffRangeFactor;
    private double knockBackVerticalLift;
    private double exitBurstFactor;
    private boolean canExcavateSuspiciousBlocks;

    // Entities that were inside the breath cone last tick
    private final Set<Entity> previouslyInCone = new HashSet<>();

    // Lava solidifying fields
    private Location lavaWaveCenter;
    private double lavaWaveRadius;
    private double lavaWaveMaxRadius;
    private int lavaWaveTickCounter;
    private boolean lavaWaveActive;

    public AirBreath(Player player) {
        super(player);

        if (bPlayer == null || !AirMovementRoute.loaded(getMouthLocation()) || getMouthLocation().getBlock().getType() == Material.LAVA) {
            return;
        }
        if (!bPlayer.canBend(this)) {
            return;
        }
        if (CoreAbility.getAbility(player, AirBreath.class) != null) {
            return;
        }

        this.selfPushFactor = getConfig().getDouble(CONFIG_ROOT_PATH + "SelfPushFactor");
        this.selfPushStrength = getConfig().getDouble(CONFIG_ROOT_PATH + "SelfPushStrength");
        this.knockback = getConfig().getDouble(CONFIG_ROOT_PATH + "Knockback");
        this.radius = getConfig().getDouble(CONFIG_ROOT_PATH + "Radius");
        this.range = Math.clamp(getConfig().getDouble(CONFIG_ROOT_PATH + "Range"), .25, 24);
        this.duration = getConfig().getLong(CONFIG_ROOT_PATH + "Duration");
        this.cooldown = getConfig().getLong(CONFIG_ROOT_PATH + "Cooldown");
        this.growTime = getConfig().getLong(CONFIG_ROOT_PATH + "GrowTime");
        this.canExcavateSuspiciousBlocks = getConfig().getBoolean(CONFIG_ROOT_PATH + "CanExcavateSuspiciousBlocks");
        this.tempBlockRevertTime = getConfig().getLong(CONFIG_ROOT_PATH + "TempBlockRevertTime");
        this.knockBackFallOffRangeFactor = getConfig().getDouble(CONFIG_ROOT_PATH + "KnockBackFallOffRangeFactor");
        this.knockBackVerticalLift = getConfig().getDouble(CONFIG_ROOT_PATH + "KnockBackVerticalLift");
        this.exitBurstFactor =  getConfig().getDouble(CONFIG_ROOT_PATH + "ExitBurstFactor");
        this.channelWorld = player.getWorld();
        this.preparedSlots = AirInput.slots(this);

        start();
    }

    @Override
    public void progress() {
        if (shouldRemoveImmediately()) {
            remove();
            return;
        }

        if (shouldRemoveWithCooldown()) {
            removeWithCooldown();
            return;
        }

        if (!com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "BreathTick")) {
            removeWithCooldown();
            return;
        }
        breathTicks++;
        BreathContext breathContext = createBreathContext();
        BreathTraceResult breathTraceResult = traceBreathPath(breathContext);
        if (closing || player.getWorld() != channelWorld) return;
        playBreathAnimation(breathContext, breathTraceResult);
        applyBreathImpact(breathTraceResult);
        if (closing || player.getWorld() != channelWorld) return;
        advanceLavaWave();
        if (closing || player.getWorld() != channelWorld) return;

        BreathContext active = new BreathContext(breathContext.mouthLocation(), breathContext.lookDirection(), breathTraceResult.hitDistance());
        handleKnockback(active);
        if (closing) return;
        handleProjectileRedirect(active);
        if (!closing) handleSelfPush(active);
    }

    @Override
    public void remove() {
        finish(false);
    }

    public static void release(final Player player) {
        final AirBreath breath = CoreAbility.getAbility(player, AirBreath.class);
        if (breath != null) breath.removeWithCooldown();
    }

    private void finish(final boolean applyCooldown) {
        if (this.closing) return;
        this.closing = true;
        try {
            if (applyCooldown) this.bPlayer.addCooldown(this);
        } finally {
            clearLavaWave();
            previouslyInCone.clear();
            super.remove();
        }
    }

    private boolean shouldRemoveImmediately() {
        return !player.isOnline() || player.isDead();
    }

    private boolean shouldRemoveWithCooldown() {
        return !this.channelWorld.equals(player.getWorld())
                || !bPlayer.canBendIgnoreBinds(this)
                || !AirInput.retains(this, preparedSlots)
                || !player.isSneaking()
                || hasExpired()
                || isInvalidEffectLocation(getMouthLocation());
    }

    /**
     * Traces the breath forward and returns the first impactful hit.
     * Any environmental interactions that are not purely visual are handled here.
     *
     * @return BreathTraceResult.
     */
    private BreathTraceResult traceBreathPath(BreathContext breathContext) {
        double hitDistance = breathContext.reach();
        HitType hitType = HitType.NONE;

        for (double distance = PARTICLE_STEP; distance <= breathContext.reach(); distance += PARTICLE_STEP) {
            Location center = breathContext.mouthLocation().clone().add(breathContext.lookDirection().clone().multiply(distance));
            if (isInvalidEffectLocation(center) || AirShield.blocksAttack(this, center)) {
                hitDistance = Math.max(0, distance - PARTICLE_STEP);
                break;
            }
            Block block = center.getBlock();
            if (block.getType() == Material.LAVA) {
                hitDistance = distance;
                hitType = block.getType() == Material.LAVA ? HitType.LAVA : HitType.NONE;
                break;
            }

            if (isLitCandle(block)) {
                extinguishCandle(block);
                extinguishCandleInCone(center, distance);
                hitDistance = distance;
                hitType = HitType.SOLID;
                break;
            }

            if (canExcavateSuspiciousBlocks && isSuspiciousBlock(block)) {
                excavateSuspiciousBlocksInCone(center, distance);
                hitDistance = distance;
                hitType = HitType.SOLID;
                break;
            }

            if (block.getType() != Material.WATER && !block.isPassable()) {
                hitDistance = distance;
                hitType = HitType.SOLID;
                break;
            }

            ContactFields.intercept(this, center);
            if (isRemoved()) break;
            if (isFireBlock(block)) {
                extinguishFireInCone(center, distance);
            }
        }

        Location hitLocation = breathContext.mouthLocation().clone().add(breathContext.lookDirection().clone().multiply(hitDistance));
        return new BreathTraceResult(hitDistance, hitType, hitLocation);
    }

    /**
     * Purely visual / audio breath rendering.
     */
    private void playBreathAnimation(BreathContext breathContext, BreathTraceResult breathTraceResult) {
        if (ThreadLocalRandom.current().nextDouble() < BREATH_SOUND_CHANCE) {
            playAirbendingSound(breathContext.mouthLocation());
        }

        int count = Math.clamp(getConfig().getInt(CONFIG_ROOT_PATH + "BeamParticles", 3), 0, 32);
        World world = player.getWorld();
        world.spawnParticle(Particle.SMALL_GUST, player.getLocation(), count, .15, .15, .15, 0);
        if (breathTicks % 8 == 0 && getConfig().getBoolean("Properties.Air.PlaySound")) world.playSound(player.getLocation(), Sound.ENTITY_BREEZE_IDLE_AIR, .5f, 1f);
        for (int step = 1; step <= breathTraceResult.hitDistance(); step++) {
            Location point = breathContext.mouthLocation().clone().add(breathContext.lookDirection().clone().multiply(step));
            if (isInvalidEffectLocation(point)) continue;
            world.spawnParticle(Particle.CLOUD, point, count, .5, .5, .5, 0);
            world.spawnParticle(Particle.WHITE_ASH, point, count, .15, .15, .15, 0);
            if (point.getBlock().getType() == Material.WATER) world.spawnParticle(Particle.BUBBLE, point, count, .5, .5, .5, 0);
        }

        ConeBasis coneBasis = createConeBasis(breathContext.lookDirection());

        for (double distance = PARTICLE_STEP; distance <= breathTraceResult.hitDistance(); distance += PARTICLE_STEP) {
            Location center = breathContext.mouthLocation().clone().add(breathContext.lookDirection().clone().multiply(distance));
            spawnBreathParticles(center, breathContext.lookDirection(), coneBasis, distance, breathContext.reach());
        }
    }

    private void applyBreathImpact(BreathTraceResult breathTraceResult) {
        Location mouth = getMouthLocation();
        Vector direction = mouth.getDirection();
        for (int step = 1; step <= breathTraceResult.hitDistance(); step++) {
            Location point = mouth.clone().add(direction.clone().multiply(step));
            if (isInvalidEffectLocation(point)) break;
            forEachBlockInRadius(point, 2, block -> isFireBlock(block) || block.getType() == Material.LAVA, block -> {
                if (block.getType() == Material.LAVA) hardenLavaBlock(block);
                else clearFlame(block);
            });
        }
        switch (breathTraceResult.hitType()) {
            case LAVA -> handleLavaSplash(breathTraceResult.hitLocation(), breathTraceResult.hitDistance());
            case NONE, SOLID -> {}
        }
    }

    private void spawnBreathParticles(Location center, Vector lookDirection, ConeBasis coneBasis, double distance, double reach) {
        double coneRadius = getConeRadius(distance);
        ThreadLocalRandom random = ThreadLocalRandom.current();

        // Scatter random particles within the cone cross-section at this distance.
        // Using polar coordinates with a slight radius bias toward the edge so the cone outline reads
        // densityFactor scales from 0.25 near the mouth to 1.0 at full reach so the
        // area close to the player stays open and visibility is not blocked.
        double densityFactor = 0.25 + 0.75 * (distance / reach);
        int count = random.nextInt(2, 4);

        for (int i = 0; i < count; i++) {
            if (random.nextDouble() > densityFactor) continue;

            double angle = random.nextDouble(Math.PI * 2);
            // sqrt distribution biases toward the outer edge while still filling the interior
            double radialDistance = coneRadius * Math.sqrt(random.nextDouble());
            // small forward jitter breaks up the uniform slice look
            double forwardJitter = random.nextDouble(-0.15, 0.15);

            Vector offset = coneBasis.perpendicular1().clone().multiply(Math.cos(angle) * radialDistance)
                    .add(coneBasis.perpendicular2().clone().multiply(Math.sin(angle) * radialDistance))
                    .add(lookDirection.clone().multiply(forwardJitter));

            playAirbendingParticles(center.clone().add(offset), 1, 0.02, 0.02, 0.02);
        }

        // Occasional central particle keeps the core of the breath visible.
        if (random.nextDouble() < 0.35 * densityFactor) {
            playAirbendingParticles(center, 1, 0.04, 0.04, 0.04);
        }
    }

    private ConeBasis createConeBasis(Vector lookDirection) {
        // Build two vectors perpendicular to dir to form the cone's cross-section plane
        Vector up = new Vector(0, 1, 0);
        Vector perpendicular1 = lookDirection.clone().crossProduct(up);

        // Fallback if the look direction is nearly vertical and cross product degenerates.
        if (perpendicular1.lengthSquared() < 1.0E-6) {
            perpendicular1 = lookDirection.clone().crossProduct(new Vector(1, 0, 0));
        }

        perpendicular1.normalize();
        Vector perpendicular2 = lookDirection.clone().crossProduct(perpendicular1).normalize();
        return new ConeBasis(perpendicular1, perpendicular2);
    }

    private void handleLavaSplash(Location location, double hitDistance) {
        World world = location.getWorld();
        if (world == null || RegionProtection.isRegionProtected(this, location)) return;

        playLavaSplashEffects(world, location);

        // Always harden the exact hit block immediately, regardless of any running wave.
        hardenLavaBlock(location.getBlock());

        if (!lavaWaveActive) {
            startLavaFreezeWave(location, computeSplashRadius(hitDistance));
        }
    }

    /**
     * Effects for lava hardening.
     */
    private void playLavaSplashEffects(World world, Location location) {
        world.spawnParticle(Particle.LAVA, location.clone().add(0, .2, 0), 8, 0.3, 0.3, 0.3, 0);
        world.spawnParticle(Particle.ASH, location, 12, 0.3, 0.5, 0.3, 0.04);

        if (ThreadLocalRandom.current().nextDouble() < BREATH_SOUND_CHANCE) {
            world.playSound(location, Sound.BLOCK_LAVA_EXTINGUISH, 1.0f, 1.0f);
        }
    }

    private void startLavaFreezeWave(Location center, double maxRadius) {
        lavaWaveCenter = center.clone();
        lavaWaveRadius = 0.0;
        lavaWaveMaxRadius = maxRadius;
        lavaWaveTickCounter = 0;
        lavaWaveActive = true;
    }

    private void advanceLavaWave() {
        if (!lavaWaveActive || lavaWaveCenter == null) return;

        lavaWaveTickCounter++;
        if (lavaWaveTickCounter < LAVA_WAVE_TICK_PERIOD) return;

        lavaWaveTickCounter = 0;

        double previousRadius = lavaWaveRadius;
        lavaWaveRadius += LAVA_WAVE_STEP;

        if (lavaWaveRadius > lavaWaveMaxRadius) {
            clearLavaWave();
            return;
        }

        forEachBlockInRadius(
                lavaWaveCenter,
                lavaWaveRadius,
                block -> isInNewWaveRing(block, lavaWaveCenter, previousRadius),
                this::hardenLavaBlock);
    }

    private void clearLavaWave() {
        lavaWaveCenter = null;
        lavaWaveRadius = 0.0;
        lavaWaveMaxRadius = 0.0;
        lavaWaveTickCounter = 0;
        lavaWaveActive = false;
    }

    private boolean isInNewWaveRing(Block block, Location center, double previousRadius) {
        Location blockCenter = block.getLocation().add(0.5, 0.5, 0.5);
        return blockCenter.distance(center) > previousRadius;
    }

    private double computeSplashRadius(double hitDistance) {
        return Math.max(MIN_SPLASH_RADIUS, radius * (hitDistance / range));
    }

    private boolean canAffectBeamBlock(Block block) {
        if (closing || block.getWorld() != channelWorld || affectedTerrain.size() >= 512
                || affectedTerrain.contains(block) || block.getType() == Material.LAVA && TempBlock.isTempBlock(block)
                || block.getType() != Material.LAVA && !isFireBlock(block)) return false;
        Location center = block.getLocation().add(.5, .5, .5);
        if (isInvalidEffectLocation(center)) return false;
        Location mouth = getMouthLocation();
        Vector offset = center.toVector().subtract(mouth.toVector());
        return !AirShield.blocksAttack(this, mouth, center)
                && AirMovementRoute.clear(this, mouth, offset, .01);
    }

    private void clearFlame(Block block) {
        if (canAffectBeamBlock(block) && affectedTerrain.add(block)) AirMechanisms.extinguish(this, block);
    }

    private void hardenLavaBlock(Block block) {
        if (block.getType() != Material.LAVA || !canAffectBeamBlock(block)
                || !affectedTerrain.add(block) || !AirMechanisms.mayBreak(this, block)) return;

        AirMechanisms.harden(this, block, tempBlockRevertTime);
    }

    /**
     * Extinguishes all fire blocks within the cone's cross-section radius at the given distance.
     */
    private void extinguishFireInCone(Location center, double distance) {
        if (isInvalidEffectLocation(center)) return;

        forEachBlockInRadius(center, getConeRadius(distance), this::isFireBlock, this::clearFlame);

        World world = center.getWorld();
        if (world == null) return;

        world.playSound(center, Sound.BLOCK_FIRE_EXTINGUISH, 1.0f, 1.0f);
        world.spawnParticle(Particle.SMOKE, center, 4, 0.15, 0.15, 0.15, 0.01);
    }

    private void extinguishCandle(Block block) {
        if (!isLitCandle(block) || RegionProtection.isRegionProtected(this, block.getLocation())) {
            return;
        }

        BlockData unlitData = block.getBlockData();
        if (unlitData instanceof Candle candle) {
            candle.setLit(false);
            new TempBlock(block, unlitData, tempBlockRevertTime, this);
        }
    }

    /**
     * Extinguish all candles in given parameters.
     */
    private void extinguishCandleInCone(Location center, double distance) {
        if (isInvalidEffectLocation(center)) return;

        forEachBlockInRadius(center, getConeRadius(distance), this::isLitCandle, this::extinguishCandle);

        World world = center.getWorld();
        if (world == null) return;

        world.playSound(center, Sound.BLOCK_CANDLE_EXTINGUISH, 1.0f, 1.0f);
        world.spawnParticle(Particle.SMOKE, center, 2, 0.1, 0.1, 0.1, 0.01);
    }

    private boolean isLitCandle(Block block) {
        return block.getBlockData() instanceof Candle candle && candle.isLit();
    }

    /**
     * Blows suspicious sand / gravel blocks apart within the cone cross-section, dropping their
     * hidden item exactly as vanilla brushing does and replacing the block with plain sand / gravel.
     * If the loot table hasn't been resolved yet (block never brushed before), it is resolved now.
     */
    private void excavateSuspiciousBlocksInCone(Location center, double distance) {
        if (isInvalidEffectLocation(center)) return;

        forEachBlockInRadius(center, getConeRadius(distance), block -> {
            if (!isSuspiciousBlock(block) || !AirMechanisms.mayBreak(this, block)) return;

            Location dropLocation = block.getLocation().add(0.5, 0.7, 0.5);

            // Resolve and drop the stored item, matching vanilla loot behavior.
            if (block.getState() instanceof BrushableBlock brushable) {
                ItemStack item = brushable.getItem();
                if (item != null && item.getType() != Material.AIR) {
                    // Item was already resolved by prior brushing. drop it directly
                    block.getWorld().dropItemNaturally(dropLocation, item);
                } else if (brushable.getLootTable() != null) {
                    // Block never brushed: resolve using the block's own seed so the
                    // result is deterministic, matching vanilla behavior exactly.
                    LootContext lootContext = new LootContext.Builder(dropLocation).build();
                    for (ItemStack drop : brushable.getLootTable().populateLoot(new Random(brushable.getSeed()), lootContext)) {
                        block.getWorld().dropItemNaturally(dropLocation, drop);
                    }
                }
            }

            Sound brushSound = block.getType() == Material.SUSPICIOUS_SAND
                    ? Sound.ITEM_BRUSH_BRUSHING_SAND_COMPLETE
                    : Sound.ITEM_BRUSH_BRUSHING_GRAVEL_COMPLETE;

            block.getWorld().spawnParticle(
                    Particle.BLOCK,
                    block.getLocation().add(0.5, 0.5, 0.5),
                    12,
                    0.3,
                    0.3,
                    0.3,
                    block.getBlockData());

            block.getWorld().playSound(block.getLocation(), brushSound, 1.0f, 1.0f);
            block.setType(block.getType() == Material.SUSPICIOUS_SAND ? Material.SAND : Material.GRAVEL);
        });
    }

    /**
     * Continuously accelerates entities inside the cone, then gives them a final burst
     * the moment they leave, carrying them well past the breath range like a wind gust.
     */
    private void handleKnockback(BreathContext breathContext) {
        Set<Entity> entitiesInCone = new HashSet<>();

        for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, breathContext.mouthLocation(), breathContext.reach() + 2)) {
            if (entity == player || entity instanceof Projectile || entity.hasMetadata("BendingImmunity")) continue;
            if (Commands.invincible.contains(entity.getName())) continue;
            if (RegionProtection.isRegionProtected(this, entity.getLocation())) continue;
            Vector center = entity.getBoundingBox().getCenter();
            Vector offset = center.clone().subtract(breathContext.mouthLocation().toVector());
            double depth = offset.dot(breathContext.lookDirection());
            if (depth < .1) continue;
            double sample = depth;
            if (depth > breathContext.reach()) {
                // Living targets can overlap the last visible sample even with their center beyond it.
                if (!(entity instanceof org.bukkit.entity.LivingEntity)) continue;
                sample = Math.floor(breathContext.reach());
                if (sample < 1) continue;
                Location end = breathContext.mouthLocation().clone().add(breathContext.lookDirection().clone().multiply(sample));
                if (isInvalidEffectLocation(end) || !end.getBlock().isPassable()) continue;
            }
            Vector separation = offset.subtract(breathContext.lookDirection().clone().multiply(sample));
            if (separation.length() > 1.5 + sample * .01 + entity.getWidth() / 2) continue;

            // A rejected hit or push while still in the beam is not an exit.
            previouslyInCone.remove(entity);

            double distance = entity.getLocation().distance(breathContext.mouthLocation());
            double strength = getDistanceScaledKnockback(distance);
            if (strength <= 0 && !(entity instanceof org.bukkit.entity.LivingEntity)) continue;

            Location mouth = breathContext.mouthLocation();
            Vector sight = center.clone().subtract(mouth.toVector());
            if (sight.lengthSquared() > .000001 && !AirMovementRoute.clear(this, mouth, sight, .03)) continue;
            if (AirShield.blocksAttack(this, mouth, entity.getBoundingBox().getCenter().toLocation(channelWorld))) continue;
            if (entity instanceof org.bukkit.entity.LivingEntity living) {
                if (living instanceof Player other && (!player.canSee(other)
                        || other.getGameMode() == org.bukkit.GameMode.SPECTATOR)) continue;
                // Aid can reach a teammate even when hostile control and damage are disabled.
                if (living.getFireTicks() > 0) living.setFireTicks(0);
                if (living.isSwimming() && living.isInWater()
                        && !living.hasPotionEffect(org.bukkit.potion.PotionEffectType.WATER_BREATHING)) {
                    living.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.WATER_BREATHING, 100, 2));
                    if (closing || player.getWorld() != channelWorld) return;
                }
                if (GeneralMethods.isHeavyEntity(living) && !bPlayer.isAvatarState()
                        || !AirWallImpact.allowed(this, living) || !living.getBoundingBox().getCenter().equals(center)) continue;
                double damage = getConfig().getDouble(CONFIG_ROOT_PATH + (living instanceof Player ? "PlayerDamage" : "MobDamage"));
                if (damage > 0) {
                    boolean hit = com.projectsevenhavens.util.DamageHandler.damageEntityConfirmed(living, damage, this);
                    if (closing) return;
                    if (!hit || !AirWallImpact.allowed(this, living) || !living.getBoundingBox().getCenter().equals(center)) continue;
                }
            } else if (!(entity instanceof org.bukkit.entity.Item || entity instanceof org.bukkit.entity.FallingBlock)) {
                continue;
            }

            // Add to existing velocity each tick, slight Y lift so entities arc upward
             Vector push = breathContext.lookDirection().clone().multiply(Math.max(.05, strength));
             push.setY(push.getY() + knockBackVerticalLift);

             Vector newVelocity = entity.getVelocity().add(push);
             if (newVelocity.length() > knockback) {
                 newVelocity = newVelocity.normalize().multiply(knockback);
             }

            if (push(entity, newVelocity)) entitiesInCone.add(entity);
            if (closing || player.getWorld() != channelWorld) return;
        }

        // Entities that just left the cone get a final burst so they fly past the range boundary (makes it seem more like a wind burst)
        for (Entity entity : Set.copyOf(previouslyInCone)) {
            if (entitiesInCone.contains(entity) || entity.isDead() || entity.getWorld() != player.getWorld()
                    || RegionProtection.isRegionProtected(this, entity.getLocation()) || !player.hasLineOfSight(entity)
                    || AirShield.blocksAttack(this, breathContext.mouthLocation(), entity.getLocation())
                    || entity instanceof org.bukkit.entity.LivingEntity living && !AirWallImpact.allowed(this, living)) continue;

            Vector burst = breathContext.lookDirection().clone().multiply(knockback * exitBurstFactor);
            push(entity, entity.getVelocity().add(burst));
            if (closing || player.getWorld() != channelWorld) return;
        }

        previouslyInCone.clear();
        previouslyInCone.addAll(entitiesInCone);
    }

    /**
     * Propels the player via recoil when their breath hits a solid surface or a heavy
     * entity (iron golem, sniffer, warden, ravager). Heavy entities act as walls
     * unless the player is in avatar state.
     */
    private void handleSelfPush(BreathContext breathContext) {
        // Skip self-push when entities are being knocked back by the breath
        if (!previouslyInCone.isEmpty() || breathContext.reach() <= 0) return;
        RayTraceResult hit = recoilContact(breathContext);
        if (hit == null) return;
        double hitDistance = hit.getHitPosition().distance(breathContext.mouthLocation().toVector());

        // A heavy entity can supply ordinary recoil, but only solid ground can launch the caster.
        if (!launched && hit.getHitBlock() != null && breathContext.lookDirection().getY() < -.5) {
            double launch = Math.clamp(getConfig().getDouble(CONFIG_ROOT_PATH + "LaunchPower", 1.4), 0, 3);
            if (launch > 0) {
                Vector lift = breathContext.lookDirection().clone().multiply(-launch);
                Location contact = hit.getHitPosition().toLocation(channelWorld)
                        .subtract(breathContext.lookDirection().clone().multiply(.04));
                if (!isInvalidEffectLocation(contact) && !isInvalidEffectLocation(hit.getHitBlock().getLocation())
                        && !isInvalidEffectLocation(player.getLocation().add(lift))
                        && AirMovementRoute.permitted(this, player.getEyeLocation(), lift)
                        && channelWorld.rayTraceBlocks(player.getEyeLocation(), lift, lift.length(), FluidCollisionMode.NEVER, true) == null
                        && push(player, lift)) {
                    launched = true;
                    playAirbendingParticles(contact, 9, .12, .04, .12, .02);
                }
                // A veto leaves the launch available without requesting a second move this tick.
                return;
            }
        }
        double strength = selfPushStrength * (1.0 + (range - hitDistance) / range);
        Vector recoil = breathContext.lookDirection.clone().multiply(-strength);
        Vector playerVelocity = player.getVelocity().add(recoil);

        if (playerVelocity.length() > selfPushFactor) {
            playerVelocity = playerVelocity.normalize().multiply(selfPushFactor);
        }

        push(player, playerVelocity);
    }

    private boolean push(Entity body, Vector impulse) {
        if (closing || !body.isValid() || body.getWorld() != channelWorld || !Double.isFinite(impulse.lengthSquared())) return false;
        return GeneralMethods.tryDirectMotion(this, body, impulse, (affected, actual) ->
                affected == body && !closing && player.isOnline() && player.getWorld() == channelWorld
                        && body.isValid() && !body.isDead() && body.getWorld() == channelWorld
                        && (body == player || !body.hasMetadata("BendingImmunity"))
                        && (!(body instanceof Projectile projectile) || AirWallImpact.opposingProjectile(this, projectile))
                        && (body instanceof org.bukkit.entity.LivingEntity || body instanceof Projectile || AirMovementRoute.loose(this, body, actual))
                        && (!(body instanceof org.bukkit.entity.LivingEntity living) || AirWallImpact.allowed(this, living))
                        && AirMovementRoute.permitsImpulse(this, body, actual)
                        && (body != player || AirMovementRoute.clear(this, player.getEyeLocation(), actual, .25)));
    }

    private RayTraceResult recoilContact(BreathContext breathContext) {
        RayTraceResult blockResult = player.getWorld().rayTraceBlocks(
                breathContext.mouthLocation(),
                breathContext.lookDirection(),
                breathContext.reach(),
                FluidCollisionMode.NEVER,
                true);

        if (blockResult != null && (blockResult.getHitBlock() == null || !isSolidRecoilSurface(blockResult.getHitBlock())))
            blockResult = null;
        if (bPlayer.isAvatarState()) return blockResult;

        RayTraceResult entityResult = player.getWorld().rayTraceEntities(
                breathContext.mouthLocation(),
                breathContext.lookDirection(),
                breathContext.reach(),
                0.5,
                entity -> !entity.equals(player) && GeneralMethods.isHeavyEntity(entity));

        if (entityResult == null || entityResult.getHitEntity() == null) return blockResult;
        Vector mouth = breathContext.mouthLocation().toVector();
        return blockResult != null && blockResult.getHitPosition().distanceSquared(mouth)
                <= entityResult.getHitPosition().distanceSquared(mouth) ? blockResult : entityResult;
    }

    private boolean isSolidRecoilSurface(Block block) {
        Material type = block.getType();

        if (type.isAir()) {
            return false;
        }

        if (isFireBlock(block)) {
            return false;
        }

        if (isLitCandle(block) || block.getBlockData() instanceof Candle) {
            return false;
        }

        return !block.isPassable();
    }

    /**
     * Deflects projectiles inside the breath cone.
     * The breath force is added to each projectile's current velocity so faster projectiles are
     * bent less than slow ones, which feels physically natural.
     * Projectiles fired by the bender themselves are ignored.
     */
    private void handleProjectileRedirect(BreathContext breathContext) {
        for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, breathContext.mouthLocation(), breathContext.reach() + 2)) {
            if (!(entity instanceof Projectile projectile)) continue;
            if (!AirWallImpact.opposingProjectile(this, projectile)) continue;
            if (RegionProtection.isRegionProtected(this, entity.getLocation())) continue;
            Vector center = entity.getBoundingBox().getCenter();
            Vector offset = center.clone().subtract(breathContext.mouthLocation().toVector());
            double depth = offset.dot(breathContext.lookDirection());
            if (depth < .1 || depth > breathContext.reach()) continue;
            Vector lateral = offset.subtract(breathContext.lookDirection().clone().multiply(depth));
            if (lateral.length() > 1.5 + depth * .01 + entity.getWidth() / 2) continue;

            double distance = entity.getLocation().distance(breathContext.mouthLocation());
            double strength = getDistanceScaledKnockback(distance);
            if (strength <= 0 && !(entity instanceof org.bukkit.entity.LivingEntity)) continue;

            Vector newVelocity = entity.getVelocity().add(breathContext.lookDirection().clone().multiply(strength));
            if (AirShield.blocksAttack(this, breathContext.mouthLocation(), entity.getLocation())
                    || !AirMovementRoute.clear(this, breathContext.mouthLocation(), center.subtract(breathContext.mouthLocation().toVector()), .03)
                    || !push(entity, newVelocity)) continue;
            newVelocity = entity.getVelocity();
            if (newVelocity.lengthSquared() < 1e-10) continue;

            // Fireballs are self-propelled via an internal lookDirection vector
            // updating velocity alone isn't enough to actually steer them
            if (projectile instanceof Fireball fireball) {
                fireball.setDirection(newVelocity.clone().normalize());
            }

            // Transfer ownership to the player so kill credit and advancements are correctly attributed
            projectile.setShooter(player);
        }
    }

    @Override
    public boolean isSneakAbility() {
        return true;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public String getName() {
        return "AirBreath";
    }

    @Override
    public Location getLocation() {
        return player != null ? GeneralMethods.getBendingEye(player).subtract(0, MOUTH_Y_OFFSET, 0) : null;
    }

    private BreathContext createBreathContext() {
        Location mouthLocation = getMouthLocation();
        return new BreathContext(mouthLocation, mouthLocation.getDirection().normalize(), currentReach());
    }

    private Location getMouthLocation() {
        return GeneralMethods.getBendingEye(player).subtract(0, MOUTH_Y_OFFSET, 0);
    }

    private double getConeHalfAngle(double distance) {
        return Math.toRadians(BASE_CONE_ANGLE_DEGREES + distance * CONE_ANGLE_GROWTH_PER_BLOCK);
    }

    private double getConeRadius(double distance) {
        return radius * (distance / range);
    }

    private double getDistanceScaledKnockback(double distance) {
        return knockback * (1.0 - distance / (range * knockBackFallOffRangeFactor));
    }

    private boolean isInvalidEffectLocation(Location location) {
        return !AirMovementRoute.loaded(location) || RegionProtection.isRegionProtected(this, location);
    }

    private boolean isOutsideBreathCone(Location origin, Vector direction, Location target) {
        Vector toTarget = target.toVector().subtract(origin.toVector());
        double distance = toTarget.length();

        if (distance < 0.1) {
            return true;
        }

        return toTarget.normalize().angle(direction) > getConeHalfAngle(distance);
    }

    private boolean isFireBlock(Block block) {
        Material type = block.getType();
        return type == Material.FIRE || type == Material.SOUL_FIRE;
    }

    private boolean isSuspiciousBlock(Block block) {
        Material type = block.getType();
        return type == Material.SUSPICIOUS_SAND || type == Material.SUSPICIOUS_GRAVEL;
    }

    private void forEachBlockInRadius(Location center, double radius, Consumer<Block> consumer) {
        forEachBlockInRadius(center, radius, block -> true, consumer);
    }

    private void forEachBlockInRadius(Location center, double radius, Predicate<Block> filter, Consumer<Block> consumer) {
        int r = (int) Math.ceil(Math.clamp(radius, 0, 24));

        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    Location at = center.clone().add(dx, dy, dz);
                    if (closing || player.getWorld() != channelWorld) return;
                    if (!AirMovementRoute.loaded(at)) continue;
                    Block block = at.getBlock();

                    if (block.getLocation().add(0.5, 0.5, 0.5).distance(center) > radius) {
                        continue;
                    }

                    if (!filter.test(block) || !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                            || RegionProtection.isRegionProtected(this, block.getLocation())) {
                        continue;
                    }

                    consumer.accept(block);
                }
            }
        }
    }

    private void removeWithCooldown() {
        finish(true);
    }

    private boolean hasExpired() {
        return getRunningTicks() >= Math.max(0L, Math.round(duration / 50.0));
    }

    // How far the breath currently reaches, grows linearly from 0 to range over given growtime
    private double currentReach() {
        if (growTime <= 0) {
            return EffectTravel.reach(getRunningTicks(), 1.5, range);
        }

        double elapsed = getRunningTicks() * 50.0;
        double progress = Math.clamp(elapsed / growTime, 0, 1);
        return range * progress;
    }

    public double getSelfPushFactor() {
        return selfPushFactor;
    }

    public double getSelfPushStrength() {
        return selfPushStrength;
    }

    public double getKnockback() {
        return knockback;
    }

    public double getRadius() {
        return radius;
    }

    public double getRange() {
        return range;
    }

    public long getDuration() {
        return duration;
    }

    public long getGrowTime() {
        return growTime;
    }

    public Set<Entity> getPreviouslyInCone() {
        return previouslyInCone;
    }

    public static String getConfigRootPath() {
        return CONFIG_ROOT_PATH;
    }


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WIND;
    }
}
