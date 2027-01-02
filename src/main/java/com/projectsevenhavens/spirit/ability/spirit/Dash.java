package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirMovementRoute.Clearance;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;

public class Dash extends SpiritAbility {

    private final int castSlot;
    private final World castWorld;

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute("Distance")
    private double distance;
    private final double[] motion = new double[3];

    private Vector dashMotion(boolean preview) {
        Vector aim = (preview ? GeneralMethods.getBendingPosition(player) : player.getLocation()).getDirection();
        BloodRules.shade_agility(0, preview, 0, 0, distance, aim.getX(), aim.getY(), aim.getZ(), motion);
        return new Vector(motion[0], motion[1], motion[2]);
    }

    public Dash(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();

        var gate1982 = BloodGate.Dash_Dash_gate1.observe(bPlayer == null);
        if (gate1982.probe == 2) gate1982 = gate1982.observe(bPlayer.canBend(this));
        if (gate1982.probe == 3) gate1982 = gate1982.observe(bPlayer.isOnCooldown("Dash"));
        if (gate1982.probe == 4) gate1982 = gate1982.observe(CoreAbility.hasAbility(player, Levitation.class));
        if (gate1982.accept()) {
            return;
        }

        setFields();
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, dashMotion(true))) return;
        //Even though this is just a dash ability, we do it via start() so that attribute modifiers can work
        Methods.startAgility(this);

    }

    @Override
    public String getAbilityType() {
        return MOBILITY;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Agility.Dash.Cooldown");
        this.distance = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Agility.Dash.Distance");
    }

    private boolean ownsSelectedCast() {
        var gate1983 = BloodGate.Dash_ownsSelectedCast_gate1.observe(bPlayer == null);
        if (gate1983.probe == 2) gate1983 = gate1983.observe(castWorld == null);
        if (gate1983.probe == 3) gate1983 = gate1983.observe(castWorld != player.getWorld());
        if (gate1983.probe == 4) gate1983 = gate1983.observe(bPlayer.getCurrentSlot() + 1 != castSlot);
        if (gate1983.accept()) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        var decision946 = BloodGate.Dash_ownsSelectedCast_decision1.observe(getName().equalsIgnoreCase(binds.get(castSlot)));
        if (decision946.probe == 2) decision946 = decision946.observe(bPlayer.canBendIgnoreBinds(this));
        return decision946.accept();
    }

    @Override
    public void progress() {
        var gate1984 = BloodGate.Dash_progress_gate1.observe(player.isOnline());
        if (gate1984.probe == 2) gate1984 = gate1984.observe(player.isDead());
        if (gate1984.probe == 3) gate1984 = gate1984.observe(ownsSelectedCast());
        if (gate1984.accept()) {
            remove();
            return;
        }
        Vector velocity = dashMotion(false);
        if (!clearRoute(this, player, velocity)) {
            super.remove();
            return;
        }
        progressDash(velocity);
    }

    public static boolean clearRoute(SpiritAbility ability, Player player, Vector velocity) {
        return clearance(ability, player, velocity) == Clearance.CLEAR;
    }

    public static Clearance clearance(SpiritAbility ability, Player player, Vector velocity) {
        var gate1985 = BloodGate.Dash_clearRoute_gate1.observe(Double.isFinite(velocity.lengthSquared()));
        if (gate1985.probe == 2) gate1985 = gate1985.observe(velocity.lengthSquared() < 1e-8);
        if (gate1985.accept()) return Clearance.DENIED;
        Location feet = player.getLocation();
        if (!AirMovementRoute.permitted(ability, feet, velocity)) return Clearance.DENIED;
        Clearance eyes = AirMovementRoute.clearance(ability, player.getEyeLocation(), velocity, .25);
        if (eyes != Clearance.CLEAR) return eyes;
        // Keep the bottom of the sweep above the supporting block when launching horizontally.
        return AirMovementRoute.clearance(ability, feet.add(0, .300001, 0), velocity, .3);
    }

    private void progressDash(Vector velocity) {
        bPlayer.addCooldown("Dash", cooldown);
        if (isRemoved() || !GeneralMethods.tryDirectMotion(this, player, velocity, (affected, actual) ->
                affected == player && !isRemoved() && player.isOnline() && !player.isDead() && ownsSelectedCast()
                        && clearRoute(this, player, actual) && !isRemoved())) {
            remove();
            return;
        }
        Location location = player.getLocation();
        location.getWorld().playSound(location, Sound.ENTITY_ELDER_GUARDIAN_HURT, 1.5F, 0.5F);
        location.getWorld().playSound(location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.3F, 0.5F);
        Methods.agilityTrail(player, this, 10);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 7));
        remove();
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
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Dash.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Dash.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Dash.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Dash.isSneakAbility;
    }
}
