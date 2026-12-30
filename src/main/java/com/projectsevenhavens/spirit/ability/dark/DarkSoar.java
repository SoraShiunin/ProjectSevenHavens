package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;

public class DarkSoar extends DarkAbility {

    private final int castSlot;
    private final World castWorld;

    private boolean closing;
    private final double[] motion = new double[7];

    @Attribute(Attribute.SPEED)
    private double speed;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;

    public DarkSoar(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();

        var gate1685 = BloodGate.DarkSoar_DarkSoar_gate1.observe(bPlayer == null);
        if (gate1685.probe == 2) gate1685 = gate1685.observe(bPlayer.canBend(this));
        if (gate1685.probe == 3) gate1685 = gate1685.observe(bPlayer.isOnCooldown("DarkSoar"));
        if (gate1685.probe == 4) gate1685 = gate1685.observe(CoreAbility.hasAbility(player, Levitation.class));
        if (gate1685.accept()) {
            return;
        }
        setFields();
        var aim = GeneralMethods.getBendingPosition(player).getDirection();
        BloodRules.demon_flight(aim.getX(), aim.getY(), aim.getZ(), speed, 0, duration, true, true, motion);
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player,
                new org.bukkit.util.Vector(motion[0], motion[1], motion[2]))) return;
        Methods.startAgility(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.DarkAgility.DarkSoar.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.DarkAgility.DarkSoar.Duration");
        this.speed = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.DarkAgility.DarkSoar.Speed");
    }

    private boolean ownsSoar() {
        if (bPlayer == null || castWorld == null || castWorld != player.getWorld()) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        var decision850 = BloodGate.DarkSoar_ownsSoar_decision1.observe(getName().equalsIgnoreCase(binds.get(castSlot)));
        if (decision850.probe == 2) decision850 = decision850.observe(bPlayer.canBendIgnoreBinds(this));
        return decision850.accept();
    }

    @Override
    public void progress() {
        var gate1686 = BloodGate.DarkSoar_progress_gate1.observe(player.isOnline());
        if (gate1686.probe == 2) gate1686 = gate1686.observe(player.isDead());
        if (gate1686.probe == 3) gate1686 = gate1686.observe(player.isSneaking());
        if (gate1686.probe == 4) gate1686 = gate1686.observe(ownsSoar());
        if (gate1686.accept()) {
            remove();
            return;
        }
        progressSoar();
    }

    private void progressSoar() {
        if (BloodGate.DarkSoar_sneakEdge.observe(player.isSneaking()).accept()) {
            var aim = GeneralMethods.getBendingEye(player).getDirection();
            int flight = BloodRules.demon_flight(aim.getX(), aim.getY(), aim.getZ(), speed, getRunningTicks(), duration, true, false, motion);
            if (flight == 0) {
                remove();
            } else {
                var velocity = new org.bukkit.util.Vector(motion[0], motion[1], motion[2]);
                if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, velocity)) {
                    remove();
                    return;
                }
                if (!GeneralMethods.tryDirectMotion(this, player, velocity, (affected, actual) ->
                        affected == player && !closing && player.isOnline() && !player.isDead() && player.isSneaking()
                                && ownsSoar() && com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, actual)
                                && !closing)) { remove(); return; }
                if (flight == 3) {
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, (float) motion[3], (float) motion[4]);
                }
                Methods.alternateSoarTrail(player, this);
            }
        }
    }

    @Override
    public void remove() {
        var gate1687 = BloodGate.DarkSoar_remove_gate1.observe(closing);
        if (gate1687.probe == 2) gate1687 = gate1687.observe(isRemoved());
        if (gate1687.accept()) return;
        closing = true;
        if (isStarted()) bPlayer.addCooldown("DarkSoar", cooldown);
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
        return "DarkAgility";
    }

    @Override
    public String getAbilityType() {
        return MOBILITY;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.DarkSoar.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.DarkSoar.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.DarkSoar.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.DarkSoar.isSneakAbility;
    }
}
