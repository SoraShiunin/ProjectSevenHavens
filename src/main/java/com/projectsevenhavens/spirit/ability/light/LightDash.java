package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;

public class LightDash extends LightAbility {

    //TODO: Update sounds.

    private Location location;

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute("Distance")
    private double distance;

    public LightDash(Player player) {
        super(player);

        if (!bPlayer.canBend(this) || CoreAbility.hasAbility(player, Levitation.class)) {
            return;
        }

        setFields();
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, player.getLocation().getDirection().multiply(Math.clamp(distance, 0, 3)).setY(.2))) return;
        //Even though this is just a dash ability, we do it via start() so that attribute modifiers can work
        start();

    }

    @Override
    public String getAbilityType() {
        return MOBILITY;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LightAgility.LightDash.Cooldown");
        this.distance = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightAgility.LightDash.Distance");
        this.location = player.getLocation();
    }

    @Override
    public void progress() {
        if (!bPlayer.canBend(this)) {
            remove();
            return;
        }
        var velocity = player.getEyeLocation().getDirection().multiply(Math.clamp(distance, 0, 3)).setY(.2);
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, velocity)) {
            super.remove();
            return;
        }
        progressDash(velocity);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 2));
        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 40, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 40, 0));
    }

    private void progressDash(org.bukkit.util.Vector velocity) {
        GeneralMethods.setVelocity(this, player, velocity);
        location.getWorld().playSound(location, Sound.ENTITY_ELDER_GUARDIAN_HURT, 1.5F, 0.5F);
        location.getWorld().playSound(location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.3F, 0.5F);
        com.projectsevenhavens.spirit.utilities.Methods.agilityTrail(player, this, 10);
        remove();
    }

    @Override
    public void remove() {
        bPlayer.addCooldown("LightDash", cooldown);
        super.remove();
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return player.getLocation();
    }

    @Override
    public String getName() {
        return "LightAgility";
    }

    @Override
    public boolean isExplosiveAbility() {
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return true;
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