package com.projectsevenhavens.airbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffectType;
import org.joml.Quaternionf;

import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.chiblocking.StanceEffects;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A stationary, unpaid focus followed by a single absorption grant and maintained movement buffs. */
public final class Meditate extends AirAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private final BlockDisplay[] wisps = new BlockDisplay[4];
    private final StanceEffects movement = new StanceEffects(11);
    private StanceEffects absorption;
    private Location origin;
    private double health;
    private boolean hurt;
    private long boosted = -1;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.CHARGE_DURATION) private int charge;
    @Attribute(Attribute.DURATION) private int duration;
    @Attribute("SpeedLevel") private int speed;
    @Attribute("JumpLevel") private int jump;
    @Attribute("AbsorptionLevel") private int shielding;

    public Meditate(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!player.isOnGround() || player.isInsideVehicle()) return;
            origin = player.getLocation();
            health = player.getHealth();
            charge = Wilds.ticks(this, "charge", 120);
            duration = Wilds.ticks(this, "duration", 1800);
            speed = Wilds.ticks(this, "speed-level", 5);
            jump = Wilds.ticks(this, "jump-level", 5);
            shielding = Wilds.ticks(this, "absorption-level", 1);
            cooldown = Wilds.cooldown(this, 10000);
            start(false);
            if (!CastChecks.active(this)) return;
            charge = Math.clamp(charge, 0, 1200);
            duration = Math.clamp(duration, 1, 12000);
        });
    }

    public static boolean charging(Player player) {
        Meditate cast = getAbility(player, Meditate.class);
        return cast != null && !cast.isRemoved() && cast.boosted < 0;
    }

    @SuppressWarnings("deprecation")
    void hit(EntityDamageEvent event) {
        if (boosted >= 0) return;
        // Final damage alone excludes a hit absorbed completely by golden hearts.
        double loss = event.getFinalDamage();
        var modifier = EntityDamageEvent.DamageModifier.ABSORPTION;
        if (event.isApplicable(modifier)) loss -= Math.min(0, event.getDamage(modifier));
        if (loss > 0 && Double.isFinite(loss)) hurt = true;
    }

    private boolean still() {
        return !hurt && player.isOnGround() && !player.isInsideVehicle() && player.isSneaking()
                && player.getWorld() == origin.getWorld() && origin.distanceSquared(player.getLocation()) <= .15 * .15
                && player.getHealth() >= health;
    }

    @Override public void progress() {
        if (player.getWorld() != origin.getWorld() || !CastChecks.maintain(this, boosted < 0)) {
            remove();
            return;
        }
        if (boosted < 0) {
            if (!still()) { remove(); return; }
            health = player.getHealth();
            if (getRunningTicks() < charge) {
                if (getRunningTicks() % DisplayMotion.TICKS == 0) focus(getRunningTicks() / (double) charge);
                return;
            }
            clearWisps();
            if (!still() || !CastChecks.pay(this)) { remove(); return; }
            boosted = getCurrentTick();
            origin.getWorld().spawnParticle(Particle.CLOUD, player.getLocation().add(0, 1, 0), 18, .5, .5, .5, 0);
            absorption = new StanceEffects(duration);
            absorption.maintain(player, PotionEffectType.ABSORPTION, amplifier(shielding));
        }
        long elapsed = getCurrentTick() - boosted;
        if (elapsed >= duration) { remove(); return; }
        if (elapsed % 20 == 0 && !isRemoved()) ring(player.getLocation(), .65);
        if (elapsed % 10 == 0 && !isRemoved()) {
            movement.maintain(player, PotionEffectType.SPEED, amplifier(speed));
            if (!isRemoved()) movement.maintain(player, PotionEffectType.JUMP_BOOST, amplifier(jump));
        }
    }

    private static int amplifier(int level) { return Math.clamp(level, 1, 21) - 1; }

    private void ring(Location center, double radius) {
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6 + getRunningTicks() * .18;
            Location at = center.clone().add(Math.cos(angle) * radius, .2, Math.sin(angle) * radius);
            center.getWorld().spawnParticle(Particle.CLOUD, at, 1, .02, .02, .02, 0);
        }
    }

    private void focus(double fraction) {
        ring(origin, .8 + fraction * .4);
        for (int i = 0; i < wisps.length && !isRemoved(); i++) {
            double angle = getRunningTicks() * .12 + i * Math.PI / 2;
            Location at = origin.clone().add(Math.cos(angle) * .8, .3 + fraction * 1.4, Math.sin(angle) * .8);
            if (!GustContact.visible(this, origin.clone().add(0, .8, 0), at)) {
                clearWisp(i);
                continue;
            }
            origin.getWorld().spawnParticle(Particle.END_ROD, at, 1, .02, .02, .02, 0);
            BlockDisplay item = wisps[i];
            float length = .18f + .14f * (float) fraction;
            var rotation = new Quaternionf().rotateY((float) -angle).rotateX(.25f);
            boolean draw = displayMotion.pose(i, item, at, .06f, .045f, length, rotation);
            if (item == null) {
                Material material = i % 2 == 0 ? Material.LIGHT_BLUE_STAINED_GLASS : Material.PEARLESCENT_FROGLIGHT;
                item = MovingBlock.spawn(this, at, material.createBlockData(), .08f);
                if (item == null) continue;
                wisps[i] = item;
                item.setBrightness(new Display.Brightness(14, 15));
            } else if (!MovingBlock.move(this, item, at, draw)) {
                clearWisp(i);
                continue;
            }
            if (draw) MovingBlock.pose(item, .06f, .045f, length, rotation);
        }
    }

    private void clearWisp(int index) {
        BlockDisplay part = wisps[index];
        wisps[index] = null;
        if (part != null) part.remove();
    }

    private void clearWisps() {
        for (int i = 0; i < wisps.length; i++) clearWisp(i);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        clearWisps();
        movement.clear(player);
        if (absorption != null) absorption.clear(player);
        if (boosted >= 0) bPlayer.addCooldown(this);
    }

    @Override public boolean consumesSustainedStamina() { return boosted >= 0; }
    @Override public String getName() { return "Meditate"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, 10000); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
}
