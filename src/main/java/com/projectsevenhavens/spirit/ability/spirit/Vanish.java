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
import com.projectsevenhavens.ability.util.ChargeParticles;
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


    private boolean closing, blinking;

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

        if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, Vanish.class)
                || hasAbility(player, Levitation.class) || hasAbility(player, com.projectsevenhavens.spirit.ability.spirit.combo.Phase.class)
                || getAbilities(Vanish.class).size() >= 256) {
            return;
        }
        setFields();
        if (ownsCast() && beginSelection() && !ownsCast()) remove();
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
        return getName().equalsIgnoreCase(binds.get(inputSlot()));
    }

    public static void bindingChanged(Player player, int slot, String replacement) {
        Vanish active = getAbility(player, Vanish.class);
        if (active != null && active.inputSlot() == slot && !active.getName().equalsIgnoreCase(replacement)) active.remove();
    }

    public static void release(Player player) {
        Vanish active = getAbility(player, Vanish.class);
        if (active != null && !active.closing && !active.blinking) active.blinkAndClose();
    }

    @Override public boolean consumesSustainedStamina() { return isCharged; }

    @Override
    public void progress() {
        if (closing || blinking || isRemoved()) return;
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
        if (getRunningTicks() > 200) { remove(); return; }
        if (player.isSneaking()) {
            if (getRunningTicks() * 50L >= chargeTime) {
                if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
                isCharged = true;
                if (isRemoved() || !ownsCast()) { remove(); return; }
                if (removeFire) player.setFireTicks(0);
                // Steering begins on the charge-completion tick.
                hasChargedSequence();
            }
            else if (new Random().nextInt(Math.max(1, particleFrequency)) == 0) {
                double progress = ChargeParticles.progress(getRunningTicks() * 50L, chargeTime);
                double spread = .35 - .28 * progress;
                player.getWorld().spawnParticle(Particle.DRAGON_BREATH, player.getLocation().add(0, .5 + .5 * progress, 0),
                        1 + (int) (progress * 3), spread, .1, spread, 0, .09f);
            }
        } else if (!isCharged) {
            remove();
        }
    }

    private boolean expired() {
        return getRunningTicks() * 50L >= Math.min(duration, 5000L);
    }

    private void blinkAndClose() {
        if (blinking || closing || isRemoved()) return;
        blinking = true;
        try {
            if (!isCharged || !player.isOnline() || player.isDead() || !ownsCast()
                    || player.isInsideVehicle() || !player.getPassengers().isEmpty()
                    || !bPlayer.canBendIgnoreBindsCooldowns(this) || isRemoved()) return;
            double blinkRange = Math.min(range, 16);
            var config = SpiritModule.getConfig();
            if (config.getBoolean("Abilities.Spirits.Neutral.Vanish.DivideRange.Enabled")
                    && player.getHealth() < config.getDouble("Abilities.Spirits.Neutral.Vanish.DivideRange.HealthRequired")) {
                blinkRange /= Math.max(1, config.getInt("Abilities.Spirits.Neutral.Vanish.DivideRange.DivideFactor"));
            }
            if (Double.isFinite(blinkRange) && Methods.blink(player, this, blinkRange) && !isRemoved() && ownsCast()) {
                if (removeFire) player.setFireTicks(0);
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, .5F, .7F);
            }
        } finally {
            remove();
        }
    }

    private void hasChargedSequence() {
        if (!player.isSneaking() || expired()) { blinkAndClose(); return; }
        Location feet = player.getLocation();
        double driftRadius = Math.clamp(radius, 0, 16);
        if (origin.distanceSquared(feet) > driftRadius * driftRadius) {
            remove();
            return;
        }
        playEffects();
        if (isRemoved() || !ownsCast()) return;
        var motion = GeneralMethods.getBendingEye(player).getDirection().multiply(.5);
        GeneralMethods.tryDirectMotion(this, player, motion, (affected, actual) -> {
            if (affected != player || isRemoved() || !ownsCast() || !Double.isFinite(actual.lengthSquared())
                    || actual.lengthSquared() > .250001 || feet.distanceSquared(player.getLocation()) > .000001) return false;
            var next = feet.clone().add(actual);
            return origin.distanceSquared(next) <= driftRadius * driftRadius
                    && SpiritRelocation.canOccupy(this, player, feet.clone().add(actual.clone().multiply(.5)))
                    && SpiritRelocation.canOccupy(this, player, next)
                    && com.projectsevenhavens.airbending.AirMovementRoute.clear(this, player.getEyeLocation(), actual, .3)
                    && !isRemoved() && ownsCast();
        });
    }

    private void playEffects() {
        concealment.maintain(player);
        if (new Random().nextInt(Math.max(1, particleFrequency)) == 0) {
            Methods.playSpiritParticles(player, player.getLocation().add(0, 1, 0), 0.5, 0.5, 0.5, 0, 1);
        }
        effects.maintain(player, PotionEffectType.INVISIBILITY, 2);
        if (isRemoved()) { effects.release(player); return; }
        effects.maintain(player, PotionEffectType.FIRE_RESISTANCE, 0);
        if (isRemoved()) { effects.release(player); return; }
        if (applyInvis) {
            
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, .5F);
            Methods.animateVanish(player);
            applyInvis = false;
        }
    }

    @Override
    public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        try {
            concealment.release(player);
            effects.release(player);
            if (isCharged && player.isOnline() && !player.isDead() && player.getWorld() == origin.getWorld()) Methods.animateVanish(player);
        } finally {
            try {
                if (isCharged && isStarted()) bPlayer.addCooldown(this);
            } finally {
                super.remove();
            }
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
