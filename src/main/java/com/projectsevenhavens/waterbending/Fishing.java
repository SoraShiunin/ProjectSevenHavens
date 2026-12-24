package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.interaction.EffectTravel;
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
    private Block source;
    private Location center;
    private double range;
    private int duration, interval, catches;
    private boolean paid, resolving, lifted;
    private long lastReward = Long.MIN_VALUE;

    public Fishing(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            range = Math.clamp(Wilds.number(this, "range", 5), 1, 8);
            duration = Math.clamp(Wilds.ticks(this, "duration", 400), 1, 2400);
            interval = Math.clamp(Wilds.ticks(this, "chance-interval", 50), 1, 10000);
            source = BlockSource.aimed(player, range);
            if (source == null || player.hasMetadata("NPC")) return;
            center = source.getLocation().add(.5, .5, .5);
            if (!focused()) return;
            start(false);
            if (CastChecks.active(this) && !focused()) remove();
        });
    }

    private boolean focused() {
        Location eye = GeneralMethods.getBendingEye(player);
        return center.getWorld() == eye.getWorld() && center.distanceSquared(eye) <= range * range
                && CastChecks.permitted(this, center) && source.getType() == Material.WATER
                && source.getBlockData() instanceof Levelled level && level.getLevel() == 0
                && !TempBlock.owns(source) && !TempBlock.hasRecoveryRecord(source)
                && source.equals(BlockSource.aimed(player, range));
    }

    @Override public void progress() {
        if (lifted || !player.isSneaking() || getRunningTicks() > duration
                || !CastChecks.maintain(this, true) || !focused()) {
            remove();
            return;
        }
        // The sneak event precedes the real posture. A refused hold never rolls or spends.
        if (!paid) {
            if (!CastChecks.pay(this)) { remove(); return; }
            paid = true;
        }
        long tick = getRunningTicks();
        wake(tick);
        boolean pull = tick % 4 == 0;
        boolean roll = tick * WaterPace.UTILITY.scale(.85) >= range && catches < 128 && ThreadLocalRandom.current().nextInt(interval) == 0;
        if (!pull && !roll) return;
        List<Fish> school = nearby(pull ? 3 : 1);
        if (!school.isEmpty()) {
            if (pull) for (Fish fish : school) draw(fish, false);
        } else if (roll) {
            reward();
        }
    }

    private void wake(long tick) {
        if (tick % 2 != 0) return;
        double reached = EffectTravel.reach(tick, WaterPace.UTILITY.scale(.85), range);
        for (int i = 0; i < 4; i++) {
            double phase = WaterPace.UTILITY.scale(tick * Math.toRadians(11)) + i * Math.PI / 2;
            double radius = reached < range ? reached : 1;
            Location rim = center.clone().add(Math.cos(phase) * radius, .5, Math.sin(phase) * radius);
            if (!CastChecks.permitted(this, rim) || !rim.getBlock().isPassable()) continue;
            rim.getWorld().spawnParticle(Particle.SPLASH, rim, 3, 0, 0, 0, .05);
            rim.getWorld().spawnParticle(Particle.FISHING, rim.subtract(0, .6, 0), 1, 0, 0, 0, .02);
        }
        center.getWorld().spawnParticle(Particle.SMOKE, center, 2, 0, 0, 0, .001);
    }

    private boolean wild(Fish fish) {
        if (fish.getWorld() != center.getWorld() || !PhysicalObjects.free(fish) || !fish.isInWater()
                || !fish.hasAI() || !fish.isAware() || fish.isLeashed() || !fish.getRemoveWhenFarAway()
                || fish.getCustomName() != null || !fish.getScoreboardTags().isEmpty()
                || !fish.getPersistentDataContainer().isEmpty() || fish.hasMetadata("NPC")
                || fish.hasMetadata("pet") || !player.canSee(fish) || !Wilds.hostile(this, fish)) return false;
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
        double reached = EffectTravel.reach(getRunningTicks(), WaterPace.UTILITY.scale(.85), range);
        if (delta.lengthSquared() > reached * reached) return false;
        int n = Math.max(1, (int) Math.ceil(delta.length() * 5));
        for (int i = 1; i <= n; i++) {
            Location at = center.clone().add(delta.clone().multiply(i / (double) n));
            if (!CastChecks.permitted(this, at) || !isWater(at.getBlock()) || !at.getBlock().isPassable()) return false;
        }
        return AirMovementRoute.clear(this, center, delta, .04);
    }

    private List<Fish> nearby(int limit) {
        return center.getWorld().getNearbyEntities(center, range, range, range, e -> e instanceof Fish)
                .stream().map(Fish.class::cast)
                .sorted(Comparator.comparingDouble(fish -> fish.getLocation().distanceSquared(center)))
                .filter(this::connected).limit(limit).toList();
    }

    void punch(Fish contact) {
        if (resolving || lifted || !paid || getCurrentTick() == lastReward || !player.isSneaking()
                || !CastChecks.maintain(this, true) || !focused()) return;
        Fish chosen = contact == null ? nearby(1).stream().findFirst().orElse(null) : contact;
        if (chosen != null && connected(chosen)) draw(chosen, true);
    }

    private void draw(Fish fish, boolean lift) {
        if (resolving || isRemoved()) return;
        Location before = fish.getLocation();
        Vector delta = (lift ? player.getEyeLocation() : center).toVector().subtract(fish.getBoundingBox().getCenter());
        if (lift) {
            if (!AirMovementRoute.clear(this, before.clone().add(0, fish.getHeight() / 2, 0), delta, .08)) return;
            double up = Math.clamp(.45 + delta.getY() * .07, .42, .72);
            delta.setY(0).multiply(.15);
            if (delta.lengthSquared() > .36) delta.normalize().multiply(.6);
            delta.setY(up);
        } else {
            if (delta.lengthSquared() < .16) return;
            delta.normalize().multiply(.16);
        }
        Vector impulse = delta.multiply(WaterPace.UTILITY.scale(1));
        resolving = true;
        try {
            if (CastChecks.canMove(this, fish, impulse)
                    && GeneralMethods.trySetVelocity(this, fish, impulse.clone(), (entity, actual) ->
                        entity == fish && actual.distanceSquared(impulse) < 1E-8 && CastChecks.active(this)
                        && before.getWorld() == fish.getWorld() && before.distanceSquared(fish.getLocation()) < 1E-6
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
        if (resolving || lifted || !CastChecks.permitted(this, origin)
                || !origin.getBlock().isPassable() || !focused()) return;
        Vector toward = player.getEyeLocation().toVector().subtract(origin.toVector());
        if (!AirMovementRoute.clear(this, origin, toward, .125)) return;
        Material kind = CATCH[ThreadLocalRandom.current().nextInt(CATCH.length)];
        resolving = true;
        try {
            var item = origin.getWorld().dropItem(origin, new ItemStack(kind), drop -> {
                drop.setVelocity(toward.multiply(WaterPace.UTILITY.scale(.15)));
                drop.setPickupDelay(10);
            });
            if (item != null && item.isValid() && !item.isDead()) {
                lastReward = getCurrentTick();
                catches++;
            }
        } finally {
            resolving = false;
        }
    }

    @Override public void remove() {
        if (paid && !isRemoved()) {
            paid = false;
            if (getCooldown() > 0) bPlayer.addCooldown(this);
        }
        super.remove();
    }

    @Override public String getName() { return "Fishing"; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 2000); }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public Block getSourceBlock() { return source; }
}
