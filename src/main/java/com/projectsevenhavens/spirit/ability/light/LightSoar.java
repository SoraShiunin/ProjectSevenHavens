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
import com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects;

public class LightSoar extends LightAbility {

    private final int castSlot;
    private final World castWorld;
    private final TemporarySpiritEffects effects = new TemporarySpiritEffects();

    //TODO: Update sounds.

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

        if (bPlayer == null || !bPlayer.canBend(this) || CoreAbility.hasAbility(player, Levitation.class)) {
            return;
        }
        setFields();
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, player.getLocation().getDirection().multiply(Math.clamp(speed, 0, 3)))) return;
        start();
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
            if (System.currentTimeMillis() > getStartTime() + duration) {
                remove();
            } else {
                var velocity = player.getEyeLocation().getDirection().multiply(Math.clamp(speed, 0, 3));
                if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, velocity)) {
                    remove();
                    return;
                }
                GeneralMethods.setVelocity(this, player, velocity);
                if (getRunningTicks() % 5 == 0) {
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 0.3F, 5F);
                }
                com.projectsevenhavens.spirit.utilities.Methods.agilityTrail(player, this, 2);
                effects.maintain(player, PotionEffectType.RESISTANCE, 0);
            }
        }
    }

    @Override
    public void remove() {
        if (player != null) effects.release(player);
        bPlayer.addCooldown("LightSoar", cooldown);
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