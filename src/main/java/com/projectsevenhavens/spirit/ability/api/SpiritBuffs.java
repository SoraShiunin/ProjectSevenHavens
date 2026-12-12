package com.projectsevenhavens.spirit.ability.api;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Highest active Spirit grant wins. A foreign effect of any strength takes precedence. */
public final class SpiritBuffs {
    private static final Map<LivingEntity, Map<PotionEffectType, Slot>> ACTIVE = new IdentityHashMap<>();

    private SpiritBuffs() {}

    public static void maintain(LivingEntity target, Object owner, PotionEffectType type, int amplifier) {
        Slot slot = ACTIVE.computeIfAbsent(target, ignored -> new HashMap<>())
                .computeIfAbsent(type, ignored -> new Slot());
        Integer previous = slot.requests.put(owner, amplifier);
        if (!slot.updating || previous == null || previous != amplifier) slot.refresh(target, type);
    }

    public static void release(LivingEntity target, Object owner, PotionEffectType type) {
        var slots = ACTIVE.get(target);
        Slot slot = slots == null ? null : slots.get(type);
        if (slot != null && slot.requests.remove(owner) != null) slot.refresh(target, type);
    }

    // Bukkit returns snapshots. Relinquish ownership on external changes, even for an identical replacement.
    public static void potionChanged(EntityPotionEffectEvent event) {
        com.projectsevenhavens.spirit.utilities.WishShield.potionChanged(event);
        var slots = ACTIVE.get(event.getEntity());
        if (slots == null) return;
        Slot slot = slots.get(event.getModifiedType());
        if (slot == null) return;
        if (event.getAction() == EntityPotionEffectEvent.Action.CHANGED && !event.isOverride()) return;
        // A nested plugin callback can submit a second, identical effect during our own add.
        if (slot.updating && slot.pending != null && !slot.observed && slot.pending.equals(event.getNewEffect())) {
            slot.observed = true;
            return;
        }
        slot.owned = null;
        slot.interrupted = true;
    }

    private static final class Slot {
        final Map<Object, Integer> requests = new IdentityHashMap<>();
        PotionEffect owned, pending;
        int appliedAt;
        boolean updating, observed, interrupted, changed;

        boolean matches(LivingEntity target, PotionEffect current) {
            return owned != null && current != null && !current.isInfinite()
                    && current.getAmplifier() == owned.getAmplifier()
                    && !current.isAmbient() && !current.hasParticles() && current.hasIcon() == owned.hasIcon()
                    && Math.abs(current.getDuration() - (owned.getDuration() - (target.getTicksLived() - appliedAt))) <= 1;
        }

        void refresh(LivingEntity target, PotionEffectType type) {
            // A Bukkit potion listener may close the link while addPotionEffect is on the stack.
            if (updating) { changed = true; return; }
            updating = true;
            try {
                do {
                    changed = false;
                    reconcile(target, type);
                } while (changed);
            } finally {
                updating = false;
                pending = null;
                if (requests.isEmpty()) {
                    var slots = ACTIVE.get(target);
                    slots.remove(type, this);
                    if (slots.isEmpty()) ACTIVE.remove(target);
                }
            }
        }

        void reconcile(LivingEntity target, PotionEffectType type) {
            int desired = requests.values().stream().mapToInt(Integer::intValue).max().orElse(-1);
            PotionEffect current = target.getPotionEffect(type);
            if (!matches(target, current)) {
                owned = null;
                if (current != null) return;
            } else if (current.getAmplifier() != desired) {
                pending = null;
                target.removePotionEffect(type);
                owned = null;
                if (changed || target.hasPotionEffect(type)) return;
            } else if (current.getDuration() > (type.equals(PotionEffectType.REGENERATION) ? 1 : 10)) {
                return;
            }
            if (desired < 0 || !target.isValid() || target.isDead()) return;
            int duration = type.equals(PotionEffectType.REGENERATION) ? 100 : 20;
            pending = new PotionEffect(type, duration, desired, false, false, !type.equals(PotionEffectType.BLINDNESS));
            interrupted = false;
            observed = false;
            if (target.addPotionEffect(pending) && !interrupted && pending.equals(target.getPotionEffect(type))) {
                owned = pending;
                appliedAt = target.getTicksLived();
            }
            pending = null;
        }
    }
}
