package com.projectsevenhavens.spirit.ability.light;

import java.util.Random;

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
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.utilities.Methods;

public class Alleviate extends LightAbility {

    //TODO: Make new sounds.
    //TODO: Implement configuration.

    private DustOptions customColor;
    private LivingEntity target;
    private Location location;
    private Vector vector = new Vector(1, 0, 0);

    private boolean hasReached, removeNegPots;
    private double range, selfDamage;
    private int currPoint, healDuration, nightVisDuration, potionduration, potionlevel;
    private long chargeTime, healInt, otherCooldown, potInt, selfCooldown, time;

    public Alleviate(Player player) {
        super(player);

        if (!bPlayer.canBend(this)) {
            return;
        }


        range = Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Alleviate.Others.Range"), 0, 32);
        var eye = player.getEyeLocation();
        var hit = player.getWorld().rayTraceEntities(eye, eye.getDirection(), range, .3,
                entity -> entity instanceof LivingEntity living && living != player && !living.isDead()
                        && living.isValid() && player.hasLineOfSight(living)
                        && !GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation()));
        if (hit != null && hit.getHitEntity() instanceof LivingEntity recipient) target = recipient;

        setFields();
        time = System.currentTimeMillis();
        start();
    }

    private void setFields() {
        //Alleviate
        this.otherCooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Alleviate.Others.Cooldown");
this.potInt = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Alleviate.Others.PotionInterval");
        this.healInt = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Alleviate.Others.HealInterval");
        this.selfDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Alleviate.Others.SelfDamage");
        this.potionduration = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Alleviate.Others.PotionDuration");
        this.potionlevel = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Alleviate.Others.PotionLevel");

        //Sanctity
        this.selfCooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Alleviate.Self.Cooldown");
        this.chargeTime = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Alleviate.Self.ChargeTime");
        this.healDuration = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Alleviate.Self.HealDuration");
        this.nightVisDuration = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Alleviate.Self.NightVisionDuration");
        this.removeNegPots = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Alleviate.Self.RemoveNegativePotionEffects");
        if (target == null) this.potionduration = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Alleviate.Self.PotionDuration");
        if (target == null) this.potionlevel = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Alleviate.Self.PotionLevel");

        int red = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Alleviate.ParticleColor.Red");
        int green = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Alleviate.ParticleColor.Green");
        int blue = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Alleviate.ParticleColor.Blue");
        this.customColor = new DustOptions(Color.fromRGB(red, green, blue), 1);

        potionduration = Math.clamp(potionduration, 1, 12000);
        potionlevel = Math.clamp(potionlevel, 0, 10);
        this.location = player.getLocation().add(0, 1, 0);
    }

    @Override
    public void progress() {
        if (!bPlayer.canBend(this) || !player.isSneaking() || getRunningTicks() > 1200) {
            remove();
            return;
        }

        if (target != null && (!target.isValid() || target.isDead() || target.getWorld() != player.getWorld() || !player.hasLineOfSight(target) || player.getLocation().distance(target.getLocation()) > range || com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, target.getLocation()))) {
            remove();
            return;
        }

        if (player.isSneaking()) {
            if (target == null) {
                progressSanctity();
            } else {
                if (!hasReached) showSelection();
                else progressAlleviate();
            }
        }
    }

    private void showSelection() {
        Location previous = location.clone();
        Location blast = Methods.advanceLocationToPoint(vector, location, target.getLocation().add(0, 1, 0), 0.5);

        Vector step = blast.toVector().subtract(previous.toVector());
        if (GeneralMethods.isRegionProtectedFromBuild(this, blast) || (step.lengthSquared() > 0 &&
                blast.getWorld().rayTraceBlocks(previous, step, step.length(), org.bukkit.FluidCollisionMode.ALWAYS, true) != null)) {
            remove();
            return;
        }
        player.getWorld().spawnParticle(Particle.DUST, blast, 10, 0.1, 0.1, 0.1, 0, customColor);

        if (blast.distance(player.getLocation()) > range ||
                blast.getBlock().isLiquid() ||
                GeneralMethods.isSolid(blast.getBlock())) {
            remove();
            return;
        }

        for (Entity entity : GeneralMethods.getEntitiesAroundPoint(blast, 1.3)) {
            if (entity.equals(target)) {
                hasReached = true;
                break;
            }
        }
    }

    private void progressAlleviate() {
        showSpirals(target.getLocation());
        if (getRunningTicks() % 3 == 0) {
            Location eye = player.getEyeLocation();
            Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
            Vector trail = center.toVector().subtract(eye.toVector());
            int steps = Math.max(1, (int) Math.ceil(Math.min(32, trail.length()) / .25));
            trail.multiply(1.0 / steps);
            for (int i = 0; i < steps; i++) {
                eye.add(trail);
                if (GeneralMethods.isRegionProtectedFromBuild(this, eye)) break;
                eye.getWorld().spawnParticle(Particle.DUST, eye, 1, 0, 0, 0, 0, customColor);
            }
            center.getWorld().spawnParticle(Particle.END_ROD, center, 3, .3, .3, .3, 0);
        }

        if (System.currentTimeMillis() - time > potInt) {
            for (PotionEffect targetEffect : target.getActivePotionEffects()) {
                if (isNegativeEffect(targetEffect.getType())) {
                    target.removePotionEffect(targetEffect.getType());
                }
            }

        }
        if (System.currentTimeMillis() - time > healInt) {
            if (player.getHealth() <= selfDamage + 2 || com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, player.getLocation())) { remove(); return; }
            target.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, potionduration, potionlevel));
            target.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, potionduration, potionlevel));
            target.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, potionduration, potionlevel));
            target.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, potionduration, potionlevel));
            target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, potionduration, potionlevel));
            target.addPotionEffect(new PotionEffect(PotionEffectType.HEALTH_BOOST, potionduration, potionlevel));
            player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, potionduration, potionlevel));
            player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, potionduration, potionlevel));
            applyStrength(potionlevel);
    		for (final PotionEffect effect : target.getActivePotionEffects()) {
    			if (ElementalAbility.isNegativeEffect(effect.getType())) {
    				target.removePotionEffect(effect.getType());
    			}
    		}
            target.getWorld().spawnParticle(Particle.END_ROD, player.getLocation(), 5, (float) Math.random() / 3, (float) Math.random() / 3, (float) Math.random() / 3, 0.05);
            DamageHandler.damageEntity(player, selfDamage, this);

            remove();
            return;
        }
        if (new Random().nextInt(20) == 0) {
            target.getWorld().playSound(target.getLocation(), Sound.ENTITY_ENDER_EYE_DEATH, 1, 1);
        }
    }

    private void applyStrength(int amplifier) {
        if (SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Alleviate.StrengthEnabled", true)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, potionduration, amplifier));
        }
    }

    private void progressSanctity() {
        showSpirals(player.getLocation());

        if (System.currentTimeMillis() > time + chargeTime) {
            for (PotionEffect playerEffects : player.getActivePotionEffects()) {
                if (isNegativeEffect(playerEffects.getType()) && removeNegPots) {
                    player.removePotionEffect(playerEffects.getType());
                }
            }
            if (nightVisDuration > 0) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, nightVisDuration * 20, 0));
            }
            if (player.getHealth() > 40) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, potionduration / 3, potionlevel / 2));
            } else if (player.getHealth() > 30) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, potionduration / 2, potionlevel / 2));
            } else if (player.getHealth() > 20) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, potionduration, potionlevel / 2));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, potionduration / 2, potionlevel / 2));
                applyStrength(potionlevel / 2);
            } else if (player.getHealth() <= 20 && player.getHealth() > 10) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, potionduration, potionlevel));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, potionduration / 2, potionlevel));
                applyStrength(potionlevel);
            } else if (player.getHealth() <= 10) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, potionduration, potionlevel + 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, potionduration / 2, potionlevel + 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.HEALTH_BOOST, potionduration / 2, potionlevel + 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, potionduration / 2, potionlevel + 1));
                applyStrength(potionlevel + 1);
            }
            
    		player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation(), 5, (float) Math.random() / 3, (float) Math.random() / 3, (float) Math.random() / 3, 0.05);
            remove();
            return;
        }

        if (new Random().nextInt(20) == 0)
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_EYE_DEATH, 1, 1);
    }

    private void showSpirals(Location location) {
        for (int i = 0; i < 6; i++) {
            currPoint += 360 / 200;
            if (currPoint > 360) {
                currPoint = 0;
            }
            double angle = currPoint * Math.PI / 180 * Math.cos(Math.PI);
            double x = (float) 0.04 * (Math.PI * 4 - angle) * Math.cos(angle + i);
            double y = 1.2 * Math.cos(angle) + 1.2;
            double z = (float) 0.04 * (Math.PI * 4 - angle) * Math.sin(angle + i);
            location.add(x, y, z);
            player.getWorld().spawnParticle(Particle.DUST, location, 1, 0, 0, 0, 0, customColor);
            location.subtract(x, y, z);
        }
    }

    @Override
    public void remove() {
        if (isStarted() && !isRemoved()) bPlayer.addCooldown(this);
        super.remove();
    }

    @Override
    public long getCooldown() {
        return target != null ? otherCooldown : selfCooldown;
    }

    @Override
    public Location getLocation() {
        return target != null ? target.getLocation() : player.getLocation();
    }

    @Override
    public String getName() {
        return "Alleviate";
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
        return true;
    }
}
