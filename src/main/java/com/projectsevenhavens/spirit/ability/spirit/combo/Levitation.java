package com.projectsevenhavens.spirit.ability.spirit.combo;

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

        if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this) || CoreAbility.hasAbility(player, Levitation.class)
                || hasAbility(player, Phase.class) || hasAbility(player, com.projectsevenhavens.spirit.ability.spirit.Vanish.class)
                || getAbilities(Levitation.class).size() >= 256) return;
        setFields();
        if (!permitted(origin) || !Double.isFinite(range) || !Double.isFinite(allowedHealthLoss)) return;
        start();
        if (!isStarted() || isRemoved()) return;
        if (!live()) { remove(); return; }
        flight = new Phase.FlightLease(player, getName(), flightHandler, flightSpeed);
        Location lifted = origin.clone().add(0, .3, 0);
        if (!player.isInsideVehicle() && player.getPassengers().isEmpty() && permitted(lifted)
                && com.projectsevenhavens.spirit.utilities.SpiritRelocation.canOccupy(this, player, lifted)
                && com.projectsevenhavens.airbending.AirMovementRoute.clear(this, player.getEyeLocation(),
                        new org.bukkit.util.Vector(0, .3, 0), .3) && live()
                && player.getLocation().distanceSquared(origin) < .000001) player.teleport(lifted);
    }

    public static boolean permitsMove(Player player, Location destination) {
        Levitation levitation = getAbility(player, Levitation.class);
        return levitation == null || levitation.flight == null || levitation.permitted(destination);
    }

    private boolean permitted(Location point) {
        return point != null && point.getWorld() == origin.getWorld() && point.getWorld().getWorldBorder().isInside(point)
                && point.getY() >= point.getWorld().getMinHeight() && point.getY() + player.getHeight() <= point.getWorld().getMaxHeight()
                && point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                && !com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, point);
    }

    private boolean live() {
        return !closing && !isRemoved() && player.isOnline() && !player.isDead() && permitted(player.getLocation())
                && origin.distanceSquared(player.getLocation()) <= Math.pow(Math.clamp(range, 0, 32), 2)
                && player.getHealth() >= initialHealth - allowedHealthLoss
                && getRunningTicks() * 50L <= Math.min(duration, 60000L)
                && bPlayer.canBendIgnoreBindsCooldowns(this) && !isRemoved();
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

        this.flightSpeed = (float) Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.FlightSpeed", .1), 0, 1);
        this.origin = player.getLocation();
        this.initialHealth = player.getHealth();
    }

    @Override
    public void progress() {
        if (closing || isRemoved() || flight == null) return;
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
        if (closing || isRemoved()) return;
        closing = true;
        try {
            if (flight == null) return;
            flight.close();
            flight = null;
            long elapsed = getRunningTicks() * 50L;
            if (doAgilityMultiplier) {
                long recovery = Math.max(0L, (long)(elapsed * agilityMultiplier));
                bPlayer.addCooldown("Dash", recovery);
                bPlayer.addCooldown("Soar", recovery);
            }
            if (doPhaseMultiplier) bPlayer.addCooldown("Phase", Math.max(0L, (long)(elapsed * phaseMultiplier)));
            long recovery = doLevitationMultiplier ? (long)(elapsed * levitationMultiplier + cooldown) : cooldown;
            bPlayer.addCooldown(this, Math.max(0L, recovery));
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
        ArrayList<AbilityInformation> combo = new ArrayList<AbilityInformation>();
        combo.add(new ComboManager.AbilityInformation("Agility", ClickType.LEFT_CLICK));
        combo.add(new ComboManager.AbilityInformation("Agility", ClickType.SHIFT_DOWN));
        combo.add(new ComboManager.AbilityInformation("Vanish", ClickType.LEFT_CLICK));
        return combo;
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
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public boolean isIgniteAbility() {
        return false;
    }

    @Override
    public boolean isExplosiveAbility() {
        return false;
    }
}
