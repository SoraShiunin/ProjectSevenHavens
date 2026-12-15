package com.projectsevenhavens.chiblocking;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.Wilds;

/** Resolve a rear strike against the actual victim of this punch. */
public final class Backstab extends ChiAbility {
    private final LivingEntity target;
    private final double range;
    private final double threshold;
    @Attribute(Attribute.DAMAGE) private double damage;
    private boolean committed;

    public Backstab(Player player, LivingEntity target) {
        this(player, target, true);
    }

    Backstab(Player player, LivingEntity target, boolean melee) {
        super(player);
        this.target = target;
        range = Math.clamp(Wilds.number(this, "range", 5), 0, 8);
        threshold = Math.cos(Math.toRadians(Math.clamp(Wilds.number(this, "rear-angle", 90), 0, 180)));
        if (melee && !Wilds.flag(this, "replaces-melee", true)) return;
        CastChecks.open(this, () -> {
            damage = Wilds.number(this, "damage", 5);
            if (!(damage > 0) || !canStrike()) return;
            start(false);
            if (!CastChecks.active(this)) return;
            try {
                if (!Double.isFinite(damage) || damage <= 0 || !canStrike() || !CastChecks.pay(this)) return;
                // Once committed, a veto of our damage must not let vanilla retry the hit.
                committed = true;
                if (DamageHandler.damageEntityConfirmed(target, damage, this)
                        && target instanceof Player victim && CastChecks.active(this)
                        && Wilds.hostile(this, victim) && ChiContact.reachable(player, victim, range, false)
                        && ChiPassive.canReceiveChiBlock(victim)) {
                    ChiPassive.blockChi(victim, 50L * Math.clamp(Wilds.ticks(this, "duration", 16), 1, 1200));
                }
            } finally {
                if (committed) bPlayer.addCooldown(this);
                remove();
            }
        });
    }

    private boolean canStrike() {
        if (!Wilds.hostile(this, target) || !ChiContact.reachable(player, target, range, false)) return false;
        Vector toward = target.getLocation().toVector().subtract(player.getLocation().toVector());
        if (toward.lengthSquared() > range * range) return false;
        toward.setY(0);
        Location view = target instanceof Player victim ? GeneralMethods.getBendingEye(victim) : target.getLocation();
        Vector facing = view.getDirection().setY(0);
        return facing.lengthSquared() > .0001 && toward.lengthSquared() > .0001
                && facing.normalize().dot(toward.normalize()) + 1e-9 >= threshold;
    }

    public boolean replacesMelee() { return committed; }

    @Override public void progress() { remove(); }
    @Override public String getName() { return "Backstab"; }
    @Override public Location getLocation() { return target == null ? null : target.getLocation(); }
    @Override public long getCooldown() { return MartialInputs.recovery(this, 300); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
