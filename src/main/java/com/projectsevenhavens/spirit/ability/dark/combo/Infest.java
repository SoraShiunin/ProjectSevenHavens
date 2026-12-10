package com.projectsevenhavens.spirit.ability.dark.combo;

import java.util.ArrayList;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle.DustOptions;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;

public class Infest extends DarkAbility implements ComboAbility {

    //TODO: Add sounds.

    private Location circleCenter;
    private Location  location;
    private Location  location2;
    private Location  location3;

    private boolean damageEntities;
    private boolean healDarkSpirits;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.RADIUS)
    private double radius;
    private double counter;
    private int currPoint;
    private int effectInt;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    private int resistanceDuration;
    private int offenseDuration;
    private int resistancePower;
    private int offensePower;
    
    public Infest(Player player) {
        super(player);

        if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this) || hasAbility(player, Infest.class)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            return;
        }
        setFields();
        if (player.getWorld() != null) {
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.3F, 0.1F);
        }
        start();
        if (isStarted() && !isRemoved()) bPlayer.addCooldown(this);
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Combo.Infest.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Combo.Infest.Duration");
        this.radius = Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Combo.Infest.Radius"), 0, 24);
        this.effectInt = SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Combo.Infest.EffectInterval");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Combo.Infest.Damage");
        this.damageEntities = SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.Combo.Infest.DamageEntities");
        this.healDarkSpirits = SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.Combo.Infest.HealDarkSpirits");
        this.resistanceDuration = Math.clamp(SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Combo.Infest.ResistanceDuration"), 1, 12000);
        this.resistancePower = Math.clamp(SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Combo.Infest.ResistancePower"), 0, 10);
        this.offenseDuration = Math.clamp(SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Combo.Infest.OffenseDuration"), 1, 12000);
        this.offensePower = Math.clamp(SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Combo.Infest.OffensePower"), 0, 10);
        location = player.getLocation();
        location2 = player.getLocation();
        location3 = player.getLocation();
        circleCenter = player.getLocation();
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !bPlayer.canBendIgnoreBindsCooldowns(this) || !player.getWorld().equals(circleCenter.getWorld()) || GeneralMethods.isRegionProtectedFromBuild(this, circleCenter)) {
            remove();
            return;
        }
        if (getRunningTicks() > Math.clamp(duration / 50, 1, 1200)) {
            remove();
            return;
        }
        spawnCircle();
        grabEntities();
    }

    private final java.util.List<org.bukkit.entity.BlockDisplay> roots = new java.util.ArrayList<>();

    private void spawnCircle() {
        int age = (int) getRunningTicks();
        if (age % 2 == 0) return;
        for (int i = 0; i < 32; i++) {
            double angle = i < 24 ? i * Math.PI / 12 : (i - 24) * Math.PI / 4;
            double r = i < 24 ? radius : radius * (.25 + .08 * ((i - 24) % 3));
            var from = new org.bukkit.util.Vector(Math.cos(angle) * r,
                    i < 24 ? .16 + Math.sin(age * .045 + i) * .045 : .12, Math.sin(angle) * r);
            var to = i < 24 ? new org.bukkit.util.Vector(Math.cos(angle + Math.PI / 12) * r,
                    .16 + Math.sin(age * .045 + i + 1) * .045, Math.sin(angle + Math.PI / 12) * r)
                    : from.clone().add(new org.bukkit.util.Vector(Math.sin(age * .06 + i) * .25,
                    .3 + .35 * (1 + Math.sin(age * .055 + i)), Math.cos(age * .06 + i) * .25));
            var span = to.subtract(from);
            float length = (float) span.length();
            if (i == roots.size()) {
                var anchor = circleCenter.clone();
                anchor.setYaw(0);
                anchor.setPitch(0);
                var root = anchor.getWorld().spawn(anchor, org.bukkit.entity.BlockDisplay.class);
                root.setPersistent(false);
                root.setBlock((i % 3 == 0 ? org.bukkit.Material.CRYING_OBSIDIAN : org.bukkit.Material.BLACKSTONE).createBlockData());
                root.setInterpolationDuration(2);
                roots.add(root);
            }
            if (length < .00001) continue;
            Location left = circleCenter.clone().add(from), right = circleCenter.clone().add(from.clone().add(span));
            if (GeneralMethods.isRegionProtectedFromBuild(this, left) || GeneralMethods.isRegionProtectedFromBuild(this, right)) {
                roots.get(i).setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),
                        new org.joml.Quaternionf(), new org.joml.Vector3f(0), new org.joml.Quaternionf()));
                continue;
            }
            float w = i < 24 ? .12f : .17f;
            var rotation = new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(0, 0, 1),
                    new org.joml.Vector3f((float) span.getX(), (float) span.getY(), (float) span.getZ()).normalize());
            var offset = rotation.transform(new org.joml.Vector3f(-w / 2, -w / 2, -.01f))
                    .add((float) from.getX(), (float) from.getY(), (float) from.getZ());
            roots.get(i).setTransformation(new org.bukkit.util.Transformation(offset, rotation,
                    new org.joml.Vector3f(w, w, length + .02f), new org.joml.Quaternionf()));
            roots.get(i).setInterpolationDelay(0);
        }
    }

    @Override
    public void remove() {
        roots.forEach(org.bukkit.entity.Entity::remove);
        roots.clear();
        super.remove();
    }
    private void grabEntities() {
        if (!Double.isFinite(radius) || radius <= 0) return;
        if (SpiritFieldTargets.within(this, circleCenter, radius, player, true)) infestEntities(player);
        int checked = 0;
        for (Entity entity : circleCenter.getWorld().getNearbyEntities(circleCenter, radius, radius, radius)) {
            if (entity == player) continue;
            if (++checked > 128) break;
            if (entity instanceof LivingEntity living && SpiritFieldTargets.within(this, circleCenter, radius, living, false)) infestEntities(living);
        }
    }

    private void infestEntities(Entity entity) {
        if (java.util.concurrent.ThreadLocalRandom.current().nextInt(Math.clamp(effectInt, 1, 1000)) == 0) {
            if (entity instanceof Player) {
                Player ePlayer = (Player) entity;
                BendingPlayer bEntity = BendingPlayer.getBendingPlayer(ePlayer);
                if (bEntity != null && bEntity.hasElement(Element.getElement("DarkSpirit"))) {
                    if (healDarkSpirits) {
                        LivingEntity le = (LivingEntity)entity;
                        le.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, resistanceDuration, resistancePower));
                        le.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, resistanceDuration, resistancePower));
                        le.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, offenseDuration, offensePower));
                        le.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, offenseDuration, offensePower));
                        Methods.spawnParticle(Particle.SOUL, entity.getLocation().add(0, 2, 0), 1, 0, 0, 0, 0);
                    }
                } else {
                    if (!Methods.canTargetOpponent(player, ePlayer, this)) return;
                    DamageHandler.damageEntity(entity, damage, this);
                    Methods.spawnParticle(Particle.PORTAL, entity.getLocation().add(0, 1, 0), 0, 0, 0, 1.5F, 5);
                }

            } else if (entity instanceof LivingEntity candidate && SpiritFieldTargets.monster(candidate)) {
                LivingEntity le = (LivingEntity)entity;
                le.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, resistanceDuration, resistancePower));
                Methods.spawnParticle(Particle.ANGRY_VILLAGER, entity.getLocation().add(0, 1, 0), 1, 0, 0, 0, 0);
            } else if (entity instanceof LivingEntity living && damageEntities && Methods.canTargetOpponent(player, living, this)) {
                DamageHandler.damageEntity(entity, damage, this);
                Methods.spawnParticle(Particle.PORTAL, entity.getLocation().add(0, 1, 0),0, 0, 0, 1.5F, 5);

            }
        }
    }

    @Override
    public Object createNewComboInstance(Player player) {
        return new Infest(player);
    }

    @Override
    public ArrayList<AbilityInformation> getCombination() {
        ArrayList<AbilityInformation> combo = new ArrayList<AbilityInformation>();
        combo.add(new AbilityInformation("Intoxicate", ClickType.LEFT_CLICK));
        combo.add(new AbilityInformation("Intoxicate", ClickType.LEFT_CLICK));
        combo.add(new AbilityInformation("Intoxicate", ClickType.SHIFT_DOWN));
        combo.add(new AbilityInformation("Intoxicate", ClickType.SHIFT_UP));
        return combo;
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
    public boolean isEnabled() { return SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.Combo.Infest.Enabled", true); }

    @Override
    public String getName() {
        return "Infest";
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