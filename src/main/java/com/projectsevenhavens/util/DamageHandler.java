package com.projectsevenhavens.util;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.listeners.TetherHealthListener;
import org.bukkit.Bukkit;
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

public class DamageHandler {

	// Armor percentage
	private static final HashMap<Integer, Double> ARMOR_PERCENTAGE_BY_ENTITY_ID = new HashMap<>();
	private static final String IGNORE_ARMOR_PREFIX = "Properties.IgnoreArmorPercentage.";
	private static final Set<LivingEntity> BEING_DAMAGED = new HashSet<>();
	private static final Set<Entity> PREPARING = new HashSet<>();
	private record Hit(Ability ability, Player attacker, double amount) {}
	private static final HashMap<LivingEntity, Hit> HITS = new HashMap<>();

	/** Spigot fires death during damage(). A lethal estimate can still be absorbed, vetoed or survived. */
	public static void confirmDeath(LivingEntity victim) {
		Hit hit = HITS.remove(victim);
		if (hit != null) Bukkit.getPluginManager().callEvent(
				new EntityBendingDeathEvent(victim, hit.amount(), hit.ability(), hit.attacker()));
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
		return ARMOR_PERCENTAGE_BY_ENTITY_ID.containsKey(entity.getEntityId());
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

		return Math.max(Math.min(percentage, 1.0), 0.0);
	}

	/**
	 *
	 * Completely ignores armor for the next DamageEvent
	 *
	 * @param lent The entity the armor is going to be ignored
	 */
	private static void ignoreArmorDamage(LivingEntity lent) {
		ignorePercentageArmorDamage(lent, 1.0);
	}

	/**
	 *
	 * Ignores a percentage of armor for the next DamageEvent
	 *
	 * @param lent The entity the armor is going to be ignored
	 * @param percentage The percentage to be ignored (1.0 meaning no armor, 0.0 meaning full armor)
	 */
	private static void ignorePercentageArmorDamage(LivingEntity lent, double percentage) {
		ARMOR_PERCENTAGE_BY_ENTITY_ID.put(lent.getEntityId(), percentage);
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
		if (!ARMOR_PERCENTAGE_BY_ENTITY_ID.containsKey(event.getEntity().getEntityId())) return;
		double ignorePercentage = ARMOR_PERCENTAGE_BY_ENTITY_ID.get(event.getEntity().getEntityId());
		ARMOR_PERCENTAGE_BY_ENTITY_ID.remove(event.getEntity().getEntityId()); // We get rid of the entry, so it doesn't call back future non-ability related damage.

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
		return BEING_DAMAGED.contains(livingEntity);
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
		applyDamage(entity, source, damage, ability, ignoreArmor, doSourcelessDamage, false);
	}

	/** Damage through the normal ability path, reporting whether the Bukkit hit reduced health or absorption. */
	public static boolean damageEntityConfirmed(final LivingEntity entity, final double damage, final Ability ability) {
		return applyDamage(entity, null, damage, ability, false, false, true);
	}

	private static boolean applyDamage(final Entity entity, Player source, double damage, final Ability ability,
			boolean ignoreArmor, boolean doSourcelessDamage, boolean confirmHit) {
		if (entity == null || ability == null || !Double.isFinite(damage) || damage < 0 || !PREPARING.add(entity)) return false;
		try {
			return applyOnce(entity, source, damage, ability, ignoreArmor, doSourcelessDamage, confirmHit);
		} finally {
			PREPARING.remove(entity);
		}
	}

	private static boolean applyOnce(final Entity entity, Player source, double damage, final Ability ability,
			boolean ignoreArmor, boolean doSourcelessDamage, boolean confirmHit) {

		if (entity.hasMetadata("BendingImmunity")) return false;
		
		if (entity instanceof LivingEntity) {
			if (checkTicks((LivingEntity) entity, damage)) {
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
		
		Bukkit.getServer().getPluginManager().callEvent(damageEvent);
		
		if (entity instanceof LivingEntity && !damageEvent.isCancelled()) {
			LivingEntity lent = (LivingEntity) entity;
			damage = Math.max(0, damageEvent.getDamage());
			if (!Double.isFinite(damage) || lent.isDead() || BEING_DAMAGED.contains(lent)) return false;

			if (!lent.isValid() || lent.hasMetadata("BendingImmunity")
					|| lent instanceof Player p && Commands.invincible.contains(p.getName())) return false;
			final var links = TetherAbility.healthLinks(lent);
			// Preparing the event call back
			if (damage > 0) {
				if (damageEvent.doesIgnoreArmor()) {
					ignoreArmorDamage(lent);
				} else {
					if (percentage == 1d) {
						ignoreArmorDamage(lent);
					} else if (percentage != 0d) {
						ignorePercentageArmorDamage(lent, percentage);
					}
				}
			}

			final DamageSource damageSource;
			if (doSourcelessDamage || source == null) {
				damageSource = null;
			} else {
				damageSource = DamageSource.builder(DamageType.GENERIC)
						.withCausingEntity(source)
						.withDirectEntity(source)
						.build();
			}

			final double prevHealth = lent.getHealth();
			final double prevAbsorption = confirmHit ? lent.getAbsorptionAmount() : 0;
			if (!BEING_DAMAGED.add(lent)) return false;
			HITS.put(lent, new Hit(ability, source, damage));
			try {
				if (damageSource == null) {
					lent.damage(damage);
				} else {
					lent.damage(damage, damageSource);
				}
			} finally {
				HITS.remove(lent);
				BEING_DAMAGED.remove(lent);
				// A refused or event-less hit must not change the armor handling of the next hit.
				ARMOR_PERCENTAGE_BY_ENTITY_ID.remove(lent.getEntityId());
			}
			final double nextHealth = lent.getHealth();
			TetherHealthListener.committedDamage(lent, links, prevHealth - nextHealth);
			if (lent instanceof Player victim && nextHealth < prevHealth) {
				com.projectsevenhavens.spirit.listeners.SpiritReactions.committed(victim, prevHealth - nextHealth);
			}
			final boolean confirmed = confirmHit && nextHealth + lent.getAbsorptionAmount() < prevHealth + prevAbsorption;

			if (nextHealth < prevHealth && source != null && ProjectSevenHavens.isStatisticsEnabled()) {
				CoreAbility definition = CoreAbility.getAbility(ability.getName());
				long dealt = (long) (prevHealth - nextHealth);
				if (definition != null && dealt > 0) {
					if (entity instanceof Player) StatisticsMethods.addStatisticAbility(source.getUniqueId(), definition, Statistic.PLAYER_DAMAGE, dealt);
					StatisticsMethods.addStatisticAbility(source.getUniqueId(), definition, Statistic.TOTAL_DAMAGE, dealt);
				}
			}

			return confirmed;
		}

		return false;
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
