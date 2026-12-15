package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;

public class LightSoar extends LightAbility {

    private final int castSlot;
    private final World castWorld;

    private boolean closing;

    @Attribute(Attribute.SPEED)
    private double speed;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;

    public LightSoar(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();

        if (bPlayer == null || bPlayer.isOnCooldown("LightSoar") || !bPlayer.canBend(this)
                || CoreAbility.hasAbility(player, Levitation.class)) {
            return;
        }
        setFields();
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, GeneralMethods.getBendingPosition(player).getDirection().multiply(Math.clamp(speed, 0, 3)))) return;
        Methods.startAgility(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LightAgility.LightSoar.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LightAgility.LightSoar.Duration");
        this.speed = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightAgility.LightSoar.Speed");
    }

    private boolean ownsSoar() {
        if (bPlayer == null || castWorld == null || castWorld != player.getWorld()) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot)) && bPlayer.canBendIgnoreBinds(this);
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !player.isSneaking() || !ownsSoar()) {
            remove();
            return;
        }
        progressSoar();
    }

    private void progressSoar() {
        if (player.isSneaking()) {
            if (getRunningTicks() * 50L > duration) {
                remove();
            } else {
                var velocity = GeneralMethods.getBendingEye(player).getDirection().multiply(Math.clamp(speed, 0, 3));
                if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, velocity)) {
                    remove();
                    return;
                }
                if (!GeneralMethods.tryDirectMotion(this, player, velocity, (affected, actual) ->
                        affected == player && !closing && player.isOnline() && !player.isDead() && player.isSneaking()
                                && ownsSoar() && !CoreAbility.hasAbility(player, Levitation.class)
                                && com.projectsevenhavens.airbending.AirMovementRoute.permitted(this, player.getLocation(), actual)
                                && com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, actual))) {
                    remove();
                    return;
                }
                if (getRunningTicks() % 5 == 0) {
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 0.3F, 2F);
                }
                Methods.alternateSoarTrail(player, this);
                if (!isRemoved()) SpiritBuffs.maintain(player, this, PotionEffectType.RESISTANCE, 0);
            }
        }
    }

    @Override
    public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        try {
            if (player != null) SpiritBuffs.release(player, this, PotionEffectType.RESISTANCE);
            if (isStarted()) bPlayer.addCooldown("LightSoar", cooldown);
        } finally {
            super.remove();
        }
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
    public String getAbilityType() {
        return MOBILITY;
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
        return true;
    }
}
