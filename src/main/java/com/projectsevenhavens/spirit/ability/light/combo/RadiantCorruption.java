package com.projectsevenhavens.spirit.ability.light.combo;

import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Particle;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle.DustOptions;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.FluidCollisionMode;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class RadiantCorruption extends LightAbility implements ComboAbility {

    private Location circleCenter, location, location2, location3;

    @Attribute(Attribute.DAMAGE)
    private double playerDamage;
    @Attribute(Attribute.DAMAGE)
    private double radiantcorruptionMobDamage;
    @Attribute(Attribute.RADIUS)
    private double radius;
    private double counter;
    private int currPoint, effectInt;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    private double rotationAngle = 0;
    
    public RadiantCorruption(Player player) {
        super(player);

        if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            return;
        }
        setFields();
        start();
        if (!isStarted()) return;
        circleCenter.getWorld().playSound(circleCenter, Sound.ENTITY_WITHER_SPAWN, 0.07F, 5);
        bPlayer.addCooldown(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Duration");
        this.radius = Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Radius"), 0, 24);
        this.effectInt = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.EffectInterval");
        this.playerDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.playerDamage");
        this.radiantcorruptionMobDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.radiantcorruptionMobDamage");
        location = player.getLocation();
        location2 = player.getLocation();
        location3 = player.getLocation();
        circleCenter = player.getLocation();
    }

    @Override
    public void progress() {
        if (player.getWorld() != circleCenter.getWorld() || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, circleCenter)) {
            remove();
            return;
        }
        if (getRunningTicks() > Math.clamp(duration, 0, 60_000) / 50) {
            remove();
            return;
        }
        spawnCircle();
        grabEntities();
    }

    private void spawnCircle() {
        Methods.createPolygon(location, 8, radius, 0.2, Particle.ENCHANT);
        for (int i = 0; i < 6; i++) {
            this.currPoint++;
            if (this.currPoint > 360) {
                this.currPoint = 0;
            }
            
         // Adjusting the angle to introduce rotation
            double angle = (this.currPoint + rotationAngle) * Math.PI / 180.0D;

         //   double angle = this.currPoint * Math.PI / 180.0D;
            double x = radius * Math.cos(angle);
            double x2 = radius * Math.sin(angle);
            double z = radius * Math.sin(angle);
            double z2 = radius * Math.cos(angle);
            location2.add(x, 0, z);
            Methods.spawnParticle(Particle.END_ROD, location2, 0, 0, 0, 0, 1);
            location2.subtract(x, 0, z);

            location3.add(x2, 0, z2);
            Methods.spawnParticle(Particle.END_ROD, location3, 0, 0, 0, 0, 1);
            location3.subtract(x2, 0, z2);
            
            location2.add(x, 3, z);
            Methods.spawnParticle(Particle.END_ROD, location2, 0, 0, 0, 0, 1);
            location2.subtract(x, 3, z);

            location3.add(x2, 4, z2);
            Methods.spawnParticle(Particle.END_ROD, location3, 0, 0, 0, 0, 1);
            location3.subtract(x2, 4, z2);
        }
        radius = Math.min(24, radius + 0.05);
        rotationAngle += 0.05;
        counter += Math.PI / 32;
        if (!(counter >= Math.PI * 4)) {
            for (double i = 0; i <= Math.PI * 2; i += Math.PI / 1.2) {
                double x = 0.5 * (Math.PI * 4 - counter) * Math.cos(counter - i);
                double y = 0.4 * counter;
                double z = 0.5 * (Math.PI * 4 - counter) * Math.sin(counter - i);
                location.add(x, y, z);
                Methods.playSpiritParticles(SpiritElement.LIGHT, location, 0, 0, 0, 0, 1);
                if (!GeneralMethods.isRegionProtectedFromBuild(this, location)) {
                    location.getWorld().spawnParticle(Particle.DUST, location, 1, 0.1, 0.1, 0.1, 0, new DustOptions(Color.WHITE, 1));
                }
                location.subtract(x, y, z);
            }
        }

        Methods.spawnParticle(Particle.ENCHANT, location, 10, (float)(radius / 2), 0.4F, (float)(radius / 2), 0);
    }

    private void grabEntities() {
        Location origin = circleCenter.clone().add(0, 1, 0);
        int checked = 0;
        for (Entity entity : circleCenter.getWorld().getNearbyEntities(circleCenter, radius, radius, radius)) {
            if (++checked > 128) break;
            if (!(entity instanceof LivingEntity target) || target instanceof ArmorStand
                    || target.isInvulnerable() || target.hasMetadata("BendingImmunity")
                    || (target instanceof Player other && (!other.isOnline() || !player.canSee(other)))
                    || !Methods.canTargetOpponent(player, target, this)) continue;
            Vector path = target.getBoundingBox().getCenter().subtract(origin.toVector());
            double distance = path.length();
            if (distance > 0 && origin.getWorld().rayTraceBlocks(origin, path.normalize(), distance,
                    FluidCollisionMode.NEVER, true) != null) continue;
            if (ThreadLocalRandom.current().nextInt(Math.clamp(effectInt, 1, 1000)) == 0) disruptVitality(target);
        }
    }

    private void disruptVitality(LivingEntity target) {
        double damage = radiantcorruptionMobDamage;
        if (target instanceof Player human) {
            int saturation = Math.min(20, Math.max(0, (int) human.getSaturation()));
            human.setSaturation(0);
            if (saturation > 0) {
                target.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, saturation * 20, saturation));
            }
            damage = playerDamage + saturation / 2;
        }
        if (damage > 0) {
            DamageHandler.damageEntity(target, damage, this);
            if (!target.isValid() || target.isDead()) return;
        }
        long duration = 0;
        int level = 0;
        for (PotionEffectType type : new PotionEffectType[] {
                PotionEffectType.ABSORPTION, PotionEffectType.HEALTH_BOOST, PotionEffectType.REGENERATION }) {
            PotionEffect effect = target.getPotionEffect(type);
            if (effect == null) continue;
            duration += Math.max(0, effect.getDuration());
            level += Math.max(0, effect.getAmplifier());
            target.removePotionEffect(type);
        }
        if (duration > 0) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER,
                    (int) Math.min(72000, duration), Math.min(254, level)));
        }
        Methods.spawnParticle(Particle.END_ROD, target.getLocation().add(0, 2, 0), 0, 0, 0, 0, 1);
    }
    @Override
    public Object createNewComboInstance(Player player) {
        return new RadiantCorruption(player);
    }

    @Override
    public ArrayList<AbilityInformation> getCombination() {
        ArrayList<AbilityInformation> combo = new ArrayList<AbilityInformation>();
        combo.add(new AbilityInformation("Lumen", ClickType.LEFT_CLICK));
        combo.add(new AbilityInformation("Lumen", ClickType.LEFT_CLICK));
        combo.add(new AbilityInformation("Lumen", ClickType.SHIFT_DOWN));
        combo.add(new AbilityInformation("Lumen", ClickType.SHIFT_UP));
        return combo;
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return circleCenter;
    }

    @Override
    public double getCollisionRadius() {
        return radius;
    }

    @Override
    public String getName() {
        return "RadiantCorruption";
    }

    @Override
    public String getAbilityType() {
        return UTILITY;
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