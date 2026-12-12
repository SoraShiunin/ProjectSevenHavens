package com.projectsevenhavens.chiblocking;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Tracks short ambient effects owned by one stance or Avatar State. */
public final class StanceEffects {
	private final int duration;
	private boolean closed;

	StanceEffects() {
		this(10);
	}

	public StanceEffects(int duration) {
		this.duration = duration;
	}

	private record Applied(int amplifier, int tick, PotionEffect prior, int priorTick) {
		boolean matches(PotionEffect effect, int now, int duration) {
			return effect != null && !effect.isInfinite() && effect.getAmplifier() == amplifier && effect.isAmbient()
					&& !effect.hasParticles() && !effect.hasIcon()
					&& Math.abs(effect.getDuration() - (duration - (now - tick))) <= 1;
		}
	}

	private final Map<PotionEffectType, Applied> applied = new HashMap<>();

	public void maintain(Player player, PotionEffectType type, int amplifier) {
		if (closed) return;
		int now = player.getTicksLived();
		PotionEffect current = player.getPotionEffect(type);
		Applied previous = applied.get(type);
		boolean owned = previous != null && previous.matches(current, now, duration);
		if (!owned && current != null && current.getAmplifier() >= amplifier) {
			applied.remove(type);
			return;
		}
		if (owned && current.getAmplifier() == amplifier && current.getDuration() > (duration == 10 ? 2 : 1)) return;
		PotionEffect request = new PotionEffect(type, duration, amplifier, true, false, false);
		if (player.addPotionEffect(request) && request.equals(player.getPotionEffect(type))) {
			applied.put(type, new Applied(amplifier, now, owned ? previous.prior() : current,
					owned ? previous.priorTick() : now));
			if (closed) clear(player); // An effect listener ended the ability during application.
		}
	}

	public void clear(Player player) {
		closed = true;
		int now = player.getTicksLived();
		applied.forEach((type, entry) -> {
			if (!entry.matches(player.getPotionEffect(type), now, duration)) return;
			player.removePotionEffect(type);
			PotionEffect prior = entry.prior();
			if (prior == null || player.hasPotionEffect(type) || player.isDead()) return;
			int remaining = prior.getDuration() - (now - entry.priorTick());
			if (prior.isInfinite() || remaining > 0) {
				player.addPotionEffect(new PotionEffect(type, prior.isInfinite() ? -1 : remaining,
						prior.getAmplifier(), prior.isAmbient(), prior.hasParticles(), prior.hasIcon()));
			}
		});
		applied.clear();
	}
}
