package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Mob;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.persistence.PersistentDataType;

/** The permanent mob ability owns one identified modifier. It does not set the base scale. */
public final class PersistentMobSize {
    private static final NamespacedKey KEY = new NamespacedKey("projectsevenhavens", "scale_mob");
    private static final double EPS = BloodTuning.Constant_PersistentMobSize_EPS;
    private static final Set<String> EXCLUDED_TAGS = Set.of("wilds:boss", "wilds:uncontrollable", "wilds:air-decoy");
    private static final Set<String> EXCLUDED_KEYS = Set.of("wildsmobs:mob_type", "wildsmobs:visual_owner", "wildsnpcs:npc-id");
    private static final Set<String> EXCLUDED_TYPES = Set.of("ENDER_DRAGON", "WITHER", "WARDEN");

    private PersistentMobSize() {}

    public record Change(UUID mob, AttributeModifier prior, Double savedFactor, double next) {}

    public static boolean eligible(Mob mob) {
        var policy = BloodGate.PersistentMobSize_eligible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Bukkit.isPrimaryThread();
                case 2 -> mob != null;
                case 3 -> mob.isValid();
                case 4 -> mob.isDead();
                case 5 -> mob.isInvulnerable();
                case 6 -> mob.hasMetadata("NPC");
                case 7 -> mob.hasMetadata("citizens_npc");
                case 8 -> mob.hasMetadata("BendingImmunity");
                case 9 -> EXCLUDED_TYPES.contains(mob.getType().name());
                case 10 -> mob.getScoreboardTags().stream().noneMatch(EXCLUDED_TAGS::contains);
                case 11 -> mob.getPersistentDataContainer().getKeys().stream().map(NamespacedKey::toString).noneMatch(EXCLUDED_KEYS::contains);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static Change prepare(Mob mob, boolean shrink, double step) {
        var gate2144 = BloodGate.PersistentMobSize_prepare_gate1.observe(eligible(mob));
        if (gate2144.probe == 2) gate2144 = gate2144.observe(Double.isFinite(step));
        if (gate2144.probe == 3) gate2144 = gate2144.observe(step <= 0);
        if (gate2144.accept()) return null;
        var scale = mob.getAttribute(Attribute.SCALE);
        if (scale == null) return null;
        var prior = findOwned(scale);
        var saved = mob.getPersistentDataContainer().get(KEY, PersistentDataType.DOUBLE);
        double next = BloodRules.soul_mob_size(shrink, step, prior != null,
                prior != null && prior.getOperation() == AttributeModifier.Operation.MULTIPLY_SCALAR_1,
                prior == null ? 0 : prior.getAmount(), saved != null, saved == null ? 0 : saved);
        return next == 0 ? null : new Change(mob.getUniqueId(), prior, saved, next);
    }

    private static AttributeModifier findOwned(AttributeInstance attribute) {
        return attribute.getModifiers().stream().filter(m -> m.getKey().equals(KEY)).findFirst().orElse(null);
    }

    public static boolean apply(Mob mob, Change change) {
        var gate2145 = BloodGate.PersistentMobSize_apply_gate1.observe(eligible(mob));
        if (gate2145.probe == 2) gate2145 = gate2145.observe(change == null);
        if (gate2145.probe == 3) gate2145 = gate2145.observe(mob.getUniqueId().equals(change.mob));
        if (gate2145.accept()) return false;
        long plan = BloodRules.essence_mob(change.next, EPS, change.prior != null, change.savedFactor != null, false);
        if (plan == 0) return false;
        var scale = mob.getAttribute(Attribute.SCALE);
        var data = mob.getPersistentDataContainer();
        var gate2146 = BloodGate.PersistentMobSize_apply_gate2.observe(scale == null);
        if (gate2146.probe == 2) gate2146 = gate2146.observe(Objects.equals(findOwned(scale), change.prior));
        if (gate2146.probe == 3) gate2146 = gate2146.observe(Objects.equals(data.get(KEY, PersistentDataType.DOUBLE), change.savedFactor));
        if (gate2146.accept()) return false;
        boolean rollback = false;
        while (plan != 0) {
            try {
                switch ((int) (plan & 15)) {
                    case BloodRules.ESSENCE_OP_REMOVE_PRIOR -> scale.removeModifier(change.prior);
                    case BloodRules.ESSENCE_OP_ATTACH -> scale.addModifier(new AttributeModifier(KEY, change.next - 1,
                            AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
                    case BloodRules.ESSENCE_OP_SAVE -> data.set(KEY, PersistentDataType.DOUBLE, change.next);
                    case BloodRules.ESSENCE_OP_ERASE -> data.remove(KEY);
                    case BloodRules.ESSENCE_OP_DETACH -> {
                        var installed = findOwned(scale);
                        if (installed != null) scale.removeModifier(installed);
                    }
                    case BloodRules.ESSENCE_OP_RESTORE_PRIOR -> scale.addModifier(change.prior);
                    case BloodRules.ESSENCE_OP_RESTORE_SAVED -> data.set(KEY, PersistentDataType.DOUBLE, change.savedFactor);
                    default -> throw new IllegalStateException("Unknown persistent scale operation");
                }
                plan >>>= 4;
            } catch (RuntimeException rejected) {
                if (rollback) throw rejected;
                rollback = true;
                plan = BloodRules.essence_mob(change.next, EPS, change.prior != null, change.savedFactor != null, true);
            }
        }
        return !rollback;
    }
}
