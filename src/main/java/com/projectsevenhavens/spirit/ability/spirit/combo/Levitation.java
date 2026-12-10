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

    //TODO: Implement sounds.

    private Location origin;

    @Attribute("EnableAgilityMultiplier")
    private boolean doAgilityMultiplier;
    @Attribute("EnableLevitationMultiplier")
    private boolean doLevitationMultiplier;
    @Attribute("EnablePhaseMultiplier")
    private boolean doPhaseMultiplier;
    private boolean wasFlying, canFly, flightActive;
    private float flightSpeed;
    private double allowedHealthLoss, initialHealth, oldFlyspeed;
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

        if (!bPlayer.canBendIgnoreBinds(this) || CoreAbility.hasAbility(player, Levitation.class)) return;


        setFields();
        start();
        if (!isStarted() || isRemoved()) return;
        flightActive = true;
        Location lifted = origin.clone().add(0, .3, 0);
        if (!com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, lifted)
                && player.getWorld().rayTraceBlocks(player.getEyeLocation(), new org.bukkit.util.Vector(0, 1, 0), .3, org.bukkit.FluidCollisionMode.NEVER, true) == null) {
            player.teleport(lifted);
        }
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setFlySpeed(flightSpeed);
    }

    private void setFields() {
        //Config
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Combo.Levitation.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Combo.Levitation.Duration");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.Range");
        this.allowedHealthLoss = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.AllowedHealthLoss");
        this.doAgilityMultiplier = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Agility.Enabled");
        this.agilityMultiplier = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Agility.Multiplier");
        this.doPhaseMultiplier = false; //SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Phase.Enabled");
        this.phaseMultiplier = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Phase.Multiplier");
        this.doLevitationMultiplier = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Levitation.Enabled");
        this.levitationMultiplier = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Levitation.Multiplier");

        this.flightSpeed = (float) Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Levitation.FlightSpeed", .1), 0, 1);
        this.wasFlying = player.isFlying();
        this.canFly = player.getAllowFlight();
        this.origin = player.getLocation();
        this.initialHealth = player.getHealth();
        this.oldFlyspeed = player.getFlySpeed();
    }

    @Override
    public void progress() {
        if (!bPlayer.canBendIgnoreBinds(this) ||
                !player.isOnline() || player.isDead() || !origin.getWorld().equals(player.getWorld()) ||
                com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()) ||
                origin.distanceSquared(player.getLocation()) > Math.pow(Math.clamp(range, 0, 32), 2) ||
                (player.getHealth() < (initialHealth - allowedHealthLoss)) ||
                System.currentTimeMillis() > getStartTime() + Math.min(duration, 60000L)) {
            remove();
            return;
        }
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setFlySpeed(flightSpeed);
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
        if (!flightActive) { super.remove(); return; }
        flightActive = false;
        if (wasFlying) player.setAllowFlight(true);
        player.setFlying(wasFlying);
        player.setAllowFlight(canFly);
        player.setFlySpeed((float) oldFlyspeed);
        long duration = System.currentTimeMillis() - getStartTime();
        if (doAgilityMultiplier) {
            long agilityCooldown = (long) (duration * agilityMultiplier);
            bPlayer.addCooldown("Dash", agilityCooldown);
            bPlayer.addCooldown("Soar", agilityCooldown);
        }
        if (doPhaseMultiplier) {
            long phaseCooldown = (long) (duration * phaseMultiplier);
            bPlayer.addCooldown("Phase", phaseCooldown);
        }
        if (doLevitationMultiplier) {
            long levitationCooldown = (long) (duration * levitationMultiplier) + cooldown;
            bPlayer.addCooldown("Levitation", levitationCooldown);
        } else {
            bPlayer.addCooldown(this, cooldown);
        }
        super.remove();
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
        return player.getLocation();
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