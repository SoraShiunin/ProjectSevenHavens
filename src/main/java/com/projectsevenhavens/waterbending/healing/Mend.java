package com.projectsevenhavens.waterbending.healing;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.waterbending.WaterPace;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.HealingAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.concurrent.ThreadLocalRandom;

/** Atmospheric self-healing with a held charge and a Hunger cost on release. */
public final class Mend extends HealingAbility {
    private static final String CONFIG = "Abilities.Water.Mend.";

    private static final java.util.Set<java.util.UUID> STARTING = new java.util.HashSet<>();
    private final long chargeTicks;
    private final int durationTicks;
    private final int healingAmplifier;
    private final int hungerAmplifier;
    private final long cooldown;
    private final World castingWorld;
    private final int startingSlot;
    private boolean charged;
    private boolean releasing;
    private double radius = 1.75;
    private double angle;

    public Mend(final Player player) {
        super(player);
        this.castingWorld = player == null ? null : player.getWorld();
        this.startingSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
        this.chargeTicks = WaterPace.UTILITY.ticks(getConfig().getLong(CONFIG + "ChargeTicks", BloodTuning.Read_Mend_ChargeTicks));
        int[] effects = {getConfig().getInt(CONFIG + "DurationTicks", BloodTuning.Read_Mend_DurationTicks),
                getConfig().getInt(CONFIG + "HealingAmplifier", BloodTuning.Read_Mend_HealingAmplifier), getConfig().getInt(CONFIG + "HungerAmplifier", BloodTuning.Read_Mend_HungerAmplifier)};
        this.cooldown = BloodRules.seed_mend(getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_Mend_Cooldown), effects);
        this.durationTicks = effects[0];
        this.healingAmplifier = effects[1];
        this.hungerAmplifier = effects[2];
        var gate2755 = BloodGate.Mend_Mend_gate1.observe(player != null);
        if (gate2755.probe == 2) gate2755 = gate2755.observe(CoreAbility.hasAbility(player, Mend.class));
        if (gate2755.probe == 3) gate2755 = gate2755.observe(STARTING.add(player.getUniqueId()));
        if (gate2755.accept()) {
            try {
                if (this.canContinue(false)) this.start(false);
            } finally {
                STARTING.remove(player.getUniqueId());
            }
        }
    }

    private boolean canContinue(final boolean ignoreOwnCooldown) {
        var gate2756 = BloodGate.Mend_canContinue_gate1.observe(this.bPlayer == null);
        if (gate2756.probe == 2) gate2756 = gate2756.observe(this.player == null);
        if (gate2756.probe == 3) gate2756 = gate2756.observe(this.player.isOnline());
        if (gate2756.probe == 4) gate2756 = gate2756.observe(this.player.isDead());
        if (gate2756.probe == 5) gate2756 = gate2756.observe(this.player.getWorld() != this.castingWorld);
        if (gate2756.probe == 6) gate2756 = gate2756.observe(this.player.getInventory().getHeldItemSlot() != this.startingSlot);
        if (gate2756.probe == 7) gate2756 = gate2756.observe(this.getName().equals(this.bPlayer.getAbilities().get(this.startingSlot + 1)));
        if (gate2756.accept()) return false;
        return (ignoreOwnCooldown ? this.bPlayer.canBendIgnoreCooldowns(this) : this.bPlayer.canBend(this))
                && this.bPlayer.canCurrentlyBendWithWeapons() && this.allowed(this.player.getLocation());
    }

    private boolean allowed(final Location location) {
        final World world = location.getWorld();
        var decision1325 = BloodGate.Mend_allowed_decision1.observe(world != null);
        if (decision1325.probe == 2) decision1325 = decision1325.observe(world == this.castingWorld);
        if (decision1325.probe == 3) decision1325 = decision1325.observe(location.getBlockY() >= world.getMinHeight());
        if (decision1325.probe == 4) decision1325 = decision1325.observe(location.getBlockY() < world.getMaxHeight());
        if (decision1325.probe == 5) decision1325 = decision1325.observe(world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4));
        if (decision1325.probe == 6) decision1325 = decision1325.observe(RegionProtection.isRegionProtected(this, location));
        return decision1325.accept();
    }

    private boolean isCurrentCast() {
        var policy = BloodGate.Mend_isCurrentCast;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> this.isRemoved();
                case 2 -> CoreAbility.getAbility(this.player, Mend.class) == this;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean effectCasterLive() {
        var policy = BloodGate.Mend_effectCasterLive;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> this.canContinue(true);
                case 2 -> this.isCurrentCast();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static void slotChanged(final Player player, final int selectedSlot) {
        final Mend mend = CoreAbility.getAbility(player, Mend.class);
        var effectGate526 = BloodGate.Mend_slotChanged_effect1.observe(mend != null);
        if (effectGate526.probe == 2) effectGate526 = effectGate526.observe(selectedSlot != mend.startingSlot);
        if (effectGate526.accept()) mend.remove();
    }

    @Override
    public void progress() {
        var gate2757 = BloodGate.Mend_progress_gate1.observe(this.player.isSneaking());
        if (gate2757.probe == 2) gate2757 = gate2757.observe(this.canContinue(false));
        if (gate2757.accept()) {
            this.remove();
            return;
        }
        double[] orbit = new double[5];
        int phase = BloodRules.finalnetting_mend(getRunningTicks(), chargeTicks, charged, radius, angle, orbit);
        if (phase == 0) { this.remove(); return; }
        this.radius = orbit[0];
        final Location center = this.player.getLocation();
        final ThreadLocalRandom random = ThreadLocalRandom.current();
        final int particles = (int) orbit[3];
        final int chance = (int) orbit[4];
        for (int i = 0; i < 2; i++) {
            this.angle = orbit[i + 1];
            final double radians = Math.toRadians(this.angle);
            final Location point = center.clone().add(this.radius * Math.cos(radians), 1,
                    this.radius * Math.sin(radians));
            if (!this.allowed(point)) {
                this.remove();
                return;
            }

            if (phase == BloodRules.FINALNETTING_OP_GATHER) {
                this.player.getWorld().spawnParticle(Particle.CLOUD, point, particles, 0, 0, 0, 0.01);
                if (random.nextInt(chance) == 0) {
                    this.player.getWorld().spawnParticle(Particle.DRIPPING_WATER, point, 3, 0, 0, 0, 0);
                }
            } else {
                this.player.getWorld().spawnParticle(Particle.FISHING, point, particles, 0, 0, 0, 0.01);
                var decision1326 = BloodGate.Mend_progress_decision1.observe(phase == BloodRules.FINALNETTING_OP_CHARGED);
                if (decision1326.probe == 2) decision1326 = decision1326.observe(random.nextInt(chance) == 0);
                if (decision1326.accept()) {
                    this.player.getWorld().playSound(point, Sound.BLOCK_WATER_AMBIENT, 1, 1);
                }
            }
        }
        if (phase == BloodRules.FINALNETTING_OP_FLASH) this.charged = true;
    }

    /** Dispatch only from the actual sneak-up input, never from generic cancellation. */
    public static void release(final Player player) {
        final Mend mend = CoreAbility.getAbility(player, Mend.class);
        var liveBranch717 = BloodGate.Mend_release_branch1.observe(mend == null);
        if (liveBranch717.probe == 2) liveBranch717 = liveBranch717.observe(mend.releasing);
        if (liveBranch717.accept()) {
            return;
        }
        mend.releasing = true;
        try {
            mend.finishCharge();
        } finally {
            mend.remove();
        }
    }

    private void finishCharge() {
        int plan = BloodRules.finalnetting_release(charged, false, false, 0, 0, hungerAmplifier);
        while (plan != 0) {
            int action = plan & 15;
            plan >>>= 4;
            switch (action) {
                case BloodRules.FINALNETTING_OP_PAY -> {
                    var gate2758 = BloodGate.Mend_finishCharge_gate1.observe(canContinue(false));
                    if (gate2758.probe == 2) gate2758 = gate2758.observe(isCurrentCast());
                    if (gate2758.probe == 3) gate2758 = gate2758.observe(Stamina.spend(this, false));
                    if (gate2758.accept()) return;
                }
                case BloodRules.FINALNETTING_OP_COOLDOWN -> bPlayer.addCooldown(this);
                case BloodRules.FINALNETTING_OP_LIVE -> { if (!effectCasterLive()) return; }
                case BloodRules.FINALNETTING_OP_HUNGER -> {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, durationTicks, hungerAmplifier));
                    PotionEffect hunger = player.getPotionEffect(PotionEffectType.HUNGER);
                    if (hunger == null) return;
                    plan = BloodRules.finalnetting_release(charged, true, hunger.isInfinite(), hunger.getDuration(),
                            hunger.getAmplifier(), hungerAmplifier);
                }
                case BloodRules.FINALNETTING_OP_HEAL ->
                        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, durationTicks, healingAmplifier));
                case BloodRules.FINALNETTING_OP_SPLASH ->
                        castingWorld.spawnParticle(Particle.SPLASH, player.getLocation(), 500, 0.3, 1, 0.3, 0);
            }
        }
    }

    @Override public String getName() { return "Mend"; }
    @Override public Location getLocation() { return this.player == null ? null : this.player.getLocation(); }
    @Override public long getCooldown() { return this.cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Mend.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Mend.isHarmlessAbility; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Mend.consumesSustainedStamina; }
}
