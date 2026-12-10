package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.airbending.AirShield;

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
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.utilities.Methods;

public class Intoxicate extends DarkAbility {

    //TODO: Make new sounds

    private DustOptions black = new DustOptions(Color.fromRGB(0, 0, 0), 1);
    private DustOptions customColor;
    private LivingEntity target;
    private Location location;
    private Vector vector = new Vector(1, 0, 0);

    private boolean locked, hasReached;
    @Attribute(Attribute.SPEED)
    private double blastSpeed;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute("SelfDamage")
    private double selfDamage;
    private int currPoint;
    private int witherDuration, hungerDuration, confusionDuration;
    private int witherPower, hungerPower, confusionPower;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    private long harmInt, potInt;

    public Intoxicate(Player player) {
        super(player);

        if (!bPlayer.canBend(this)) {
            return;
        }

        setFields();
        if (player.getHealth() < selfDamage + 2) return;
        var eye = player.getEyeLocation();
        var hit = player.getWorld().rayTraceEntities(eye, eye.getDirection(), Math.clamp(range, 0, 32),
                .1, entity -> entity instanceof LivingEntity && entity != player);
        if (hit != null && hit.getHitEntity() instanceof LivingEntity selected && player.hasLineOfSight(selected)) {
            if (!Methods.canTargetOpponent(player, selected, this)) return;
            target = selected;
            location = player.getLocation().add(0, 1, 0);
            locked = true;
        } else if (!SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.Intoxicate.AllowFreeAim", false)) {
            return;
        }
        start();
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Intoxicate.Cooldown");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Intoxicate.Range");
        this.potInt = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Intoxicate.PotionInterval");
        this.harmInt = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Intoxicate.HarmInterval");
        this.selfDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Intoxicate.SelfDamage");
        this.blastSpeed = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Intoxicate.BlastSpeed");
        this.witherDuration = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.WitherDuration");
        this.witherPower = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.WitherPower");
        this.hungerDuration = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.HungerDuration");
        this.hungerPower = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.HungerPower");
        this.confusionDuration = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.ConfusionDuration");
        this.confusionPower = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.ConfusionPower");

        int red = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Intoxicate.ParticleColor.Red");
        int green = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Intoxicate.ParticleColor.Green");
        int blue = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Intoxicate.ParticleColor.Blue");
        this.customColor = new DustOptions(Color.fromRGB(red, green, blue), 1);

