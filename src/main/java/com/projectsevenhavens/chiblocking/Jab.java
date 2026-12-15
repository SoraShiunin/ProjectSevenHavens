package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.Wilds;

/** A paid chain counts real contacts. A punch already has its own vanilla damage. */
public final class Jab extends ChiAbility {
    private static final double REACH = 3;
    private final World world;
    private final int limit;
    private int contacts;
    private long next;
    private boolean striking;

    private Jab(Player player) {
        super(player);
        world = player.getWorld();
        limit = Math.clamp(Wilds.ticks(this, "uses", 4), 1, 64);
    }

    static boolean contact(Player player, LivingEntity actual, boolean use) {
        LivingEntity victim = actual != null ? actual : use ? ChiContact.aimed(player, REACH,
                target -> target.isValid() && !target.isDead() && player.canSee(target)) : null;
        if (victim == null) return false;
        Jab chain = getAbility(player, Jab.class);
        if (chain != null) return chain.strike(victim, use);
        Jab first = new Jab(player);
        CastChecks.open(first, () -> {
            if (!first.inReach(victim)) return;
            first.start(false);
            if (CastChecks.active(first) && !first.strike(victim, use)) first.remove();
        });
        return first.contacts > 0;
    }

    private boolean inReach(LivingEntity victim) {
        return player.getWorld() == world && Wilds.hostile(this, victim)
                && ChiContact.reachable(player, victim, REACH, false);
    }

    private boolean strike(LivingEntity victim, boolean use) {
        if (striking || contacts >= limit || getCurrentTick() < next || getRunningTicks() >= 2400
                || !CastChecks.active(this) || !bPlayer.canBend(this) || !bPlayer.canCurrentlyBendWithWeapons()) return false;
        striking = true;
        try {
            if (!inReach(victim) || !CastChecks.active(this) || contacts == 0 && !CastChecks.pay(this)) return false;
            Location impact = victim.getLocation().add(0, 1, 0);
            if (use && !DamageHandler.rapidDamage(victim, 1, this)) return false;
            ++contacts;
            next = getCurrentTick() + Math.max(1, Math.round(AvatarState.referenceValue(bPlayer, "Cooldown",
                    Wilds.ticks(this, "interval", 2))));
            world.spawnParticle(Particle.END_ROD, impact, 4, .2, .2, .2, 0);
            if (contacts >= limit) {
                bPlayer.addCooldown(this);
                remove();
            }
            return true;
        } finally {
            striking = false;
        }
    }

    @Override public void progress() {
        if (getRunningTicks() >= 2400 || player.getWorld() != world || !CastChecks.maintain(this, false)) remove();
    }

    @Override public String getName() { return "Jab"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return MartialInputs.recovery(this, 3000); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
