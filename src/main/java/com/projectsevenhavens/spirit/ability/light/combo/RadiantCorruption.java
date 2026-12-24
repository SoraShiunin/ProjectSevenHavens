package com.projectsevenhavens.spirit.ability.light.combo;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class RadiantCorruption extends LightAbility implements ComboAbility {

    private Location circleCenter;

    @Attribute(Attribute.DAMAGE)
    private double playerDamage;
    @Attribute(Attribute.DAMAGE)
    private double radiantcorruptionMobDamage;
    @Attribute(Attribute.RADIUS)
    private double radius, fullRadius;
    private int effectInt;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    
    public RadiantCorruption(Player player) {
        super(player);

        if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            return;
        }
        setFields();
        if (!Double.isFinite(radius) || !SpiritFieldTargets.begin(this)) return;
        circleCenter.getWorld().playSound(circleCenter, Sound.ENTITY_WITHER_SPAWN, 0.07F, 5);
        bPlayer.addCooldown(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Duration");
        this.radius = Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Radius"), 0, 24);
        fullRadius = radius;
        this.effectInt = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.EffectInterval");
        this.playerDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.playerDamage");
        this.radiantcorruptionMobDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.radiantcorruptionMobDamage");
        circleCenter = player.getLocation();
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || player.getWorld() != circleCenter.getWorld() || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || !SpiritFieldTargets.allowed(this, circleCenter)) {
            remove();
            return;
        }
        if (getRunningTicks() > Math.clamp(duration, 0, 60_000) / 50) {
            remove();
            return;
        }
        radius = EffectTravel.reach(getRunningTicks(), .8, fullRadius);
        if (radius <= 0) return;
        SpiritFieldTargets.lightRing(this, circleCenter, radius, true);
        fullRadius = Math.min(24, fullRadius + .05);
        if (!isRemoved()) grabEntities();
    }

    private void grabEntities() {
        for (LivingEntity target : SpiritFieldTargets.candidates(circleCenter, radius, player)) {
            if (isRemoved()) return;
            if (!SpiritFieldTargets.within(this, circleCenter, radius, target, false)) continue;
            if (ThreadLocalRandom.current().nextInt(Math.clamp(effectInt, 1, 1000)) == 0 && live(target)) disruptVitality(target);
        }
    }

    private boolean live(LivingEntity target) {
        return !isRemoved() && player.isOnline() && !player.isDead() && player.getWorld() == circleCenter.getWorld()
                && SpiritFieldTargets.allowed(this, circleCenter) && SpiritFieldTargets.hostile(this, target)
                && SpiritFieldTargets.within(this, circleCenter, radius, target, false);
    }

    private void disruptVitality(LivingEntity target) {
        double damage = radiantcorruptionMobDamage;
        if (target instanceof Player human) {
            float before = human.getSaturation();
            if (!Float.isFinite(before) || before < 0 || before > 20) return;
            int saturation = (int) before;
            human.setSaturation(0);
            if (saturation > 0) {
                target.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, saturation * 20, saturation));
            }
            damage = playerDamage + saturation / 2;
        }
        if (!Double.isFinite(damage) || !live(target)) return;
        if (damage > 0 && (!DamageHandler.damageEntityConfirmed(target, damage, this) || !live(target))) return;

        // Snapshot all three effects before Wither. Potion callbacks may replace them or close the field.
        var converted = new java.util.ArrayList<PotionEffect>(3);
        long total = 0;
        int level = 0;
        for (var type : java.util.List.of(PotionEffectType.ABSORPTION, PotionEffectType.HEALTH_BOOST, PotionEffectType.REGENERATION)) {
            PotionEffect effect = target.getPotionEffect(type);
            if (effect == null) continue;
            converted.add(effect);
            total += Math.max(0, effect.getDuration());
            level += Math.max(0, effect.getAmplifier());
        }
        if (total > 0) target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER,
                (int) Math.min(72000, total), Math.min(254, level)));
        for (PotionEffect effect : converted) {
            if (!live(target)) return;
            if (effect.equals(target.getPotionEffect(effect.getType()))) target.removePotionEffect(effect.getType());
        }
        if (!live(target)) return;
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
