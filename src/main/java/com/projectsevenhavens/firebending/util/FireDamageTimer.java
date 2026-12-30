package com.projectsevenhavens.firebending.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
	private static final double DAMAGE = BloodTuning.Constant_FireDamageTimer_DAMAGE;
	private static final Map<Entity, Player> INSTANCES = new ConcurrentHashMap<>();
	private static final Map<Entity, Long> TIMES = new ConcurrentHashMap<>();

	/** A contact may extend a burn. A shorter burn must not steal its remaining damage or attribution. */
	public static void ignite(CoreAbility cast, LivingEntity target, int ticks) {
		int duration = BloodRules.fire_ignition(ticks, 0);
		var gate1539 = BloodGate.FireDamageTimer_ignite_gate1.observe(duration == 0);
		if (gate1539.probe == 2) gate1539 = gate1539.observe(cast.isRemoved());
		if (gate1539.probe == 3) gate1539 = gate1539.observe(cast.isStarted());
		if (gate1539.accept()) return;
		Player source = cast.getPlayer();
		var gate1540 = BloodGate.FireDamageTimer_ignite_gate2.observe(source == null);
		if (gate1540.probe == 2) gate1540 = gate1540.observe(source.isOnline());
		if (gate1540.probe == 3) gate1540 = gate1540.observe(source.isDead());
		if (gate1540.accept()) return;
		var gate1541 = BloodGate.FireDamageTimer_ignite_gate3.observe(target.getFireTicks() >= duration);
		if (gate1541.probe == 2) gate1541 = gate1541.observe(com.projectsevenhavens.ability.FireAbility.canAffectTarget(cast, target));
		if (gate1541.probe == 3) gate1541 = gate1541.observe(cast.isRemoved());
		if (gate1541.probe == 4) gate1541 = gate1541.observe(source.getWorld() != target.getWorld());
		if (gate1541.probe == 5) gate1541 = gate1541.observe(target.isDead());
		if (gate1541.probe == 6) gate1541 = gate1541.observe(target.isValid());
		if (gate1541.probe == 7) gate1541 = gate1541.observe(target.getFireTicks() >= duration);
		if (gate1541.accept()) return;
		// A confirmed ignition also touches restraints wrapped around the target.
		var at = target.getBoundingBox().getCenter().toLocation(target.getWorld());
		ContactFields.transform(cast, at,
		        ElementalPart.FLAME, () -> true);
		var gate1542 = BloodGate.FireDamageTimer_ignite_gate4.observe(cast.isRemoved());
		if (gate1542.probe == 2) gate1542 = gate1542.observe(target.isValid());
		if (gate1542.probe == 3) gate1542 = gate1542.observe(target.isDead());
		if (gate1542.probe == 4) gate1542 = gate1542.observe(source.getWorld() != target.getWorld());
		if (gate1542.accept()) return;
		// ContactFields can fire a collision event that ignites the same target first.
		if (BloodRules.fire_ignition(duration, target.getFireTicks()) == 0) return;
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
		if (entity == null || source == null) return;
		int owner = BloodRules.finalburning_owner(entity.getEntityId(), source.getEntityId(), affectSelf, abil != null);
		if (owner == 0) return;
		INSTANCES.put(entity, source);
		if (owner == 1) ABILITIES.remove(entity);
		else ABILITIES.put(entity, abil);
	}

	public static boolean isEnflamed(final Entity entity) {
		if (!INSTANCES.containsKey(entity)) return false;
		long tick = CoreAbility.getCurrentTick();
		Long previous = TIMES.put(entity, tick);
		return BloodRules.finalburning_timer(false, 0, previous == null, previous == null ? 0L : previous, tick);
	}
	
	public static void dealFlameDamage(final Entity entity, final double damage) {
		if (!INSTANCES.containsKey(entity) || !(entity instanceof LivingEntity target)) return;
		if (entity instanceof Player player && !HeatControl.canBurn(player)) return;
		final Player source = INSTANCES.get(entity);
		Ability ability = ABILITIES.get(entity);
		var decision793 = BloodGate.FireDamageTimer_dealFlameDamage_decision1.observe(source != null);
		if (decision793.probe == 2) decision793 = decision793.observe(source.isOnline());
		if (decision793.probe == 3) decision793 = decision793.observe(source.getWorld() == entity.getWorld());
		boolean live = decision793.accept();
		boolean fire = ability instanceof com.projectsevenhavens.ability.FireAbility;
		int route = BloodRules.heated_damage(live, ability != null, fire, live && fire && entity.equals(source));
		if (route < 0) return;
		if (route == 0) {
			var defaults = CoreAbility.getAbilitiesByElement(Element.FIRE);
			if (defaults.isEmpty()) return;
			ability = defaults.get(0);
		} else {
			var liveBranch499 = BloodGate.FireDamageTimer_dealFlameDamage_branch1.observe(route == 2);
			if (liveBranch499.probe == 2) liveBranch499 = liveBranch499.observe(com.projectsevenhavens.ability.FireAbility.canAffectTarget(
				(com.projectsevenhavens.ability.FireAbility) ability, target));
			if (liveBranch499.accept()) return;
		}
		DamageHandler.damageEntity(target, source, damage, ability, false, true);
	}

	public static void dealFlameDamage(final Entity entity) {
		dealFlameDamage(entity, DAMAGE);
	}

	public static void handleFlames() {
		for (final Entity entity : INSTANCES.keySet()) {
			Player source = INSTANCES.get(entity);
			var decision794 = BloodGate.FireDamageTimer_handleFlames_decision1.observe(entity.isValid());
			if (decision794.probe == 2) decision794 = decision794.observe(entity.isDead());
			if (decision794.probe == 3) decision794 = decision794.observe(BloodRules.finalburning_timer(true, entity.getFireTicks(), false, 0, 0));
			if (decision794.probe == 4) decision794 = decision794.observe(source == null);
			if (decision794.probe == 5) decision794 = decision794.observe(source.isOnline());
			if (decision794.probe == 6) decision794 = decision794.observe(source.getWorld() != entity.getWorld());
			if (decision794.accept()) {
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
