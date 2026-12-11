package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.airbending.AirShield;



import org.bukkit.Color;
import org.bukkit.GameMode;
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

        if (!player.isSneaking() || !canPay(player.getHealth(), selfDamage)) return;
        start();
        if (!isStarted() || isRemoved()) return;
        if (!canPay(player.getHealth(), selfDamage)) { remove(); return; }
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
        this.origin = player.getEyeLocation();
        this.location = origin.clone();
        this.direction = origin.getDirection().normalize();

    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !location.getWorld().equals(player.getWorld())) {
            remove();
            return;
        }
        double remaining = (Double.isFinite(range) ? Math.clamp(range, .1, 64) : 28) - origin.distance(location);
        double step = Math.min(.8, remaining);
        var world = location.getWorld();
        for (double d = 0; d < step;) {
            double length = Math.min(.16, step - d);
            var hit = world.rayTrace(location, direction, length, org.bukkit.FluidCollisionMode.NEVER, true,
                    Math.clamp(radius, 0, 2), e -> e instanceof LivingEntity living && !living.equals(player)
                            && canReceive(living) && !GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation()));
            Location contact = hit == null ? location.clone().add(direction.clone().multiply(length))
                    : hit.getHitPosition().toLocation(world);
            if (AirShield.blocksAttack(this, location, contact)) { remove(); return; }
            if (GeneralMethods.isRegionProtectedFromBuild(this, contact)) { remove(); return; }
            if (hit != null) {
                location = hit.getHitPosition().toLocation(world).subtract(direction.clone().multiply(.001));
                burst();

                return;
            }
            location.add(direction.clone().multiply(length));
            if (GeneralMethods.isRegionProtectedFromBuild(this, location)) { remove(); return; }

            d += length;
        }
        drawSpiral();
        if (remaining <= .8) burst();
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

    static boolean canPay(double health, double cost) {
        return Double.isFinite(cost) && cost >= 0 && health - cost >= 2;
    }

    private static boolean canReceive(LivingEntity living) {
        return living.isValid() && !living.isDead()
                && (!(living instanceof Player recipient) || recipient.getGameMode() != GameMode.SPECTATOR);
    }

    private void burst() {
        if (!GeneralMethods.isRegionProtectedFromBuild(this, location)) {
            double reach = Double.isFinite(aoeRadius) ? Math.clamp(aoeRadius, 0, 16) : 6;
            var world = location.getWorld();
            for (Entity entity : world.getNearbyEntities(location, reach, reach, reach)) {
                if (!(entity instanceof LivingEntity living) || !canReceive(living)) continue;
                Location center = living == player ? player.getEyeLocation() : living.getBoundingBox().getCenter().toLocation(world);
                Vector offset = center.toVector().subtract(location.toVector());
                if (offset.lengthSquared() > reach * reach || GeneralMethods.isRegionProtectedFromBuild(this, center)) continue;
                if (offset.lengthSquared() > .000001 && world.rayTraceBlocks(location, offset, offset.length(),
                        org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
                living.addPotionEffect(new PotionEffect(PotionEffectType.HEALTH_BOOST, potionduration, 0));
                living.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, potionduration, 0));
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
                if (GeneralMethods.isRegionProtectedFromBuild(this, point)) continue;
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