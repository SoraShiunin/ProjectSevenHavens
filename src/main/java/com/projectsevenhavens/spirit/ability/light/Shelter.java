package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.spirit.utilities.Methods;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class Shelter extends LightAbility {
    private static final java.util.Set<String> DISPERSIBLE = java.util.Set.of("ARROW", "SPECTRAL_ARROW",
            "SNOWBALL", "EGG", "FIREBALL", "SMALL_FIREBALL", "DRAGON_FIREBALL", "WITHER_SKULL",
            "SHULKER_BULLET", "WIND_CHARGE", "BREEZE_WIND_CHARGE");

    //TODO: Add ability collisions
    //TODO: Update sounds.

    public enum ShelterType {
        CLICK, SHIFT
    }
    private Entity target;
    private Location blast, location, origin;
    private ShelterType shelterType;
    private Vector direction;

    private boolean blockArrowsSelf, blockArrowsOthers, moveBlast, removeIfFar, removeOnDamage;
    private double othersRadius;
    private double selfRadius;
    @Attribute(Attribute.RADIUS)
    private double radius;
    private double startHealth;
    private int currPoint;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.RANGE)
    private double removeRange;
    @Attribute(Attribute.DURATION)
    private long duration;
    private long othersCooldown;
    private long selfCooldown;
    private long darkSpiritDamage;
    private long hostilemobDamage;
    private long allDamage;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    private long realStartTime;

    public Shelter(Player player, ShelterType shelterType) {
        super(player);

        if (!bPlayer.canBend(this)) {
            return;
        }
        this.shelterType = shelterType;
        setFields();

        realStartTime = System.currentTimeMillis();

        startHealth = player.getHealth();
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, 0.1F, 2);

        start();
    }

    private void setFields() {
        this.othersCooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Shelter.Others.Cooldown");
        this.selfCooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Shelter.Self.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Shelter.Duration");
        this.removeOnDamage = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Shelter.RemoveOnDamage");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Shelter.Others.Range");
        this.removeIfFar = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Shelter.RemoveIfFarAway.Enabled");
        this.removeRange = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Shelter.RemoveIfFarAway.Range");
        this.othersRadius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Shelter.Others.Radius");
        this.selfRadius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Shelter.Self.Radius");
        this.blockArrowsSelf = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Shelter.Self.BlockArrows");
        this.blockArrowsOthers = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Shelter.Others.BlockArrows");
        this.darkSpiritDamage = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Shelter.DarkSpiritDamage");
        this.hostilemobDamage = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Shelter.HostileMobDamage");
        this.allDamage = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Shelter.DamageAll");

        this.origin = player.getLocation().clone().add(0, 1, 0);
        this.location = origin.clone();
        this.direction = player.getLocation().getDirection();
        this.moveBlast = true;

        if (this.shelterType == ShelterType.CLICK) {
            this.cooldown = this.othersCooldown;
            this.radius = this.othersRadius;
        } else {
            this.cooldown = this.selfCooldown;
            this.radius = this.selfRadius;
        }
    }

    @Override
    public void progress() {
        if (!bPlayer.canBend(this)) {
            remove();
            return;
        }
        if (this.shelterType == ShelterType.CLICK) shieldOther();
        else if (player.isSneaking()) shieldSelf();
        else remove();
    }

    private void shieldSelf() {
        if (System.currentTimeMillis() > realStartTime + duration) {
            remove();
        } else {
            rotateShield(player.getLocation(), 96, radius);
            for (Entity approachingEntity : GeneralMethods.getEntitiesAroundPoint(player.getLocation(), radius)) {
                if (approachingEntity instanceof LivingEntity && !approachingEntity.getUniqueId().equals(player.getUniqueId())) {
                    this.blockEntity((LivingEntity)approachingEntity);
                } else if (approachingEntity instanceof Projectile && blockArrowsSelf) {
                    Projectile projectile = (Projectile)approachingEntity;
                    if (GeneralMethods.isRegionProtectedFromBuild(this, projectile.getLocation()) || projectile.getShooter() == player || projectile.getShooter() == target || !DISPERSIBLE.contains(projectile.getType().name())) continue;
                    projectile.getWorld().spawnParticle(Particle.FIREWORK, projectile.getLocation(), 20, 0, 0, 0, 0.09);
                    projectile.remove();
                }
            }
        }
    }

    private void shieldOther() {
        if (moveBlast) {
            blast = location.add(direction.multiply(1).normalize());
            progressBlast(blast);
            if (blast.getWorld() != player.getWorld() || origin.distance(blast) > Math.min(32, range) || !clearShelterPath(blast.clone().subtract(direction), blast) || GeneralMethods.isRegionProtectedFromBuild(this, blast)) {
                remove();
                return;
            }
            LivingEntity closest = null;
            double distance = Double.POSITIVE_INFINITY;
            for (Entity candidate : blast.getWorld().getNearbyEntities(blast, 2, 2, 2)) {
                if (!(candidate instanceof LivingEntity living) || living == player || living.isDead()) continue;
                Location center = living.getBoundingBox().getCenter().toLocation(living.getWorld());
                double current = blast.distanceSquared(center);
                if (current >= distance || GeneralMethods.isRegionProtectedFromBuild(this, center)
                        || !clearShelterPath(blast, center)) continue;
                distance = current;
                closest = living;
            }
            if (closest != null) {
                target = closest;
                realStartTime = System.currentTimeMillis();
                moveBlast = false;
            }
        } else {
            if (System.currentTimeMillis() > realStartTime + duration) {
                remove();
            } else {
                if (target == null || !target.isValid() || target.isDead() || target.getWorld() != player.getWorld()
                        || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) {
                    remove();
                    return;
                }
                rotateShield(this.target.getLocation(), 100, radius);
                if (removeIfFar && (player.getLocation().distance(target.getLocation()) > removeRange)) {
                    remove();
                    return;
                }
                if (removeOnDamage && (player.getHealth() < startHealth)) {
                    remove();
                    return;
                }
                for (Entity approachingEntity : GeneralMethods.getEntitiesAroundPoint(this.target.getLocation(), radius)) {
                    if (approachingEntity instanceof LivingEntity && !approachingEntity.getUniqueId().equals(this.target.getUniqueId()) && !approachingEntity.getUniqueId().equals(player.getUniqueId())) {
                        this.blockEntity((LivingEntity)approachingEntity);
                    } else if (approachingEntity instanceof Projectile && blockArrowsOthers) {
                        Projectile projectile = (Projectile)approachingEntity;
                        if (GeneralMethods.isRegionProtectedFromBuild(this, projectile.getLocation()) || projectile.getShooter() == player || projectile.getShooter() == target || !DISPERSIBLE.contains(projectile.getType().name())) continue;
                    projectile.getWorld().spawnParticle(Particle.FIREWORK, projectile.getLocation(), 20, 0, 0, 0, 0.09);
                        projectile.remove();
                    }
                }
            }
        }
    }

    private void rotateShield(Location location, int points, double size) {
        for (int t = 0; t < 6; t++) {
            currPoint += 360 / points;
            if (currPoint > 360) {
                currPoint = 0;
            }
            double angle = currPoint * Math.PI / 180 * Math.cos(Math.PI);
            double x2 = size * Math.cos(angle);
            double y = 0.9 * (Math.PI * 5 - t) - 10;
            double z2 = size * Math.sin(angle);
            location.add(x2, y, z2);
            Methods.displaySpellInstantParticle(location, 1, 0.5F, 0.5F, 0.5F, 0);
            location.subtract(x2, y, z2);
        }
    }
    private void progressBlast(Location location) {
        for (int i = 0; i < 6; i++) {
            currPoint += 360 / 100;
            if (currPoint > 360) {
                currPoint = 0;
            }
            double angle = currPoint * Math.PI / 180 * Math.cos(Math.PI);
            double x = 0.04 * (Math.PI * 4 - angle) * Math.cos(angle + i);
            double z = 0.04 * (Math.PI * 4 - angle) * Math.sin(angle + i);
            location.add(x, 0.1F, z);
            Methods.displaySpellInstantParticle(location, 1, 0, 0, 0, 0);
            location.subtract(x, 0.1F, z);
        }
    }

    private boolean clearShelterPath(Location start, Location end) {
        Vector ray = end.toVector().subtract(start.toVector());
        double distance = ray.length();
        return distance < .00001 || start.getWorld().rayTraceBlocks(start, ray, distance,
                org.bukkit.FluidCollisionMode.NEVER, true) == null;
    }

    private void blockEntity(LivingEntity entity) {
        Location center = (shelterType == ShelterType.CLICK ? target.getLocation() : player.getLocation()).add(0, 1, 0);
        if (!Methods.canTargetOpponent(player, entity, this)
                || !clearShelterPath(center, entity.getBoundingBox().getCenter().toLocation(entity.getWorld()))) return;
        Vector velocity = entity.getLocation().toVector().subtract(player.getLocation().toVector()).multiply(.1).setY(-.7);
        GeneralMethods.setVelocity(this, entity, velocity);
        entity.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 60, 1));
        double damage = allDamage;
        if (entity instanceof org.bukkit.entity.Enemy) damage += hostilemobDamage;
        if (entity instanceof Player other) {
            BendingPlayer profile = BendingPlayer.getBendingPlayer(other);
            if (profile != null && profile.hasElement(SpiritElement.DARK)) damage += darkSpiritDamage;
        }
        if (damage > 0) DamageHandler.damageEntity(entity, damage, this);
    }
    @Override
    public void remove() {
        bPlayer.addCooldown(this);
        super.remove();
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return shelterType == ShelterType.CLICK ? blast : player.getLocation();
    }

    @Override
    public double getCollisionRadius() {
        return radius;
    }

    @Override
    public String getName() {
        return "Shelter";
    }

    @Override
    public String getAbilityType() {
        return DEFENSE;
    }

    @Override
    public boolean isExplosiveAbility() {
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public boolean isIgniteAbility() {
        return false;
    }

    @Override
    public boolean isSneakAbility() {
        return false;
    }
}