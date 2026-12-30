package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Short-lived effects refreshed by one active cast. */
public final class TemporarySpiritEffects {
    private static final int TICKS = BloodTuning.Constant_TemporarySpiritEffects_TICKS;
    private record Applied(int amplifier, int tick, PotionEffect prior, int priorTick) {
        static boolean matches(Applied prior, PotionEffect effect) {
            var policy = BloodGate.TemporarySpiritEffects_matches;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> prior != null;
                    case 2 -> effect != null;
                    case 3 -> effect.getAmplifier() == prior.amplifier;
                    case 4 -> effect.isAmbient();
                    case 5 -> effect.hasParticles();
                    case 6 -> effect.hasIcon();
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }
        static int decision(Applied prior, PotionEffect effect, int now, int desired, boolean releasing) {
            return BloodRules.soul_effect(releasing, effect != null, matches(prior, effect),
                    effect == null ? 0 : effect.getDuration(), effect == null ? 0 : effect.getAmplifier(),
                    desired, now, prior == null ? 0 : prior.tick, TICKS);
        }
    }

    private final Map<PotionEffectType, Applied> applied = new HashMap<>();

    public void maintain(LivingEntity target, PotionEffectType type, int amplifier) {
        int now = target.getTicksLived();
        var current = target.getPotionEffect(type);
        var previous = applied.get(type);
        long plan = BloodRules.essence_effect(current != null, Applied.matches(previous, current),
                current == null ? 0 : current.getDuration(), current == null ? 0 : current.getAmplifier(),
                amplifier, now, previous == null ? 0 : previous.tick(), previous == null ? 0 : previous.priorTick(), TICKS);
        int action = (int) (plan & 15);
        switch (action) {
            case 0 -> { }
            case BloodRules.ESSENCE_OP_FORGET -> applied.remove(type);
            case BloodRules.ESSENCE_OP_CAPTURE, BloodRules.ESSENCE_OP_REFRESH -> {
                if (target.addPotionEffect(new PotionEffect(type, TICKS, amplifier, true, false, false))) {
                    var prior = action == BloodRules.ESSENCE_OP_REFRESH ? previous.prior() : current;
                    applied.put(type, new Applied(amplifier, now, prior, (int) (plan >> 4)));
                }
            }
            default -> throw new IllegalStateException("Unknown potion maintenance operation");
        }
    }

    public void release(LivingEntity target) {
        int now = target.getTicksLived();
        applied.forEach((type, entry) -> {
            if (Applied.decision(entry, target.getPotionEffect(type), now, 0, true) == 0) return;
            target.removePotionEffect(type);
            var prior = entry.prior();
            if (prior == null) return;
            int remaining = BloodRules.soul_restore_prior(prior.isInfinite(), prior.getDuration(), now, entry.priorTick());
            if (remaining != 0) {
                target.addPotionEffect(new PotionEffect(type, remaining,
                        prior.getAmplifier(), prior.isAmbient(), prior.hasParticles(), prior.hasIcon()));
            }
        });
        applied.clear();
    }
}