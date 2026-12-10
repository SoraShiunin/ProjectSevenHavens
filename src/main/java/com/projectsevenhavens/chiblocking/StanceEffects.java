package com.projectsevenhavens.chiblocking;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Tracks the short potion effects owned by the active chi stance. */
final class StanceEffects {
	private static final int DURATION = 10;

	private record Applied(int amplifier, int tick, PotionEffect prior, int priorTick) {
		boolean matches(PotionEffect effect, int now) {
			return effect != null && effect.getAmplifier() == amplifier && effect.isAmbient()
					&& !effect.hasParticles() && !effect.hasIcon()
					&& Math.abs(effect.getDuration() - (DURATION - (now - tick))) <= 1;
		}
	}

	private final Map<PotionEffectType, Applied> applied = new HashMap<>();

	void maintain(Player player, PotionEffectType type, int amplifier) {
		int now = player.getTicksLived();
		PotionEffect current = player.getPotionEffect(type);
		Applied previous = applied.get(type);
		boolean owned = previous != null && previous.matches(current, now);
		if (!owned && current != null && current.getAmplifier() >= amplifier) {
			applied.remove(type);
			return;
		}
		if (owned && current.getAmplifier() == amplifier && current.getDuration() > 2) return;
		if (player.addPotionEffect(new PotionEffect(type, DURATION, amplifier, true, false, false))) {
			applied.put(type, new Applied(amplifier, now, owned ? previous.prior() : current,
					owned ? previous.priorTick() : now));
		}
	}

	void clear(Player player) {
		int now = player.getTicksLived();
		applied.forEach((type, entry) -> {
			if (!entry.matches(player.getPotionEffect(type), now)) return;
			player.removePotionEffect(type);
			PotionEffect prior = entry.prior();
			if (prior == null) return;
			int remaining = prior.getDuration() - (now - entry.priorTick());
			if (prior.isInfinite() || remaining > 0) {
				player.addPotionEffect(new PotionEffect(type, prior.isInfinite() ? -1 : remaining,
						prior.getAmplifier(), prior.isAmbient(), prior.hasParticles(), prior.hasIcon()));
			}
		});
		applied.clear();
	}
}
