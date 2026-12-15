package com.projectsevenhavens.firebending.util;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.ability.Ability;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.firebending.HeatControl;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.DamageHandler;

public class FireDamageTimer {

	private static final Map<Entity, Ability> ABILITIES = new ConcurrentHashMap<>();
	private static final double DAMAGE = 1;
	private static final Map<Entity, Player> INSTANCES = new ConcurrentHashMap<>();
	private static final Map<Entity, Long> TIMES = new ConcurrentHashMap<>();

	/** A contact may extend a burn. A shorter burn must not steal its remaining damage or attribution. */
	public static void ignite(CoreAbility cast, LivingEntity target, int ticks) {
		if (ticks <= 0 || cast.isRemoved() || !cast.isStarted()) return;
		Player source = cast.getPlayer();
		int duration = Math.min(ticks, 1200);
		if (source == null || !source.isOnline() || source.isDead() || target.getFireTicks() >= duration
				|| !com.projectsevenhavens.ability.FireAbility.canAffectTarget(cast, target)
				|| cast.isRemoved() || source.getWorld() != target.getWorld() || target.isDead()
				|| !target.isValid() || target.getFireTicks() >= duration) return;
		// A confirmed ignition also touches restraints wrapped around the target.
		var at = target.getBoundingBox().getCenter().toLocation(target.getWorld());
		ContactFields.transform(cast, at,
		        ElementalPart.FLAME, () -> true);
		if (cast.isRemoved() || !target.isValid() || target.isDead() || source.getWorld() != target.getWorld()) return;
		target.setFireTicks(duration);
		if (target.getFireTicks() >= duration) new FireDamageTimer(target, source, cast);
	}

	/**
	 * Deprecated. Use FireDamageTimer#FireDamageTimer(final Entity entity, Final Player source, Ability abil)
	 * instead.
	 * @param entity affected entity.
	 * @param source player who used the fire move.
	 */
	@Deprecated
	public FireDamageTimer(final Entity entity, final Player source) {
		this(entity, source, null, false);
	}
	
	public FireDamageTimer(final Entity entity, final Player source, Ability abil) {
		this(entity, source, abil, false);
	}

	public FireDamageTimer(final Entity entity, final Player source, Ability abil, final boolean affectSelf) {
		if (entity == null || source == null || entity.getEntityId() == source.getEntityId() && !affectSelf) {
			return;
		}

		INSTANCES.put(entity, source);
		if (abil == null) ABILITIES.remove(entity);
		else ABILITIES.put(entity, abil);
	}

	public static boolean isEnflamed(final Entity entity) {
		if (!INSTANCES.containsKey(entity)) return false;
		long tick = CoreAbility.getCurrentTick();
		Long previous = TIMES.put(entity, tick);
		return previous == null || previous != tick;
	}
	
	public static void dealFlameDamage(final Entity entity, final double damage) {
		if (INSTANCES.containsKey(entity) && entity instanceof LivingEntity) {
			if (entity instanceof Player) {
				if (!HeatControl.canBurn((Player) entity)) {
					return;
				}
			}
			final LivingEntity Lentity = (LivingEntity) entity;
			final Player source = INSTANCES.get(entity);
			
			// Independent burns must never inherit the latest ability used elsewhere.
			final Ability ability = ABILITIES.get(entity);
			if (source == null || !source.isOnline() || source.getWorld() != entity.getWorld()) return;
			if (ability instanceof com.projectsevenhavens.ability.FireAbility fire && !entity.equals(source)
					&& !com.projectsevenhavens.ability.FireAbility.canAffectTarget(fire, Lentity)) return;
			if (ability == null) {
				var fire = CoreAbility.getAbilitiesByElement(Element.FIRE);
				if (fire.isEmpty()) return;
				DamageHandler.damageEntity(Lentity, source, damage, fire.get(0), false, true);
			} else {
				DamageHandler.damageEntity(Lentity, source, damage, ability, false, true);
			}
			
		}
	}

	public static void dealFlameDamage(final Entity entity) {
		dealFlameDamage(entity, DAMAGE);
	}

	public static void handleFlames() {
		for (final Entity entity : INSTANCES.keySet()) {
			Player source = INSTANCES.get(entity);
			if (!entity.isValid() || entity.isDead() || entity.getFireTicks() <= 0
					|| source == null || !source.isOnline() || source.getWorld() != entity.getWorld()) {
				INSTANCES.remove(entity);
				ABILITIES.remove(entity);
				TIMES.remove(entity);
			}
		}
	}

	/**
	 * Util so that players can find benders who were hurt/killed by bending
	 * fire as opened to regular firetick.
	 * @return Map from Entity to Player, entity on fire to player who set them
	 * alight with firebending.
	 */
	public static Map<Entity, Player> getInstances() {
		return INSTANCES;
	}
}
