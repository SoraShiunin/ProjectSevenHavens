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
import org.bukkit.block.Container;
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
    private boolean airborne, diving, landed;

    public Skyrocket(Player player) {
        super(player);
        var config = SpiritModule.getConfig();
        cooldown = Math.clamp(config.getLong(PATH + "Cooldown", 3000), 0, 60_000);
        restoreTicks = Math.max(1, Math.clamp(config.getLong(PATH + "RegenTime", 5000), 50, 30_000) / 50);
        speed = sane(config.getDouble(PATH + "Speed", 1.5), 2, 1.5);
        damage = sane(config.getDouble(PATH + "Damage", 5), 200, 5);
        radius = sane(config.getDouble(PATH + "Radius", 3), 8, 3);
        origin = player == null ? null : player.getWorld();
        if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this) || hasAbility(player, Skyrocket.class)
                || speed <= 0 || !mayMove(new Vector(0, speed, 0))) return;
        start();
        if (!isStarted() || isRemoved()) return;
        bPlayer.addCooldown(this);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, .2f, 2f);
        GeneralMethods.setVelocity(this, player, new Vector(0, speed, 0));
    }

    private static double sane(double n, double max, double fallback) {
        return Double.isFinite(n) ? Math.clamp(n, 0, max) : fallback;
    }

    public static boolean dive(Player player) {
        Skyrocket sky = getAbility(player, Skyrocket.class);
        if (sky == null || sky.landed) return false;
        sky.diving = true;
        return true;
    }

    public static boolean protectsFromFall(Player player) {
        Skyrocket sky = getAbility(player, Skyrocket.class);
        return sky != null && !sky.landed && player.getWorld() == sky.origin;
    }

    private boolean mayMove(Vector velocity) {
        return !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation().add(velocity));
    }

    @Override public void progress() {
        long age = getRunningTicks();
        if (!player.isOnline() || player.isDead() || origin != player.getWorld() || age > 100
                || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
            remove();
            return;
        }
        airborne |= !player.isOnGround();
        if (airborne && player.isOnGround()) {
            landed = true;
            if (!GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) slam();
            player.setFallDistance(0);
            remove();
            return;
        }
        if (airborne && (diving || age > 12)) {
            Vector dive = flatUnit(player.getEyeLocation().getDirection()).multiply(.3).setY(-speed);
            if (mayMove(dive)) GeneralMethods.setVelocity(this, player, dive);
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
            int checked = 0;
            for (Entity entity : origin.getNearbyEntities(impact, radius, radius, radius)) {
                if (++checked > 128) break;
                if (!(entity instanceof LivingEntity target) || target instanceof ArmorStand
                        || target.isInvulnerable() || target.hasMetadata("BendingImmunity")
                        || !Methods.canTargetOpponent(player, target, this)) continue;
                if (damage <= 0 || DamageHandler.isReceivingDamage(target)) continue;
                double before = target.getHealth();
                DamageHandler.damageEntity(target, damage, this);
                if (target.isValid() && !target.isDead() && target.getHealth() < before) {
                    Vector away = flatUnit(target.getBoundingBox().getCenter().subtract(center.toVector()));
                    Vector impulse = away.multiply(.6).setY(.6);
                    if (!GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation().add(impulse)))
                        GeneralMethods.setVelocity(this, target, impulse);
                }
            }
        }
        int changed = 0;
        int bound = (int) Math.ceil(radius);
        for (int x = -bound; x <= bound && changed < 64; x++) {
            for (int z = -bound; z <= bound && changed < 64; z++) {
                int dist2 = x * x + z * z;
                if (dist2 < 1 || dist2 > radius * radius) continue;
                Block ground = supportAt(center.getBlockX() + x, center.getBlockY(), center.getBlockZ() + z);
                if (ground == null || !EarthAbility.isEarthbendable(ground.getType(), false, true, false)
                        || ground.getState() instanceof Container || TempBlock.isTempBlock(ground)
                        || GeneralMethods.isRegionProtectedFromBuild(this, ground.getLocation())) continue;
                var data = ground.getBlockData();
                Location debrisAt = ground.getLocation().add(.5, 0, .5);
                var lease = new TempBlock(ground, Material.AIR);
                lease.setRevertTime(restoreTicks * 50);
                FallingBlock piece = origin.spawnFallingBlock(debrisAt, data);
                piece.setHurtEntities(false);
                piece.setCancelDrop(true);
                piece.setDropItem(false);
                piece.setPersistent(false);
                piece.setVelocity(flatUnit(debrisAt.toVector().subtract(center.toVector())).multiply(.55).setY(.55));
                fallingBlocks.removeIf(e -> !e.isValid());
                fallingBlocks.add(piece);
                player.getServer().getScheduler().runTaskLater(SpiritModule.plugin, () -> {
                    fallingBlocks.remove(piece);
                    if (piece.isValid()) piece.remove();
                }, restoreTicks);
                Methods.spawnParticle(Particle.BLOCK, debrisAt.add(0, 1, 0), 4, .2, .2, .2, 0, data);
                changed++;
            }
        }
        Methods.spawnParticle(Particle.EXPLOSION, center.add(0, .3, 0), 1, 0, 0, 0, 0);
    }

    public static void clearDebris() {
        for (Entity piece : List.copyOf(fallingBlocks)) piece.remove();
        fallingBlocks.clear();
    }

    private Block supportAt(int x, int y, int z) {
        if (!origin.isChunkLoaded(x >> 4, z >> 4)) return null;
        for (int by = Math.min(y, origin.getMaxHeight() - 1); by >= Math.max(y - 2, origin.getMinHeight()); by--) {
            Block block = origin.getBlockAt(x, by, z);
            if (block.getType().isSolid()) return block;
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
