package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import static com.projectsevenhavens.util.BloodRules.*;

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

    private static final double MOUTH_Y_OFFSET = BloodTuning.Constant_AirBreath_MOUTH_Y_OFFSET;
    private static final double PARTICLE_STEP = BloodTuning.Constant_AirBreath_PARTICLE_STEP;
    private static final double BASE_CONE_ANGLE_DEGREES = BloodTuning.Constant_AirBreath_BASE_CONE_ANGLE_DEGREES;
    private static final double CONE_ANGLE_GROWTH_PER_BLOCK = BloodTuning.Constant_AirBreath_CONE_ANGLE_GROWTH_PER_BLOCK;

    private static final double BREATH_SOUND_CHANCE = BloodTuning.Constant_AirBreath_BREATH_SOUND_CHANCE;

    private enum HitType {
        NONE,
        LAVA,
        SOLID
    }

    private record BreathContext(Location mouthLocation, Vector lookDirection, double reach) {}
    private record ConeBasis(Vector perpendicular1, Vector perpendicular2) {}
    private record BreathTraceResult(double hitDistance, HitType hitType, Location hitLocation) {}

    // One page covers the default maximum reach. Attribute modifiers can extend it.
    private static final class BeamPath {
        private final double[] offsets = new double[48 * 4];
        private final Vector direction;
        private final double reach, stride;
        private int index = -4, end;

        BeamPath(Vector direction, double reach, double stride) {
            this.direction = direction;
            this.reach = reach;
            this.stride = stride;
        }

        boolean next() {
            if ((index += 4) < end) return true;
            end = BloodRules.cyclone_page(direction.getX(), direction.getY(), direction.getZ(), reach,
                    stride, end, offsets);
            index = 0;
            return end > 0;
        }

        double distance() { return offsets[index]; }
        Location from(Location mouth) {
            return mouth.clone().add(offsets[index + 1], offsets[index + 2], offsets[index + 3]);
        }
    }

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
    private static final int[] GATES = new int[138];
    private static final double[] BOUNDS = new double[10];
    private static final int ENTER = BloodRules.forcecone_breath(GATES, BOUNDS);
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

        var gate142 = BloodGate.AirBreath_AirBreath_gate1.observe(bPlayer == null);
        if (gate142.probe == 2) gate142 = gate142.observe(AirMovementRoute.loaded(getMouthLocation()));
        if (gate142.probe == 3) gate142 = gate142.observe(getMouthLocation().getBlock().getType() == Material.LAVA);
        if (gate142.accept()) {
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
        this.range = BloodRules.cyclone_range(getConfig().getDouble(CONFIG_ROOT_PATH + "Range"));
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
        boolean immediate = shouldRemoveImmediately();
        var decision85 = BloodGate.AirBreath_progress_decision1.observe(immediate);
        if (decision85.probe == 2) decision85 = decision85.observe(shouldRemoveWithCooldown());
        boolean interrupted = decision85.accept();
        var decision86 = BloodGate.AirBreath_progress_decision2.observe(immediate);
        if (decision86.probe == 2) decision86 = decision86.observe(interrupted);
        if (decision86.probe == 3) decision86 = decision86.observe(com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "BreathTick"));
        boolean paid = decision86.accept();
        int[] state = new int[1];
        switch (BloodRules.squall_channel(immediate, interrupted, paid, breathTicks, state)) {
            case -1 -> { remove(); return; }
            case 0 -> { removeWithCooldown(); return; }
            default -> breathTicks = state[0];
        }
        BreathContext breathContext = createBreathContext();
        BreathTraceResult breathTraceResult = traceBreathPath(breathContext);
        var gate143 = BloodGate.AirBreath_progress_gate1.observe(closing);
        if (gate143.probe == 2) gate143 = gate143.observe(player.getWorld() != channelWorld);
        if (gate143.accept()) return;
        playBreathAnimation(breathContext, breathTraceResult);
        applyBreathImpact(breathTraceResult);
        var gate144 = BloodGate.AirBreath_progress_gate2.observe(closing);
        if (gate144.probe == 2) gate144 = gate144.observe(player.getWorld() != channelWorld);
        if (gate144.accept()) return;
        advanceLavaWave();
        var gate145 = BloodGate.AirBreath_progress_gate3.observe(closing);
        if (gate145.probe == 2) gate145 = gate145.observe(player.getWorld() != channelWorld);
        if (gate145.accept()) return;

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
        var policy = BloodGate.AirBreath_shouldRemoveImmediately;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.isOnline();
                case 2 -> player.isDead();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean shouldRemoveWithCooldown() {
        var policy = BloodGate.AirBreath_shouldRemoveWithCooldown;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> this.channelWorld.equals(player.getWorld());
                case 2 -> bPlayer.canBendIgnoreBinds(this);
                case 3 -> AirInput.retains(this, preparedSlots);
                case 4 -> player.isSneaking();
                case 5 -> hasExpired();
                case 6 -> isInvalidEffectLocation(getMouthLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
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

        BeamPath path = new BeamPath(breathContext.lookDirection(), breathContext.reach(), PARTICLE_STEP);
        double[] contact = new double[1];
        while (path.next()) {
            double distance = path.distance();
            Location center = path.from(breathContext.mouthLocation());
            var decision87 = BloodGate.AirBreath_traceBreathPath_decision1.observe(isInvalidEffectLocation(center));
            if (decision87.probe == 2) decision87 = decision87.observe(AirShield.blocksAttack(this, center));
            boolean blocked = decision87.accept();
            Block block = blocked ? null : center.getBlock();
            var decision88 = BloodGate.AirBreath_traceBreathPath_decision2.observe(blocked);
            if (decision88.probe == 2) decision88 = decision88.observe(block.getType() == Material.LAVA);
            boolean lava = decision88.accept();
            var decision89 = BloodGate.AirBreath_traceBreathPath_decision3.observe(blocked);
            if (decision89.probe == 2) decision89 = decision89.observe(lava);
            if (decision89.probe == 3) decision89 = decision89.observe(isLitCandle(block));
            boolean candle = decision89.accept();
            var decision90 = BloodGate.AirBreath_traceBreathPath_decision4.observe(blocked);
            if (decision90.probe == 2) decision90 = decision90.observe(lava);
            if (decision90.probe == 3) decision90 = decision90.observe(candle);
            if (decision90.probe == 4) decision90 = decision90.observe(canExcavateSuspiciousBlocks);
            if (decision90.probe == 5) decision90 = decision90.observe(isSuspiciousBlock(block));
            boolean dig = decision90.accept();
            var decision91 = BloodGate.AirBreath_traceBreathPath_decision5.observe(blocked);
            if (decision91.probe == 2) decision91 = decision91.observe(lava);
            if (decision91.probe == 3) decision91 = decision91.observe(candle);
            if (decision91.probe == 4) decision91 = decision91.observe(dig);
            if (decision91.probe == 5) decision91 = decision91.observe(block.getType() != Material.WATER);
            if (decision91.probe == 6) decision91 = decision91.observe(block.isPassable());
            boolean solid = decision91.accept();
            int action = BloodRules.squall_impact(blocked, lava, candle, dig, solid, distance, PARTICLE_STEP, contact);
            if (action != 0) {
                switch (action) {
                    case 2 -> hitType = block.getType() == Material.LAVA ? HitType.LAVA : HitType.NONE;
                    case 3 -> {
                        extinguishCandle(block);
                        extinguishCandleInCone(center, distance);
                        hitType = HitType.SOLID;
                    }
                    case 4 -> {
                        excavateSuspiciousBlocksInCone(center, distance);
                        hitType = HitType.SOLID;
                    }
                    case 5 -> hitType = HitType.SOLID;
                }
                hitDistance = contact[0];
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

        int[] animation = new int[1];
        boolean idleSound = BloodRules.cyclone_animation(breathTicks,
                getConfig().getInt(CONFIG_ROOT_PATH + "BeamParticles", BloodTuning.Read_AirBreath_BeamParticles), animation);
        int count = animation[0];
        World world = player.getWorld();
        world.spawnParticle(Particle.SMALL_GUST, player.getLocation(), count, .15, .15, .15, 0);
        var effectGate16 = BloodGate.AirBreath_playBreathAnimation_effect1.observe(idleSound);
        if (effectGate16.probe == 2) effectGate16 = effectGate16.observe(getConfig().getBoolean("Properties.Air.PlaySound"));
        if (effectGate16.accept()) world.playSound(player.getLocation(), Sound.ENTITY_BREEZE_IDLE_AIR, .5f, 1f);
        BeamPath core = new BeamPath(breathContext.lookDirection(), breathTraceResult.hitDistance(), 1);
        while (core.next()) {
            Location point = core.from(breathContext.mouthLocation());
            if (isInvalidEffectLocation(point)) continue;
            world.spawnParticle(Particle.CLOUD, point, count, .5, .5, .5, 0);
            world.spawnParticle(Particle.WHITE_ASH, point, count, .15, .15, .15, 0);
            if (point.getBlock().getType() == Material.WATER) world.spawnParticle(Particle.BUBBLE, point, count, .5, .5, .5, 0);
        }

        ConeBasis coneBasis = createConeBasis(breathContext.lookDirection());

        BeamPath cone = new BeamPath(breathContext.lookDirection(), breathTraceResult.hitDistance(), PARTICLE_STEP);
        while (cone.next()) {
            spawnBreathParticles(cone.from(breathContext.mouthLocation()), breathContext.lookDirection(),
                    coneBasis, cone.distance(), breathContext.reach());
        }
    }

    private static int breathGate(int step, boolean result) {
        return GATES[step * 2 + (result ? 1 : 0)];
    }

    private void applyBreathImpact(BreathTraceResult breathTraceResult) {
        Location mouth = getMouthLocation();
        Vector direction = mouth.getDirection();
        BeamPath path = new BeamPath(direction, breathTraceResult.hitDistance(), BOUNDS[5]);
        while (path.next()) {
            Location point = path.from(mouth);
            if (isInvalidEffectLocation(point)) break;
            forEachBlockInRadius(point, BOUNDS[6], block -> {
                int op = breathGate(51, isFireBlock(block));
                if (op == 52) op = breathGate(52, block.getType() == Material.LAVA);
                return op == -1;
            }, block -> {
                switch (breathGate(53, block.getType() == Material.LAVA)) {
                    case -2 -> hardenLavaBlock(block);
                    case -1 -> clearFlame(block);
                }
            });
        }
        if (breathGate(54, breathTraceResult.hitType() == HitType.LAVA) == -1) {
            handleLavaSplash(breathTraceResult.hitLocation(), breathTraceResult.hitDistance());
        }
    }

    private void spawnBreathParticles(Location center, Vector lookDirection, ConeBasis coneBasis, double distance, double reach) {
        double[] section = new double[5];
        double densityFactor = BloodRules.squall_density(distance, reach, radius, range, section);
        Vector a = coneBasis.perpendicular1(), b = coneBasis.perpendicular2();
        ThreadLocalRandom random = ThreadLocalRandom.current();

        // Scatter random particles within the cone cross-section at this distance.
        // Using polar coordinates with a slight radius bias toward the edge so the cone outline reads
        // densityFactor scales from 0.25 near the mouth to 1.0 at full reach so the
        // area close to the player stays open and visibility is not blocked.
        int count = random.nextInt(2, 4);

        for (int i = 0; i < count; i++) {
            if (random.nextDouble() > densityFactor) continue;

            double angle = random.nextDouble(Math.PI * 2);
            BloodRules.cyclone_scatter(random.nextDouble(), random.nextDouble(-0.15, 0.15),
                    Math.cos(angle), Math.sin(angle), a.getX(), a.getY(), a.getZ(),
                    b.getX(), b.getY(), b.getZ(), lookDirection.getX(), lookDirection.getY(), lookDirection.getZ(), section);
            playAirbendingParticles(center.clone().add(section[2], section[3], section[4]), 1, 0.02, 0.02, 0.02);
        }

        // Occasional central particle keeps the core of the breath visible.
        if (random.nextDouble() < section[1]) {
            playAirbendingParticles(center, 1, 0.04, 0.04, 0.04);
        }
    }

    private ConeBasis createConeBasis(Vector lookDirection) {
        double[] basis = new double[6];
        BloodRules.squall_basis(lookDirection.getX(), lookDirection.getY(), lookDirection.getZ(), basis);
        return new ConeBasis(new Vector(basis[0], basis[1], basis[2]), new Vector(basis[3], basis[4], basis[5]));
    }

    private void handleLavaSplash(Location location, double hitDistance) {
        World world = location.getWorld();
        var gate146 = BloodGate.AirBreath_handleLavaSplash_gate1.observe(world == null);
        if (gate146.probe == 2) gate146 = gate146.observe(RegionProtection.isRegionProtected(this, location));
        if (gate146.accept()) return;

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
        double previousRadius = lavaWaveRadius;
        double[] state = new double[2];
        int action = BloodRules.cyclone_wave(lavaWaveActive && lavaWaveCenter != null,
                lavaWaveTickCounter, previousRadius, lavaWaveMaxRadius, state);
        if (action == 0) return;
        lavaWaveTickCounter = (int) state[1];
        if (action == 1) return;
        if (action == -1) {
            clearLavaWave();
            return;
        }
        lavaWaveRadius = state[0];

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
        return BloodRules.squall_radius(hitDistance, radius, range, true);
    }

    private boolean canAffectBeamBlock(Block block) {
        var decision92 = BloodGate.AirBreath_canAffectBeamBlock_decision1.observe(closing);
        if (decision92.probe == 2) decision92 = decision92.observe(block.getWorld() != channelWorld);
        if (decision92.probe == 3) decision92 = decision92.observe(BloodTuning.Quota_AirBreath_affectedTerrain.admit(affectedTerrain.size()));
        if (decision92.probe == 4) decision92 = decision92.observe(affectedTerrain.contains(block));
        if (decision92.probe == 5) decision92 = decision92.observe(block.getType() == Material.LAVA);
        if (decision92.probe == 6) decision92 = decision92.observe(TempBlock.isTempBlock(block));
        if (decision92.probe == 7) decision92 = decision92.observe(block.getType() != Material.LAVA);
        if (decision92.probe == 8) decision92 = decision92.observe(isFireBlock(block));
        if (decision92.accept()) return false;
        Location center = block.getLocation().add(.5, .5, .5);
        if (isInvalidEffectLocation(center)) return false;
        Location mouth = getMouthLocation();
        Vector offset = center.toVector().subtract(mouth.toVector());
        var decision93 = BloodGate.AirBreath_canAffectBeamBlock_decision2.observe(AirShield.blocksAttack(this, mouth, center));
        if (decision93.probe == 2) decision93 = decision93.observe(AirMovementRoute.clear(this, mouth, offset, .01));
        return decision93.accept();
    }

    private void clearFlame(Block block) {
        var effectGate17 = BloodGate.AirBreath_clearFlame_effect1.observe(canAffectBeamBlock(block));
        if (effectGate17.probe == 2) effectGate17 = effectGate17.observe(affectedTerrain.add(block));
        if (effectGate17.accept()) AirMechanisms.extinguish(this, block);
    }

    private void hardenLavaBlock(Block block) {
        var gate147 = BloodGate.AirBreath_hardenLavaBlock_gate1.observe(block.getType() != Material.LAVA);
        if (gate147.probe == 2) gate147 = gate147.observe(canAffectBeamBlock(block));
        if (gate147.probe == 3) gate147 = gate147.observe(affectedTerrain.add(block));
        if (gate147.probe == 4) gate147 = gate147.observe(AirMechanisms.mayBreak(this, block));
        if (gate147.accept()) return;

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
        var gate148 = BloodGate.AirBreath_extinguishCandle_gate1.observe(isLitCandle(block));
        if (gate148.probe == 2) gate148 = gate148.observe(RegionProtection.isRegionProtected(this, block.getLocation()));
        if (gate148.accept()) {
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
            Location dropLocation = null;
            BrushableBlock brushable = null;
            ItemStack item = null;
            Sound brushSound = null;
            Material original = block.getType();
            int op = 55;
            while (op > 0) {
                // Drops have already fired synchronous events. Consume the source even if the
                // cast ended during the drop, but never overwrite a replacement block.
                if (op == 61 && (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                        || block.getType() != original)) return;
                boolean result = switch (op) {
                    case 55 -> isSuspiciousBlock(block);
                    case 56 -> AirMechanisms.mayBreak(this, block) && block.getType() == original;
                    case 57 -> {
                        dropLocation = block.getLocation().add(BOUNDS[7], BOUNDS[8], BOUNDS[9]);
                        brushable = block.getState() instanceof BrushableBlock b ? b : null;
                        yield brushable != null;
                    }
                    case 58 -> {
                        item = brushable.getItem();
                        yield item != null && item.getType() != Material.AIR;
                    }
                    case 59 -> brushable.getLootTable() != null;
                    case 60 -> {
                        block.getWorld().dropItemNaturally(dropLocation, item);
                        yield true;
                    }
                    case 62 -> {
                        LootContext lootContext = new LootContext.Builder(dropLocation).build();
                        for (ItemStack drop : brushable.getLootTable().populateLoot(new Random(brushable.getSeed()), lootContext)) {
                            block.getWorld().dropItemNaturally(dropLocation, drop);
                        }
                        yield true;
                    }
                    case 61, 66 -> block.getType() == Material.SUSPICIOUS_SAND;
                    case 63 -> { brushSound = Sound.ITEM_BRUSH_BRUSHING_GRAVEL_COMPLETE; yield true; }
                    case 64 -> { brushSound = Sound.ITEM_BRUSH_BRUSHING_SAND_COMPLETE; yield true; }
                    case 65 -> {
                        block.getWorld().spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5),
                                12, 0.3, 0.3, 0.3, block.getBlockData());
                        block.getWorld().playSound(block.getLocation(), brushSound, 1.0f, 1.0f);
                        yield true;
                    }
                    case 67 -> { block.setType(Material.GRAVEL); yield true; }
                    case 68 -> { block.setType(Material.SAND); yield true; }
                    default -> throw new IllegalStateException("Unknown excavation step");
                };
                op = breathGate(op, result);
            }
        });
    }

    /**
     * Continuously accelerates entities inside the cone, then gives them a final burst
     * the moment they leave, carrying them well past the breath range like a wind gust.
     */
    private void handleKnockback(BreathContext breathContext) {
        Set<Entity> entitiesInCone = new HashSet<>();
        double[] plan = new double[8];

        for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, breathContext.mouthLocation(), breathContext.reach() + BOUNDS[0])) {
            Vector center = null;
            Location mouth = null;
            org.bukkit.entity.LivingEntity living = null;
            int action = CYCLONE_OP_REJECT;
            double damage = 0;
            int op = ENTER;
            while (op > 0) {
                boolean result = switch (op) {
                    case 35 -> entity == player;
                    case 36 -> entity instanceof Projectile;
                    case 37 -> entity.hasMetadata("BendingImmunity");
                    case 38 -> Commands.invincible.contains(entity.getName());
                    case 39 -> RegionProtection.isRegionProtected(this, entity.getLocation());
                    case 40 -> {
                        center = entity.getBoundingBox().getCenter();
                        yield insideBeam(breathContext, center, entity, entity instanceof org.bukkit.entity.LivingEntity);
                    }
                    case 41 -> previouslyInCone.remove(entity);
                    case 42 -> {
                        mouth = breathContext.mouthLocation();
                        action = planContact(entity, center, mouth, false, plan);
                        yield action != CYCLONE_OP_REJECT;
                    }
                    case 43 -> plan[3] == 0 || AirMovementRoute.clear(this, mouth, new Vector(plan[0], plan[1], plan[2]), BOUNDS[1]);
                    case 44 -> AirShield.blocksAttack(this, mouth, entity.getBoundingBox().getCenter().toLocation(channelWorld));
                    case 45 -> {
                        if (action == CYCLONE_OP_LIVING) living = (org.bukkit.entity.LivingEntity) entity;
                        yield action == CYCLONE_OP_LIVING;
                    }
                    case 46 -> action == CYCLONE_OP_LOOSE;
                    case 47 -> accelerate(entity, breathContext.lookDirection(), false, plan[5], plan[4]);
                    case 48 -> entitiesInCone.add(entity);
                    case 49 -> closing || player.getWorld() != channelWorld;
                    case 1 -> living instanceof Player;
                    case 2 -> player.canSee((Player) living);
                    case 3 -> ((Player) living).getGameMode() == org.bukkit.GameMode.SPECTATOR;
                    case 4 -> living.getFireTicks() > 0;
                    case 5 -> { living.setFireTicks(0); yield true; }
                    case 6 -> living.isSwimming();
                    case 7 -> living.isInWater();
                    case 8 -> living.hasPotionEffect(org.bukkit.potion.PotionEffectType.WATER_BREATHING);
                    case 9 -> living.addPotionEffect(new org.bukkit.potion.PotionEffect(
                                            org.bukkit.potion.PotionEffectType.WATER_BREATHING, (int) plan[6], (int) plan[7]));
                    case 10 -> closing || player.getWorld() != channelWorld;
                    case 11 -> GeneralMethods.isHeavyEntity(living);
                    case 12 -> bPlayer.isAvatarState();
                    case 13 -> AirWallImpact.allowed(this, living);
                    case 14 -> living.getBoundingBox().getCenter().equals(center);
                    case 15 -> (damage = getConfig().getDouble(CONFIG_ROOT_PATH +
                                            (living instanceof Player ? "PlayerDamage" : "MobDamage"))) > 0;
                    case 16 -> com.projectsevenhavens.util.DamageHandler.damageEntityConfirmed(living, damage, this);
                    case 17 -> closing;
                    case 18 -> closing;
                    case 19 -> AirWallImpact.allowed(this, living);
                    case 20 -> living.getBoundingBox().getCenter().equals(center);
                    default -> throw new IllegalStateException("Unknown air contact check");
                };
                op = breathGate(op, result);
            }
            if (op == -2) return;
        }

        // Entities that just left the cone get a final burst so they fly past the range boundary (makes it seem more like a wind burst)
        for (Entity entity : Set.copyOf(previouslyInCone)) {
            int op = 21;
            while (op > 0) {
                boolean result = switch (op) {
                    case 21 -> entitiesInCone.contains(entity);
                    case 22 -> entity.isDead();
                    case 23 -> entity.getWorld() == player.getWorld();
                    case 24 -> RegionProtection.isRegionProtected(this, entity.getLocation());
                    case 25 -> player.hasLineOfSight(entity);
                    case 26 -> AirShield.blocksAttack(this, breathContext.mouthLocation(), entity.getLocation());
                    case 27 -> entity instanceof org.bukkit.entity.LivingEntity;
                    case 28 -> AirWallImpact.allowed(this, (org.bukkit.entity.LivingEntity) entity);
                    case 50 -> push(entity, redirectedVelocity(entity, breathContext.lookDirection(), knockback, exitBurstFactor));
                    case 49 -> closing || player.getWorld() != channelWorld;
                    default -> throw new IllegalStateException("Unknown air contact check");
                };
                op = GATES[op * 2 + (result ? 1 : 0)];
            }
            if (op == -2) return;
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
        int recoil = BloodRules.cyclone_recoil(!previouslyInCone.isEmpty(), breathContext.reach(),
                launched, breathContext.lookDirection().getY());
        if (recoil == 0) return;
        RayTraceResult hit = recoilContact(breathContext);
        if (hit == null) return;
        double hitDistance = hit.getHitPosition().distance(breathContext.mouthLocation().toVector());

        // A heavy entity can supply ordinary recoil, but only solid ground can launch the caster.
        Vector aim = breathContext.lookDirection();
        var decision94 = BloodGate.AirBreath_handleSelfPush_decision1.observe(launched);
        if (decision94.probe == 2) decision94 = decision94.observe(hit.getHitBlock() != null);
        boolean ground = decision94.accept();
        double power = ground && recoil == 2 ? getConfig().getDouble(CONFIG_ROOT_PATH + "LaunchPower", BloodTuning.Read_AirBreath_LaunchPower) : 0;
        double[] path = new double[6];
        if (BloodRules.squall_launch(launched, ground, aim.getX(), aim.getY(), aim.getZ(), power, path)) {
            Vector lift = new Vector(path[0], path[1], path[2]);
            Location contact = hit.getHitPosition().toLocation(channelWorld).subtract(path[3], path[4], path[5]);
            int op = 29;
            while (op > 0) {
                boolean result = switch (op) {
                    case 29 -> isInvalidEffectLocation(contact);
                    case 30 -> isInvalidEffectLocation(hit.getHitBlock().getLocation());
                    case 31 -> isInvalidEffectLocation(player.getLocation().add(lift));
                    case 32 -> AirMovementRoute.permitted(this, player.getEyeLocation(), lift);
                    case 33 -> channelWorld.rayTraceBlocks(player.getEyeLocation(), lift, lift.length(), FluidCollisionMode.NEVER, true) == null;
                    case 34 -> push(player, lift);
                    default -> throw new IllegalStateException("Unknown air contact check");
                };
                op = GATES[op * 2 + (result ? 1 : 0)];
            }
            if (op == -1) {
                launched = true;
                playAirbendingParticles(contact, 9, .12, .04, .12, .02);
            }
            // A veto leaves the launch available without requesting a second move this tick.
            return;
        }
        accelerate(player, breathContext.lookDirection(), true, selfPushStrength, hitDistance);
    }

    private boolean insideBeam(BreathContext context, Vector center, Entity target, boolean mayOverlapEnd) {
        Vector aim = context.lookDirection();
        Location mouth = context.mouthLocation();
        double[] contact = new double[6];
        int result = BloodRules.cyclone_beam(center.getX(), center.getY(), center.getZ(),
                mouth.getX(), mouth.getY(), mouth.getZ(), aim.getX(), aim.getY(), aim.getZ(),
                context.reach(), mayOverlapEnd, contact);
        if (result == 0) return false;
        if (result == 2) {
            Location end = mouth.clone().add(contact[3], contact[4], contact[5]);
            var gate149 = BloodGate.AirBreath_insideBeam_gate1.observe(isInvalidEffectLocation(end));
            if (gate149.probe == 2) gate149 = gate149.observe(end.getBlock().isPassable());
            if (gate149.accept()) return false;
        }
        return BloodRules.cyclone_overlap(contact[1], contact[2], target.getWidth());
    }

    private int planContact(Entity entity, Vector center, Location mouth, boolean projectile, double[] plan) {
        Location position = entity.getLocation();
        if (closing || player.getWorld() != channelWorld || position.getWorld() != channelWorld
                || mouth.getWorld() != channelWorld) return CYCLONE_OP_REJECT;
        return BloodRules.cyclone_contact(entity instanceof org.bukkit.entity.LivingEntity,
                entity instanceof org.bukkit.entity.Item || entity instanceof org.bukkit.entity.FallingBlock,
                projectile, position.distanceSquared(mouth), range, knockBackFallOffRangeFactor, knockback,
                mouth.getX(), mouth.getY(), mouth.getZ(), center.getX(), center.getY(), center.getZ(), plan);
    }

    private Vector redirectedVelocity(Entity entity, Vector aim, double power, double factor) {
        Vector velocity = entity.getVelocity();
        double[] xyz = {velocity.getX(), velocity.getY(), velocity.getZ()};
        BloodRules.squall_redirect(aim.getX(), aim.getY(), aim.getZ(), power, factor, xyz);
        return velocity.setX(xyz[0]).setY(xyz[1]).setZ(xyz[2]);
    }

    private boolean accelerate(Entity body, Vector aim, boolean recoil, double strength, double distance) {
        Vector velocity = body.getVelocity();
        double[] xyz = {velocity.getX(), velocity.getY(), velocity.getZ()};
        double vertical = BloodRules.vortex_accelerate(recoil, strength, knockBackVerticalLift, range, distance,
                aim.getX(), aim.getY(), aim.getZ(), knockback, selfPushFactor, xyz);
        velocity.setX(xyz[0]).setY(vertical).setZ(xyz[2]);
        return push(body, velocity);
    }

    private boolean push(Entity body, Vector impulse) {
        var gate150 = BloodGate.AirBreath_push_gate1.observe(closing);
        if (gate150.probe == 2) gate150 = gate150.observe(body.isValid());
        if (gate150.probe == 3) gate150 = gate150.observe(body.getWorld() != channelWorld);
        if (gate150.probe == 4) gate150 = gate150.observe(Double.isFinite(impulse.lengthSquared()));
        if (gate150.accept()) return false;
        return GeneralMethods.tryDirectMotion(this, body, impulse, (affected, actual) ->
                affected == body && !closing && player.isOnline() && player.getWorld() == channelWorld
                        && body.isValid() && !body.isDead() && body.getWorld() == channelWorld
                        && (body == player || !body.hasMetadata("BendingImmunity"))
                        && (!(body instanceof Projectile projectile) || AirWallImpact.opposingProjectile(this, projectile))
                        && (body instanceof org.bukkit.entity.LivingEntity || body instanceof Projectile || AirMovementRoute.loose(this, body, actual))
                        && (!(body instanceof org.bukkit.entity.LivingEntity living) || AirWallImpact.allowed(this, living))
                        && AirMovementRoute.permitsImpulse(this, body, actual)
                        && (body != player || AirMovementRoute.clear(this, player.getEyeLocation(), actual, BOUNDS[3])));
    }

    private RayTraceResult recoilContact(BreathContext breathContext) {
        RayTraceResult blockResult = player.getWorld().rayTraceBlocks(
                breathContext.mouthLocation(),
                breathContext.lookDirection(),
                breathContext.reach(),
                FluidCollisionMode.NEVER,
                true);

        var effectGate18 = BloodGate.AirBreath_recoilContact_effect1.observe(blockResult != null);
        if (effectGate18.probe == 2) effectGate18 = effectGate18.observe(blockResult.getHitBlock() == null);
        if (effectGate18.probe == 3) effectGate18 = effectGate18.observe(isSolidRecoilSurface(blockResult.getHitBlock()));
        if (effectGate18.accept())
            blockResult = null;
        if (bPlayer.isAvatarState()) return blockResult;

        RayTraceResult entityResult = player.getWorld().rayTraceEntities(
                breathContext.mouthLocation(),
                breathContext.lookDirection(),
                breathContext.reach(),
                BOUNDS[2],
                entity -> !entity.equals(player) && GeneralMethods.isHeavyEntity(entity));

        var gate151 = BloodGate.AirBreath_recoilContact_gate1.observe(entityResult == null);
        if (gate151.probe == 2) gate151 = gate151.observe(entityResult.getHitEntity() == null);
        if (gate151.accept()) return blockResult;
        Vector mouth = breathContext.mouthLocation().toVector();
        return BloodRules.cyclone_surface(blockResult != null,
                blockResult == null ? 0 : blockResult.getHitPosition().distanceSquared(mouth),
                blockResult == null ? 0 : entityResult.getHitPosition().distanceSquared(mouth)) ? blockResult : entityResult;
    }

    private boolean isSolidRecoilSurface(Block block) {
        Material type = block.getType();

        if (type.isAir()) {
            return false;
        }

        if (isFireBlock(block)) {
            return false;
        }

        var gate152 = BloodGate.AirBreath_isSolidRecoilSurface_gate1.observe(isLitCandle(block));
        if (gate152.probe == 2) gate152 = gate152.observe(block.getBlockData() instanceof Candle);
        if (gate152.accept()) {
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
        double[] plan = new double[8];
        for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, breathContext.mouthLocation(), breathContext.reach() + BOUNDS[0])) {
            if (!(entity instanceof Projectile projectile)) continue;
            if (!AirWallImpact.opposingProjectile(this, projectile)) continue;
            if (RegionProtection.isRegionProtected(this, entity.getLocation())) continue;
            Vector center = entity.getBoundingBox().getCenter();
            if (!insideBeam(breathContext, center, entity, false)) continue;

            Location mouth = breathContext.mouthLocation();
            if (planContact(entity, center, mouth, true, plan) != CYCLONE_OP_REDIRECT) continue;
            Vector newVelocity = redirectedVelocity(entity, breathContext.lookDirection(), plan[5], 1);
            var gate153 = BloodGate.AirBreath_handleProjectileRedirect_gate1.observe(AirShield.blocksAttack(this, mouth, entity.getLocation()));
            if (gate153.probe == 2) gate153 = gate153.observe(AirMovementRoute.clear(this, mouth, new Vector(plan[0], plan[1], plan[2]), BOUNDS[1]));
            if (gate153.probe == 3) gate153 = gate153.observe(push(entity, newVelocity));
            if (gate153.accept()) continue;
            newVelocity = entity.getVelocity();
            double[] applied = {newVelocity.getX(), newVelocity.getY(), newVelocity.getZ()};
            int transfer = BloodRules.squall_transfer(projectile instanceof Fireball, applied);
            if (transfer == 0) continue;
            if (transfer == 2) {
                ((Fireball) projectile).setDirection(new Vector(applied[0], applied[1], applied[2]));
            }

            // Transfer ownership to the player so kill credit and advancements are correctly attributed
            projectile.setShooter(player);
        }
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.AirBreath.isSneakAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.AirBreath.isHarmlessAbility;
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
        return Math.toRadians(BloodRules.cyclone_angle(BASE_CONE_ANGLE_DEGREES, CONE_ANGLE_GROWTH_PER_BLOCK, distance));
    }

    private double getConeRadius(double distance) {
        return BloodRules.squall_radius(distance, radius, range, false);
    }

    private double getDistanceScaledKnockback(double distance) {
        return BloodRules.gust_breath_force(distance, range, knockBackFallOffRangeFactor, knockback);
    }

    private boolean isInvalidEffectLocation(Location location) {
        var policy = BloodGate.AirBreath_isInvalidEffectLocation;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> AirMovementRoute.loaded(location);
                case 2 -> RegionProtection.isRegionProtected(this, location);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean isOutsideBreathCone(Location origin, Vector direction, Location target) {
        Vector toTarget = target.toVector().subtract(origin.toVector());
        double distance = toTarget.length();

        if (distance < BOUNDS[4]) {
            return true;
        }

        return toTarget.normalize().angle(direction) > getConeHalfAngle(distance);
    }

    private boolean isFireBlock(Block block) {
        Material type = block.getType();
        var decision95 = BloodGate.AirBreath_isFireBlock_decision1.observe(type == Material.FIRE);
        if (decision95.probe == 2) decision95 = decision95.observe(type == Material.SOUL_FIRE);
        return decision95.accept();
    }

    private boolean isSuspiciousBlock(Block block) {
        Material type = block.getType();
        var decision96 = BloodGate.AirBreath_isSuspiciousBlock_decision1.observe(type == Material.SUSPICIOUS_SAND);
        if (decision96.probe == 2) decision96 = decision96.observe(type == Material.SUSPICIOUS_GRAVEL);
        return decision96.accept();
    }

    private void forEachBlockInRadius(Location center, double radius, Consumer<Block> consumer) {
        forEachBlockInRadius(center, radius, block -> true, consumer);
    }

    private void forEachBlockInRadius(Location center, double radius, Predicate<Block> filter, Consumer<Block> consumer) {
        int r = BloodRules.cyclone_span(radius);

        int side = 2 * r + 1;
        int[] offsets = new int[side * side * side * 3];
        int size = BloodRules.vortex_terrain(center.getX(), center.getY(), center.getZ(), radius, r, offsets);
        for (int i = 0; i < size; i += 3) {
            var gate154 = BloodGate.AirBreath_forEachBlockInRadius_gate1.observe(closing);
            if (gate154.probe == 2) gate154 = gate154.observe(player.getWorld() != channelWorld);
            if (gate154.accept()) return;
            Location at = center.clone().add(offsets[i], offsets[i+1], offsets[i+2]);
            if (!AirMovementRoute.loaded(at)) continue;
            Block block = at.getBlock();
            var gate155 = BloodGate.AirBreath_forEachBlockInRadius_gate2.observe(filter.test(block));
            if (gate155.probe == 2) gate155 = gate155.observe(!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4));
            if (gate155.probe == 3) gate155 = gate155.observe(RegionProtection.isRegionProtected(this, block.getLocation()));
            if (gate155.accept()) continue;
            consumer.accept(block);
        }
    }

    private void removeWithCooldown() {
        finish(true);
    }

    private boolean hasExpired() {
        return BloodRules.squall_expired(getRunningTicks(), duration, true);
    }

    // How far the breath currently reaches, grows linearly from 0 to range over given growtime
    private double currentReach() {
        return BloodRules.squall_reach(getRunningTicks(), growTime, range);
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
