package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;

/** Finite Wish absorption. All entry points run on the server thread. */
public final class WishShield {
    private static final Map<Player, WishShield> ACTIVE = new IdentityHashMap<>();
    private static final PotionEffectType TYPE = PotionEffectType.ABSORPTION;
    private static final double EPSILON = BloodTuning.Constant_WishShield_EPSILON;
    private static boolean clearing;

    private final Player owner;
    private final World world;
    private final String ability;
    private final PotionEffect grant;
    private final long expires;
    private final double[] pool = new double[2];
    private final int appliedAt;
    private boolean opening = true;
    private boolean observed;
    private boolean interrupted;
    private boolean closed;
    private double remaining;

    private WishShield(CoreAbility cast, int ticks, int amplifier) {
        owner = cast.getPlayer();
        world = owner.getWorld();
        ability = cast.getName();
        // Spigot derives the icon flag from particles in both the potion event and the live snapshot.
        grant = new PotionEffect(TYPE, ticks, amplifier, false, false);
        expires = BloodRules.finalcoronas_grant(CoreAbility.getCurrentTick(), ticks, amplifier, EPSILON, pool);
        appliedAt = owner.getTicksLived();
    }

    /** Never borrow or extend an existing pool, even when it is smaller than the reward. */
    public static void install(CoreAbility cast, double amount, long duration) {
        Player target = cast.getPlayer();
        int[] plan = new int[2];
        var decision1036 = BloodGate.WishShield_install_decision1.observe(clearing);
        if (decision1036.probe == 2) decision1036 = decision1036.observe(cast.isRemoved());
        if (decision1036.probe == 3) decision1036 = decision1036.observe(BloodRules.soul_wish(amount, duration, ACTIVE.size(), plan));
        if (decision1036.probe == 4) decision1036 = decision1036.observe(ACTIVE.containsKey(target));
        if (decision1036.probe == 5) decision1036 = decision1036.observe(target.hasPotionEffect(TYPE));
        if (decision1036.probe == 6) decision1036 = decision1036.observe(target.getAbsorptionAmount() != 0);
        if (decision1036.accept()) return;
        WishShield shield = new WishShield(cast, plan[0], plan[1]);
        ACTIVE.put(target, shield);
        boolean installed = false;
        try {
            var gate2203 = BloodGate.WishShield_install_gate1.observe(target.addPotionEffect(shield.grant));
            if (gate2203.probe == 2) gate2203 = gate2203.observe(shield.observed);
            if (gate2203.probe == 3) gate2203 = gate2203.observe(shield.interrupted);
            if (gate2203.probe == 4) gate2203 = gate2203.observe(shield.grant.equals(target.getPotionEffect(TYPE)));
            if (gate2203.accept()) return;
            shield.opening = false;
            shield.remaining = target.getAbsorptionAmount();
            int grant = BloodRules.finalcoronas_pool(true, amount, shield.remaining, shield.remaining, shield.pool);
            if (grant == 0) return;
            var gate2204 = BloodGate.WishShield_install_gate2.observe(cast.isRemoved());
            if (gate2204.probe == 2) gate2204 = gate2204.observe(shield.allowed());
            if (gate2204.probe == 3) gate2204 = gate2204.observe(shield.closed);
            if (gate2204.probe == 4) gate2204 = gate2204.observe(grant == 1);
            if (gate2204.accept()) {
                shield.close();
                return;
            }
            if (!shield.owns()) return;
            // Only reduce the absorption granted by vanilla. Never create an attribute modifier.
            if (BloodRules.finalcoronas_pool(false, amount, target.getAbsorptionAmount(),
                    target.getAbsorptionAmount(), shield.pool) == 3) target.setAbsorptionAmount(shield.pool[1]);
            shield.remaining = target.getAbsorptionAmount();
            installed = true;
        } finally {
            shield.opening = false;
            if (!installed) ACTIVE.remove(target, shield);
        }
    }

