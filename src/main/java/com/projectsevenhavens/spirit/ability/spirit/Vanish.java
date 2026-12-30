package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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


    private boolean closing, blinking;
    private final double[] veil = new double[6];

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

        var decision964 = BloodGate.Vanish_Vanish_decision1.observe(bPlayer == null);
        if (decision964.probe == 2) decision964 = decision964.observe(bPlayer.canBend(this));
        if (decision964.probe == 3) decision964 = decision964.observe(hasAbility(player, Vanish.class));
        if (decision964.probe == 4) decision964 = decision964.observe(hasAbility(player, Levitation.class));
        if (decision964.probe == 5) decision964 = decision964.observe(hasAbility(player, com.projectsevenhavens.spirit.ability.spirit.combo.Phase.class));
        if (decision964.probe == 6) decision964 = decision964.observe(BloodTuning.Quota_VanishCasts.admit(getAbilities(Vanish.class).size()));
        if (decision964.accept()) {
            return;
        }
        setFields();
        var effectGate385 = BloodGate.Vanish_Vanish_effect1.observe(ownsCast());
        if (effectGate385.probe == 2) effectGate385 = effectGate385.observe(beginSelection());
        if (effectGate385.probe == 3) effectGate385 = effectGate385.observe(ownsCast());
        if (effectGate385.accept()) remove();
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
        var effectGate386 = BloodGate.Vanish_bindingChanged_effect1.observe(active != null);
        if (effectGate386.probe == 2) effectGate386 = effectGate386.observe(active.inputSlot() == slot);
        if (effectGate386.probe == 3) effectGate386 = effectGate386.observe(active.getName().equalsIgnoreCase(replacement));
        if (effectGate386.accept()) active.remove();
    }

    public static void release(Player player) {
        Vanish active = getAbility(player, Vanish.class);
        var effectGate387 = BloodGate.Vanish_release_effect1.observe(active != null);
        if (effectGate387.probe == 2) effectGate387 = effectGate387.observe(active.closing);
        if (effectGate387.probe == 3) effectGate387 = effectGate387.observe(active.blinking);
        if (effectGate387.accept()) active.blinkAndClose();
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.Vanish_consumesSustainedStamina.observe(isCharged).accept(); }

    @Override
    public void progress() {
        var gate2052 = BloodGate.Vanish_progress_gate1.observe(closing);
        if (gate2052.probe == 2) gate2052 = gate2052.observe(blinking);
        if (gate2052.probe == 3) gate2052 = gate2052.observe(isRemoved());
        if (gate2052.accept()) return;
        var gate2053 = BloodGate.Vanish_progress_gate2.observe(player.isOnline());
        if (gate2053.probe == 2) gate2053 = gate2053.observe(player.isDead());
        if (gate2053.probe == 3) gate2053 = gate2053.observe(ownsCast());
        if (gate2053.probe == 4) gate2053 = gate2053.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate2053.accept()) {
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
        double[] frame = new double[4];
        int charge = BloodRules.cyclones_charge(getRunningTicks(), chargeTime, player.isSneaking(), particleFrequency, frame);
        if (charge < 0) { remove(); return; }
        if (charge == 1) {
            if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
            isCharged = true;
            int arrival = BloodRules.cyclones_arrival(false, !isRemoved() && ownsCast(), removeFire);
            if (arrival < 0) { remove(); return; }
            if ((arrival & 4) != 0) player.setFireTicks(0);
            // Steering begins on the charge-completion tick.
            hasChargedSequence();
        } else if (new Random().nextInt((int) frame[0]) == 0) {
            player.getWorld().spawnParticle(Particle.DRAGON_BREATH, player.getLocation().add(0, frame[2], 0),
                    (int) frame[3], frame[1], .1, frame[1], 0, .09f);
        }
    }

    private void blinkAndClose() {
        var gate2054 = BloodGate.Vanish_blinkAndClose_gate1.observe(blinking);
        if (gate2054.probe == 2) gate2054 = gate2054.observe(closing);
        if (gate2054.probe == 3) gate2054 = gate2054.observe(isRemoved());
        if (gate2054.accept()) return;
        blinking = true;
        try {
            var gate2055 = BloodGate.Vanish_blinkAndClose_gate2.observe(isCharged);
            if (gate2055.probe == 2) gate2055 = gate2055.observe(player.isOnline());
            if (gate2055.probe == 3) gate2055 = gate2055.observe(player.isDead());
            if (gate2055.probe == 4) gate2055 = gate2055.observe(ownsCast());
            if (gate2055.probe == 5) gate2055 = gate2055.observe(player.isInsideVehicle());
            if (gate2055.probe == 6) gate2055 = gate2055.observe(player.getPassengers().isEmpty());
            if (gate2055.probe == 7) gate2055 = gate2055.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
            if (gate2055.probe == 8) gate2055 = gate2055.observe(isRemoved());
            if (gate2055.accept()) return;
            var config = SpiritModule.getConfig();
            String path = "Abilities.Spirits.Neutral.Vanish.DivideRange.";
            boolean divide = config.getBoolean(path + "Enabled");
            double blinkRange = BloodRules.primal_blink(range, divide, player.getHealth(),
                    config.getDouble(path + "HealthRequired"), config.getInt(path + "DivideFactor"));
            int arrival = BloodRules.cyclones_arrival(true, Double.isFinite(blinkRange)
                    && Methods.blink(player, this, blinkRange) && !isRemoved() && ownsCast(), removeFire);
            var gate2056 = BloodGate.Vanish_blinkAndClose_gate3.observe(arrival >= 0);
            if (gate2056.probe == 2) gate2056 = gate2056.observe((arrival & 2) != 0);
            if (gate2056.accept()) {
                if ((arrival & 4) != 0) player.setFireTicks(0);
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, .5F, .7F);
            }
        } finally {
            remove();
        }
    }

    private void hasChargedSequence() {
        if (BloodRules.primal_vanish(getRunningTicks(), duration, player.isSneaking())) { blinkAndClose(); return; }
        Location feet = player.getLocation();
        double[] frame = veil;
        if (!BloodRules.cyclones_veil(radius, origin.distanceSquared(feet), particleFrequency, frame)) {
            remove();
            return;
        }
        double driftRadius = frame[0];
        playEffects();
        var gate2057 = BloodGate.Vanish_hasChargedSequence_gate1.observe(isRemoved());
        if (gate2057.probe == 2) gate2057 = gate2057.observe(ownsCast());
        if (gate2057.accept()) return;
        var motion = GeneralMethods.getBendingEye(player).getDirection().multiply(frame[4]);
        GeneralMethods.tryDirectMotion(this, player, motion, (affected, actual) -> {
            var gate2058 = BloodGate.Vanish_hasChargedSequence_gate2.observe(affected != player);
            if (gate2058.probe == 2) gate2058 = gate2058.observe(isRemoved());
            if (gate2058.probe == 3) gate2058 = gate2058.observe(ownsCast());
            if (gate2058.accept()) return false;
            var next = feet.clone().add(actual);
            double[] midpoint = new double[3];
            var decision965 = BloodGate.Vanish_hasChargedSequence_decision1.observe(BloodRules.cyclones_drift(actual.getX(), actual.getY(), actual.getZ(), feet.distanceSquared(player.getLocation()), origin.distanceSquared(next), driftRadius, midpoint));
            if (decision965.probe == 2) decision965 = decision965.observe(SpiritRelocation.canOccupy(this, player, feet.clone().add(midpoint[0], midpoint[1], midpoint[2])));
            if (decision965.probe == 3) decision965 = decision965.observe(SpiritRelocation.canOccupy(this, player, next));
            if (decision965.probe == 4) decision965 = decision965.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(this, player.getEyeLocation(), actual, frame[5]));
            if (decision965.probe == 5) decision965 = decision965.observe(isRemoved());
            if (decision965.probe == 6) decision965 = decision965.observe(ownsCast());
            return decision965.accept();
        });
    }

    private void playEffects() {
        double[] frame = veil;
        concealment.maintain(player);
        if (new Random().nextInt((int) frame[1]) == 0) {
            Methods.playSpiritParticles(player, player.getLocation().add(0, 1, 0), 0.5, 0.5, 0.5, 0, 1);
        }
        effects.maintain(player, PotionEffectType.INVISIBILITY, (int) frame[2]);
        if (isRemoved()) { effects.release(player); return; }
        effects.maintain(player, PotionEffectType.FIRE_RESISTANCE, (int) frame[3]);
        if (isRemoved()) { effects.release(player); return; }
        if (applyInvis) {
            
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, .5F);
            Methods.animateVanish(player);
            applyInvis = false;
        }
    }

    @Override
    public void remove() {
        var gate2059 = BloodGate.Vanish_remove_gate1.observe(closing);
        if (gate2059.probe == 2) gate2059 = gate2059.observe(isRemoved());
        if (gate2059.accept()) return;
        closing = true;
        try {
            concealment.release(player);
            effects.release(player);
            var effectGate388 = BloodGate.Vanish_remove_effect1.observe(isCharged);
            if (effectGate388.probe == 2) effectGate388 = effectGate388.observe(player.isOnline());
            if (effectGate388.probe == 3) effectGate388 = effectGate388.observe(player.isDead());
            if (effectGate388.probe == 4) effectGate388 = effectGate388.observe(player.getWorld() == origin.getWorld());
            if (effectGate388.accept()) Methods.animateVanish(player);
        } finally {
            try {
                var effectGate389 = BloodGate.Vanish_remove_effect2.observe(isCharged);
                if (effectGate389.probe == 2) effectGate389 = effectGate389.observe(isStarted());
                if (effectGate389.accept()) bPlayer.addCooldown(this);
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
        return com.projectsevenhavens.util.BloodCatalog.Vanish.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Vanish.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Vanish.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Vanish.isSneakAbility;
    }
}
