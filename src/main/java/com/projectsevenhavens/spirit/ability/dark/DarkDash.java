package com.projectsevenhavens.spirit.ability.dark;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.spirit.Dash;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;

public class DarkDash extends DarkAbility {

    private Location location;

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute("Distance")
    private double distance;

    public DarkDash(Player player) {
        super(player);

        if (bPlayer == null || !bPlayer.canBend(this) || bPlayer.isOnCooldown("DarkDash") || CoreAbility.hasAbility(player, Levitation.class)) {
            return;
        }

        setFields();
        if (Dash.clearRoute(this, player, velocity()) && Methods.startAgility(this)) progress();
    }

    @Override
    public String getAbilityType() {
        return MOBILITY;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.DarkAgility.DarkDash.Cooldown");
        this.distance = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.DarkAgility.DarkDash.Distance");
        this.location = player.getLocation();
    }

    private Vector velocity() {
        return GeneralMethods.getBendingEye(player).getDirection().multiply(Math.clamp(distance, 0, 3));
    }

    @Override
    public void progress() {
        if (isRemoved()) return;
        try {
            if (!player.isOnline() || player.isDead() || location.getWorld() != player.getWorld() || !bPlayer.canBend(this)) return;
            Vector motion = velocity();
            if (!Dash.clearRoute(this, player, motion)) return;
            bPlayer.addCooldown("DarkDash", cooldown);
            if (isRemoved() || !GeneralMethods.tryDirectMotion(this, player, motion, (affected, actual) ->
                    affected == player && selectedAtOrigin(location.getWorld()) && bPlayer.canBendIgnoreBindsCooldowns(this)
                            && Dash.clearRoute(this, player, actual) && !isRemoved())) return;
            location.getWorld().playSound(location, Sound.ENTITY_ELDER_GUARDIAN_HURT, 1.5F, 0.5F);
            location.getWorld().playSound(location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.3F, 0.5F);
        } finally {
            remove();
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
        return "DarkAgility";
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
