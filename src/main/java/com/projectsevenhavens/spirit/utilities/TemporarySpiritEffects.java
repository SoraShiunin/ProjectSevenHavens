package com.projectsevenhavens.spirit.utilities;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Short-lived effects refreshed by one active cast. */
public final class TemporarySpiritEffects {
    private static final int TICKS = 30;
    private record Applied(int amplifier, int tick, PotionEffect prior, int priorTick) {
        boolean matches(PotionEffect effect, int now) {
            return effect != null && effect.getAmplifier() == amplifier && effect.isAmbient()
                    && !effect.hasParticles() && !effect.hasIcon()
                    && Math.abs(effect.getDuration() - (TICKS - (now - tick))) <= 1;
        }
    }

    private final Map<PotionEffectType, Applied> applied = new HashMap<>();

    public void maintain(LivingEntity target, PotionEffectType type, int amplifier) {
        int now = target.getTicksLived();
        var current = target.getPotionEffect(type);
        var previous = applied.get(type);
        boolean owned = previous != null && previous.matches(current, now);
        if (!owned && current != null && current.getAmplifier() >= amplifier) {
            applied.remove(type);
            return;
        }
        if (owned && current.getDuration() > 15) return;
        if (target.addPotionEffect(new PotionEffect(type, TICKS, amplifier, true, false, false))) {
            applied.put(type, new Applied(amplifier, now, owned ? previous.prior() : current,
                    owned ? previous.priorTick() : now));
        }
    }

    public void release(LivingEntity target) {
        int now = target.getTicksLived();
        applied.forEach((type, entry) -> {
            if (!entry.matches(target.getPotionEffect(type), now)) return;
            target.removePotionEffect(type);
            var prior = entry.prior();
            if (prior == null) return;
            int remaining = prior.getDuration() - (now - entry.priorTick());
            if (prior.isInfinite() || remaining > 0) {
                target.addPotionEffect(new PotionEffect(type, prior.isInfinite() ? -1 : remaining,
                        prior.getAmplifier(), prior.isAmbient(), prior.hasParticles(), prior.hasIcon()));
            }
        });
        applied.clear();
    }
}