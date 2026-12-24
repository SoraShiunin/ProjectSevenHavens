package com.projectsevenhavens.spirit.ability.dark.combo;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.ArrayList;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Location;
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
    private final DisplayMotion displayMotion = new DisplayMotion();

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
    private double radius, fullRadius;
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

        if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            return;
        }
        setFields();
        if (!Double.isFinite(radius) || radius <= 0 || !SpiritFieldTargets.begin(this)) return;
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.3F, 0.1F);
        bPlayer.addCooldown(this);
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Combo.Infest.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Combo.Infest.Duration");
        this.radius = Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Combo.Infest.Radius"), 0, 24);
        fullRadius = radius;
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
        if (!player.isOnline() || player.isDead() || !bPlayer.canBendIgnoreBindsCooldowns(this) || !player.getWorld().equals(circleCenter.getWorld()) || !SpiritFieldTargets.allowed(this, circleCenter)) {
            remove();
            return;
        }
        if (getRunningTicks() > Math.clamp(duration / 50, 1, 1200)) {
            remove();
            return;
        }
        radius = EffectTravel.reach(getRunningTicks(), .8, fullRadius);
        if (radius <= 0) return;
        spawnCircle();
        if (!isRemoved()) grabEntities();
    }

    private final java.util.List<org.bukkit.entity.BlockDisplay> roots = new java.util.ArrayList<>();
    private boolean closing;

    private void spawnCircle() {
        int age = (int) getRunningTicks();
        if (age % DisplayMotion.TICKS != 1) return;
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
                var root = DisplaySpawn.pending(anchor);
                if (isRemoved()) { root.remove(); return; }
                root.setPersistent(false);
                root.setBlock(SpiritPalette.DARK.segment(i).createBlockData());
                root.setBrightness(SpiritPalette.DARK.brightness);
                root.setInterpolationDuration(DisplayMotion.TICKS);
                roots.add(root);
            }
            if (length < .00001) continue;
            Location left = circleCenter.clone().add(from), right = circleCenter.clone().add(from.clone().add(span));
            boolean blocked = !SpiritFieldTargets.allowed(this, left);
            if (isRemoved()) return;
            if (!blocked) blocked = !SpiritFieldTargets.allowed(this, right);
            if (isRemoved()) return;
            if (blocked) {
                displayMotion.forget(i);
                roots.get(i).setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),
                        new org.joml.Quaternionf(), new org.joml.Vector3f(0), new org.joml.Quaternionf()));
                continue;
            }
            float w = i < 24 ? .12f : .17f;
            var rotation = new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(0, 0, 1),
                    new org.joml.Vector3f((float) span.getX(), (float) span.getY(), (float) span.getZ()).normalize());
            var offset = rotation.transform(new org.joml.Vector3f(-w / 2, -w / 2, -.01f))
                    .add((float) from.getX(), (float) from.getY(), (float) from.getZ());
            if (!displayMotion.pose(i, roots.get(i), left.clone().add(span.clone().multiply(.5)),
                    w, w, length + .02f, rotation)) continue;
            DisplayMotion.transform(roots.get(i), new org.bukkit.util.Transformation(offset, rotation,
                    new org.joml.Vector3f(w, w, length + .02f), new org.joml.Quaternionf()));
        }
    }

    @Override
    public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        roots.forEach(org.bukkit.entity.Entity::remove);
        roots.clear();
        super.remove();
    }
    private void grabEntities() {
        if (!Double.isFinite(radius) || radius <= 0) return;
        if (SpiritFieldTargets.within(this, circleCenter, radius, player, true) && !isRemoved()) infestEntities(player);
        for (LivingEntity living : SpiritFieldTargets.candidates(circleCenter, radius, player)) {
            if (isRemoved()) return;
            if (SpiritFieldTargets.within(this, circleCenter, radius, living, false) && !isRemoved()) infestEntities(living);
        }
    }

    private void infestEntities(Entity entity) {
        if (java.util.concurrent.ThreadLocalRandom.current().nextInt(Math.clamp(effectInt, 1, 1000)) == 0) {
            if (entity instanceof Player) {
                Player ePlayer = (Player) entity;
                BendingPlayer bEntity = BendingPlayer.getBendingPlayer(ePlayer);
                if (bEntity != null && bEntity.hasElement(com.projectsevenhavens.spirit.SpiritElement.DARK)) {
                    if (healDarkSpirits) {
                        for (var effect : java.util.List.of(PotionEffectType.RESISTANCE, PotionEffectType.FIRE_RESISTANCE,
                                PotionEffectType.STRENGTH, PotionEffectType.SPEED)) {
                            if (closing || !SpiritFieldTargets.within(this, circleCenter, radius, ePlayer, ePlayer == player)) return;
                            boolean defensive = effect == PotionEffectType.RESISTANCE || effect == PotionEffectType.FIRE_RESISTANCE;
                            ePlayer.addPotionEffect(new PotionEffect(effect, defensive ? resistanceDuration : offenseDuration,
                                    defensive ? resistancePower : offensePower));
                        }
                        Methods.spawnParticle(Particle.SOUL, entity.getLocation().add(0, 2, 0), 1, 0, 0, 0, 0);
                    }
                } else {
                    if (!(damage > 0) || !com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, ePlayer)
                            || !DamageHandler.damageEntityConfirmed(ePlayer, damage, this)) return;
                    Methods.spawnParticle(Particle.PORTAL, entity.getLocation().add(0, 1, 0), 0, 0, 0, 1.5F, 5);
                }

            } else if (entity instanceof LivingEntity candidate && SpiritFieldTargets.monster(candidate)) {
                LivingEntity le = (LivingEntity)entity;
                le.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, resistanceDuration, resistancePower));
                Methods.spawnParticle(Particle.ANGRY_VILLAGER, entity.getLocation().add(0, 1, 0), 1, 0, 0, 0, 0);
            } else if (entity instanceof LivingEntity living && damageEntities && damage > 0
                    && com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, living)
                    && DamageHandler.damageEntityConfirmed(living, damage, this)) {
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
