package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.spirit.Dash;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;

public class LightDash extends LightAbility {

    private Location location;

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute("Distance")
    private double distance;

    public LightDash(Player player) {
        super(player);

        if (bPlayer == null || bPlayer.isOnCooldown("LightDash") || !bPlayer.canBend(this)
                || CoreAbility.hasAbility(player, Levitation.class)) {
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
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.LightAgility.LightDash.Cooldown");
        this.distance = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.LightAgility.LightDash.Distance");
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
            bPlayer.addCooldown("LightDash", cooldown);
            GeneralMethods.tryDirectMotion(this, player, motion, (affected, actual) ->
                    affected == player && !isRemoved() && player.isOnline() && !player.isDead()
                            && player.getWorld() == location.getWorld() && !CoreAbility.hasAbility(player, Levitation.class)
                            && com.projectsevenhavens.airbending.AirMovementRoute.permitted(this, player.getLocation(), actual)
                            && Dash.clearRoute(this, player, actual));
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
