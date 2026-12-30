package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        double[] profile = new double[1];
        double angle = BloodRules.finaltraumas_rear(Wilds.number(this, "range", BloodTuning.Wilds_Backstab_Range),
                Wilds.number(this, "rear-angle", BloodTuning.Wilds_Backstab_RearAngle), profile);
        range = profile[0];
        threshold = Math.cos(Math.toRadians(angle));
        var decision308 = BloodGate.Backstab_Backstab_decision1.observe(melee);
        if (decision308.probe == 2) decision308 = decision308.observe(Wilds.flag(this, "replaces-melee", BloodTuning.Wilds_Backstab_ReplacesMelee));
        if (decision308.accept()) return;
        CastChecks.open(this, () -> {
            damage = Wilds.number(this, "damage", BloodTuning.Wilds_Backstab_Damage);
            if (!resolve(BloodRules.finaltraumas_strike(damage, false))) return;
            try {
                resolve(BloodRules.finaltraumas_strike(damage, true));
            } finally {
                if (committed) bPlayer.addCooldown(this);
                remove();
            }
        });
    }

    private boolean resolve(long plan) {
        if (plan == 0) return false;
        for (; plan != 0; plan >>>= 4) {
            boolean proceed = switch ((int) (plan & 15)) {
                case BloodRules.FINALTRAUMAS_OP_POSITION -> canStrike();
                case BloodRules.FINALTRAUMAS_OP_START -> { start(false); yield true; }
                case BloodRules.FINALTRAUMAS_OP_ACTIVE -> CastChecks.active(this);
                case BloodRules.FINALTRAUMAS_OP_PAY -> CastChecks.pay(this);
                // Suppress vanilla damage even if a listener vetoes the paid strike.
                case BloodRules.FINALTRAUMAS_OP_COMMIT -> { committed = true; yield true; }
                case BloodRules.FINALTRAUMAS_OP_DAMAGE -> DamageHandler.damageEntityConfirmed(target, damage, this);
                case BloodRules.FINALTRAUMAS_OP_PLAYER -> target instanceof Player;
                case BloodRules.FINALTRAUMAS_OP_HOSTILE -> Wilds.hostile(this, (Player) target);
                case BloodRules.FINALTRAUMAS_OP_REACH -> ChiContact.reachable(player, target, range, false);
                case BloodRules.FINALTRAUMAS_OP_CHI -> ChiPassive.canReceiveChiBlock((Player) target);
                case BloodRules.FINALTRAUMAS_OP_BLOCK -> {
                    int ticks = Wilds.ticks(this, "duration", BloodTuning.Wilds_Backstab_Duration);
                    ChiPassive.blockChi((Player) target, BloodRules.finaltraumas_block_time(ticks));
                    yield true;
                }
                default -> false;
            };
            if (!proceed) return false;
        }
        return true;
    }

    private boolean canStrike() {
        var gate437 = BloodGate.Backstab_canStrike_gate1.observe(Wilds.hostile(this, target));
        if (gate437.probe == 2) gate437 = gate437.observe(ChiContact.reachable(player, target, range, false));
        if (gate437.accept()) return false;
        Location to = target.getLocation(), from = player.getLocation();
        Location view = target instanceof Player victim ? GeneralMethods.getBendingEye(victim) : target.getLocation();
        Vector facing = view.getDirection().setY(0);
        return BloodRules.finaltraumas_cone(to.getX(), to.getY(), to.getZ(), from.getX(), from.getY(), from.getZ(),
                facing.getX(), facing.getZ(), range, threshold);
    }

    public boolean replacesMelee() { return committed; }

    @Override public void progress() { remove(); }
    @Override public String getName() { return "Backstab"; }
    @Override public Location getLocation() { return target == null ? null : target.getLocation(); }
    @Override public long getCooldown() { return MartialInputs.recovery(this, 300); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Backstab.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Backstab.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Backstab.isHarmlessAbility; }
}
