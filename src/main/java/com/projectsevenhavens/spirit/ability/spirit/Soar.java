package com.projectsevenhavens.spirit.ability.spirit;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;

public class Soar extends SpiritAbility {

    private final int castSlot;
    private final World castWorld;

    //TODO: Update sounds.

    @Attribute(Attribute.SPEED)
    private double speed;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;

    public Soar(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();

        if (bPlayer == null || !bPlayer.canBend(this) || bPlayer.isOnCooldown("Soar") || CoreAbility.hasAbility(player, Levitation.class)) {
            return;
        }
        setFields();
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, GeneralMethods.getBendingPosition(player).getDirection().multiply(Math.clamp(speed, 0, 3)))) return;
        Methods.startAgility(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Agility.Soar.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Agility.Soar.Duration");
        this.speed = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Agility.Soar.Speed");
    }

    private boolean ownsSelectedCast() {
        if (bPlayer == null || castWorld == null || castWorld != player.getWorld() || bPlayer.getCurrentSlot() + 1 != castSlot) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot)) && bPlayer.canBendIgnoreBinds(this);
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !player.isSneaking() || !ownsSelectedCast()) {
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
                var velocity = GeneralMethods.getBendingPosition(player).getDirection().multiply(Math.clamp(speed, 0, 3));
                if (!Dash.clearRoute(this, player, velocity)
                        || !GeneralMethods.tryDirectMotion(this, player, velocity, (affected, actual) ->
                            affected == player && !isRemoved() && player.isOnline() && !player.isDead()
                                    && player.isSneaking() && ownsSelectedCast()
                                    && Dash.clearRoute(this, player, actual) && !isRemoved())) {
                    remove();
                    return;
                }
                if (getRunningTicks() % 5 == 0) {
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 0.3F, 5F);
                }
                Methods.agilityTrail(player, this, 2);
            }
        }
    }

    @Override
    public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (isStarted()) bPlayer.addCooldown("Soar", cooldown);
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
        return "Agility";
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