    /** Called at MONITOR after cancellation checks. Bukkit exposes snapshots instead of effect identity. */
    public static void potionChanged(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player target) || !TYPE.equals(event.getModifiedType())) return;
        WishShield shield = ACTIVE.get(target);
        if (shield == null) return;
        int action = BloodRules.spirits_potion(event.getAction() == EntityPotionEffectEvent.Action.CHANGED,
                event.isOverride(), shield.opening, shield.observed,
                event.getOldEffect() == null && shield.grant.equals(event.getNewEffect()), false);
        if (action == 0) return;
        if (action == 1) {
            shield.observed = true;
            return;
        }
        shield.interrupted = true;
        if (action == 3) ACTIVE.remove(target, shield);
    }

    private boolean allowed() {
        var gate2205 = BloodGate.WishShield_allowed_gate1.observe(owner.isOnline());
        if (gate2205.probe == 2) gate2205 = gate2205.observe(owner.isValid());
        if (gate2205.probe == 3) gate2205 = gate2205.observe(owner.isDead());
        if (gate2205.probe == 4) gate2205 = gate2205.observe(owner.getWorld() != world);
        if (gate2205.accept()) return false;
        var point = owner.getLocation();
        var decision1037 = BloodGate.WishShield_allowed_decision1.observe(point.getBlockY() >= world.getMinHeight());
        if (decision1037.probe == 2) decision1037 = decision1037.observe(point.getBlockY() < world.getMaxHeight());
        if (decision1037.probe == 3) decision1037 = decision1037.observe(world.getWorldBorder().isInside(point));
        if (decision1037.probe == 4) decision1037 = decision1037.observe(world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
        if (decision1037.probe == 5) decision1037 = decision1037.observe(GeneralMethods.isRegionProtectedFromBuild(owner, ability, point));
        return decision1037.accept();
    }

    private boolean owns() {
        var current = owner.getPotionEffect(TYPE);
        if (current == null) return false;
        var decision1038 = BloodGate.WishShield_owns_decision1.observe(current.isInfinite());
        if (decision1038.probe == 2) decision1038 = decision1038.observe(current.isAmbient());
        if (decision1038.probe == 3) decision1038 = decision1038.observe(current.hasParticles());
        if (decision1038.probe == 4) decision1038 = decision1038.observe(current.hasIcon() == grant.hasIcon());
        if (decision1038.probe == 5) decision1038 = decision1038.observe(current.getAmplifier() == grant.getAmplifier());
        boolean signature = decision1038.accept();
        return BloodRules.soul_owns_wish(interrupted, owner.getAbsorptionAmount(), remaining, signature,
                current.getDuration(), grant.getDuration(), owner.getTicksLived(), appliedAt);
    }

    public static void tick() {
        for (var shield : List.copyOf(ACTIVE.values())) {
            var gate2206 = BloodGate.WishShield_tick_gate1.observe(shield.opening);
            if (gate2206.probe == 2) gate2206 = gate2206.observe(shield.closed);
            if (gate2206.accept()) continue;
            var effectGate420 = BloodGate.WishShield_tick_effect1.observe(CoreAbility.getCurrentTick() >= shield.expires);
            if (effectGate420.probe == 2) effectGate420 = effectGate420.observe(shield.allowed());
            if (effectGate420.probe == 3) effectGate420 = effectGate420.observe(shield.owns());
            if (effectGate420.accept()) shield.close();
            else shield.remaining = shield.owner.getAbsorptionAmount();
        }
    }

    private void close() {
        closed = true;
        var effectGate421 = BloodGate.WishShield_close_effect1.observe(opening);
        if (effectGate421.probe == 2) effectGate421 = effectGate421.observe(ACTIVE.remove(owner, this));
        if (effectGate421.probe == 3) effectGate421 = effectGate421.observe(owns());
        if (effectGate421.accept()) owner.removePotionEffect(TYPE);
    }

    public static void release(Player player) {
        var shield = ACTIVE.get(player);
        if (shield != null) shield.close();
    }

    public static void clear() {
        if (clearing) return;
        clearing = true;
        try {
            for (var shield : List.copyOf(ACTIVE.values())) shield.close();
        } finally {
            clearing = false;
        }
    }
}
