package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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

        var gate1866 = BloodGate.LightSoar_LightSoar_gate1.observe(bPlayer == null);
        if (gate1866.probe == 2) gate1866 = gate1866.observe(bPlayer.isOnCooldown("LightSoar"));
        if (gate1866.probe == 3) gate1866 = gate1866.observe(bPlayer.canBend(this));
        if (gate1866.probe == 4) gate1866 = gate1866.observe(CoreAbility.hasAbility(player, Levitation.class));
        if (gate1866.accept()) {
            return;
        }
        setFields();
        var aim = GeneralMethods.getBendingPosition(player).getDirection();
        double[] motion = {aim.getX(), aim.getY(), aim.getZ()};
        if (BloodRules.day_motion(0, 0, 0, speed, motion) < 0) return;
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player,
                new org.bukkit.util.Vector(motion[0], motion[1], motion[2]))) return;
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
        var decision899 = BloodGate.LightSoar_ownsSoar_decision1.observe(getName().equalsIgnoreCase(binds.get(castSlot)));
        if (decision899.probe == 2) decision899 = decision899.observe(bPlayer.canBendIgnoreBinds(this));
        return decision899.accept();
    }

    @Override
    public void progress() {
        var gate1867 = BloodGate.LightSoar_progress_gate1.observe(player.isOnline());
        if (gate1867.probe == 2) gate1867 = gate1867.observe(player.isDead());
        if (gate1867.probe == 3) gate1867 = gate1867.observe(player.isSneaking());
        if (gate1867.probe == 4) gate1867 = gate1867.observe(ownsSoar());
        if (gate1867.accept()) {
            remove();
            return;
        }
        progressSoar();
    }

    private void progressSoar() {
        if (BloodGate.LightSoar_sneakEdge.observe(player.isSneaking()).accept()) {
            long age = getRunningTicks();
            var aim = GeneralMethods.getBendingEye(player).getDirection();
            double[] motion = {aim.getX(), aim.getY(), aim.getZ()};
            int phase = BloodRules.day_motion(2, age, duration, speed, motion);
            if (phase < 0) {
                remove();
            } else {
                var velocity = new org.bukkit.util.Vector(motion[0], motion[1], motion[2]);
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
                if ((phase & 8) != 0) {
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 0.3F, 2F);
                }
                if ((phase & 2) != 0) Methods.alternateSoarTrail(player, this);
                var effectGate339 = BloodGate.LightSoar_progressSoar_effect1.observe((phase & 4) != 0);
                if (effectGate339.probe == 2) effectGate339 = effectGate339.observe(isRemoved());
                if (effectGate339.accept()) SpiritBuffs.maintain(player, this, PotionEffectType.RESISTANCE, 0);
            }
        }
    }

    @Override
    public void remove() {
        var gate1868 = BloodGate.LightSoar_remove_gate1.observe(closing);
        if (gate1868.probe == 2) gate1868 = gate1868.observe(isRemoved());
        if (gate1868.accept()) return;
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
        return com.projectsevenhavens.util.BloodCatalog.LightSoar.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightSoar.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightSoar.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightSoar.isSneakAbility;
    }
}
