package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Common cast, exposed heat and dry-ground checks for the returning fire attacks. */
abstract class FlameCast extends FireAbility {
    private record Opening(UUID player, Class<?> type) {}
    private static final Set<Opening> OPENING = new HashSet<>();
    private static final double STEP_EPSILON = 1e-6;
    enum Step { OPEN, SOLID, WET, DENIED }

    Location at;
    boolean paid;
    private boolean paying;
    private final double[] obstacle = new double[4];

    FlameCast(Player player) {
        super(player);
        if (this.player != null) at = player.getLocation();
    }

    private boolean eligible() {
        return bPlayer != null && bPlayer.canCurrentlyBendWithWeapons()
                && (this instanceof ComboAbility ? bPlayer.canBendIgnoreBinds(this) : bPlayer.canBend(this));
    }

    /** Recheck the real site after the start event. Preparations defer their debit until commitment. */
    final boolean begin(boolean deferred, BooleanSupplier valid) {
        var decision698 = BloodGate.FlameCast_begin_decision1.observe(bPlayer == null);
        if (decision698.probe == 2) decision698 = decision698.observe(hasAbility(player, getClass()));
        if (decision698.probe == 3) decision698 = decision698.observe(BloodRules.blazejet_begin(getAbilities(getClass()).size(), false, false, deferred) < 0);
        if (decision698.accept()) return false;
        Opening key = new Opening(player.getUniqueId(), getClass());
        if (!OPENING.add(key)) return false;
        try {
            var gate1277 = BloodGate.FlameCast_begin_gate1.observe(eligible());
            if (gate1277.probe == 2) gate1277 = gate1277.observe(valid.getAsBoolean());
            if (gate1277.probe == 3) gate1277 = gate1277.observe(isRemoved());
            if (gate1277.accept()) return false;
            start(false);
            var decision699 = BloodGate.FlameCast_begin_decision2.observe(CastChecks.active(this));
            if (decision699.probe == 2) decision699 = decision699.observe(eligible());
            if (decision699.probe == 3) decision699 = decision699.observe(valid.getAsBoolean());
            if (decision699.probe == 4) decision699 = decision699.observe(CastChecks.active(this));
            boolean confirmed = decision699.accept();
            int action = BloodRules.blazejet_begin(0, true, confirmed, deferred);
            var gate1278 = BloodGate.FlameCast_begin_gate2.observe(action < 0);
            if (gate1278.probe == 2) gate1278 = gate1278.observe(action == 2);
            if (gate1278.probe == 3) gate1278 = gate1278.observe(pay());
            if (gate1278.accept()) {
                remove();
                return false;
            }
            return true;
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally {
            OPENING.remove(key);
        }
    }

    final boolean pay() {
        int payment = BloodRules.blazejet_pay(paid, paying, (paid || !paying) && CastChecks.active(this));
        if (payment <= 0) return payment == 0;
        paying = true;
        try {
            var gate1279 = BloodGate.FlameCast_pay_gate1.observe(eligible());
            if (gate1279.probe == 2) gate1279 = gate1279.observe(CastChecks.active(this));
            if (gate1279.probe == 3) gate1279 = gate1279.observe(Stamina.spend(this, false));
            if (gate1279.probe == 4) gate1279 = gate1279.observe(CastChecks.active(this));
            if (gate1279.accept()) return false;
            paid = true;
            ChatUtil.castStarted(this);
            return !isRemoved();
        } finally {
            paying = false;
        }
    }

    final double number(String key, double fallback, double min, double max) {
        return Math.clamp(Wilds.number(this, key, fallback), min, max);
    }

    final boolean permitted(Location point) {
        var policy = BloodGate.FlameCast_permitted;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.permitted(this, point);
                case 2 -> AirShield.blocksAttack(this, point);
                case 3 -> FireShield.isWithinShield(point, player);
                case 4 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static boolean wet(Block cell) {
        return cell.isLiquid() ? BlockSource.liquidStopsFire(cell) : isWater(cell.getBlockData());
    }

    final boolean open(Location point) {
        return open(point, false);
    }

    private boolean open(Location point, boolean shot) {
        var policy = BloodGate.FlameCast_open;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> permitted(point);
                case 2 -> point.getBlock().isPassable() || shot && GeneralMethods.projectileClear(point, STEP_EPSILON);
                case 3 -> wet(point.getBlock());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean loadedBetween(Location from, Location to) {
        if (from.getWorld() != to.getWorld() || !BlockSource.loaded(from) || !BlockSource.loaded(to)) return false;
        int x0 = from.getBlockX(), z0 = from.getBlockZ();
        int x1 = to.getBlockX(), z1 = to.getBlockZ();
        // Keep the common same-chunk query local to the Bukkit adapter.
        var liveBranch454 = BloodGate.FlameCast_loadedBetween_branch1.observe((x0 >> 4) == (x1 >> 4));
        if (liveBranch454.probe == 2) liveBranch454 = liveBranch454.observe((z0 >> 4) == (z1 >> 4));
        if (liveBranch454.accept())
            return from.getWorld().isChunkLoaded(x0 >> 4, z0 >> 4);
        int[] bounds = new int[4];
        if (!BloodRules.combustionflight_chunks(x0, z0, x1, z1, bounds)) return false;
        for (int x = bounds[0]; x <= bounds[1]; x++)
            for (int z = bounds[2]; z <= bounds[3]; z++)
                if (!from.getWorld().isChunkLoaded(x, z)) return false;
        return true;
    }

    /** A sight line cannot skip thin obstacles, protected cells or the edge of a shield. */
    final boolean clear(Location from, Location to) {
        var gate1280 = BloodGate.FlameCast_clear_gate1.observe(permitted(to));
        if (gate1280.probe == 2) gate1280 = gate1280.observe(loadedBetween(from, to));
        if (gate1280.accept()) return false;
        double[] ray = obstacle;
        double length = BloodRules.blazejet_ray(to.getX()-from.getX(), to.getY()-from.getY(),
                to.getZ()-from.getZ(), true, ray);
        if (length == 0) return true;
        Vector direction = new Vector(ray[0], ray[1], ray[2]);
        double first = ray[3];
        if (BlockSource.fireObstacle(from, direction, length) != null) return false;
        double[] samples = new double[1 + 3 * 32];
        samples[0] = first;
        while (samples[0] < length) {
            int end = BloodRules.heat_ray(length, direction.getX(), direction.getY(), direction.getZ(), samples);
            for (int i = 1; i < end; i += 3)
                if (!permitted(from.clone().add(samples[i], samples[i+1], samples[i+2]))) return false;
        }
        return true;
    }

    final boolean reachable(Location from, LivingEntity target) {
        var policy = BloodGate.FlameCast_reachable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> target != player;
                case 2 -> target instanceof ArmorStand;
                case 3 -> isRemoved();
                case 4 -> Wilds.hostile(this, target);
                case 5 -> clear(from, target.getBoundingBox().getCenter().toLocation(target.getWorld()));
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Resolve each short, loaded step before applying damage. A guard spends only the intercepted part. */
    final Step step(Location from, Location to, ElementalPart part) {
        var gate1281 = BloodGate.FlameCast_step_gate1.observe(permitted(to));
        if (gate1281.probe == 2) gate1281 = gate1281.observe(loadedBetween(from, to));
        if (gate1281.accept()) return Step.DENIED;
        Vector delta = to.toVector().subtract(from.toVector());
        double length = BloodRules.blazejet_ray(delta.getX(), delta.getY(), delta.getZ(), false, obstacle);
        Block hit = length == 0 ? null : BlockSource.fireObstacle(from,
                new Vector(obstacle[0], obstacle[1], obstacle[2]), length);
        // A clear ray can end in the empty part of a stair. Keep checking that cell for water and reactions.
        Block cell = hit == null ? to.getBlock() : hit;
        var gate1282 = BloodGate.FlameCast_step_gate2.observe(cell.equals(to.getBlock()));
        if (gate1282.probe == 2) gate1282 = gate1282.observe(permitted(cell.getLocation().add(.5, .5, .5)));
        if (gate1282.accept()) return Step.DENIED;
        if (wet(cell)) {
            var effectGate224 = BloodGate.FlameCast_step_effect1.observe(isWater(cell.getBlockData()));
            if (effectGate224.probe == 2) effectGate224 = effectGate224.observe(Reaction.WATER_EXTINGUISHES_FIRE.enabled());
            if (effectGate224.accept())
                to.getWorld().spawnParticle(Particle.CLOUD, to, 5, .15, .16, .15, .02);
            return Step.WET;
        }
        if (TerrainReactions.snow(cell.getType())) TerrainReactions.thaw(this, cell);
        if (!cell.isPassable() && (hit != null || !GeneralMethods.projectileClear(to, STEP_EPSILON))) {
            var gate1283 = BloodGate.FlameCast_step_gate3.observe(isIce(cell));
            if (gate1283.probe == 2) gate1283 = gate1283.observe(TerrainReactions.thaw(this, cell));
            if (gate1283.accept()) return Step.WET;
            return Step.SOLID;
        }
        if (reactAt(to, part, delta)) return Step.DENIED;
        return open(to, true) ? Step.OPEN : Step.DENIED;
    }

    static boolean dryFloor(Block floor) {
        var policy = BloodGate.FlameCast_dryFloor;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> floor.getType().isSolid();
                case 2 -> floor.isPassable();
                case 3 -> wet(floor);
                case 4 -> isIce(floor);
                case 5 -> isPlant(floor);
                case 6 -> floor.getState() instanceof TileState;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean canLight(Block cell) {
        var gate1284 = BloodGate.FlameCast_canLight_gate1.observe(CastChecks.active(this));
        if (gate1284.probe == 2) gate1284 = gate1284.observe(permitted(cell.getLocation().add(.5, .5, .5)));
        if (gate1284.probe == 3) gate1284 = gate1284.observe(cell.getY() <= cell.getWorld().getMinHeight());
        if (gate1284.probe == 4) gate1284 = gate1284.observe(cell.getType().isAir());
        if (gate1284.probe == 5) gate1284 = gate1284.observe(TempBlock.isTempBlock(cell));
        if (gate1284.probe == 6) gate1284 = gate1284.observe(TempBlock.hasRecoveryRecord(cell));
        if (gate1284.accept()) return false;
        Block floor = cell.getRelative(BlockFace.DOWN);
        var decision700 = BloodGate.FlameCast_canLight_decision1.observe(CastChecks.permitted(this, floor.getLocation()));
        if (decision700.probe == 2) decision700 = decision700.observe(dryFloor(floor));
        if (decision700.probe == 3) decision700 = decision700.observe(floor.getBoundingBox().getMaxY() > floor.getY() + .8);
        return decision700.accept();
    }

    /** Give protection hooks a veto, then ask the shared fire helper to own and attribute the exact lease. */
    final TempBlock light(Block cell, int ticks) {
        if (!canLight(cell)) return null;
        var before = cell.getBlockData();
        var support = cell.getRelative(BlockFace.DOWN).getBlockData();
        var event = new BlockIgniteEvent(cell, BlockIgniteEvent.IgniteCause.FIREBALL, player);
        Bukkit.getPluginManager().callEvent(event);
        var gate1285 = BloodGate.FlameCast_light_gate1.observe(event.isCancelled());
        if (gate1285.probe == 2) gate1285 = gate1285.observe(canLight(cell));
        if (gate1285.probe == 3) gate1285 = gate1285.observe(before.equals(cell.getBlockData()));
        if (gate1285.probe == 4) gate1285 = gate1285.observe(support.equals(cell.getRelative(BlockFace.DOWN).getBlockData()));
        if (gate1285.accept()) return null;
        createTempFire(cell.getLocation(), ticks * 50L);
        return getFlameSource(cell) == this ? TempBlock.get(cell) : null;
    }

    @Override public Location getLocation() { return at == null ? null : at.clone(); }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.FlameCast.isHarmlessAbility; }
    @Override public boolean consumesSustainedStamina() { return BloodGate.FlameCast_consumesSustainedStamina.observe(paid).accept(); }
}
