package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Fish;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A wake stays fixed to one natural still-water block. A live catch is never converted to loot. */
public final class Fishing extends WaterAbility {
    private static final Material[] CATCH = {Material.COD, Material.PUFFERFISH, Material.TROPICAL_FISH, Material.SALMON};
    private static final Pattern WILD = Pattern.compile("\\bFromBucket[\"']?\\s*:\\s*(?:0[bB]?|false)\\b");
    private final Map<Fish, Boolean> wildSpawn = new WeakHashMap<>();
    private final double[] pullMotion = new double[3];
    private Block source;
    private Location center;
    private double range, rangeSquared, impulseTolerance, positionTolerance, pathMargin, liftMargin, lootMargin;
    private int duration, interval, catches;
    private boolean paid, resolving, lifted;
    private long lastReward = Long.MIN_VALUE;

    public Fishing(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            double[] options = new double[9];
            BloodRules.finalnetting_fish(Wilds.number(this, "range", BloodTuning.Wilds_Fishing_Range), Wilds.ticks(this, "duration", BloodTuning.Wilds_Fishing_Duration),
                    Wilds.ticks(this, "chance-interval", BloodTuning.Wilds_Fishing_ChanceInterval), options);
            range = options[0];
            duration = (int) options[1];
            interval = (int) options[2];
            rangeSquared = options[3];
            impulseTolerance = options[4];
            positionTolerance = options[5];
            pathMargin = options[6];
            liftMargin = options[7];
            lootMargin = options[8];
            source = BlockSource.aimed(player, range);
            var gate2404 = BloodGate.Fishing_Fishing_gate1.observe(source == null);
            if (gate2404.probe == 2) gate2404 = gate2404.observe(player.hasMetadata("NPC"));
            if (gate2404.accept()) return;
            center = source.getLocation().add(.5, .5, .5);
            if (!focused()) return;
            start(false);
            var effectGate463 = BloodGate.Fishing_Fishing_effect1.observe(CastChecks.active(this));
            if (effectGate463.probe == 2) effectGate463 = effectGate463.observe(focused());
            if (effectGate463.accept()) remove();
        });
    }

    private boolean focused() {
        Location eye = GeneralMethods.getBendingEye(player);
        return center.getWorld() == eye.getWorld() && center.distanceSquared(eye) <= rangeSquared
                && CastChecks.permitted(this, center) && source.getType() == Material.WATER
                && source.getBlockData() instanceof Levelled level && level.getLevel() == 0
                && !TempBlock.owns(source) && !TempBlock.hasRecoveryRecord(source)
                && source.equals(BlockSource.aimed(player, range));
    }

    @Override public void progress() {
        int action = BloodRules.tidepool_fishing(false, resolving, lifted, paid, getCurrentTick(), lastReward,
                !lifted && player.isSneaking(), getRunningTicks(), duration);
        var gate2405 = BloodGate.Fishing_progress_gate1.observe(action < 0);
        if (gate2405.probe == 2) gate2405 = gate2405.observe(CastChecks.maintain(this, true));
        if (gate2405.probe == 3) gate2405 = gate2405.observe(focused());
        if (gate2405.accept()) {
            remove();
            return;
        }
        // The sneak event precedes the real posture. A refused hold never rolls or spends.
        var liveBranch710 = BloodGate.Fishing_progress_branch1.observe(action == 1);
        if (liveBranch710.probe == 2) liveBranch710 = liveBranch710.observe(paid);
        if (liveBranch710.accept()) {
            if (!CastChecks.pay(this)) { remove(); return; }
            paid = true;
        }
        long tick = getRunningTicks();
        wake(tick);
        int choices = BloodRules.finalnetting_school(tick, range, catches, interval);
        int bound = choices >>> 8;
        var decision1155 = BloodGate.Fishing_progress_decision1.observe(bound != 0);
        if (decision1155.probe == 2) decision1155 = decision1155.observe(ThreadLocalRandom.current().nextInt(bound) == 0);
        boolean won = decision1155.accept();
        int decision = (choices >>> (won ? 4 : 0)) & 15;
        if (decision == 0) return;
        int limit = decision & 3;
        List<Fish> school = nearby(limit);
        if (school.isEmpty()) {
            if ((decision & 4) != 0) reward();
        } else if ((decision & 8) != 0) {
            for (Fish fish : school) draw(fish, false);
        }
    }

    private void wake(long tick) {
        double[] points = new double[5];
        if (!BloodRules.tide_pool(tick, range, Math.toRadians(11), Math.PI, points)) return;
        for (int i = 1; i < points.length; i++) {
            Location rim = center.clone().add(Math.cos(points[i]) * points[0], .5, Math.sin(points[i]) * points[0]);
            var gate2406 = BloodGate.Fishing_wake_gate1.observe(CastChecks.permitted(this, rim));
            if (gate2406.probe == 2) gate2406 = gate2406.observe(rim.getBlock().isPassable());
            if (gate2406.accept()) continue;
            rim.getWorld().spawnParticle(Particle.SPLASH, rim, 3, 0, 0, 0, .05);
            rim.getWorld().spawnParticle(Particle.FISHING, rim.subtract(0, .6, 0), 1, 0, 0, 0, .02);
        }
        center.getWorld().spawnParticle(Particle.SMOKE, center, 2, 0, 0, 0, .001);
    }

    private boolean wild(Fish fish) {
        var gate2407 = BloodGate.Fishing_wild_gate1.observe(fish.getWorld() != center.getWorld());
        if (gate2407.probe == 2) gate2407 = gate2407.observe(PhysicalObjects.free(fish));
        if (gate2407.probe == 3) gate2407 = gate2407.observe(fish.isInWater());
        if (gate2407.probe == 4) gate2407 = gate2407.observe(fish.hasAI());
        if (gate2407.probe == 5) gate2407 = gate2407.observe(fish.isAware());
        if (gate2407.probe == 6) gate2407 = gate2407.observe(fish.isLeashed());
        if (gate2407.probe == 7) gate2407 = gate2407.observe(fish.getRemoveWhenFarAway());
        if (gate2407.probe == 8) gate2407 = gate2407.observe(fish.getCustomName() != null);
        if (gate2407.probe == 9) gate2407 = gate2407.observe(fish.getScoreboardTags().isEmpty());
        if (gate2407.probe == 10) gate2407 = gate2407.observe(fish.getPersistentDataContainer().isEmpty());
        if (gate2407.probe == 11) gate2407 = gate2407.observe(fish.hasMetadata("NPC"));
        if (gate2407.probe == 12) gate2407 = gate2407.observe(fish.hasMetadata("pet"));
        if (gate2407.probe == 13) gate2407 = gate2407.observe(player.canSee(fish));
        if (gate2407.probe == 14) gate2407 = gate2407.observe(Wilds.hostile(this, fish));
        if (gate2407.accept()) return false;
        return switch (fish.getType()) {
            // In Spigot 26.3 the despawn preference and the native FromBucket flag are independent.
            // Bucket release creates a new entity. Read the latter once per fish in this wake.
            case COD, SALMON, PUFFERFISH, TROPICAL_FISH -> wildSpawn.computeIfAbsent(fish, candidate -> {
                String state = candidate.getAsString();
                return state != null && WILD.matcher(state).find();
            });
            default -> false;
        };
    }

    /** The attraction cannot cross a bank, dry gap, protected cell or an unloaded chunk. */
    private boolean connected(Fish fish) {
        if (!wild(fish)) return false;
        Vector delta = fish.getBoundingBox().getCenter().subtract(center.toVector());
        // Eight blocks at five samples per block, plus one for boundary rounding.
        double[] path = new double[41 * 3];
        int end = BloodRules.tide_channel(getRunningTicks(), range, delta.getX(), delta.getY(), delta.getZ(), path);
        if (end == 0) return false;
        for (int i = 0; i < end; i += 3) {
            Location at = center.clone().add(path[i], path[i + 1], path[i + 2]);
            var gate2408 = BloodGate.Fishing_connected_gate1.observe(CastChecks.permitted(this, at));
            if (gate2408.probe == 2) gate2408 = gate2408.observe(isWater(at.getBlock()));
            if (gate2408.probe == 3) gate2408 = gate2408.observe(at.getBlock().isPassable());
            if (gate2408.accept()) return false;
        }
        return AirMovementRoute.clear(this, center, delta, pathMargin);
    }

    private List<Fish> nearby(int limit) {
        return center.getWorld().getNearbyEntities(center, range, range, range, e -> e instanceof Fish)
                .stream().map(Fish.class::cast)
                .sorted(Comparator.comparingDouble(fish -> fish.getLocation().distanceSquared(center)))
                .filter(this::connected).limit(limit).toList();
    }

    void punch(Fish contact) {
        var decision1156 = BloodGate.Fishing_punch_decision1.observe(BloodRules.tidepool_fishing(true, resolving, lifted, paid, getCurrentTick(), lastReward, !resolving && !lifted && paid && player.isSneaking(), getRunningTicks(), duration) != 2);
        if (decision1156.probe == 2) decision1156 = decision1156.observe(CastChecks.maintain(this, true));
        if (decision1156.probe == 3) decision1156 = decision1156.observe(focused());
        if (decision1156.accept()) return;
        Fish chosen = contact == null ? nearby(1).stream().findFirst().orElse(null) : contact;
        var liveBranch711 = BloodGate.Fishing_punch_branch1.observe(chosen != null);
        if (liveBranch711.probe == 2) liveBranch711 = liveBranch711.observe(connected(chosen));
        if (liveBranch711.accept()) draw(chosen, true);
    }

    private void draw(Fish fish, boolean lift) {
        var gate2409 = BloodGate.Fishing_draw_gate1.observe(resolving);
        if (gate2409.probe == 2) gate2409 = gate2409.observe(isRemoved());
        if (gate2409.accept()) return;
        Location before = fish.getLocation();
        Vector delta = (lift ? player.getEyeLocation() : center).toVector().subtract(fish.getBoundingBox().getCenter());
        var gate2410 = BloodGate.Fishing_draw_gate2.observe(lift);
        if (gate2410.probe == 2) gate2410 = gate2410.observe(AirMovementRoute.clear(this, before.clone().add(0, fish.getHeight() / 2, 0), delta, liftMargin));
        if (gate2410.accept()) return;
        if (!BloodRules.wave_fish(lift, delta.getX(), delta.getY(), delta.getZ(), pullMotion)) return;
        Vector impulse = new Vector(pullMotion[0], pullMotion[1], pullMotion[2]);
        resolving = true;
        try {
            if (CastChecks.canMove(this, fish, impulse)
                    && GeneralMethods.trySetVelocity(this, fish, impulse.clone(), (entity, actual) ->
                        entity == fish && actual.distanceSquared(impulse) < impulseTolerance && CastChecks.active(this)
                        && before.getWorld() == fish.getWorld() && before.distanceSquared(fish.getLocation()) < positionTolerance
                        && player.isSneaking() && CastChecks.maintain(this, true) && focused()
                        && connected(fish) && CastChecks.canMove(this, fish, actual))
                    && lift) {
                lifted = true;
                before.getWorld().spawnParticle(Particle.SPLASH, before, 8, .15, .12, .15, .05);
                // Remain registered through the melee event so it cannot harm this catch.
            }
        } finally {
            resolving = false;
        }
    }

    private void reward() {
        Location origin = center.clone().add(0, 1, 0);
        var gate2411 = BloodGate.Fishing_reward_gate1.observe(resolving);
        if (gate2411.probe == 2) gate2411 = gate2411.observe(lifted);
        if (gate2411.probe == 3) gate2411 = gate2411.observe(CastChecks.permitted(this, origin));
        if (gate2411.probe == 4) gate2411 = gate2411.observe(origin.getBlock().isPassable());
        if (gate2411.probe == 5) gate2411 = gate2411.observe(focused());
        if (gate2411.accept()) return;
        Vector toward = player.getEyeLocation().toVector().subtract(origin.toVector());
        if (!AirMovementRoute.clear(this, origin, toward, lootMargin)) return;
        Material kind = CATCH[ThreadLocalRandom.current().nextInt(CATCH.length)];
        resolving = true;
        try {
            var item = origin.getWorld().dropItem(origin, new ItemStack(kind), drop -> {
                double[] velocity = new double[3];
                int delay = BloodRules.tidepool_reward(toward.getX(), toward.getY(), toward.getZ(), velocity);
                drop.setVelocity(new Vector(velocity[0], velocity[1], velocity[2]));
                drop.setPickupDelay(delay);
            });
            var gate2412 = BloodGate.Fishing_reward_gate2.observe(item != null);
            if (gate2412.probe == 2) gate2412 = gate2412.observe(item.isValid());
            if (gate2412.probe == 3) gate2412 = gate2412.observe(item.isDead());
            if (gate2412.accept()) {
                lastReward = getCurrentTick();
                catches++;
            }
        } finally {
            resolving = false;
        }
    }

    @Override public void remove() {
        var gate2413 = BloodGate.Fishing_remove_gate1.observe(paid);
        if (gate2413.probe == 2) gate2413 = gate2413.observe(isRemoved());
        if (gate2413.accept()) {
            paid = false;
            if (getCooldown() > 0) bPlayer.addCooldown(this);
        }
        super.remove();
    }

    @Override public String getName() { return "Fishing"; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Fishing.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Fishing.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Fishing.isSneakAbility; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.Fishing.getCooldown); }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public Block getSourceBlock() { return source; }
}
