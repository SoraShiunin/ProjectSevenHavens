package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private final double[] motion = new double[3];

    private int plan(boolean preview) {
        return plan(preview, new int[4]);
    }

    private int plan(boolean preview, int[] steps) {
        Vector aim = GeneralMethods.getBendingEye(player).getDirection();
        return BloodRules.garden_motion(false, soaring, preview, preview ? 0 : getRunningTicks(), duration,
                power, aim.getX(), aim.getY(), aim.getZ(), motion, steps);
    }

    public Agility2(Player player, boolean soaring) {
        super(player);
        this.soaring = soaring;
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();
        var config = SpiritModule.getConfig();
        power = config.getDouble(PATH + (soaring ? "SoarSpeed" : "DashSpeed"), soaring ? .8 : 2);
        int[] timing = new int[1];
        cooldown = BloodRules.finalselfward_agility(config.getInt(PATH + "SoarDurationTicks", BloodTuning.Read_Agility2_SoarDurationTicks),
                config.getLong(PATH + (soaring ? "SoarCooldown" : "DashCooldown"), soaring ? 500 : 2000), timing);
        duration = timing[0];
        var gate1973 = BloodGate.Agility2_Agility2_gate1.observe(bPlayer == null);
        if (gate1973.probe == 2) gate1973 = gate1973.observe(bPlayer.canBend(this));
        if (gate1973.probe == 3) gate1973 = gate1973.observe(bPlayer.isOnCooldown(recovery()));
        if (gate1973.probe == 4) gate1973 = gate1973.observe(hasAbility(player, Levitation.class));
        if (gate1973.probe == 5) gate1973 = gate1973.observe(plan(true) == 0);
        if (gate1973.probe == 6) gate1973 = gate1973.observe(validRoute(velocity()));
        if (gate1973.accept()) return;
        committed = Methods.startAgility(this);
        var effectGate366 = BloodGate.Agility2_Agility2_effect1.observe(committed);
        if (effectGate366.probe == 2) effectGate366 = effectGate366.observe(soaring);
        if (effectGate366.accept()) progress();
    }

    private Vector velocity() {
        return new Vector(motion[0], motion[1], motion[2]);
    }

    private boolean validRoute(Vector velocity) {
        var policy = BloodGate.Agility2_validRoute;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> velocity.lengthSquared() > 0;
                case 2 -> GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
                case 3 -> Dash.clearRoute(this, player, velocity);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean ownsSoar() {
        if (bPlayer == null || castWorld == null || castWorld != player.getWorld()) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        var decision940 = BloodGate.Agility2_ownsSoar_decision1.observe(getName().equalsIgnoreCase(binds.get(castSlot)));
        if (decision940.probe == 2) decision940 = decision940.observe(bPlayer.canBendIgnoreBinds(this));
        return decision940.accept();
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
        int[] steps = new int[4];
        plan(false, steps);
        Vector velocity = velocity();
        for (int step : steps) {
            switch (step) {
                case 0 -> { return; }
                case 1 -> { remove(); return; }
                case 2 -> {
                    if (!validRoute(velocity)) { remove(); return; }
                }
                case 3 -> {
                    try {
                        bPlayer.addCooldown(DASH_RECOVERY, cooldown, false);
                        move(velocity);
                    } finally {
                        remove();
                    }
                    return;
                }
                case 4 -> {
                    if (!move(velocity)) { remove(); return; }
                }
                case 5 -> player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, .3f, 2f);
                case 6 -> Methods.alternateSoarTrail(player, this);
            }
        }
    }

    private String recovery() { return soaring ? SOAR_RECOVERY : DASH_RECOVERY; }

    @Override public void remove() {
        if (committed) {
            committed = false;
            if (soaring) bPlayer.addCooldown(SOAR_RECOVERY, cooldown, false);
        }
        super.remove();
    }

    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_Agility2_Enabled); }
    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.Agility2_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> soaring;
                case 2 -> committed;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Agility2"; }
    @Override public String getAbilityType() { return MOBILITY; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Agility2.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Agility2.isHarmlessAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Agility2.isExplosiveAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Agility2.isIgniteAbility; }
}
