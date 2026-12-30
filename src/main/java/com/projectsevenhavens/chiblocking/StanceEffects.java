package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
			var decision329 = BloodGate.StanceEffects_matches_decision1.observe(effect != null);
			if (decision329.probe == 2) decision329 = decision329.observe(BloodRules.fists_owned(amplifier, tick, now, duration, effect.isInfinite(), effect.getAmplifier(), effect.isAmbient(), effect.hasParticles(), effect.hasIcon(), effect.getDuration()));
			return decision329.accept();
		}
	}

	private final Map<PotionEffectType, Applied> applied = new HashMap<>();

	public void maintain(Player player, PotionEffectType type, int amplifier) {
		if (closed) return;
		int now = player.getTicksLived();
		PotionEffect current = player.getPotionEffect(type);
		Applied previous = applied.get(type);
		var decision330 = BloodGate.StanceEffects_maintain_decision1.observe(previous != null);
		if (decision330.probe == 2) decision330 = decision330.observe(previous.matches(current, now, duration));
		boolean owned = decision330.accept();
		int action = BloodRules.chi_stance_effect(owned, current != null, current == null ? 0 : current.getAmplifier(),
				amplifier, current == null ? 0 : current.getDuration(), duration);
		if (action < 0) applied.remove(type);
		if (action <= 0) return;
		PotionEffect request = new PotionEffect(type, duration, amplifier, true, false, false);
		var gate516 = BloodGate.StanceEffects_maintain_gate1.observe(player.addPotionEffect(request));
		if (gate516.probe == 2) gate516 = gate516.observe(request.equals(player.getPotionEffect(type)));
		if (gate516.accept()) {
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
			var gate517 = BloodGate.StanceEffects_clear_gate1.observe(prior == null);
			if (gate517.probe == 2) gate517 = gate517.observe(player.hasPotionEffect(type));
			if (gate517.probe == 3) gate517 = gate517.observe(player.isDead());
			if (gate517.accept()) return;
			int remaining = BloodRules.fists_restore(prior.isInfinite(), prior.getDuration(), now, entry.priorTick());
			if (remaining != 0) {
				player.addPotionEffect(new PotionEffect(type, remaining,
						prior.getAmplifier(), prior.isAmbient(), prior.hasParticles(), prior.hasIcon()));
			}
		});
		applied.clear();
	}
}
