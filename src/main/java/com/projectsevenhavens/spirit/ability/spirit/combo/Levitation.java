package com.projectsevenhavens.spirit.ability.spirit.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.ClickType;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;

public class Levitation extends SpiritAbility implements ComboAbility {


    private Location origin;

    @Attribute("EnableAgilityMultiplier")
    private boolean doAgilityMultiplier;
    @Attribute("EnableLevitationMultiplier")
    private boolean doLevitationMultiplier;
    @Attribute("EnablePhaseMultiplier")
    private boolean doPhaseMultiplier;
    private Phase.FlightLease flight;
    private boolean closing;
    private float flightSpeed;
    private double allowedHealthLoss, initialHealth;
    @Attribute("AgilityMultiplier")
    private double agilityMultiplier;
    @Attribute("LevitationMultiplier")
    private double levitationMultiplier;
    @Attribute("PhaseMultiplier")
    private double phaseMultiplier;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;

    public Levitation(Player player) {
        super(player);

        var decision968 = BloodGate.Levitation_Levitation_decision1.observe(bPlayer == null);
        if (decision968.probe == 2) decision968 = decision968.observe(bPlayer.canBendIgnoreBinds(this));
        if (decision968.probe == 3) decision968 = decision968.observe(CoreAbility.hasAbility(player, Levitation.class));
        if (decision968.probe == 4) decision968 = decision968.observe(hasAbility(player, Phase.class));
        if (decision968.probe == 5) decision968 = decision968.observe(hasAbility(player, com.projectsevenhavens.spirit.ability.spirit.Vanish.class));
        if (decision968.probe == 6) decision968 = decision968.observe(BloodTuning.Quota_LevitationCasts.admit(getAbilities(Levitation.class).size()));
        if (decision968.accept()) return;
        setFields();
        var gate2068 = BloodGate.Levitation_Levitation_gate1.observe(permitted(origin));
        if (gate2068.probe == 2) gate2068 = gate2068.observe(Double.isFinite(range));
        if (gate2068.probe == 3) gate2068 = gate2068.observe(Double.isFinite(allowedHealthLoss));
        if (gate2068.accept()) return;
        start();
        var gate2069 = BloodGate.Levitation_Levitation_gate2.observe(isStarted());
        if (gate2069.probe == 2) gate2069 = gate2069.observe(isRemoved());
        if (gate2069.accept()) return;
        if (!live()) { remove(); return; }
        flight = new Phase.FlightLease(player, getName(), flightHandler, flightSpeed);
        Location lifted = origin.clone().add(0, .3, 0);
        var liveBranch587 = BloodGate.Levitation_open_branch1.observe(player.isInsideVehicle());
        if (liveBranch587.probe == 2) liveBranch587 = liveBranch587.observe(player.getPassengers().isEmpty());
        if (liveBranch587.probe == 3) liveBranch587 = liveBranch587.observe(permitted(lifted));
        if (liveBranch587.probe == 4) liveBranch587 = liveBranch587.observe(com.projectsevenhavens.spirit.utilities.SpiritRelocation.canOccupy(this, player, lifted));
        if (liveBranch587.probe == 5) liveBranch587 = liveBranch587.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(this, player.getEyeLocation(),
                        new org.bukkit.util.Vector(0, .3, 0), .3));
        if (liveBranch587.probe == 6) liveBranch587 = liveBranch587.observe(live());
        if (liveBranch587.probe == 7) liveBranch587 = liveBranch587.observe(player.getLocation().distanceSquared(origin) < .000001);
        if (liveBranch587.accept()) player.teleport(lifted);
    }

    public static boolean permitsMove(Player player, Location destination) {
        Levitation levitation = getAbility(player, Levitation.class);
        var decision969 = BloodGate.Levitation_permitsMove_decision1.observe(levitation == null);
        if (decision969.probe == 2) decision969 = decision969.observe(levitation.flight == null);
        if (decision969.probe == 3) decision969 = decision969.observe(levitation.permitted(destination));
        return decision969.accept();
    }

    private boolean permitted(Location point) {
        var policy = BloodGate.Levitation_permitted;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> point != null;
                case 2 -> point.getWorld() == origin.getWorld();
                case 3 -> point.getWorld().getWorldBorder().isInside(point);
                case 4 -> point.getY() >= point.getWorld().getMinHeight();
                case 5 -> point.getY() + player.getHeight() <= point.getWorld().getMaxHeight();
                case 6 -> point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
                case 7 -> com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, point);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean live() {
        var decision970 = BloodGate.Levitation_live_decision1.observe(closing);
        if (decision970.probe == 2) decision970 = decision970.observe(isRemoved());
        if (decision970.probe == 3) decision970 = decision970.observe(player.isOnline());
        if (decision970.probe == 4) decision970 = decision970.observe(player.isDead());
        if (decision970.probe == 5) decision970 = decision970.observe(permitted(player.getLocation()));
        if (decision970.probe == 6) decision970 = decision970.observe(BloodRules.primal_levitate(getRunningTicks(), duration, origin.distanceSquared(player.getLocation()), range, player.getHealth(), initialHealth, allowedHealthLoss));
        if (decision970.probe == 7) decision970 = decision970.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (decision970.probe == 8) decision970 = decision970.observe(isRemoved());
        return decision970.accept();
    }

    private void setFields() {
        //Config
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Combo.Levitation.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Combo.Levitation.Duration");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.Range");
        this.allowedHealthLoss = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.AllowedHealthLoss");
        this.doAgilityMultiplier = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Agility.Enabled");
        this.agilityMultiplier = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Agility.Multiplier");
        this.doPhaseMultiplier = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Phase.Enabled");
        this.phaseMultiplier = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Phase.Multiplier");
        this.doLevitationMultiplier = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Levitation.Enabled");
        this.levitationMultiplier = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Levitation.Multiplier");

        this.flightSpeed = (float) Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.FlightSpeed", BloodTuning.Read_Spirits_Neutral_Combo_Levitation_FlightSpeed), BloodTuning.Rule_Levitation_Bounds_Abilities_Spirits_Neutral_Combo_Levitation_FlightSpeed_Min, BloodTuning.Rule_Levitation_Bounds_Abilities_Spirits_Neutral_Combo_Levitation_FlightSpeed_Max);
        this.origin = player.getLocation();
        this.initialHealth = player.getHealth();
    }

    @Override
    public void progress() {
        var gate2070 = BloodGate.Levitation_progress_gate1.observe(closing);
        if (gate2070.probe == 2) gate2070 = gate2070.observe(isRemoved());
        if (gate2070.probe == 3) gate2070 = gate2070.observe(flight == null);
        if (gate2070.accept()) return;
        if (!live()) { remove(); return; }
        flight.refresh();
        player.setFallDistance(0);
        this.playParticles();
    }

    private void playParticles() {
        Location location = player.getLocation().add(0, 1, 0);
        location.getWorld().spawnParticle(Particle.DRAGON_BREATH, location, 1, 0.3, 0.3, 0.3, .01, 1.0f);
        Methods.playSpiritParticles(player, location, 0.4, 0.6, 0.4, 0, 1);
    }

    @Override
    public void remove() {
        var gate2071 = BloodGate.Levitation_remove_gate1.observe(closing);
        if (gate2071.probe == 2) gate2071 = gate2071.observe(isRemoved());
        if (gate2071.accept()) return;
        closing = true;
        try {
            if (flight == null) return;
            flight.close();
            flight = null;
            long[] linked = new long[2];
            long recovery = BloodRules.ghosts_levitation(getRunningTicks() * 50L, cooldown, doLevitationMultiplier,
                    doAgilityMultiplier, doPhaseMultiplier, levitationMultiplier, agilityMultiplier, phaseMultiplier, linked);
            if (linked[0] >= 0) {
                bPlayer.addCooldown("Dash", linked[0]);
                bPlayer.addCooldown("Soar", linked[0]);
            }
            if (linked[1] >= 0) bPlayer.addCooldown("Phase", linked[1]);
            bPlayer.addCooldown(this, recovery);
        } finally {
            super.remove();
        }
    }

    @Override
    public Object createNewComboInstance(Player player) {
        return new Levitation(player);
    }

    @Override
    public ArrayList<ComboManager.AbilityInformation> getCombination() {
        return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
                com.projectsevenhavens.util.BloodRules.ASTRAL_OP_LEVITATION);
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return player == null ? null : player.getLocation();
    }

    @Override
    public String getName() {
        return "Levitation";
    }

    @Override
    public String getAbilityType() {
        return UTILITY;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Levitation.isSneakAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Levitation.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Levitation.isIgniteAbility;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Levitation.isExplosiveAbility;
    }
}
