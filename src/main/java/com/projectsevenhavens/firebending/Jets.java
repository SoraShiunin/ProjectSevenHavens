package com.projectsevenhavens.firebending;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.wilds.Wilds;

/** A low-cost held jet. Releasing sneak ends the thrust even if the slot has changed. */
public final class Jets extends FireAbility {
    private World world;
    private double speed;
    private int slot;
    private boolean committed, glide;
    private long cooldown;

    public Jets(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            world = player.getWorld();
            slot = bPlayer.getCurrentSlot() + 1;
            speed = Math.clamp(Wilds.number(this, "speed", .35), 0, 3);
            cooldown = Wilds.cooldown(this, 1000);
            if (!JetInputs.available(this) || !bPlayer.canCurrentlyBendWithWeapons()) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!thrust()) { remove(); return; }
            committed = true;
            if (Wilds.flag(this, "show-gliding", false) && !player.isGliding()) {
                player.setGliding(true);
                glide = player.isGliding();
                if (glide && isRemoved()) player.setGliding(false);
            }
        });
    }

    private boolean thrust() {
        return JetInputs.thrust(this, GeneralMethods.getBendingEye(player).getDirection().multiply(speed),
                () -> world == player.getWorld() && CastChecks.bound(this, slot) && bPlayer.canCurrentlyBendWithWeapons()
                    && (committed ? powered() : CastChecks.pay(this)));
    }

    boolean powered() {
        return committed && player.isSneaking() && player.getWorld() == world && !player.isInsideVehicle()
                && JetInputs.available(this) && CastChecks.bound(this, slot) && bPlayer.canCurrentlyBendWithWeapons()
                && CastChecks.maintain(this, true);
    }

    boolean ownsGlide() { return glide && powered(); }

    @Override public void progress() {
        if (!powered() || !thrust()) { remove(); return; }
        Location plume = player.getLocation().add(0, .4, 0);
        if (!CastChecks.permitted(this, plume) || reactAt(plume)) { remove(); return; }
        playFirebendingParticles(plume, 3, .15, .15, .15);
        emitFirebendingLight(plume);
        if (getRunningTicks() % 8 == 0) playFirebendingSound(plume);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (glide && player.isGliding()) player.setGliding(false);
        if (committed) bPlayer.addCooldown(this);
    }

    @Override public boolean consumesSustainedStamina() { return powered(); }
    @Override public String getName() { return "Jets"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public ElementalPart elementAt(Location point) { return committed ? ElementalPart.FLAME : ElementalPart.NONE; }
}
