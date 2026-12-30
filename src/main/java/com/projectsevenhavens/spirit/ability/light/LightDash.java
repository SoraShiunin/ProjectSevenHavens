package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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

        var gate1831 = BloodGate.LightDash_LightDash_gate1.observe(bPlayer == null);
        if (gate1831.probe == 2) gate1831 = gate1831.observe(bPlayer.isOnCooldown("LightDash"));
        if (gate1831.probe == 3) gate1831 = gate1831.observe(bPlayer.canBend(this));
        if (gate1831.probe == 4) gate1831 = gate1831.observe(CoreAbility.hasAbility(player, Levitation.class));
        if (gate1831.accept()) {
            return;
        }

        setFields();
        var effectGate326 = BloodGate.LightDash_LightDash_effect1.observe(dayPreview());
        if (effectGate326.probe == 2) effectGate326 = effectGate326.observe(Methods.startAgility(this));
        if (effectGate326.accept()) progress();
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

    private boolean dayPreview() {
        var preview = velocity();
        return preview != null && Dash.clearRoute(this, player, preview);
    }

    private Vector velocity() {
        Vector aim = GeneralMethods.getBendingEye(player).getDirection();
        double[] motion = {aim.getX(), aim.getY(), aim.getZ()};
        int action = BloodRules.day_motion(isStarted() ? 1 : 0, 0, 0, distance, motion);
        if (action < 0) return null;
        return new Vector(motion[0], motion[1], motion[2]);
    }

    @Override
    public void progress() {
        if (isRemoved()) return;
        try {
            var gate1832 = BloodGate.LightDash_progress_gate1.observe(player.isOnline());
            if (gate1832.probe == 2) gate1832 = gate1832.observe(player.isDead());
            if (gate1832.probe == 3) gate1832 = gate1832.observe(location.getWorld() != player.getWorld());
            if (gate1832.probe == 4) gate1832 = gate1832.observe(bPlayer.canBend(this));
            if (gate1832.accept()) return;
            Vector motion = velocity();
            var liveBranch565 = BloodGate.LightDash_progress_branch1.observe(motion == null);
            if (liveBranch565.probe == 2) liveBranch565 = liveBranch565.observe(Dash.clearRoute(this, player, motion));
            if (liveBranch565.accept()) return;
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
        return com.projectsevenhavens.util.BloodCatalog.LightDash.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightDash.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightDash.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightDash.isSneakAbility;
    }
}
