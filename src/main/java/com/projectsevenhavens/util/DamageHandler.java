package com.projectsevenhavens.util;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.firebending.combustion.Combustion;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.listeners.TetherHealthListener;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;

import com.projectsevenhavens.ability.Ability;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.event.EntityBendingDeathEvent;

import org.bukkit.metadata.FixedMetadataValue;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class DamageHandler {

	private static final String IGNORE_ARMOR_PREFIX = "Properties.IgnoreArmorPercentage.";
	private static final Set<UUID> PREPARING = new HashSet<>();
	private static final HashMap<LivingEntity, Hit> HITS = new HashMap<>();
	private enum Mode { NORMAL, RAPID, MISFIRE }

	private static final class Hit {
		final Ability ability;
		final Player attacker;
		final double amount;
		double ignoreArmor;
		EntityDamageEvent event;
		boolean death;

		Hit(Ability ability, Player attacker, double amount, double ignoreArmor) {
			this.ability = ability;
			this.attacker = attacker;
			this.amount = amount;
			this.ignoreArmor = ignoreArmor;
		}
	}

	/** Remember the native event itself. A listener can issue another hit before armor handling runs. */
	public static void observeDamage(EntityDamageEvent event) {
		Hit hit = HITS.get(event.getEntity());
		if (hit != null && hit.event == null) hit.event = event;
	}

	/** Spigot fires death during damage(). A lethal estimate can still be absorbed, vetoed or survived. */
	public static void confirmDeath(LivingEntity victim) {
		Hit hit = HITS.get(victim);
		if (hit == null || hit.death || hit.event == null || hit.event.isCancelled()) return;
		hit.death = true;
		Bukkit.getPluginManager().callEvent(new EntityBendingDeathEvent(victim, hit.amount, hit.ability, hit.attacker));
	}

	private static boolean checkTicks(LivingEntity entity, double damage) {
		return entity.getNoDamageTicks() > entity.getMaximumNoDamageTicks() / 2.0f && damage <= entity.getLastDamage();
	}

	/**
	 *
	 * @param entity The entity that is being damaged.
	 * @return If this damage event should be call-backed to {@link #entityDamageCallback(EntityDamageEvent)}.
	 */
	public static boolean ignoreArmor(@NotNull Entity entity) {
		Hit hit = HITS.get(entity);
		return hit != null && hit.ignoreArmor > 0;
	}

	/**
	 * Get the percentage of armor that should be ignored for this ability.
	 * @param ability The ability
	 * @return The percentage, between 0.0 and 1.0
	 */
	public static double getIgnoreArmorPercentage(@NotNull final Ability ability) {
		FileConfiguration config = ProjectSevenHavens.plugin.getConfig();

		double percentage = config.getDouble(IGNORE_ARMOR_PREFIX + "Default", 0.0);

		if (config.isSet(IGNORE_ARMOR_PREFIX + "Ability." + ability.getName())) {

			percentage = config.getDouble(IGNORE_ARMOR_PREFIX + "Ability." + ability.getName(), 0.0);

		} else {
			if (config.isSet(IGNORE_ARMOR_PREFIX + "Element." + ability.getElement().getName())) {
				percentage = config.getDouble(IGNORE_ARMOR_PREFIX + "Element." + ability.getElement().getName(), 0.0);
			}

			if (ability.getElement() instanceof Element.SubElement) {
				Element parentElement = ((Element.SubElement) ability.getElement()).getParentElement();
				if (config.isSet(IGNORE_ARMOR_PREFIX + "Element." + parentElement.getName())) {
					percentage = config.getDouble(IGNORE_ARMOR_PREFIX + "Element." + parentElement.getName(), 0.0);
				}
			}
		}

		return Double.isFinite(percentage) ? Math.clamp(percentage, 0, 1) : 0;
	}

	/**
	 * Basically, what is happening here is: We execute Entity#damage on the entity
	 * (in {@link #damageEntity(Entity, Player, double, Ability, boolean)}) and that produces an {@link EntityDamageEvent} amongst other events.
	 * We catch that {@link EntityDamageEvent} in {@link com.projectsevenhavens.BendingListener}, and if an instance of damage is up for "armor ignoring" (checked with {@link #ignoreArmor(Entity)}),
	 * then we call back to this function, where it tinkers with the damage modifiers, so we can achieve the armor ignoring effect.
	 * <p>
	 * As for "DamageModifier" being depreciated
	 * <p>
	 * <strong><a href="https://www.spigotmc.org/threads/stripping-down-entitydamageevent-damagemodifier.194446">Recommend reading this whole thread</a></strong>
	 * <br>
	 * <a href="https://www.spigotmc.org/threads/stripping-down-entitydamageevent-damagemodifier.194446/page-6">Post by "almic"</a>
	 * <br>
	 * <a href="https://www.spigotmc.org/threads/stripping-down-entitydamageevent-damagemodifier.194446/page-6">Post by "ShaneBee"</a>
	 *
	 * @param event The event we want to modify
	 */
	public static void entityDamageCallback(EntityDamageEvent event) {
		Hit hit = HITS.get(event.getEntity());
		if (hit == null || hit.event != event || event.isCancelled()) return;
		double ignorePercentage = hit.ignoreArmor;
		hit.ignoreArmor = 0;

		if (ignorePercentage == 0) return;

		if (event.getEntity() instanceof ArmorStand) return; //ArmorStands produce errors when we modify the armor damage, so ignore them.

		if (!event.isApplicable(EntityDamageEvent.DamageModifier.ARMOR) || !event.isApplicable(EntityDamageEvent.DamageModifier.MAGIC)) return;
		if (ignorePercentage >= 1) {
			event.setDamage(EntityDamageEvent.DamageModifier.ARMOR, 0); //Bypass armor points
			event.setDamage(EntityDamageEvent.DamageModifier.MAGIC, 0); //Bypass protection enchantments
		} else {
			event.setDamage(EntityDamageEvent.DamageModifier.ARMOR, event.getDamage(EntityDamageEvent.DamageModifier.ARMOR) * (1d - ignorePercentage));
			event.setDamage(EntityDamageEvent.DamageModifier.MAGIC, event.getDamage(EntityDamageEvent.DamageModifier.MAGIC) * (1d - ignorePercentage));
		}
	}

	/**
	 * @param livingEntity The living entity
	 * @return If the player is receiving bending damage, return true. Used to stop swing events that shouldn't fire
	 */
	public static boolean isReceivingDamage(LivingEntity livingEntity) {
		return HITS.containsKey(livingEntity);
	}

	/**
	 * Damages an Entity by amount of damage specified. Starts a
	 * {@link org.bukkit.event.entity.EntityDamageByEntityEvent}.
	 *
	 * @param ability The ability that is used to damage the entity
	 * @param entity The entity that is receiving the damage
	 * @param damage The amount of damage to deal
	 */
	public static void damageEntity(final Entity entity, Player source, double damage, final Ability ability, boolean ignoreArmor, boolean doSourcelessDamage) {
		if (!doSourcelessDamage && !GeneralMethods.canContact(ability, entity)) return;
		applyDamage(entity, source, damage, ability, ignoreArmor, doSourcelessDamage, Mode.NORMAL);
	}

	/** Damage through the normal ability path, reporting whether the Bukkit hit reduced health or absorption. */
	public static boolean damageEntityConfirmed(final LivingEntity entity, final double damage, final Ability ability) {
		return GeneralMethods.canContact(ability, entity)
				&& applyDamage(entity, null, damage, ability, false, false, Mode.NORMAL);
	}

	/** Ignore the prior damage threshold for one hostile strike. Explicit invulnerability still applies. */
	public static boolean rapidDamage(final LivingEntity target, final double damage, final Ability ability) {
		Player source = ability == null ? null : ability.getPlayer();
		if (source == null || source.equals(target)) return false;
		return applyDamage(target, source, damage, ability, false, false, Mode.RAPID);
	}

	/** A deliberate cost, reflected hit or environmental backlash, never an outgoing body contact. */
	public static boolean damageSelf(final Ability ability, final double damage, final boolean ignoreArmor) {
		Player caster = ability.getPlayer();
		return caster != null && applyDamage(caster, caster, damage, ability, ignoreArmor, false, Mode.NORMAL);
	}

	/** An interrupted Combustion charge is a self-inflicted explosion, even during a prior hurt window. */
	public static boolean chargeMisfire(final Player caster, final double damage, final Ability ability) {
		if (!(ability instanceof Combustion) || caster == null || caster != ability.getPlayer() || damage > 1000) return false;
		return applyDamage(caster, caster, damage, ability, false, false, Mode.MISFIRE);
	}

	private static boolean applyDamage(final Entity entity, Player source, double damage, final Ability ability,
			boolean ignoreArmor, boolean doSourcelessDamage, Mode mode) {
		if (entity == null || ability == null || !Bukkit.isPrimaryThread() || !Double.isFinite(damage)
				|| damage < 0 || damage > 1_000_000 || mode != Mode.NORMAL && damage == 0) return false;
		UUID victim = entity.getUniqueId();
		if (!PREPARING.add(victim)) return false;
		try {
			return applyOnce(entity, source, damage, ability, ignoreArmor, doSourcelessDamage, mode);
		} finally {
			PREPARING.remove(victim);
		}
	}

	/** Check the actual participants after the cancellable ability hook. RegionProtection checks both ends. */
	private static boolean permitted(LivingEntity victim, Player source, Ability ability) {
		if (source != null) {
			if (source.getWorld() != victim.getWorld() || !source.isValid() || !victim.isValid()) return false;
			var at = victim.getLocation();
			var origin = source.getLocation();
			if (RegionProtection.isRegionProtected(source, at, ability instanceof CoreAbility core ? core : null)
					|| !at.equals(victim.getLocation()) || !origin.equals(source.getLocation())
					|| !source.isValid() || source.isDead() || !source.isOnline() && !source.hasMetadata("NPC")) return false;
		}
		if (!victim.isValid() || victim.isDead() || victim.isInvulnerable()
				|| victim.hasMetadata("BendingImmunity") || BendingPlayer.isWorldDisabled(victim.getWorld())) return false;
		if (victim instanceof Player player && ((!player.isOnline() && !player.hasMetadata("NPC"))
				|| player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR
				|| Commands.invincible.contains(player.getName()))) return false;
		// Preserve intentional self-hazards, recoil and unowned environmental damage.
		return source == null || source.equals(victim) || !BendingBoardManager.isTeammate(source, victim)
				&& (!(victim instanceof Player player) || source.getWorld().getPVP() && source.canSee(player));
	}

	private static boolean applyOnce(final Entity entity, Player source, double damage, final Ability ability,
			boolean ignoreArmor, boolean doSourcelessDamage, Mode mode) {

		if (entity.hasMetadata("BendingImmunity")) return false;
		
		if (entity instanceof LivingEntity) {
			if (mode == Mode.NORMAL && checkTicks((LivingEntity) entity, damage)) {
				return false;
			}
			
			if (TempArmor.hasTempArmor((LivingEntity) entity)) {
				ignoreArmor = true;
			}
		}
		
		if (source == null) {
			source = ability.getPlayer();
		}

		double percentage = getIgnoreArmorPercentage(ability);
		// Adding source so that we don't need to modify FireDamageTimer class, which would cause breaks.
		final AbilityDamageEntityEvent damageEvent = new AbilityDamageEntityEvent(entity, ability, damage, (ignoreArmor || percentage == 1.));
		
		if (entity instanceof Player && Commands.invincible.contains(entity.getName())) {
			damageEvent.setCancelled(true);
		}
		
		final var world = entity.getWorld();
		final CoreAbility active = ability instanceof CoreAbility core && core.isStarted() && !core.isRemoved() ? core : null;
		Bukkit.getPluginManager().callEvent(damageEvent);
		if (damageEvent.isCancelled() || !(entity instanceof LivingEntity lent) || lent.getWorld() != world) return false;
		final double amount = damageEvent.getDamage();
		// Preserve intentional zero-damage contacts, but never turn an event veto into a native hit.
		if (!Double.isFinite(amount) || amount < 0 || amount > (mode == Mode.MISFIRE ? 1000 : 1_000_000)
				|| amount == 0 && damage > 0 || !permitted(lent, source, ability)
				|| active != null && active.isRemoved()) return false;

		final DamageSource misfire = mode == Mode.MISFIRE ? DamageSource.builder(DamageType.EXPLOSION)
				.withCausingEntity(source).withDirectEntity(source).withDamageLocation(source.getEyeLocation()).build() : null;

		final var links = TetherAbility.healthLinks(lent);
		final double prevHealth = lent.getHealth();
		final double prevVitality = prevHealth + lent.getAbsorptionAmount();
		final Hit hit = new Hit(ability, source, amount, amount == 0 ? 0 : damageEvent.doesIgnoreArmor() ? 1 : percentage);
		// Spigot 26.3 exposes temporary invulnerability through getNoDamageTicks(), separately
		// from the damage cooldown. That cooldown compares against (and subtracts) last damage.
		// Clear only this threshold so a rapid strike still respects actual invulnerability.
		final double previous = mode == Mode.NORMAL ? 0 : lent.getLastDamage();
		boolean accepted = false;
		double nextHealth;
		HITS.put(lent, hit);
		try {
			if (previous != 0) lent.setLastDamage(0);
			if (misfire != null) lent.damage(amount, misfire);
			else if (doSourcelessDamage || source == null) lent.damage(amount);
			else lent.damage(amount, source);
			nextHealth = lent.getHealth();
			accepted = hit.event != null && !hit.event.isCancelled()
					&& (hit.death || nextHealth + lent.getAbsorptionAmount() < prevVitality - 1e-9);
		} finally {
			HITS.remove(lent);
			if (!accepted && previous != 0 && lent.isValid() && !lent.isDead() && lent.getLastDamage() == 0) {
				lent.setLastDamage(previous);
			}
		}
		if (!accepted) return false;
		double loss = prevHealth - nextHealth;
		if (loss > 0) {
			TetherHealthListener.committedDamage(lent, links, loss);
			if (lent instanceof Player victim) com.projectsevenhavens.spirit.listeners.SpiritReactions.committed(victim, loss);
			if (source != null && ProjectSevenHavens.isStatisticsEnabled()) {
				CoreAbility definition = CoreAbility.getAbility(ability.getName());
				long dealt = (long) loss;
				if (definition != null && dealt > 0) {
					if (entity instanceof Player) StatisticsMethods.addStatisticAbility(source.getUniqueId(), definition, Statistic.PLAYER_DAMAGE, dealt);
					StatisticsMethods.addStatisticAbility(source.getUniqueId(), definition, Statistic.TOTAL_DAMAGE, dealt);
				}
			}
		}
		return true;
	}
	
	public static void damageEntity(final Entity entity, final Player source, final double damage, final Ability ability, final boolean ignoreArmor) {
		damageEntity(entity, source, damage, ability, ignoreArmor, false);
	}
	
	public static void damageEntity(final Entity entity, final double damage, final Ability ability, final boolean ignoreArmor) {
		damageEntity(entity, ability.getPlayer(), damage, ability, ignoreArmor, false);
	}

	public static void damageEntity(final Entity entity, final Player source, final double damage, final Ability ability) {
		damageEntity(entity, source, damage, ability, false, false);
	}

	public static void damageEntity(final Entity entity, final double damage, final Ability ability) {
		damageEntity(entity, ability.getPlayer(), damage, ability);
	}

	/**
	 * Sets the immunity of an entity towards bending. If immune, it won't be affected by abilities
	 * @param entity The entity to set the immunity of
	 * @param immunity If the entity should be immune
	 */
	public static void setImmunity(final Entity entity, boolean immunity) {
		if (immunity) entity.setMetadata("BendingImmunity", new FixedMetadataValue(ProjectSevenHavens.plugin, true));
		else entity.removeMetadata("BendingImmunity", ProjectSevenHavens.plugin);
	}
}
