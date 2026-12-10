package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.airbending.AirShield;



import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Particle.DustOptions;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class LightShot extends LightAbility {
    private Location location, origin;
    private Vector direction;
    @Attribute(Attribute.DURATION)
    private int potionduration;
    @Attribute(Attribute.RADIUS)
    private double radius;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    private double selfDamage;
	private double aoeRadius;

	
    public LightShot(Player player) {
        super(player);

        if (!bPlayer.canBend(this)) {
            return;
        }

        setFields();

        if (!player.isSneaking() || selfDamage < 0 || player.getHealth() - selfDamage < 2) return;
        start();
        if (!isStarted() || isRemoved()) return;
        if (player.getHealth() - selfDamage < 2) { remove(); return; }
        player.setHealth(player.getHealth() - selfDamage);
        bPlayer.addCooldown(this);
        player.getWorld().playSound(location, Sound.ENTITY_EVOKER_CAST_SPELL, 1f, 2);
    }
    @Override
    public String getAbilityType() {
        return UTILITY;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LightShot.Cooldown");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.Range");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.Radius");
        this.selfDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.SelfDamage");
        this.aoeRadius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightShot.AoeRadius");
        this.potionduration = Math.clamp(SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.LightShot.PotionDuration"), 1, 12000);
        this.origin = player.getLocation().add(0, 1, 0);
        this.location = origin.clone();
        this.direction = player.getLocation().getDirection();

    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !location.getWorld().equals(player.getWorld())) {
            remove();
            return;
        }
        double remaining = Math.min(96, range) - origin.distance(location);
        double step = Math.min(1, remaining);
        var world = location.getWorld();
        for (double d = 0; d < step;) {
            double length = Math.min(.16, step - d);
            var hit = world.rayTrace(location, direction, length, org.bukkit.FluidCollisionMode.NEVER, true,
                    Math.clamp(radius, 0, 2), e -> e instanceof LivingEntity && !e.equals(player) && !e.isDead() && !GeneralMethods.isRegionProtectedFromBuild(this, e.getLocation()));
            Location contact = hit == null ? location.clone().add(direction.clone().multiply(length))
                    : hit.getHitPosition().toLocation(world);
            if (AirShield.blocksAttack(this, location, contact)) { remove(); return; }
            if (hit != null) {
                location = hit.getHitPosition().toLocation(world).subtract(direction.clone().multiply(.001));
                if (hit.getHitEntity() != null) burst();
                else remove();
                return;
            }
            location.add(direction.clone().multiply(length));
            if (GeneralMethods.isRegionProtectedFromBuild(this, location)) { remove(); return; }

            d += length;
        }
        drawSpiral();
        if (remaining <= 1) remove();
    }

    private int spiral;
    private void drawSpiral() {
        var world = location.getWorld();
        for (int i = 0; i < 6; i++) {
            double angle = -Math.toRadians(spiral++ % 360);
            double radius = .04 * (3 * Math.PI - angle);
            Location at = location.clone().add(radius * Math.cos(angle + i), .1, radius * Math.sin(angle + i));
            if (GeneralMethods.isRegionProtectedFromBuild(this, at)) continue;
            world.spawnParticle(Particle.DUST, at, 5, 0, 0, 0, 0, new DustOptions(Color.WHITE, 1));
            world.spawnParticle(Particle.ELECTRIC_SPARK, at, 5, 0, .8, 0, 0);
        }
    }

    private void burst() {
        if (!GeneralMethods.isRegionProtectedFromBuild(this, location)) {
            double reach = Math.clamp(aoeRadius, 0, 24);
            var world = location.getWorld();
            for (Entity entity : world.getNearbyEntities(location, reach, reach, reach)) {
                if (!(entity instanceof LivingEntity living) || living.isDead() || living == player) continue;
                Location center = living.getBoundingBox().getCenter().toLocation(world);
                Vector offset = center.toVector().subtract(location.toVector());
                if (GeneralMethods.isRegionProtectedFromBuild(this, center)) continue;
                if (offset.lengthSquared() > .000001 && world.rayTraceBlocks(location, offset, offset.length(),
                        org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
                living.addPotionEffect(new PotionEffect(PotionEffectType.HEALTH_BOOST, potionduration, 4));
                living.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, potionduration, 0));
                Location feet = living.getLocation();
                world.spawnParticle(Particle.END_ROD, feet, 20, 0, 0, 0, .3);
                world.spawnParticle(Particle.ENCHANT, feet, 4, 0, .1, 0, .3);
                world.spawnParticle(Particle.ELECTRIC_SPARK, feet, 4, 0, 0, .2, .3);
                world.spawnParticle(Particle.DUST, feet, 8, .2, .2, .2, 0, new DustOptions(Color.WHITE, 1));
                world.spawnParticle(Particle.DUST, feet, 8, .2, .2, .2, 0, new DustOptions(Color.fromRGB(0x00cfeb), 1));
            }
            for (int i = 0; i < 40; i++) {
                double y = 1 - 2 * (i + .5) / 40, horizontal = Math.sqrt(1 - y * y), angle = i * 2.3999632297;
                Location point = location.clone().add(reach * horizontal * Math.cos(angle), reach * y, reach * horizontal * Math.sin(angle));
                world.spawnParticle(Particle.END_ROD, point, 1, .05, .05, .05, 0);
            }
        }
        remove();
    }

    @Override    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return location;
    }

    @Override
    public double getCollisionRadius() {
        return radius;
    }

    @Override
    public String getName() {
        return "LightShot";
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