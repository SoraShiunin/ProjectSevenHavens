package com.projectsevenhavens.util;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffect;

import com.projectsevenhavens.ability.CoreAbility;

public class TempPotionEffect {

	private static final Map<UUID, TempPotionEffect> instances = new ConcurrentHashMap<>();

	private int ID = Integer.MIN_VALUE;
	private final Map<Integer, PotionInfo> infos = new ConcurrentHashMap<Integer, PotionInfo>();
	private final LivingEntity entity;

	public TempPotionEffect(final LivingEntity entity, final PotionEffect effect) {
		this(entity, effect, System.currentTimeMillis());
	}

	public TempPotionEffect(final LivingEntity entity, final PotionEffect effect, final long starttime) {
		this(entity, effect, starttime, 0);
	}

	private TempPotionEffect(LivingEntity entity, PotionEffect effect, long start, long delay) {
		this.entity = entity;
		// A reconnect may reuse the UUID while the previous queue is pending.
		TempPotionEffect target = instances.compute(entity.getUniqueId(), (id, prior) ->
				prior == null || prior.entity != entity ? this : prior);
		int key = target.ID;
		long[] deadline = new long[1];
		target.ID = BloodRules.vest_schedule(key, start, delay, deadline);
		target.infos.put(key, new PotionInfo(deadline[0], delay > 0, effect));
	}

	public static void progressAll() {
		for (TempPotionEffect queue : instances.values()) queue.progress();
	}

	private void addEffect(final PotionEffect effect) {
		PotionEffect active = entity.getPotionEffect(effect.getType());
		long[] tail = new long[2];
		int action = BloodRules.vest_potion(active != null,
				active == null ? 0 : active.getAmplifier(), active == null ? 0 : active.getDuration(),
				effect.getAmplifier(), effect.getDuration(), tail);
		if (action == 1) entity.addPotionEffect(effect);
		if (action == 2) {
			var later = new PotionEffect(effect.getType(), (int)tail[0], effect.getAmplifier(),
					effect.isAmbient(), effect.hasParticles(), effect.hasIcon());
			new TempPotionEffect(entity, later, CoreAbility.getCurrentTick(), tail[1]);
		}
	}

	private void progress() {
		if (!entity.isValid() || entity.isDead()) {
			instances.remove(entity.getUniqueId(), this);
			return;
		}
		for (var entry : infos.entrySet()) {
			var info = entry.getValue();
			long now = info.ticks() ? CoreAbility.getCurrentTick() : System.currentTimeMillis();
			if (BloodRules.vest_due(info.start(), now, info.ticks()) && infos.remove(entry.getKey(), info)) {
				addEffect(info.effect());
			}
		}
		if (infos.isEmpty()) instances.remove(entity.getUniqueId(), this);
	}

	private record PotionInfo(long start, boolean ticks, PotionEffect effect) { }
}
