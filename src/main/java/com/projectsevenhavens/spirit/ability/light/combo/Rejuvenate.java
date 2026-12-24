package com.projectsevenhavens.spirit.ability.light.combo;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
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


    private Location circleCenter;

    private boolean damageDarkSpirits, damageMonsters;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.RADIUS)
    private double radius, fullRadius;
    private int effectInt;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    private int regenduration;
    private int regenpower;

    public Rejuvenate(Player player) {
        super(player);

        if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            return;
        }
        setFields();
        if (!Double.isFinite(radius) || !SpiritFieldTargets.begin(this)) return;
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, .07F, 5);
        bPlayer.addCooldown(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Duration");
        this.radius = Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Radius"), 0, 24);
        fullRadius = radius;
        this.effectInt = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.EffectInterval");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Damage");
        this.damageDarkSpirits = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.HurtDarkSpirits");
        this.damageMonsters = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.HurtMonsters");
        this.regenduration = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.RegenDuration");
        this.regenpower = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.RegenPower");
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
        SpiritFieldTargets.lightRing(this, circleCenter, radius, false);
        if (!isRemoved()) grabEntities();
    }

    private void grabEntities() {
        if (!Double.isFinite(radius) || radius <= 0) return;
        if (SpiritFieldTargets.within(this, circleCenter, radius, player, true)) roll(player);
        for (LivingEntity living : SpiritFieldTargets.candidates(circleCenter, radius, player)) {
            if (isRemoved()) return;
            if (SpiritFieldTargets.within(this, circleCenter, radius, living, false)) roll(living);
        }
    }

    private void roll(LivingEntity target) {
        if (ThreadLocalRandom.current().nextInt(Math.clamp(effectInt, 1, 1000)) == 0) applyField(target);
    }

    private void applyField(LivingEntity target) {
        boolean harmful = damageMonsters && SpiritFieldTargets.monster(target);
        if (target instanceof Player recipient) {
            BendingPlayer bender = BendingPlayer.getBendingPlayer(recipient);
            harmful = damageDarkSpirits && bender != null && bender.hasElement(SpiritElement.DARK)
                    && !bender.hasElement(SpiritElement.LIGHT);
        }
        if (harmful) {
            if (Double.isFinite(damage) && damage > 0 && SpiritFieldTargets.hostile(this, target)) DamageHandler.damageEntity(target, damage, this);
            return;
        }
        if (!target.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,
                Math.clamp(regenduration, 1, 12000), Math.clamp(regenpower, 0, 10))) || isRemoved()) return;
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
        return circleCenter;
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
