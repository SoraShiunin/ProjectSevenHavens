package com.projectsevenhavens.spirit.ability.api;

import com.google.common.collect.MapMaker;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Highest active Spirit grant wins. A foreign effect of any strength takes precedence. */
public final class SpiritBuffs {
    // Keep the provenance of a fading tether effect until expiry, without retaining its former
    // recipient across unloads. Weak identity keys also separate two logins with the same UUID.
    private static final Map<LivingEntity, Map<PotionEffectType, Slot>> ACTIVE = new MapMaker().weakKeys().makeMap();

    private SpiritBuffs() {}

    public static void maintain(LivingEntity target, Object owner, PotionEffectType type, int amplifier) {
        maintain(target, owner, type, amplifier, false);
    }

    // Tether effects last long enough for periodic effects such as Wither to tick between refreshes.
    static void maintainTether(LivingEntity target, Object owner, PotionEffectType type, int amplifier) {
        maintain(target, owner, type, amplifier, true);
    }

    private record Request(int amplifier, boolean tether) {}

    private static void maintain(LivingEntity target, Object owner, PotionEffectType type, int amplifier, boolean tether) {
        Slot slot = ACTIVE.computeIfAbsent(target, ignored -> new HashMap<>())
                .computeIfAbsent(type, ignored -> new Slot());
        Request request = new Request(amplifier, tether);
        Request previous = slot.requests.put(owner, request);
        if (!slot.updating || !request.equals(previous)) slot.refresh(target, type);
    }

    static boolean suppliedByTether(LivingEntity target, PotionEffect effect) {
        var slots = ACTIVE.get(target);
        Slot slot = slots == null ? null : slots.get(effect.getType());
        return slot != null && slot.tetherGrant && slot.matches(target, effect);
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
        if (!slot.updating && slot.requests.isEmpty()) {
            slots.remove(event.getModifiedType(), slot);
            if (slots.isEmpty()) ACTIVE.remove(event.getEntity());
        }
    }

    private static final class Slot {
        final Map<Object, Request> requests = new IdentityHashMap<>();
        PotionEffect owned, pending;
        int appliedAt;
        boolean updating, observed, interrupted, changed, tetherGrant;

        boolean fadesNaturally() {
            return tetherGrant && owned != null && !owned.getType().equals(PotionEffectType.REGENERATION);
        }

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
                if (requests.isEmpty() && !fadesNaturally()) {
                    var slots = ACTIVE.get(target);
                    slots.remove(type, this);
                    if (slots.isEmpty()) ACTIVE.remove(target);
                }
            }
        }

        void reconcile(LivingEntity target, PotionEffectType type) {
            int desired = -1;
            boolean tether = false;
            for (Request request : requests.values()) {
                if (request.amplifier() > desired) {
                    desired = request.amplifier();
                    tether = request.tether();
                } else if (request.amplifier() == desired) {
                    tether |= request.tether();
                }
            }
            PotionEffect current = target.getPotionEffect(type);
            if (!matches(target, current)) {
                owned = null;
                if (current != null) return;
            } else if (fadesNaturally() && current.getAmplifier() > desired) {
                // Losing the link or a copied buff stops refreshes. A weaker remaining
                // request can take over once the last stronger application has expired.
                return;
            } else if (current.getAmplifier() != desired) {
                pending = null;
                target.removePotionEffect(type);
                owned = null;
                if (changed || target.hasPotionEffect(type)) return;
            } else if (current.getDuration() > (type.equals(PotionEffectType.REGENERATION) ? 1 : 10)) {
                return;
            }
            if (desired < 0 || !target.isValid() || target.isDead()) return;
            // CraftBukkit snapshots use the five-argument constructor, including for the add event.
            int duration = type.equals(PotionEffectType.REGENERATION) ? 100 : tether ? 60 : 20;
            pending = new PotionEffect(type, duration, desired, false, false);
            interrupted = false;
            observed = false;
            if (target.addPotionEffect(pending) && !interrupted && pending.equals(target.getPotionEffect(type))) {
                owned = pending;
                tetherGrant = tether;
                appliedAt = target.getTicksLived();
            }
            pending = null;
        }
    }
}
