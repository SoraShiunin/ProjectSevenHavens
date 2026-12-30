package com.projectsevenhavens.spirit.ability.api;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
        var effectGate283 = BloodGate.SpiritBuffs_maintain_effect1.observe(slot.updating);
        if (effectGate283.probe == 2) effectGate283 = effectGate283.observe(request.equals(previous));
        if (effectGate283.accept()) slot.refresh(target, type);
    }

    static boolean suppliedByTether(LivingEntity target, PotionEffect effect) {
        var slots = ACTIVE.get(target);
        Slot slot = slots == null ? null : slots.get(effect.getType());
        var decision825 = BloodGate.SpiritBuffs_suppliedByTether_decision1.observe(slot != null);
        if (decision825.probe == 2) decision825 = decision825.observe(slot.tetherGrant);
        if (decision825.probe == 3) decision825 = decision825.observe(slot.matches(target, effect));
        return decision825.accept();
    }

    public static void release(LivingEntity target, Object owner, PotionEffectType type) {
        var slots = ACTIVE.get(target);
        Slot slot = slots == null ? null : slots.get(type);
        var effectGate284 = BloodGate.SpiritBuffs_release_effect1.observe(slot != null);
        if (effectGate284.probe == 2) effectGate284 = effectGate284.observe(slot.requests.remove(owner) != null);
        if (effectGate284.accept()) slot.refresh(target, type);
    }

    // Bukkit returns snapshots. Relinquish ownership on external changes, even for an identical replacement.
    public static void potionChanged(EntityPotionEffectEvent event) {
        com.projectsevenhavens.spirit.utilities.WishShield.potionChanged(event);
        var slots = ACTIVE.get(event.getEntity());
        if (slots == null) return;
        Slot slot = slots.get(event.getModifiedType());
        if (slot == null) return;
        int action = BloodRules.spirits_potion(event.getAction() == EntityPotionEffectEvent.Action.CHANGED,
                event.isOverride(), slot.updating, slot.observed,
                slot.pending != null && slot.pending.equals(event.getNewEffect()), !slot.requests.isEmpty());
        if (action == 0) return;
        if (action == 1) {
            slot.observed = true;
            return;
        }
        slot.owned = null;
        slot.interrupted = true;
        if (action == 3) {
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
            var policy = BloodGate.SpiritBuffs_fadesNaturally;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> tetherGrant;
                    case 2 -> owned != null;
                    case 3 -> owned.getType().equals(PotionEffectType.REGENERATION);
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        boolean matches(LivingEntity target, PotionEffect current) {
            var decision826 = BloodGate.SpiritBuffs_matches_decision1.observe(owned != null);
            if (decision826.probe == 2) decision826 = decision826.observe(current != null);
            if (decision826.probe == 3) decision826 = decision826.observe(BloodRules.spirits_owned(current.isInfinite(), current.getAmplifier(), owned.getAmplifier(), current.isAmbient(), current.hasParticles(), current.hasIcon() == owned.hasIcon(), current.getDuration(), owned.getDuration(), target.getTicksLived(), appliedAt));
            return decision826.accept();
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
                var gate1626 = BloodGate.SpiritBuffs_refresh_gate1.observe(requests.isEmpty());
                if (gate1626.probe == 2) gate1626 = gate1626.observe(fadesNaturally());
                if (gate1626.accept()) {
                    var slots = ACTIVE.get(target);
                    slots.remove(type, this);
                    if (slots.isEmpty()) ACTIVE.remove(target);
                }
            }
        }

        void reconcile(LivingEntity target, PotionEffectType type) {
            int[] grants = new int[2 + requests.size() * 2];
            int i = 2;
            for (Request request : requests.values()) {
                grants[i++] = request.amplifier();
                grants[i++] = request.tether() ? 1 : 0;
            }
            PotionEffect current = target.getPotionEffect(type);
            boolean matching = matches(target, current);
            if (!matching) owned = null;
            int action = BloodRules.spirits_buffs(grants, current != null, matching,
                    matching ? current.getAmplifier() : 0, matching ? current.getDuration() : 0,
                    tetherGrant, type.equals(PotionEffectType.REGENERATION));
            int desired = grants[0];
            boolean tether = grants[1] != 0;
            if (action == 0) return;
            if (action < 0) {
                pending = null;
                target.removePotionEffect(type);
                owned = null;
                var gate1627 = BloodGate.SpiritBuffs_reconcile_gate1.observe(changed);
                if (gate1627.probe == 2) gate1627 = gate1627.observe(target.hasPotionEffect(type));
                if (gate1627.accept()) return;
            }
            var gate1628 = BloodGate.SpiritBuffs_reconcile_gate2.observe(desired < 0);
            if (gate1628.probe == 2) gate1628 = gate1628.observe(target.isValid());
            if (gate1628.probe == 3) gate1628 = gate1628.observe(target.isDead());
            if (gate1628.accept()) return;
            // CraftBukkit snapshots use the five-argument constructor, including for the add event.
            int duration = Math.abs(action);
            pending = new PotionEffect(type, duration, desired, false, false);
            interrupted = false;
            observed = false;
            var gate1629 = BloodGate.SpiritBuffs_reconcile_gate3.observe(target.addPotionEffect(pending));
            if (gate1629.probe == 2) gate1629 = gate1629.observe(interrupted);
            if (gate1629.probe == 3) gate1629 = gate1629.observe(pending.equals(target.getPotionEffect(type)));
            if (gate1629.accept()) {
                owned = pending;
                tetherGrant = tether;
                appliedAt = target.getTicksLived();
            }
            pending = null;
        }
    }
}
