package com.projectsevenhavens.spirit.ability.spirit.combo;

import java.util.ArrayList;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.util.ClickType;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.TempSpectator;

public class Phase extends SpiritAbility implements ComboAbility {

    //TODO: Implement config for new variables. Variables are already made, just need the config paths.
    //TODO: Feature where flying through entities while phased could give the target and/or spirit effects (shivers, etc)
    //TODO: Update sounds.

    private Location origin;
    private boolean previousFlight, previousFlying;
    private float previousSpeed, flightSpeed;
    private int nextCrossing;
    private double wallReach;

    private boolean applyLevitationCD, applyVanishCD, isPhased, playEffects;
    private double multiplier, levitationMultiplier, vanishMultiplier;
    private int minHealth, range;
    private long cooldown, duration, time;

    public Phase(Player player) {
        super(player);

        if (!bPlayer.canBendIgnoreBinds(this))
            return;

        setFields();
        if (player.getHealth() < minHealth || hasAbility(player, Phase.class) || !allowed(origin))
            return;

        this.time = System.currentTimeMillis();
        start();
        if (!isStarted() || isRemoved()) return;
        previousFlight = player.getAllowFlight();
        previousFlying = player.isFlying();
        previousSpeed = player.getFlySpeed();
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setFlySpeed(flightSpeed);
        isPhased = true;
        phaseEffects.maintain(player, PotionEffectType.FIRE_RESISTANCE, 0);
        phaseEffects.maintain(player, PotionEffectType.INVISIBILITY, 0);
        concealment.maintain(player);
        player.getWorld().playSound(origin, org.bukkit.Sound.ENTITY_ENDERMAN_TELEPORT, .5f, .5f);
        playEffects();
    }

    private void setFields() {
        this.multiplier = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Combo.Phase.CooldownMultiplier");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Combo.Phase.Duration");
        this.range = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Combo.Phase.Range");
        this.minHealth = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Combo.Phase.MinHealth");
        this.applyVanishCD = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Combo.Phase.Vanish.ApplyCooldown");
        this.vanishMultiplier = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Combo.Phase.Vanish.CooldownMultiplier");

        applyLevitationCD = false; //Temporary workaround for a bending bug
        levitationMultiplier = 4;

        this.origin = player.getLocation();
        wallReach = Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Phase.WallReach", 4), 0, 6);
        flightSpeed = (float) Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Phase.FlightSpeed", .1), 0, 1);
        this.isPhased = false;
        this.playEffects = true;
    }

    @Override
    public void progress() {
        this.cooldown = (long) ((System.currentTimeMillis() - time) * multiplier);

        Location from = player.getLocation();
        if (!player.isOnline() || player.isDead() || !bPlayer.canBendIgnoreBinds(this) || !allowed(from)
                || player.getHealth() < minHealth || System.currentTimeMillis() - time > Math.min(duration, 15000L) || player.isSneaking()) {
            remove();
            return;
        }
        concealment.maintain(player);
        phaseEffects.maintain(player, PotionEffectType.FIRE_RESISTANCE, 0);
        phaseEffects.maintain(player, PotionEffectType.INVISIBILITY, 0);
        var input = player.getCurrentInput();
        if (getRunningTicks() < nextCrossing || !(input.isForward() || input.isBackward() || input.isLeft() || input.isRight() || input.isJump())) return;
        var aim = from.getDirection();
        boolean encounteredWall = false;
        for (double d = .25; d <= wallReach; d += .25) {
            Location next = from.clone().add(aim.clone().multiply(d));
            if (!allowed(next)) break;
            var bounds = player.getBoundingBox().shift(aim.clone().multiply(d));
            boolean solid = false;
            for (int x = (int)Math.floor(bounds.getMinX()); x <= (int)Math.floor(Math.nextDown(bounds.getMaxX())); x++)
                for (int z = (int)Math.floor(bounds.getMinZ()); z <= (int)Math.floor(Math.nextDown(bounds.getMaxZ())); z++) {
                    if (!next.getWorld().isChunkLoaded(x >> 4, z >> 4)) return;
                    for (int y = (int)Math.floor(bounds.getMinY()); y <= (int)Math.floor(Math.nextDown(bounds.getMaxY())); y++) {
                        var block = next.getWorld().getBlockAt(x,y,z);
                        if (com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return;
                        if (!block.isPassable()) solid = true;
                    }
                }
            if (solid) encounteredWall = true;
            else if (encounteredWall) {
                nextCrossing = (int)getRunningTicks() + 3;
                player.teleport(next);
                return;
            } else if (d >= .75) return;
        }
    }

    private final com.projectsevenhavens.spirit.utilities.SpiritConcealment concealment = new com.projectsevenhavens.spirit.utilities.SpiritConcealment();
    private final com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects phaseEffects = new com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects();

    private boolean allowed(Location point) {
        return origin.getWorld().equals(point.getWorld()) && origin.distanceSquared(point) <= Math.pow(Math.clamp(range, 0, 24), 2)
                && point.getWorld().getWorldBorder().isInside(point) && point.getY() >= point.getWorld().getMinHeight() && point.getY()+player.getHeight() < point.getWorld().getMaxHeight()
                && point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                && !com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, point);
    }
    @Override
    public void remove() {
        if (!isPhased) { super.remove(); return; }
        isPhased = false;
        if (previousFlying) player.setAllowFlight(true);
        player.setFlying(previousFlying);
        player.setAllowFlight(previousFlight);
        player.setFlySpeed(previousSpeed);
        if (player.isOnline() && !player.isDead()) playEffects();
        concealment.release(player);
        phaseEffects.release(player);

        // Cooldown calculations
        long duration = System.currentTimeMillis() - time;
        if (applyVanishCD) {
            long vanishCooldown = (long) (duration * vanishMultiplier);
            bPlayer.addCooldown("Vanish", vanishCooldown);
        }
        if (applyLevitationCD) {
            long levitationCooldown = (long) (duration * levitationMultiplier);
            bPlayer.addCooldown("Levitation", levitationCooldown);
        }
        bPlayer.addCooldown(this);
        super.remove();
    }

    private void playEffects() {
        Methods.spawnParticle(Particle.PORTAL, player.getLocation().add(0, 1, 0), 0, 0, 0, (int) 1.5F, 100);
        Methods.playSpiritParticles(player, player.getLocation().add(0, 1, 0), 1, 1, 1, 0, 20);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, -1);
        player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 20, 0));
        concealment.release(player);
        phaseEffects.release(player);
    }

    @Override
    public Object createNewComboInstance(Player player) {
        return new Phase(player);
    }

    @Override
    public ArrayList<AbilityInformation> getCombination() {
        ArrayList<AbilityInformation> combo = new ArrayList<AbilityInformation>();
        combo.add(new AbilityInformation("Vanish", ClickType.LEFT_CLICK));
        combo.add(new AbilityInformation("Vanish", ClickType.LEFT_CLICK));
        combo.add(new AbilityInformation("Possess", ClickType.LEFT_CLICK));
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
        return "Phase";
    }

    @Override
    public String getAbilityType() {
        return UTILITY;
    }

    @Override
    public boolean isExplosiveAbility() {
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
    public boolean isSneakAbility() {
        return false;
    }
}