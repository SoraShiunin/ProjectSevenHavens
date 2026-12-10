package com.projectsevenhavens.spirit.ability.light.combo;

import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;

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
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class Rejuvenate extends LightAbility implements ComboAbility {

    //TODO: Add sounds.

    private Location circleCenter, location, location2, location3;

    private boolean damageDarkSpirits, damageMonsters;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.RADIUS)
    private double radius;
    private double counter;
    private int currPoint, effectInt;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    private int regenduration;
    private int regenpower;

    public Rejuvenate(Player player) {
        super(player);

        if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this) || hasAbility(player, Rejuvenate.class)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            return;
        }
        setFields();
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.07F, 5);
        start();
        if (isStarted() && !isRemoved()) bPlayer.addCooldown(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Duration");
        this.radius = Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Radius"), 0, 24);
        this.effectInt = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.EffectInterval");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Damage");
        this.damageDarkSpirits = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.HurtDarkSpirits");
        this.damageMonsters = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.HurtMonsters");
        this.regenduration = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.RegenDuration");
        this.regenpower = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.RegenPower");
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

    private void spawnCircle() {
        Methods.createPolygon(location, 8, radius, 0.2, Particle.ENCHANT);
        for (int i = 0; i < 6; i++) {
            this.currPoint += 360 / 300;
            if (this.currPoint > 360) {
                this.currPoint = 0;
            }
            double angle = this.currPoint * Math.PI / 180.0D;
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
        }
        counter += Math.PI / 32;
        if (!(counter >= Math.PI * 4)) {
            for (double i = 0; i <= Math.PI * 2; i += Math.PI / 1.2) {
                double x = 0.5 * (Math.PI * 4 - counter) * Math.cos(counter - i);
                double y = 0.4 * counter;
                double z = 0.5 * (Math.PI * 4 - counter) * Math.sin(counter - i);
                location.add(x, y, z);
                Methods.playSpiritParticles(SpiritElement.LIGHT, location, 0, 0, 0, 0, 1);
                player.getWorld().spawnParticle(Particle.DUST, location, 1, 0.1, 0.1, 0.1, 0, new DustOptions(Color.fromBGR(255, 255, 255), 1));
                location.subtract(x, y, z);
            }
        }

        Methods.spawnParticle(Particle.ENCHANT, location, 10, (float)(radius / 2), 0.4F, (float)(radius / 2), 0);
    }

    private void grabEntities() {
        if (!Double.isFinite(radius) || radius <= 0) return;
        if (SpiritFieldTargets.within(this, circleCenter, radius, player, true)) roll(player);
        int checked = 0;
        for (Entity entity : circleCenter.getWorld().getNearbyEntities(circleCenter, radius, radius, radius)) {
            if (entity == player) continue;
            if (++checked > 128) break;
            if (entity instanceof LivingEntity living && SpiritFieldTargets.within(this, circleCenter, radius, living, false)) roll(living);
        }
    }

    private void roll(LivingEntity target) {
        if (ThreadLocalRandom.current().nextInt(Math.clamp(effectInt, 1, 1000)) == 0) applyField(target);
    }

    private void applyField(LivingEntity target) {
        boolean harmful = damageMonsters && SpiritFieldTargets.monster(target);
        if (target instanceof Player recipient) {
            BendingPlayer bender = BendingPlayer.getBendingPlayer(recipient);
            harmful = damageDarkSpirits && bender != null && bender.hasElement(Element.getElement("DarkSpirit"))
                    && !bender.hasElement(Element.getElement("LightSpirit"));
        }
        if (harmful) {
            if (Methods.canTargetOpponent(player, target, this)) DamageHandler.damageEntity(target, damage, this);
            return;
        }
        target.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,
                Math.clamp(regenduration, 1, 12000), Math.clamp(regenpower, 0, 10)));
        Methods.spawnParticle(Particle.HEART, target.getLocation().add(0, 2, 0), 0, 0, 0, 0, 1);
    }
    @Override
    public Object createNewComboInstance(Player player) {
        return new Rejuvenate(player);
    }

    @Override
    public ArrayList<AbilityInformation> getCombination() {
        ArrayList<AbilityInformation> combo = new ArrayList<AbilityInformation>();
        combo.add(new AbilityInformation("Alleviate", ClickType.LEFT_CLICK));
        combo.add(new AbilityInformation("Alleviate", ClickType.LEFT_CLICK));
        combo.add(new AbilityInformation("Alleviate", ClickType.SHIFT_DOWN));
        combo.add(new AbilityInformation("Alleviate", ClickType.SHIFT_UP));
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
    public boolean isEnabled() { return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Enabled", true); }

    @Override
    public String getName() {
        return "Rejuvenate";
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