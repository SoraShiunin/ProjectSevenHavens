package com.projectsevenhavens.waterbending.healing;

import com.projectsevenhavens.waterbending.WaterPace;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.HealingAbility;
import com.projectsevenhavens.ability.util.ChargeParticles;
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
        this.chargeTicks = WaterPace.UTILITY.ticks(getConfig().getLong(CONFIG + "ChargeTicks", 120));
        this.durationTicks = Math.clamp(getConfig().getInt(CONFIG + "DurationTicks", 100), 1, 12000);
        this.healingAmplifier = Math.clamp(getConfig().getInt(CONFIG + "HealingAmplifier", 0), 0, 4);
        this.hungerAmplifier = Math.clamp(getConfig().getInt(CONFIG + "HungerAmplifier", 1), 0, 4);
        this.cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 2000));
        if (player != null && !CoreAbility.hasAbility(player, Mend.class) && STARTING.add(player.getUniqueId())) {
            try {
                if (this.canContinue(false)) this.start(false);
            } finally {
                STARTING.remove(player.getUniqueId());
            }
        }
    }

    private boolean canContinue(final boolean ignoreOwnCooldown) {
        if (this.bPlayer == null || this.player == null || !this.player.isOnline() || this.player.isDead()
                || this.player.getWorld() != this.castingWorld
                || this.player.getInventory().getHeldItemSlot() != this.startingSlot
                || !this.getName().equals(this.bPlayer.getAbilities().get(this.startingSlot + 1))) return false;
        return (ignoreOwnCooldown ? this.bPlayer.canBendIgnoreCooldowns(this) : this.bPlayer.canBend(this))
                && this.bPlayer.canCurrentlyBendWithWeapons() && this.allowed(this.player.getLocation());
    }

    private boolean allowed(final Location location) {
        final World world = location.getWorld();
        return world != null && world == this.castingWorld
                && location.getBlockY() >= world.getMinHeight() && location.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)
                && !RegionProtection.isRegionProtected(this, location);
    }

    private boolean isCurrentCast() {
        return !this.isRemoved() && CoreAbility.getAbility(this.player, Mend.class) == this;
    }

    private boolean effectCasterLive() {
        return this.canContinue(true) && this.isCurrentCast();
    }

    public static void slotChanged(final Player player, final int selectedSlot) {
        final Mend mend = CoreAbility.getAbility(player, Mend.class);
        if (mend != null && selectedSlot != mend.startingSlot) mend.remove();
    }

    @Override
    public void progress() {
        if (!this.player.isSneaking() || !this.canContinue(false) || getRunningTicks() > Math.max(2400, chargeTicks + 20)) {
            this.remove();
            return;
        }

        if (this.radius >= 0.1) {
            this.radius -= WaterPace.UTILITY.scale(.01);
        }
        final Location center = this.player.getLocation();
        final ThreadLocalRandom random = ThreadLocalRandom.current();
        final double progress = ChargeParticles.progress(getRunningTicks(), chargeTicks);
        for (int i = 0; i < 2; i++) {
            this.angle += WaterPace.UTILITY.scale(6);
            if (this.angle > 360) {
                this.angle = 0;
            }
            final double radians = Math.toRadians(this.angle);
            final Location point = center.clone().add(this.radius * Math.cos(radians), 1,
                    this.radius * Math.sin(radians));
            if (!this.allowed(point)) {
                this.remove();
                return;
            }

            if (this.charged) {
                this.player.getWorld().spawnParticle(Particle.FISHING, point, 2, 0, 0, 0, 0.01);
                if (random.nextInt(10) == 0) {
                    this.player.getWorld().playSound(point, Sound.BLOCK_WATER_AMBIENT, 1, 1);
                }
            } else if (getRunningTicks() > chargeTicks) {
                this.player.getWorld().spawnParticle(Particle.FISHING, point, 5, 0, 0, 0, 0.01);
            } else {
                this.player.getWorld().spawnParticle(Particle.CLOUD, point, 1 + (int) (progress * 2), 0, 0, 0, 0.01);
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
        if (mend == null || mend.releasing) {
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
        if (!this.charged || !this.canContinue(false) || !this.isCurrentCast() || !Stamina.spend(this, false)) {
            return;
        }
        this.bPlayer.addCooldown(this);
        if (!this.effectCasterLive()) return;

        // An existing Hunger effect of equal or greater strength can already satisfy the cost.
        this.player.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER,
                this.durationTicks, this.hungerAmplifier));
        final PotionEffect hunger = this.player.getPotionEffect(PotionEffectType.HUNGER);
        if (hunger == null || hunger.getDuration() <= 0 || hunger.getAmplifier() < this.hungerAmplifier
                || !this.effectCasterLive()) {
            return;
        }
        this.player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,
                this.durationTicks, this.healingAmplifier));
        if (this.effectCasterLive()) {
            this.castingWorld.spawnParticle(Particle.SPLASH, this.player.getLocation(), 500, 0.3, 1, 0.3, 0);
        }
    }

    @Override public String getName() { return "Mend"; }
    @Override public Location getLocation() { return this.player == null ? null : this.player.getLocation(); }
    @Override public long getCooldown() { return this.cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean consumesSustainedStamina() { return false; }
}
