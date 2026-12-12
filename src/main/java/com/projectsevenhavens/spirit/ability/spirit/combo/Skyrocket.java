package com.projectsevenhavens.spirit.ability.spirit.combo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import java.util.ArrayDeque;
import java.util.Comparator;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

/** Ports the selected Wilds vertical launch/dive version, not its retired aim-launch variant. */
public final class Skyrocket extends SpiritAbility implements ComboAbility {
    private static final String PATH = "Abilities.Spirits.Neutral.Combo.Skyrocket.";
    public static final Set<Entity> fallingBlocks = new HashSet<>();

    private final long cooldown;
    private final long restoreTicks;
    private final double speed;
    private final double damage;
    private final double radius;
    private final World origin;
    private boolean airborne, diving, landed, closing;
    private long landedAt;
    private final ArrayDeque<TempBlock> cells = new ArrayDeque<>();
    private final Set<FallingBlock> pieces = new HashSet<>();

    public Skyrocket(Player player) {
        super(player);
        var config = SpiritModule.getConfig();
        cooldown = Math.clamp(config.getLong(PATH + "Cooldown", 3000), 0, 60_000);
        restoreTicks = com.projectsevenhavens.ability.util.CastTiming.ticksFromMillis(
                Math.clamp(config.getLong(PATH + "RegenTime", 5000), 50, 30_000));
        speed = sane(config.getDouble(PATH + "Speed", 1.5), 2, 1.5);
        damage = sane(config.getDouble(PATH + "Damage", 5), 200, 5);
        radius = sane(config.getDouble(PATH + "Radius", 3), 8, 3);
        origin = player == null ? null : player.getWorld();
        if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this) || flying(player)
                || getAbilities(Skyrocket.class).size() >= 128 || speed <= 0 || !mayMove(player, new Vector(0, speed, 0))) return;
        start();
        if (!isStarted() || isRemoved()) return;
        if (!push(player, new Vector(0, speed, 0))) { remove(); return; }
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, .2f, 2f);
    }

    private static double sane(double n, double max, double fallback) {
        return Double.isFinite(n) ? Math.clamp(n, 0, max) : fallback;
    }

    private static Skyrocket launch(Player player) {
        for (Skyrocket sky : getAbilities(player, Skyrocket.class)) {
            if (!sky.landed && !sky.closing && sky.origin == player.getWorld()) return sky;
        }
        return null;
    }

    public static boolean flying(Player player) { return launch(player) != null; }

    public static boolean dive(Player player) {
        Skyrocket sky = launch(player);
        if (sky == null) return false;
        if (sky.getRunningTicks() > 0) sky.diving = true;
        return true;
    }

    public static boolean protectsFromFall(Player player) { return flying(player); }

    private boolean mayMove(LivingEntity target, Vector velocity) {
        if (closing || isRemoved() || target.isDead() || target.getWorld() != origin || player.getWorld() != origin
                || !Double.isFinite(velocity.lengthSquared()) || velocity.lengthSquared() > 49) return false;
        int steps = Math.max(1, (int)Math.ceil(velocity.length() / .2));
        Location at = target.getLocation();
        for (int i = 0; i <= steps; i++) {
            Location point = at.clone().add(velocity.clone().multiply(i / (double)steps));
            if (point.getY() < origin.getMinHeight() || point.getY() >= origin.getMaxHeight()
                    || !origin.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                    || !origin.getWorldBorder().isInside(point) || GeneralMethods.isRegionProtectedFromBuild(this, point)) return false;
        }
        return !isRemoved() && player.getWorld() == origin && target.getWorld() == origin
                && at.distanceSquared(target.getLocation()) < .000001;
    }

    private boolean push(LivingEntity target, Vector motion) {
        return mayMove(target, motion) && GeneralMethods.trySetVelocity(this, target, motion,
                (affected, actual) -> affected == target && (target == player || canHit(target)) && mayMove(target, actual));
    }

    private boolean canHit(LivingEntity target) {
        return !closing && !isRemoved() && player.getWorld() == origin && target.getWorld() == origin
                && !(target instanceof ArmorStand) && !target.isInvulnerable() && !target.hasMetadata("BendingImmunity")
                && !(target instanceof Player other && (other.getGameMode() == org.bukkit.GameMode.SPECTATOR
                        || other.getGameMode() == org.bukkit.GameMode.CREATIVE))
                && Methods.canTargetOpponent(player, target, this);
    }

    @Override public void progress() {
        long age = getRunningTicks();
        if (closing || isRemoved()) return;
        if (!player.isOnline() || player.isDead() || origin != player.getWorld() || (!landed && age > 100)
                || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
            remove();
            return;
        }
        if (landed) {
            if (age - landedAt >= restoreTicks) { remove(); return; }
            pieces.removeIf(piece -> {
                if (piece.isValid() && piece.getWorld() == origin && !GeneralMethods.isRegionProtectedFromBuild(this, piece.getLocation())) return false;
                fallingBlocks.remove(piece);
                if (piece.isValid()) piece.remove();
                return true;
            });
            return;
        }
        airborne |= !player.isOnGround();
        if (airborne && player.isOnGround()) {
            landed = true;
            landedAt = age;
            player.setFallDistance(0);
            bPlayer.addCooldown(this);
            if (!isRemoved() && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) slam();
            if (cells.isEmpty() && !isRemoved()) remove();
            return;
        }
        if (airborne && (diving || age > 12)) {
            Vector dive = flatUnit(player.getEyeLocation().getDirection()).multiply(.3).setY(-speed);
            push(player, dive);
        }
        if (age % 2 == 0) Methods.spawnParticle(Particle.ENCHANTED_HIT, player.getLocation(), 3, .2, .2, .2, 0);
    }

    static Vector flatUnit(Vector direction) {
        Vector flat = direction.clone().setY(0);
        return flat.lengthSquared() > 1e-10 ? flat.normalize() : new Vector();
    }

    private void slam() {
        Location center = player.getLocation();
        Location impact = center.clone().add(0, 1, 0);
        if (radius > 0) {
            var targets = origin.getNearbyEntities(impact, radius, radius, radius).stream()
                    .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                    .filter(this::canHit)
                    .sorted(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(impact))).toList();
            int checked = 0;
            Location ray = impact.clone().add(0, .2, 0);
            for (LivingEntity target : targets) {
                if (isRemoved() || player.getWorld() != origin) return;
                Vector boxCenter = target.getBoundingBox().getCenter();
                Vector relative = boxCenter.clone().subtract(impact.toVector());
                if (relative.lengthSquared() > radius * radius || !canHit(target)
                        || !com.projectsevenhavens.airbending.AirMovementRoute.clear(this, ray, boxCenter.subtract(ray.toVector()), .05)) continue;
                if (++checked > 64) break;
                if (!DamageHandler.isReceivingDamage(target) && (damage <= 0 || DamageHandler.damageEntityConfirmed(target, damage, this))
                        && canHit(target)) push(target, flatUnit(relative).multiply(.6).setY(.6));
            }
        }
        int changed = 0;
        int bound = (int) Math.ceil(radius);
        for (int x = -bound; x <= bound && changed < 64; x++) {
            for (int z = -bound; z <= bound && changed < 64; z++) {
                if (closing || isRemoved() || player.getWorld() != origin) return;
                int dist2 = x * x + z * z;
                if (dist2 < 1 || dist2 > radius * radius) continue;
                Block ground = supportAt(center.getBlockX() + x, center.getBlockY(), center.getBlockZ() + z);
                if (ground == null || !EarthAbility.isEarthbendable(ground.getType(), false, true, false, false)
                        || ground.getState() instanceof TileState || TempBlock.isTempBlock(ground)
                        || !origin.getWorldBorder().isInside(ground.getLocation())
                        || GeneralMethods.isRegionProtectedFromBuild(this, ground.getLocation())) continue;
                if (isRemoved() || player.getWorld() != origin) return;
                var data = ground.getBlockData();
                Location debrisAt = ground.getLocation().add(.5, 0, .5);
                var lease = new TempBlock(ground, Material.AIR);
                if (isRemoved()) { lease.revertBlock(); return; }
                cells.add(lease);
                if (!lease.isExposed()) continue;
                FallingBlock piece = origin.spawnFallingBlock(debrisAt, data);
                if (isRemoved()) { piece.remove(); return; }
                pieces.add(piece);
                piece.setHurtEntities(false);
                piece.setCancelDrop(true);
                piece.setDropItem(false);
                piece.setPersistent(false);
                piece.setVelocity(flatUnit(debrisAt.toVector().subtract(center.toVector())).multiply(.55).setY(.55));
                fallingBlocks.add(piece);
                Methods.spawnParticle(Particle.BLOCK, debrisAt.add(0, 1, 0), 4, .2, .2, .2, 0, data);
                changed++;
            }
        }
        for (int i = 0; i < 32; i++) {
            double y = 1 - 2 * (i + .5) / 32, ring = Math.sqrt(1 - y * y), angle = i * 2.399963229728653;
            Location puff = center.clone().add(radius * ring * Math.cos(angle), .5 + radius * y, radius * ring * Math.sin(angle));
            origin.spawnParticle(Particle.CLOUD, puff, 1, 0, 0, 0, 0);
        }
        Methods.spawnParticle(Particle.EXPLOSION, center.add(0, .3, 0), 1, 0, 0, 0, 0);
    }

    @Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        try {
            for (FallingBlock piece : pieces) {
                fallingBlocks.remove(piece);
                if (piece.isValid()) piece.remove();
            }
            pieces.clear();
            while (!cells.isEmpty()) {
                TempBlock lease = cells.removeFirst();
                if (!lease.isReverted() && !lease.forgetIfExternallyChanged()) lease.revertBlock();
            }
        } finally {
            try {
                if (!landed && isStarted()) bPlayer.addCooldown(this);
            } finally {
                super.remove();
            }
        }
    }

    public static void clearDebris() {
        for (Skyrocket sky : List.copyOf(getAbilities(Skyrocket.class))) sky.remove();
        for (Entity piece : List.copyOf(fallingBlocks)) piece.remove();
        fallingBlocks.clear();
    }

    private Block supportAt(int x, int y, int z) {
        if (!origin.isChunkLoaded(x >> 4, z >> 4)) return null;
        for (int by = Math.min(y, origin.getMaxHeight() - 1); by >= Math.max(y - 2, origin.getMinHeight()); by--) {
            Block block = origin.getBlockAt(x, by, z);
            if (by + 1 >= origin.getMaxHeight() || block.getState() instanceof TileState || block.isPassable()) continue;
            Block above = origin.getBlockAt(x, by + 1, z);
            if (above.isPassable() && !above.isLiquid() && !(above.getBlockData() instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged()))
                return block;
        }
        return null;
    }

    @Override public Object createNewComboInstance(Player player) { return new Skyrocket(player); }

    @Override public ArrayList<AbilityInformation> getCombination() {
        var combo = new ArrayList<AbilityInformation>();
        combo.add(new AbilityInformation("Agility2", ClickType.SHIFT_DOWN));
        combo.add(new AbilityInformation("Agility2", ClickType.SHIFT_UP));
        combo.add(new AbilityInformation("Agility2", ClickType.SHIFT_DOWN));
        combo.add(new AbilityInformation("Agility2", ClickType.SHIFT_UP));
        combo.add(new AbilityInformation("Agility2", ClickType.LEFT_CLICK));
        return combo;
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Skyrocket"; }
    @Override public String getAbilityType() { return MOBILITY; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public boolean consumesSustainedStamina() { return !landed; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
}
