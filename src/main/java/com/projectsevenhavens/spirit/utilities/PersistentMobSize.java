package com.projectsevenhavens.spirit.utilities;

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
    private static final double EPS = 1e-6;
    private static final Set<String> EXCLUDED_TAGS = Set.of("wilds:boss", "wilds:uncontrollable", "wilds:air-decoy");
    private static final Set<String> EXCLUDED_KEYS = Set.of("wildsmobs:mob_type", "wildsmobs:visual_owner", "wildsnpcs:npc-id");
    private static final Set<String> EXCLUDED_TYPES = Set.of("ENDER_DRAGON", "WITHER", "WARDEN");

    private PersistentMobSize() {}

    public record Change(UUID mob, AttributeModifier prior, Double savedFactor, double next) {}

    public static boolean eligible(Mob mob) {
        return Bukkit.isPrimaryThread() && mob != null && mob.isValid() && !mob.isDead() && !mob.isInvulnerable()
                && !mob.hasMetadata("NPC") && !mob.hasMetadata("citizens_npc") && !mob.hasMetadata("BendingImmunity")
                && !EXCLUDED_TYPES.contains(mob.getType().name())
                && mob.getScoreboardTags().stream().noneMatch(EXCLUDED_TAGS::contains)
                && mob.getPersistentDataContainer().getKeys().stream().map(NamespacedKey::toString).noneMatch(EXCLUDED_KEYS::contains);
    }

    public static Change prepare(Mob mob, boolean shrink, double step) {
        if (!eligible(mob) || !Double.isFinite(step) || step <= 0) return null;
        step = Math.min(step, 1.5);
        var scale = mob.getAttribute(Attribute.SCALE);
        if (scale == null) return null;
        var prior = findOwned(scale);
        var saved = mob.getPersistentDataContainer().get(KEY, PersistentDataType.DOUBLE);
        double factor = prior == null ? 1 : 1 + prior.getAmount();
        if (!Double.isFinite(factor) || factor < .5 || factor > 2
                || prior != null && prior.getOperation() != AttributeModifier.Operation.MULTIPLY_SCALAR_1
                || prior == null && saved != null || prior != null && (saved == null || !Double.isFinite(saved)
                || Math.abs(saved - factor) > EPS)) return null;
        double next = Math.clamp(Math.round((factor + (shrink ? -step : step)) * 1_000_000) / 1_000_000d, .5, 2);
        return Math.abs(next - factor) <= EPS ? null : new Change(mob.getUniqueId(), prior, saved, next);
    }

    private static AttributeModifier findOwned(AttributeInstance attribute) {
        return attribute.getModifiers().stream().filter(m -> m.getKey().equals(KEY)).findFirst().orElse(null);
    }

    public static boolean apply(Mob mob, Change change) {
        if (!eligible(mob) || change == null || !mob.getUniqueId().equals(change.mob)
                || !Double.isFinite(change.next) || change.next < .5 || change.next > 2) return false;
        var scale = mob.getAttribute(Attribute.SCALE);
        var data = mob.getPersistentDataContainer();
        if (scale == null || !Objects.equals(findOwned(scale), change.prior)
                || !Objects.equals(data.get(KEY, PersistentDataType.DOUBLE), change.savedFactor)) return false;
        try {
            if (change.prior != null) scale.removeModifier(change.prior);
            if (Math.abs(change.next - 1) > EPS) {
                scale.addModifier(new AttributeModifier(KEY, change.next - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
                data.set(KEY, PersistentDataType.DOUBLE, change.next);
            } else data.remove(KEY);
            return true;
        } catch (RuntimeException rejected) {
            var installed = findOwned(scale);
            if (installed != null) scale.removeModifier(installed);
            if (change.prior != null) scale.addModifier(change.prior);
            if (change.savedFactor == null) data.remove(KEY);
            else data.set(KEY, PersistentDataType.DOUBLE, change.savedFactor);
            return false;
        }
    }
}
