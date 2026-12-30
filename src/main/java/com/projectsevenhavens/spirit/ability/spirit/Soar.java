package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.util.Vector;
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
    private final int[] ownership = new int[6], tickChecks = new int[4], motionChecks = new int[8];

    //TODO: Update sounds.

    @Attribute(Attribute.SPEED)
    private double speed;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    private final double[] motion = new double[3];

    private int flight(boolean preview) {
        return flight(preview, new int[4]);
    }

    private int flight(boolean preview, int[] steps) {
        Vector aim = GeneralMethods.getBendingPosition(player).getDirection();
        return BloodRules.garden_motion(true, true, preview, preview ? 0 : getRunningTicks(), duration,
                speed, aim.getX(), aim.getY(), aim.getZ(), motion, steps);
    }

    private Vector velocity() { return new Vector(motion[0], motion[1], motion[2]); }

    public Soar(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : BloodRules.skyward_soar(bPlayer.getCurrentSlot(),
                ownership, tickChecks, motionChecks);
        castWorld = player == null ? null : player.getWorld();

        var gate2033 = BloodGate.Soar_Soar_gate1.observe(bPlayer == null);
        if (gate2033.probe == 2) gate2033 = gate2033.observe(bPlayer.canBend(this));
        if (gate2033.probe == 3) gate2033 = gate2033.observe(bPlayer.isOnCooldown("Soar"));
        if (gate2033.probe == 4) gate2033 = gate2033.observe(CoreAbility.hasAbility(player, Levitation.class));
        if (gate2033.accept()) {
            return;
        }
        setFields();
        var gate2034 = BloodGate.Soar_Soar_gate2.observe(flight(true) == 0);
        if (gate2034.probe == 2) gate2034 = gate2034.observe(Dash.clearRoute(this, player, velocity()));
        if (gate2034.accept()) return;
        Methods.startAgility(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Agility.Soar.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Agility.Soar.Duration");
        this.speed = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Agility.Soar.Speed");
    }

    private boolean ownsSelectedCast() {
        java.util.Map<Integer, String> binds = null;
        for (int i = 1; i < ownership.length; i++) {
            switch (ownership[i]) {
                case 1 -> {
                    if (bPlayer == null || castWorld == null || castWorld != player.getWorld()) return false;
                }
                case 2 -> {
                    if (bPlayer.getCurrentSlot() != ownership[0]) return false;
                }
                case 3 -> binds = MultiAbilityManager.playerAbilities.get(player);
                case 4 -> {
                    if (binds == null) binds = bPlayer.getAbilities();
                    if (!getName().equalsIgnoreCase(binds.get(castSlot))) return false;
                }
                case 5 -> { return bPlayer.canBendIgnoreBinds(this); }
                default -> { return false; }
            }
        }
        return false;
    }

    private boolean controlsFlight(int[] checks, org.bukkit.entity.Entity affected, Vector actual) {
        for (int check : checks) {
            boolean pass = switch (check) {
                case 1 -> player.isOnline();
                case 2 -> !player.isDead();
                case 3 -> player.isSneaking();
                case 4 -> ownsSelectedCast();
                case 5 -> affected == player;
                case 6 -> !isRemoved();
                case 7 -> Dash.clearRoute(this, player, actual);
                default -> false;
            };
            if (!pass) return false;
        }
        return true;
    }

    @Override
    public void progress() {
        if (controlsFlight(tickChecks, null, null)) progressSoar();
        else remove();
    }

    private void progressSoar() {
        if (BloodGate.Soar_sneakEdge.observe(player.isSneaking()).accept()) return;
        int[] steps = new int[4];
        flight(false, steps);
        var velocity = velocity();
        for (int step : steps) {
            switch (step) {
                case 0 -> { return; }
                case 1 -> { remove(); return; }
                case 2 -> {
                    if (!Dash.clearRoute(this, player, velocity)) { remove(); return; }
                }
                case 4 -> {
                    if (!GeneralMethods.tryDirectMotion(this, player, velocity, (affected, actual) ->
                            controlsFlight(motionChecks, affected, actual))) {
                        remove();
                        return;
                    }
                }
                case 5 -> player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 0.3F, 5F);
                case 6 -> Methods.agilityTrail(player, this, 2);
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
        return com.projectsevenhavens.util.BloodCatalog.Soar.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Soar.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Soar.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Soar.isSneakAbility;
    }
}
