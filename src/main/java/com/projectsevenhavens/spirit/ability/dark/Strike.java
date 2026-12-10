package com.projectsevenhavens.spirit.ability.dark;

import org.bukkit.Location;
import org.bukkit.Particle;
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

public class Strike extends DarkAbility {

    //TODO: Remove the checkEntities boolean and add an Entity variable instead.
    //TODO: Add sounds.

    private Entity target;
    private Location location;
    private Location origin;
    private Vector direction;

    private boolean checkEntities;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.RADIUS)
    private double radius;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    public Strike(Player player) {
        super(player);

        if (!bPlayer.canBend(this)) {
            return;
        }

        setFields();
        start();
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Strike.Cooldown");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Damage");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Range");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Radius");
        this.origin = player.getLocation().clone().add(0, 1, 0);
        this.location = origin.clone();
        this.direction = player.getLocation().getDirection();
        this.checkEntities = true;
    }

    @Override
    public void progress() {
        strike();

    }

    private final java.util.List<org.bukkit.entity.BlockDisplay> tendril = new java.util.ArrayList<>();

    private void strike() {
        if (!player.isOnline() || player.isDead() || player.getWorld() != origin.getWorld() || getRunningTicks() > 100) {
            remove();
            return;
        }
        if (checkEntities) {
            Location previous = location.clone();
            Location blast = location.add(direction);
            if (origin.distance(blast) > Math.min(48, range) || !blast.getBlock().isPassable()
                    || GeneralMethods.isRegionProtectedFromBuild(this, blast)
                    || com.projectsevenhavens.airbending.AirShield.blocksAttack(this, previous, blast)) {
                remove();
                return;
            }
            drawTendril(blast);
            double reach = Math.clamp(radius, 0, 4);
            for (Entity entity : blast.getWorld().getNearbyEntities(blast, reach, reach, reach)) {
                if (entity instanceof LivingEntity living && com.projectsevenhavens.spirit.utilities.Methods.canTargetOpponent(player, living, this)) {
                    target = living;
                    checkEntities = false;
                    break;
                }
            }
            return;
        }
        if (target instanceof LivingEntity living && com.projectsevenhavens.spirit.utilities.Methods.canTargetOpponent(player, living, this)
                && living.getLocation().distanceSquared(origin) <= range * range + radius * radius
                && com.projectsevenhavens.spirit.utilities.SpiritRelocation.canOccupy(this, player, living.getLocation())
                && player.teleport(living.getLocation())) {
            double previousVitality = living.getHealth() + living.getAbsorptionAmount();
            DamageHandler.damageEntity(target, damage, this);
            if (living.getHealth() + living.getAbsorptionAmount() >= previousVitality) {
                remove();
                return;
            }
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 40, 1));
            player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 7));
            player.getWorld().playSound(location, Sound.ENTITY_PLAYER_BURP, .2F, .2F);
        }
        remove();
    }

    private void drawTendril(Location tip) {
        Location body = player.getLocation().add(0, 1, 0);
        Vector span = tip.toVector().subtract(body.toVector());
        double length = Math.min(span.length(), (getRunningTicks() + 1) * .45);
        if (length < .0001) return;
        span.normalize().multiply(length);
        int pieces = Math.clamp((int) Math.ceil(length / .6), 1, 24);
        Location previous = body;
        for (int i = 0; i < pieces; i++) {
            double fraction = (i + 1.0) / pieces;
            Location next = body.clone().add(span.clone().multiply(fraction)).subtract(0,
                    Math.sin(Math.PI * fraction) * Math.min(.8, length * .085), 0);
            Vector link = next.toVector().subtract(previous.toVector());
            Location anchor = previous.clone().setDirection(link);
            if (i == tendril.size()) {
                var display = anchor.getWorld().spawn(anchor, org.bukkit.entity.BlockDisplay.class);
                display.setBlock((i % 2 == 0 ? org.bukkit.Material.OBSIDIAN : org.bukkit.Material.CRYING_OBSIDIAN).createBlockData());
                display.setPersistent(false);
                tendril.add(display);
            }
            var display = tendril.get(i);
            display.teleport(anchor);
            float width = i == pieces - 1 ? .12F : .22F;
            display.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(-width / 2, -width / 2, 0),
                    new org.joml.Quaternionf(), new org.joml.Vector3f(width, width, (float) link.length() + .025F),
                    new org.joml.Quaternionf()));
            previous = next;
        }
        while (tendril.size() > pieces) tendril.remove(tendril.size() - 1).remove();
    }
    @Override
    public void remove() {
        tendril.forEach(Entity::remove);
        tendril.clear();
        bPlayer.addCooldown(this);
        super.remove();
    }

    @Override
    public long getCooldown() {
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
        return "Strike";
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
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