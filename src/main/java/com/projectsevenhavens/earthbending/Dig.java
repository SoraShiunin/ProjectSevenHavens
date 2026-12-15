package com.projectsevenhavens.earthbending;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import com.projectsevenhavens.wilds.Wilds;

/** Steered excavation around the swimmer's eyes. The velocity event decides whether each step commits. */
public final class Dig extends EarthAbility {
    private static final int CAP = 8192;
    private Location last;
    private int duration, slot, opened;
    private boolean paid, swimming;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.COOLDOWN) private long cooldown;

    public Dig(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!TunnelCut.mobile(this) || player.isSwimming() || hasAbility(player, EarthMole.class)) return;
            last = player.getLocation();
            slot = bPlayer.getCurrentSlot() + 1;
            cooldown = Wilds.cooldown(this, 1000);
            speed = Wilds.number(this, "speed", .9);
            duration = Math.clamp(Wilds.ticks(this, "duration", 0), 0, 12000);
            if (duration == 0) duration = 12000;
            var face = TunnelCut.select(this, EarthAim.target(player, 4));
            if (!grounded() || face == null) return;
            start(false);
            if (!CastChecks.active(this) || !face.matches(this) || !grounded()) remove();
        });
    }

    private boolean grounded() {
        Location feet = player.getLocation().subtract(0, .1, 0);
        if (!EarthAim.loaded(feet)) return false;
        var support = feet.getBlock();
        if (support.getType() == org.bukkit.Material.SNOW) support = support.getRelative(0, -1, 0);
        return TunnelCut.earth(this, support);
    }

    private boolean holding() {
        return CastChecks.maintain(this, true) && player.isSneaking() && bPlayer.canCurrentlyBendWithWeapons()
                && bPlayer.getCurrentSlot() + 1 == slot && CastChecks.bound(this, slot) && TunnelCut.mobile(this)
                && player.getWorld() == last.getWorld() && player.getLocation().distanceSquared(last) <= 16;
    }

    @Override public void progress() {
        if (!holding() || getRunningTicks() >= duration || opened >= CAP || !paid && !grounded()) {
            remove();
            return;
        }
        var target = TunnelCut.select(this, EarthAim.target(player, 4));
        if (target == null) {
            if (paid && CastChecks.active(this))
                CastChecks.move(this, player, GeneralMethods.getBendingEye(player).getDirection().multiply(.9));
            remove();
            return;
        }
        // Spigot may clear the swimming flag between dry-land ticks. Never retain it beyond the ride.
        if (!player.isSwimming()) {
            swimming = true;
            player.setSwimming(true);
        }
        if (!holding() || !player.isSwimming() || !target.matches(this)) { remove(); return; }
        Location eye = GeneralMethods.getBendingEye(player);
        last = player.getLocation();
        Vector motion = eye.getDirection().multiply(Math.clamp(speed, .05, 3));
        try (var cut = new TunnelCut(this)) {
            if (!cut.sphere(eye, 2.4, CAP - opened) || !paid && cut.count() == 0
                    || !CastChecks.canMove(this, player, motion)
                    || !GeneralMethods.trySetVelocity(this, player, motion, (entity, adjusted) ->
                            entity == player && holding() && player.getLocation().distanceSquared(last) < 1e-6
                            && adjusted.lengthSquared() > 0 && CastChecks.canMove(this, player, adjusted)
                            && cut.intact() && (paid || CastChecks.pay(this)))) {
                remove();
                return;
            }
            paid = true;
            opened += cut.count();
            cut.commit();
        }
        if (!isRemoved()) SpiritBuffs.maintain(player, this, PotionEffectType.NIGHT_VISION, 1);
        if (!isRemoved() && getRunningTicks() % 2 == 0)
            eye.getWorld().spawnParticle(Particle.CRIT, eye, 5, .55, .55, .55, .01);
    }

    @Override public void remove() {
        if (isRemoved() || player == null) return;
        super.remove();
        if (swimming && player.isSwimming() && !player.isInWater()) player.setSwimming(false);
        SpiritBuffs.release(player, this, PotionEffectType.NIGHT_VISION);
        if (paid) bPlayer.addCooldown(this);
    }

    @Override public boolean consumesSustainedStamina() { return paid; }
    @Override public String getName() { return "Dig"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public Location getLocation() { return last == null ? null : last.clone(); }
}
