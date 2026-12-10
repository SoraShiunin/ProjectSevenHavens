package com.projectsevenhavens.spirit.ability.spirit;

import java.util.Random;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritConcealment;

public class Vanish extends SpiritAbility {
    private final TemporarySpiritEffects effects = new TemporarySpiritEffects();
    private final SpiritConcealment concealment = new SpiritConcealment();


    //TODO: Update sounds.

    private Location origin;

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

        if (!bPlayer.canBend(this) || CoreAbility.hasAbility(player, Levitation.class)) {
            return;
        }
        setFields();
        start(false);
    }

    private void setFields() {
        // Main configuration
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Vanish.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Vanish.Duration");
        this.chargeTime = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Vanish.ChargeTime");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Vanish.Radius");
        this.particleFrequency = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Vanish.ParticleFrequency");
        this.removeFire = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Vanish.RemoveFire");

        // DivideRange configuration
        boolean doHalfEffect = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Vanish.DivideRange.Enabled");
        double healthReq = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Vanish.DivideRange.HealthRequired");
        int divideFactor = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Vanish.DivideRange.DivideFactor");

        // Health logic
        if (doHalfEffect && player.getHealth() < healthReq) {
            this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Vanish.Range") / Math.max(1, divideFactor);
        } else {
            this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Vanish.Range");
        }

        this.origin = player.getLocation();
        this.isCharged = false;
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || origin.getWorld() != player.getWorld() || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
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
            if (System.currentTimeMillis() > getStartTime() + chargeTime) {
                if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
                isCharged = true;
                bPlayer.addCooldown(this);
                playEffects();
            }
            else if (new Random().nextInt(Math.max(1, particleFrequency)) == 0)
                player.getWorld().spawnParticle(Particle.DRAGON_BREATH, player.getLocation().add(0, 1, 0), 1, 0, 0, 0, 0,  0.09f);
        } else if (!isCharged) {
            remove();
        }
    }

    private void hasChargedSequence() {
        if (player.isSneaking()) {
            playEffects();

            if (origin.getWorld() != player.getWorld() || (origin.distanceSquared(player.getLocation()) > radius * radius) || (System.currentTimeMillis() > getStartTime() + duration)) {
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, .5F);
                remove();
            }
        } else {
            if (!Methods.blink(player, this, range)) { remove(); return; }
            player.setFireTicks(0);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, .5F);
            player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 20, 0)); 
            remove();
        }
        if (removeFire) {
            player.setFireTicks(-1);
        }
    }

    private void playEffects() {
        concealment.maintain(player);
        if (new Random().nextInt(Math.max(1, particleFrequency)) == 0) {
            Methods.playSpiritParticles(player, player.getLocation().add(0, 1, 0), 0.5, 0.5, 0.5, 0, 1);
        }
        effects.maintain(player, PotionEffectType.INVISIBILITY, 2);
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