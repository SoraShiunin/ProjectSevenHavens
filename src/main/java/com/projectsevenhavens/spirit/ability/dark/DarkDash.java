package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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

        var gate1682 = BloodGate.DarkDash_DarkDash_gate1.observe(bPlayer == null);
        if (gate1682.probe == 2) gate1682 = gate1682.observe(bPlayer.canBend(this));
        if (gate1682.probe == 3) gate1682 = gate1682.observe(bPlayer.isOnCooldown("DarkDash"));
        if (gate1682.probe == 4) gate1682 = gate1682.observe(CoreAbility.hasAbility(player, Levitation.class));
        if (gate1682.accept()) {
            return;
        }

        setFields();
        var effectGate292 = BloodGate.DarkDash_DarkDash_effect1.observe(Dash.clearRoute(this, player, velocity()));
        if (effectGate292.probe == 2) effectGate292 = effectGate292.observe(Methods.startAgility(this));
        if (effectGate292.accept()) progress();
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

    private final double[] frame = new double[7];

    private Vector velocity() {
        Vector aim = GeneralMethods.getBendingEye(player).getDirection();
        BloodRules.demon_flight(aim.getX(), aim.getY(), aim.getZ(), distance, 0, 0, false, false, frame);
        return new Vector(frame[0], frame[1], frame[2]);
    }

    @Override
    public void progress() {
        if (isRemoved()) return;
        try {
            var gate1683 = BloodGate.DarkDash_progress_gate1.observe(player.isOnline());
            if (gate1683.probe == 2) gate1683 = gate1683.observe(player.isDead());
            if (gate1683.probe == 3) gate1683 = gate1683.observe(location.getWorld() != player.getWorld());
            if (gate1683.probe == 4) gate1683 = gate1683.observe(bPlayer.canBend(this));
            if (gate1683.accept()) return;
            Vector aim = GeneralMethods.getBendingEye(player).getDirection();
            long plan = BloodRules.darkdrive_dash(aim.getX(), aim.getY(), aim.getZ(), distance, frame);
            Vector motion = new Vector(frame[0], frame[1], frame[2]);
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.DARKDRIVE_OP_ROUTE -> { if (!Dash.clearRoute(this, player, motion)) return; }
                    case BloodRules.DARKDRIVE_OP_COOLDOWN -> bPlayer.addCooldown("DarkDash", cooldown);
                    case BloodRules.DARKDRIVE_OP_MOTION -> {
                        if (isRemoved() || !GeneralMethods.tryDirectMotion(this, player, motion, (affected, actual) ->
                                affected == player && selectedAtOrigin(location.getWorld()) && bPlayer.canBendIgnoreBindsCooldowns(this)
                                        && Dash.clearRoute(this, player, actual) && !isRemoved())) return;
                    }
                    case BloodRules.DARKDRIVE_OP_HURT -> location.getWorld().playSound(location,
                            Sound.ENTITY_ELDER_GUARDIAN_HURT, (float) frame[3], (float) frame[4]);
                    case BloodRules.DARKDRIVE_OP_SWEEP -> location.getWorld().playSound(location,
                            Sound.ENTITY_PLAYER_ATTACK_SWEEP, (float) frame[5], (float) frame[6]);
                    default -> throw new IllegalStateException("Unknown DarkDash action");
                }
            }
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
        return com.projectsevenhavens.util.BloodCatalog.DarkDash.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.DarkDash.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.DarkDash.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.DarkDash.isSneakAbility;
    }
}
