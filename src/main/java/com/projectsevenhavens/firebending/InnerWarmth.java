package com.projectsevenhavens.firebending;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.wilds.Wilds;

/** A held breath removes only accumulated freeze ticks, never fire, potions or health. */
public final class InnerWarmth extends HeatTechnique {
    private final int charge;
    private final int thaw;

    public InnerWarmth(Player player) {
        super(player);
        charge = Wilds.ticks(this, "charge", 15);
        thaw = Math.clamp(Wilds.ticks(this, "thaw", 12), 1, 1200);
        CastChecks.open(this, () -> start(false));
    }

    @Override public void progress() {
        long age = getRunningTicks();
        if (!CastChecks.maintain(this, true) || !player.isSneaking() || age > 12000) {
            remove();
            return;
        }
        Location chest = player.getLocation().add(0, 1.1, 0);
        if (age % 6 == 0) chest.getWorld().spawnParticle(flame(), chest, 2, .2, .2, .2, .005);
        if (age < charge) {
            double angle = age * .38;
            ember(chest.add(Math.cos(angle) * .44, -.4 + age * .6 / charge, Math.sin(angle) * .44));
            return;
        }
        retireEmber();
        if (!commit()) {
            remove();
            return;
        }
        if (player.getFreezeTicks() > 0) {
            if (!Stamina.spendAmount(this, .15) || !CastChecks.active(this)) {
                remove();
                return;
            }
            player.setFreezeTicks(Math.max(0, player.getFreezeTicks() - thaw));
        }
    }

    @Override public boolean isHarmlessAbility() { return true; }
    @Override public String getName() { return "InnerWarmth"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 2000); }
}
