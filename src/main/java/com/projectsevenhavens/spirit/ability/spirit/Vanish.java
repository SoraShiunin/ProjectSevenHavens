package com.projectsevenhavens.spirit.ability.spirit;

import java.util.Map;
import java.util.Random;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritConcealment;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;

public class Vanish extends SpiritAbility {
    private final TemporarySpiritEffects effects = new TemporarySpiritEffects();
    private final SpiritConcealment concealment = new SpiritConcealment();


    //TODO: Update sounds.

    private Location origin;
    private final int castSlot;

    private boolean applyInvis = true, isCharged, removeFire;
    private int particleFrequency;
    @Attribute(Attribute.CHARGE_DURATION)
    private long chargeTime;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    @Attribute(Attribute.RADIUS)
    private double radius;
    @Attribute(Attribute.RANGE)
    private double range;

    public Vanish(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;

        if (bPlayer == null || !bPlayer.canBend(this) || CoreAbility.hasAbility(player, Levitation.class)) {
            return;
        }
        setFields();
        if (ownsCast()) start(false);
    }

    private void setFields() {
        // Main configuration
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Vanish.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Vanish.Duration");
        this.chargeTime = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Vanish.ChargeTime");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Vanish.Radius");
        this.particleFrequency = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Vanish.ParticleFrequency");
        this.removeFire = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Vanish.RemoveFire");

        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Vanish.Range");

        this.origin = player.getLocation();
        this.isCharged = false;
    }

    private boolean ownsCast() {
        if (bPlayer == null || origin == null || origin.getWorld() != player.getWorld()) return false;
        // A temporary multi-ability overlay does not replace the original Vanish bind.
        final Map<Integer, String> saved = MultiAbilityManager.playerAbilities.get(player);
        final Map<Integer, String> binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !ownsCast() || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
            remove();
            return;
        }
        if (!isCharged) {
            this.chargingSequence();
        } else {
            this.hasChargedSequence();
        }
    }

    private void chargingSequence() {
        if (player.isSneaking()) {
            if (getRunningTicks() * 50L >= chargeTime) {
                if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
                isCharged = true;
                bPlayer.addCooldown(this);
                if (removeFire) player.setFireTicks(0);
                playEffects();
            }
            else if (new Random().nextInt(Math.max(1, particleFrequency)) == 0)
                player.getWorld().spawnParticle(Particle.DRAGON_BREATH, player.getLocation().add(0, 1, 0), 1, 0, 0, 0, 0,  0.09f);
        } else if (!isCharged) {
            remove();
        }
    }

    private void hasChargedSequence() {
        if (!player.isSneaking() || getRunningTicks() * 50L >= duration) {
            double blinkRange = range;
            var config = SpiritModule.getConfig();
            if (config.getBoolean("Abilities.Spirits.Neutral.Vanish.DivideRange.Enabled")
                    && player.getHealth() < config.getDouble("Abilities.Spirits.Neutral.Vanish.DivideRange.HealthRequired")) {
                blinkRange /= Math.max(1, config.getInt("Abilities.Spirits.Neutral.Vanish.DivideRange.DivideFactor"));
            }
            if (Methods.blink(player, this, blinkRange)) {
                if (removeFire) player.setFireTicks(0);
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, .5F, .7F);
            }
            remove();
            return;
        }

        Location feet = player.getLocation();
        double driftRadius = Math.clamp(radius, 0, 16);
        if (origin.distanceSquared(feet) > driftRadius * driftRadius) {
            remove();
            return;
        }
        playEffects();
        var motion = player.getEyeLocation().getDirection().multiply(.5);
        var next = feet.clone().add(motion);
        if (origin.distanceSquared(next) <= driftRadius * driftRadius
                && SpiritRelocation.canOccupy(this, player, feet.clone().add(motion.clone().multiply(.5)))
                && SpiritRelocation.canOccupy(this, player, next)
                && com.projectsevenhavens.airbending.AirMovementRoute.clear(this, player.getEyeLocation(), motion, .3)) {
            GeneralMethods.setVelocity(this, player, motion);
        }
    }

    private void playEffects() {
        concealment.maintain(player);
        if (new Random().nextInt(Math.max(1, particleFrequency)) == 0) {
            Methods.playSpiritParticles(player, player.getLocation().add(0, 1, 0), 0.5, 0.5, 0.5, 0, 1);
        }
        effects.maintain(player, PotionEffectType.INVISIBILITY, 2);
        effects.maintain(player, PotionEffectType.FIRE_RESISTANCE, 0);
        if (applyInvis) {
            
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, .5F);
            Methods.animateVanish(player);
            applyInvis = false;
        }
    }

    @Override
    public void remove() {
        concealment.release(player);
        effects.release(player);
        if (isCharged) Methods.animateVanish(player);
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
        return "Vanish";
    }

    @Override
    public String getAbilityType() {
        return MOBILITY;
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
        return true;
    }
}