        this.selfDamage = Math.max(0, selfDamage);
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !bPlayer.canBend(this) || !player.isSneaking()
                || getRunningTicks() > 600 || player.getHealth() < selfDamage + 2) {
            remove();
            return;
        }
        if (locked) {
            channel();
            return;
        }
        if (getRunningTicks() < nextPulse) return;
        if (location == null) {
            location = player.getEyeLocation();
            vector = location.getDirection();
            traveled = 0;
        }
        if (!location.getWorld().equals(player.getWorld())) { remove(); return; }
        double step = Math.min(Math.clamp(range, 0, 32) - traveled, Math.clamp(blastSpeed, .1, 3));
        if (step <= 0) { finishPulse(); return; }
        var world = location.getWorld();
        for (double d = 0; d < step;) {
            double length = Math.min(.1, step - d);
            if (world.rayTraceBlocks(location, vector, length, org.bukkit.FluidCollisionMode.NEVER, true) != null) {
                finishPulse();
                return;
            }
            location.add(vector.clone().multiply(length));
            d += length;
            if (GeneralMethods.isRegionProtectedFromBuild(this, location) || AirShield.blocksAttack(this, location)) { finishPulse(); return; }
            for (Entity entity : world.getNearbyEntities(location, .25, .25, .25)) {
                if (!(entity instanceof LivingEntity living) || !Methods.canTargetOpponent(player, living, this)) continue;
                target = living;
                player.setHealth(player.getHealth() - selfDamage);
                for (PotionEffect effect : living.getActivePotionEffects()) {
                    if (isPositiveEffect(effect.getType())) living.removePotionEffect(effect.getType());
                }
                living.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 20 * witherDuration, witherPower));
                living.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 20 * hungerDuration, hungerPower));
                living.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 20 * confusionDuration, confusionPower));
                living.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 20 * confusionDuration, confusionPower));
                world.playSound(living.getLocation(), Sound.ENTITY_ENDER_EYE_DEATH, .5f, .5f);
                showSpirals();
                finishPulse();
                return;
            }
        }
        traveled += step;
        world.spawnParticle(Particle.DUST, location, 2, .03, .03, .03, 0, customColor);
        drawShards();
        if (traveled >= Math.min(32, range)) finishPulse();
    }

    private void channel() {
        double reach = Math.clamp(range, 0, 32);
        if (!Methods.canTargetOpponent(player, target, this) || !player.hasLineOfSight(target)
                || target.getLocation().distanceSquared(player.getLocation()) > reach * reach) {
            remove();
            return;
        }
        if (!hasReached) {
            var toward = target.getLocation().add(0, 1, 0).subtract(location).toVector();
            if (toward.lengthSquared() > .000001) {
                vector.add(toward);
                if (vector.lengthSquared() < .000001) vector = toward;
                vector.normalize();
            }
            double step = Math.clamp(blastSpeed, .1, 3);
            Location next = location.clone().add(vector.clone().multiply(step));
            if (next.distanceSquared(player.getLocation()) > reach * reach || next.getBlock().isLiquid() || GeneralMethods.isRegionProtectedFromBuild(this, next)
                    || AirShield.blocksAttack(this, location, next) || next.getWorld().rayTraceBlocks(location, vector, step, org.bukkit.FluidCollisionMode.ALWAYS, true) != null) {
                remove();
                return;
            }
            location = next;
            for (DustOptions dust : new DustOptions[]{black, customColor})
                location.getWorld().spawnParticle(Particle.DUST, location, 10, 0, 0, 0, 0, dust);
            hasReached = target.getBoundingBox().expand(1.3).contains(location.toVector());
            return;
        }
        showSpirals();
        long elapsed = System.currentTimeMillis() - getStartTime();
        if (elapsed > potInt) {
            for (PotionEffect effect : target.getActivePotionEffects())
                if (isPositiveEffect(effect.getType())) target.removePotionEffect(effect.getType());
        }
        if (elapsed > harmInt) {
            if (player.getHealth() > selfDamage + 2) {
                player.setHealth(player.getHealth() - selfDamage);
                target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 20 * witherDuration, witherPower));
                target.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 20 * hungerDuration, hungerPower));
                target.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 20 * confusionDuration, confusionPower));
                target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 20 * confusionDuration, confusionPower));
            }
            remove();
        } else if (java.util.concurrent.ThreadLocalRandom.current().nextInt(20) == 0) {
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_EYE_DEATH, 1, .5f);
        }
    }
    private long nextPulse;
    private double traveled;
    private final java.util.List<org.bukkit.entity.BlockDisplay> shards = new java.util.ArrayList<>();

    private void drawShards() {
        Vector side = vector.clone().crossProduct(Math.abs(vector.getY()) > .95 ? new Vector(0,0,1) : new Vector(0,1,0)).normalize();
        Vector up = side.clone().crossProduct(vector);
        double angle = traveled * 2.2;
        Vector offset = side.multiply(.14 * Math.cos(angle)).add(up.multiply(.14 * Math.sin(angle)));
        for (int i = 0; i < 3; i++) {
            Location at = location.clone();
            if (i > 0) at.subtract(vector.clone().multiply(Math.min(.23, traveled))).add(offset.clone().multiply(i == 1 ? 1 : -1));
            at.setDirection(vector);
            if (shards.size() <= i) {
                var shard = at.getWorld().spawn(at, org.bukkit.entity.BlockDisplay.class);
                shard.setPersistent(false);
                shard.setBlock((i == 1 ? org.bukkit.Material.CRYING_OBSIDIAN : org.bukkit.Material.OBSIDIAN).createBlockData());
                shards.add(shard);
            }
            var shard = shards.get(i);
            shard.teleport(at);
            float width = i == 0 ? .13f : .08f, length = i == 0 ? .38f : .21f;
            var rotation = new org.joml.Quaternionf().rotateZ((float)(i == 2 ? -angle : angle));
            shard.setTransformation(new org.bukkit.util.Transformation(rotation.transform(new org.joml.Vector3f(-width/2,-width/2,-length/2)),
                    rotation, new org.joml.Vector3f(width,width,length), new org.joml.Quaternionf()));
        }
    }

    private void finishPulse() {
        shards.forEach(Entity::remove);
        shards.clear();
        location = null;
        target = null;
        nextPulse = getRunningTicks() + Math.max(1, Math.round(harmInt / 50.0));
    }
    private void showSpirals() {
        if (target == null) return;

        Location location = target.getLocation();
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
            player.getWorld().spawnParticle(Particle.DUST, location, 1, 0, 0, 0, 0, black);
            player.getWorld().spawnParticle(Particle.DUST, location, 1, 0, 0, 0, 0, customColor);
            location.subtract(x, y, z);
        }
    }

    @Override
    public void remove() {
        shards.forEach(Entity::remove);
        shards.clear();
        if (isStarted()) bPlayer.addCooldown(this);
        super.remove();
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return isCollidable() ? location : target != null ? target.getLocation() : player.getLocation();
    }

    @Override
    public boolean isCollidable() {
        return location != null && !hasReached && getRunningTicks() >= nextPulse;
    }

    @Override
    public double getCollisionRadius() {
        return .25;
    }

    @Override
    public String getName() {
        return "Intoxicate";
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