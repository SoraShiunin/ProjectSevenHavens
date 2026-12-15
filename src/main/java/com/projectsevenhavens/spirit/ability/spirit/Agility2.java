package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** The separate Wilds velocity-based dash and steerable flight. */
public final class Agility2 extends SpiritAbility {
    private static final String PATH = "Abilities.Spirits.Neutral.Agility2.";
    private static final String DASH_RECOVERY = "Agility2Dash", SOAR_RECOVERY = "Agility2Soar";

    private final boolean soaring;
    private final int castSlot;
    private final World castWorld;
    private final int duration;
    @Attribute(Attribute.SPEED)
    private double power;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    private boolean committed;

    public Agility2(Player player, boolean soaring) {
        super(player);
        this.soaring = soaring;
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();
        var config = SpiritModule.getConfig();
        power = config.getDouble(PATH + (soaring ? "SoarSpeed" : "DashSpeed"), soaring ? .8 : 2);
        duration = Math.clamp(config.getInt(PATH + "SoarDurationTicks", 400), 1, 1200);
        cooldown = Math.clamp(config.getLong(PATH + (soaring ? "SoarCooldown" : "DashCooldown"), soaring ? 500 : 2000), 0, 60_000);
        if (bPlayer == null || !bPlayer.canBend(this) || bPlayer.isOnCooldown(recovery())
                || hasAbility(player, Levitation.class)
                || !validRoute(velocity())) return;
        committed = Methods.startAgility(this);
        if (committed && !soaring) progress();
    }

    private Vector velocity() {
        return GeneralMethods.getBendingEye(player).getDirection().multiply(Double.isFinite(power) ? Math.clamp(power, 0, 3) : 0);
    }

    private boolean validRoute(Vector velocity) {
        return velocity.lengthSquared() > 0 && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
                && Dash.clearRoute(this, player, velocity);
    }

    private boolean ownsSoar() {
        if (bPlayer == null || castWorld == null || castWorld != player.getWorld()) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot)) && bPlayer.canBendIgnoreBinds(this);
    }

    private boolean controlsMotion() {
        return committed && !isRemoved() && player.isOnline() && !player.isDead() && player.getWorld() == castWorld
                && (soaring ? ownsSoar() && player.isSneaking() && getRunningTicks() <= duration
                            : selectedAtOrigin(castWorld) && bPlayer.canBend(this));
    }

    private boolean move(Vector velocity) {
        return !isRemoved() && GeneralMethods.tryDirectMotion(this, player, velocity,
                (affected, actual) -> affected == player && controlsMotion() && validRoute(actual) && !isRemoved());
    }

    @Override public void progress() {
        if (!controlsMotion()) {
            remove();
            return;
        }
        Vector velocity = velocity();
        if (!validRoute(velocity)) {
            remove();
            return;
        }
        if (!soaring) {
            try {
                bPlayer.addCooldown(DASH_RECOVERY, cooldown, false);
                move(velocity);
            } finally {
                remove();
            }
            return;
        }
        if (!move(velocity)) {
            remove();
            return;
        }
        if (getRunningTicks() % 5 == 0) {
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, .3f, 2f);
        }
        Methods.alternateSoarTrail(player, this);
    }

    private String recovery() { return soaring ? SOAR_RECOVERY : DASH_RECOVERY; }

    @Override public void remove() {
        if (committed) {
            committed = false;
            if (soaring) bPlayer.addCooldown(SOAR_RECOVERY, cooldown, false);
        }
        super.remove();
    }

    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public boolean consumesSustainedStamina() { return soaring && committed; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Agility2"; }
    @Override public String getAbilityType() { return MOBILITY; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
}
