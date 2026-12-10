package com.projectsevenhavens.waterbending.healing;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.HealingAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.concurrent.ThreadLocalRandom;

/** Atmospheric self-healing with a held charge and a Hunger cost on release. */
public final class Mend extends HealingAbility {
    private static final String CONFIG = "Abilities.Water.Mend.";

    private final long chargeTicks;
    private final int durationTicks;
    private final int healingAmplifier;
    private final int hungerAmplifier;
    private final long cooldown;
    private boolean charged;
    private double radius = 1.75;
    private int angle;

    public Mend(final Player player) {
        super(player);
        this.chargeTicks = Math.max(0, getConfig().getLong(CONFIG + "ChargeTicks", 120));
        this.durationTicks = Math.clamp(getConfig().getInt(CONFIG + "DurationTicks", 100), 1, 12000);
        this.healingAmplifier = Math.clamp(getConfig().getInt(CONFIG + "HealingAmplifier", 0), 0, 4);
        this.hungerAmplifier = Math.clamp(getConfig().getInt(CONFIG + "HungerAmplifier", 1), 0, 4);
        this.cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 2000));
        if (player != null && this.canContinue() && !CoreAbility.hasAbility(player, Mend.class)) {
            this.start(false);
        }
    }

    private boolean canContinue() {
        return this.bPlayer != null && this.player.isOnline() && !this.player.isDead()
                && this.bPlayer.canBend(this) && this.bPlayer.canCurrentlyBendWithWeapons()
                && !RegionProtection.isRegionProtected(this, this.player.getLocation());
    }

    @Override
    public void progress() {
        if (!this.player.isSneaking() || !this.canContinue()) {
            this.remove();
            return;
        }

        if (this.radius >= 0.1) {
            this.radius -= 0.01;
        }
        final Location center = this.player.getLocation();
        final ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 2; i++) {
            this.angle += 6;
            if (this.angle > 360) {
                this.angle = 0;
            }
            final double radians = Math.toRadians(this.angle);
            final Location point = center.clone().add(this.radius * Math.cos(radians), 1,
                    this.radius * Math.sin(radians));
            if (RegionProtection.isRegionProtected(this, point)) {
                this.remove();
                return;
            }

            if (this.charged) {
                this.player.getWorld().spawnParticle(Particle.FISHING, point, 50, 0, 0, 0, 0.01);
                if (random.nextInt(10) == 0) {
                    this.player.getWorld().playSound(point, Sound.BLOCK_WATER_AMBIENT, 1, 1);
                }
            } else {
                this.player.getWorld().spawnParticle(Particle.CLOUD, point, i + 1, 0, 0, 0, 0.01);
                if (random.nextInt(40) == 0) {
                    this.player.getWorld().spawnParticle(Particle.DRIPPING_WATER, point, 3, 0, 0, 0, 0);
                }
            }
        }

        if (CoreAbility.getCurrentTick() - this.getStartTick() > this.chargeTicks) {
            this.charged = true;
        }
    }

    /** Dispatch only from the actual sneak-up input, never from generic cancellation. */
    public static void release(final Player player) {
        final Mend mend = CoreAbility.getAbility(player, Mend.class);
        if (mend == null) {
            return;
        }
        try {
            mend.finishCharge();
        } finally {
            mend.remove();
        }
    }

    private void finishCharge() {
        if (!this.charged || !this.canContinue() || !Stamina.spend(this, false)) {
            return;
        }
        this.bPlayer.addCooldown(this);

        this.player.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER,
                this.durationTicks, this.hungerAmplifier));
        final PotionEffect hunger = this.player.getPotionEffect(PotionEffectType.HUNGER);
        if (hunger == null || hunger.getDuration() <= 0 || hunger.getAmplifier() < this.hungerAmplifier) {
            return;
        }
        this.player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,
                this.durationTicks, this.healingAmplifier));
        this.player.getWorld().spawnParticle(Particle.SPLASH, this.player.getLocation(),
                500, 0.3, 1, 0.3, 0);
    }

    @Override public String getName() { return "Mend"; }
    @Override public Location getLocation() { return this.player == null ? null : this.player.getLocation(); }
    @Override public long getCooldown() { return this.cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean consumesSustainedStamina() { return false; }
}
