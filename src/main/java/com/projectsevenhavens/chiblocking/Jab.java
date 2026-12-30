package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private static final double REACH = BloodTuning.Constant_Jab_REACH;
    private final World world;
    private final int limit;
    private int contacts;
    private long next;
    private boolean striking;

    private Jab(Player player) {
        super(player);
        world = player.getWorld();
        limit = Wilds.ticks(this, "uses", BloodTuning.Wilds_Jab_Uses);
    }

    static boolean contact(Player player, LivingEntity actual, boolean use) {
        LivingEntity victim = actual;
        long plan = BloodRules.jabcast_contact(actual != null, use);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.JABCAST_OP_AIM -> {
                    victim = ChiContact.aimed(player, REACH,
                            target -> target.isValid() && !target.isDead() && player.canSee(target));
                    if (victim == null) return false;
                }
                case BloodRules.JABCAST_OP_EXISTING -> {
                    Jab chain = getAbility(player, Jab.class);
                    if (chain != null) return chain.strike(victim, use);
                }
                case BloodRules.JABCAST_OP_OPEN -> {
                    Jab first = new Jab(player);
                    LivingEntity reserved = victim;
                    long opening = plan >>> 4;
                    CastChecks.open(first, () -> first.openContact(reserved, use, opening));
                    return first.contacts > 0;
                }
                default -> { return false; }
            }
        }
        return false;
    }

    private void openContact(LivingEntity victim, boolean use, long plan) {
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.JABCAST_OP_REACH -> { if (!inReach(victim)) return; }
                case BloodRules.JABCAST_OP_START -> start(false);
                case BloodRules.JABCAST_OP_ACTIVE -> { if (!CastChecks.active(this)) return; }
                case BloodRules.JABCAST_OP_STRIKE -> { if (strike(victim, use)) return; }
                case BloodRules.JABCAST_OP_ABORT -> remove();
                default -> { return; }
            }
        }
    }

    private boolean inReach(LivingEntity victim) {
        var policy = BloodGate.Jab_inReach;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.getWorld() == world;
                case 2 -> Wilds.hostile(this, victim);
                case 3 -> ChiContact.reachable(player, victim, REACH, false);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean strike(LivingEntity victim, boolean use) {
        var decision322 = BloodGate.Jab_strike_decision1.observe(striking);
        if (decision322.probe == 2) decision322 = decision322.observe(checkAccess(BloodRules.finaltraumas_jab(true, contacts, limit, getCurrentTick(), next, getRunningTicks())));
        if (decision322.accept()) return false;
        striking = true;
        try {
            var gate481 = BloodGate.Jab_strike_gate1.observe(inReach(victim));
            if (gate481.probe == 2) gate481 = gate481.observe(CastChecks.active(this));
            if (gate481.accept()) return false;
            long plan = BloodRules.ninja_jab(contacts, use);
            Location impact = null;
            while (plan != 0) {
                int gate = (int) (plan & 15);
                plan >>>= 4;
                switch (gate) {
                    case BloodRules.NINJA_OP_PAY -> { if (!CastChecks.pay(this)) return false; }
                    case BloodRules.NINJA_OP_IMPACT -> impact = victim.getLocation().add(0, 1, 0);
                    case BloodRules.NINJA_OP_DAMAGE -> { if (!DamageHandler.rapidDamage(victim, 1, this)) return false; }
                    case BloodRules.NINJA_OP_COUNT -> {
                        long[] state = new long[2];
                        plan = BloodRules.finaltraumas_count(contacts, limit, getCurrentTick(), AvatarState.referenceValue(
                                bPlayer, "Cooldown", Wilds.ticks(this, "interval", BloodTuning.Wilds_Jab_Interval)), state);
                        contacts = (int) state[0];
                        next = state[1];
                    }
                    case BloodRules.NINJA_OP_CUE -> world.spawnParticle(Particle.END_ROD, impact, 4, .2, .2, .2, 0);
                    case BloodRules.NINJA_OP_END -> {
                        bPlayer.addCooldown(this);
                        remove();
                    }
                    default -> { return false; }
                }
            }
            return true;
        } finally {
            striking = false;
        }
    }

    private boolean checkAccess(long plan) {
        if (plan == 0) return false;
        for (; plan != 0; plan >>>= 4) {
            boolean allowed = switch ((int) (plan & 15)) {
                case BloodRules.FINALTRAUMAS_OP_WORLD -> player.getWorld() == world;
                case BloodRules.FINALTRAUMAS_OP_SUSTAIN -> CastChecks.maintain(this, false);
                case BloodRules.FINALTRAUMAS_OP_ACTIVE -> CastChecks.active(this);
                case BloodRules.FINALTRAUMAS_OP_BEND -> bPlayer.canBend(this);
                case BloodRules.FINALTRAUMAS_OP_WEAPONS -> bPlayer.canCurrentlyBendWithWeapons();
                default -> false;
            };
            if (!allowed) return false;
        }
        return true;
    }

    @Override public void progress() {
        if (!checkAccess(BloodRules.finaltraumas_jab(false, contacts, limit, 0, next, getRunningTicks()))) remove();
    }

    @Override public String getName() { return "Jab"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return MartialInputs.recovery(this, 3000); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Jab.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Jab.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Jab.isHarmlessAbility; }
}
