package com.projectsevenhavens.util;

import com.projectsevenhavens.util.BloodTuning;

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
		var gate2314 = BloodGate.DamageHandler_confirmDeath_gate1.observe(hit == null);
		if (gate2314.probe == 2) gate2314 = gate2314.observe(hit.death);
		if (gate2314.probe == 3) gate2314 = gate2314.observe(hit.event == null);
		if (gate2314.probe == 4) gate2314 = gate2314.observe(hit.event.isCancelled());
		if (gate2314.accept()) return;
		hit.death = true;
		Bukkit.getPluginManager().callEvent(new EntityBendingDeathEvent(victim, hit.amount, hit.ability, hit.attacker));
	}

	/**
	 *
	 * @param entity The entity that is being damaged.
	 * @return If this damage event should be call-backed to {@link #entityDamageCallback(EntityDamageEvent)}.
	 */
	public static boolean ignoreArmor(@NotNull Entity entity) {
		Hit hit = HITS.get(entity);
		var decision1099 = BloodGate.DamageHandler_ignoreArmor_decision1.observe(hit != null);
		if (decision1099.probe == 2) decision1099 = decision1099.observe(hit.ignoreArmor > 0);
		return decision1099.accept();
	}

	/**
	 * Get the percentage of armor that should be ignored for this ability.
	 * @param ability The ability
	 * @return The percentage, between 0.0 and 1.0
	 */
	public static double getIgnoreArmorPercentage(@NotNull final Ability ability) {
		FileConfiguration config = ProjectSevenHavens.plugin.getConfig();

		double defaults = config.getDouble(IGNORE_ARMOR_PREFIX + "Default", BloodTuning.Read_DamageHandler_Default);
		String skill = IGNORE_ARMOR_PREFIX + "Ability." + ability.getName();
		if (config.isSet(skill)) {
			return BloodRules.moving_piercing(defaults, true, config.getDouble(skill, 0.0), false, 0, false, 0);
		}
		String element = IGNORE_ARMOR_PREFIX + "Element." + ability.getElement().getName();
		String parent = ability.getElement() instanceof Element.SubElement sub
				? IGNORE_ARMOR_PREFIX + "Element." + sub.getParentElement().getName() : null;
		boolean byElement = config.isSet(element), byParent = parent != null && config.isSet(parent);
		return BloodRules.moving_piercing(defaults, false, 0,
				byElement, byElement ? config.getDouble(element, 0.0) : 0,
				byParent, byParent ? config.getDouble(parent, 0.0) : 0);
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
		var gate2315 = BloodGate.DamageHandler_entityDamageCallback_gate1.observe(hit == null);
		if (gate2315.probe == 2) gate2315 = gate2315.observe(hit.event != event);
		if (gate2315.probe == 3) gate2315 = gate2315.observe(event.isCancelled());
		if (gate2315.accept()) return;
		double ignorePercentage = hit.ignoreArmor;
		hit.ignoreArmor = 0;

		if (ignorePercentage == 0) return;

		if (event.getEntity() instanceof ArmorStand) return; //ArmorStands produce errors when we modify the armor damage, so ignore them.

		var liveBranch660 = BloodGate.DamageHandler_entityDamageCallback_branch1.observe(event.isApplicable(EntityDamageEvent.DamageModifier.ARMOR));
		if (liveBranch660.probe == 2) liveBranch660 = liveBranch660.observe(event.isApplicable(EntityDamageEvent.DamageModifier.MAGIC));
		if (liveBranch660.accept()) return;
		double[] modifiers = { event.getDamage(EntityDamageEvent.DamageModifier.ARMOR),
				event.getDamage(EntityDamageEvent.DamageModifier.MAGIC) };
		if (!BloodRules.damage_modifiers(ignorePercentage, modifiers)) throw new IllegalStateException("Invalid armor modifiers");
		event.setDamage(EntityDamageEvent.DamageModifier.ARMOR, modifiers[0]);
		event.setDamage(EntityDamageEvent.DamageModifier.MAGIC, modifiers[1]);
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
		var gate2316 = BloodGate.DamageHandler_damageEntity_gate1.observe(doSourcelessDamage);
		if (gate2316.probe == 2) gate2316 = gate2316.observe(GeneralMethods.canContact(ability, entity));
		if (gate2316.accept()) return;
		applyDamage(entity, source, damage, ability, ignoreArmor, doSourcelessDamage, Mode.NORMAL);
	}

	/** Damage through the normal ability path, reporting whether the Bukkit hit reduced health or absorption. */
	public static boolean damageEntityConfirmed(final LivingEntity entity, final double damage, final Ability ability) {
		var policy = BloodGate.DamageHandler_damageEntityConfirmed;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> GeneralMethods.canContact(ability, entity);
		        case 2 -> applyDamage(entity, null, damage, ability, false, false, Mode.NORMAL);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** Ignore the prior damage threshold for one hostile strike. Explicit invulnerability still applies. */
	public static boolean rapidDamage(final LivingEntity target, final double damage, final Ability ability) {
		Player source = ability == null ? null : ability.getPlayer();
		var gate2317 = BloodGate.DamageHandler_rapidDamage_gate1.observe(source == null);
		if (gate2317.probe == 2) gate2317 = gate2317.observe(source.equals(target));
		if (gate2317.accept()) return false;
		return applyDamage(target, source, damage, ability, false, false, Mode.RAPID);
	}

	/** A deliberate cost, reflected hit or environmental backlash, never an outgoing body contact. */
	public static boolean damageSelf(final Ability ability, final double damage, final boolean ignoreArmor) {
		Player caster = ability.getPlayer();
		var decision1100 = BloodGate.DamageHandler_damageSelf_decision1.observe(caster != null);
		if (decision1100.probe == 2) decision1100 = decision1100.observe(applyDamage(caster, caster, damage, ability, ignoreArmor, false, Mode.NORMAL));
		return decision1100.accept();
	}

	/** An interrupted Combustion charge is a self-inflicted explosion, even during a prior hurt window. */
	public static boolean chargeMisfire(final Player caster, final double damage, final Ability ability) {
		var gate2318 = BloodGate.DamageHandler_chargeMisfire_gate1.observe(ability instanceof Combustion);
		if (gate2318.probe == 2) gate2318 = gate2318.observe(caster == null);
		if (gate2318.probe == 3) gate2318 = gate2318.observe(caster != ability.getPlayer());
		if (gate2318.accept()) return false;
		return applyDamage(caster, caster, damage, ability, false, false, Mode.MISFIRE);
	}

	private static boolean applyDamage(final Entity entity, Player source, double damage, final Ability ability,
			boolean ignoreArmor, boolean doSourcelessDamage, Mode mode) {
		var gate2319 = BloodGate.DamageHandler_applyDamage_gate1.observe(entity == null);
		if (gate2319.probe == 2) gate2319 = gate2319.observe(ability == null);
		if (gate2319.probe == 3) gate2319 = gate2319.observe(Bukkit.isPrimaryThread());
		if (gate2319.accept()) return false;
		int request = BloodRules.damage_prepare(damage, mode == Mode.NORMAL, mode == Mode.MISFIRE,
				entity instanceof LivingEntity, source != null);
		if ((request & BloodRules.DAMAGE_OP_DISPATCH) == 0) return false;
		UUID victim = entity.getUniqueId();
		if (!PREPARING.add(victim)) return false;
		try {
			return applyOnce(entity, source, damage, ability, ignoreArmor, doSourcelessDamage, mode, request);
		} finally {
			PREPARING.remove(victim);
		}
	}

	/** Check the actual participants after the cancellable ability hook. RegionProtection checks both ends. */
	private static boolean permitted(LivingEntity victim, Player source, Ability ability) {
		if (source != null) {
			var gate2320 = BloodGate.DamageHandler_permitted_gate1.observe(source.getWorld() != victim.getWorld());
			if (gate2320.probe == 2) gate2320 = gate2320.observe(source.isValid());
			if (gate2320.probe == 3) gate2320 = gate2320.observe(victim.isValid());
			if (gate2320.accept()) return false;
			var at = victim.getLocation();
			var origin = source.getLocation();
			if (RegionProtection.isRegionProtected(source, at, ability instanceof CoreAbility core ? core : null)
					|| !at.equals(victim.getLocation()) || !origin.equals(source.getLocation())
					|| !source.isValid() || source.isDead() || !source.isOnline() && !source.hasMetadata("NPC")) return false;
		}
		if (!victim.isValid()) return false;
		Player player = victim instanceof Player target ? target : null;
		boolean online = player == null || player.isOnline();
		GameMode gameMode = player == null ? null : player.getGameMode();
		int policy = BloodRules.damage_victim(victim.isDead(), victim.isInvulnerable(),
				victim.hasMetadata("BendingImmunity"), BendingPlayer.isWorldDisabled(victim.getWorld()),
				player != null, online, !online && player.hasMetadata("NPC"),
				gameMode == GameMode.CREATIVE, gameMode == GameMode.SPECTATOR,
				player != null && Commands.invincible.contains(player.getName()), source != null, source != null && source.equals(victim));
		return switch (policy) {
			case 1 -> true;
			case 2 -> !BendingBoardManager.isTeammate(source, victim);
			case 3 -> !BendingBoardManager.isTeammate(source, victim) && source.getWorld().getPVP() && source.canSee(player);
			default -> false;
		};
	}

	private static boolean applyOnce(final Entity entity, Player source, double damage, final Ability ability,
			boolean ignoreArmor, boolean doSourcelessDamage, Mode mode, int request) {
		if (entity.hasMetadata("BendingImmunity")) return false;
		if ((request & BloodRules.DAMAGE_OP_HURT) != 0) {
			LivingEntity target = (LivingEntity) entity;
			if (BloodRules.moving_hurt_window(damage, target.getNoDamageTicks(),
					target.getMaximumNoDamageTicks(), target.getLastDamage())) return false;
		}
		var effectGate441 = BloodGate.DamageHandler_applyOnce_effect1.observe((request & BloodRules.DAMAGE_OP_EQUIPMENT) != 0);
		if (effectGate441.probe == 2) effectGate441 = effectGate441.observe(TempArmor.hasTempArmor((LivingEntity) entity));
		if (effectGate441.accept())
			ignoreArmor = true;
		if ((request & BloodRules.DAMAGE_OP_CASTER) != 0) source = ability.getPlayer();

		double percentage = getIgnoreArmorPercentage(ability);
		// Adding source so that we don't need to modify FireDamageTimer class, which would cause breaks.
		final AbilityDamageEntityEvent damageEvent = new AbilityDamageEntityEvent(entity, ability, damage, (ignoreArmor || percentage == 1.));
		
		var gate2321 = BloodGate.DamageHandler_applyOnce_gate1.observe(entity instanceof Player);
		if (gate2321.probe == 2) gate2321 = gate2321.observe(Commands.invincible.contains(entity.getName()));
		if (gate2321.accept()) {
			damageEvent.setCancelled(true);
		}
		
		final var world = entity.getWorld();
		final CoreAbility active = ability instanceof CoreAbility core && core.isStarted() && !core.isRemoved() ? core : null;
		Bukkit.getPluginManager().callEvent(damageEvent);
		if (damageEvent.isCancelled() || !(entity instanceof LivingEntity lent) || lent.getWorld() != world) return false;
		final double amount = damageEvent.getDamage();
		// Preserve intentional zero-damage contacts, but never turn an event veto into a native hit.
		var liveBranch661 = BloodGate.DamageHandler_applyOnce_branch1.observe(BloodRules.moving_damage(damage, amount, mode == Mode.NORMAL, mode == Mode.MISFIRE));
		if (liveBranch661.probe == 2) liveBranch661 = liveBranch661.observe(permitted(lent, source, ability));
		if (liveBranch661.probe == 3) liveBranch661 = liveBranch661.observe(active != null);
		if (liveBranch661.probe == 4) liveBranch661 = liveBranch661.observe(active.isRemoved());
		if (liveBranch661.accept()) return false;

		double[] plan = new double[2];
		int route = BloodRules.damage_route(mode == Mode.NORMAL, mode == Mode.MISFIRE, doSourcelessDamage,
				source != null, amount, damageEvent.doesIgnoreArmor(), percentage, plan);
		if (route < 0) throw new IllegalStateException("Invalid damage plan");
		int kind = route & ~BloodRules.DAMAGE_OP_RAPID;
		final DamageSource misfire = kind == BloodRules.DAMAGE_OP_EXPLOSION ? DamageSource.builder(DamageType.EXPLOSION)
				.withCausingEntity(source).withDirectEntity(source).withDamageLocation(source.getEyeLocation()).build() : null;

		final var links = TetherAbility.healthLinks(lent);
		final double prevHealth = lent.getHealth();
		final double prevAbsorption = lent.getAbsorptionAmount();
		final Hit hit = new Hit(ability, source, amount, plan[0]);
		// Spigot 26.3 exposes temporary invulnerability through getNoDamageTicks(), separately
		// from the damage cooldown. That cooldown compares against (and subtracts) last damage.
		// Clear only this threshold so a rapid strike still respects actual invulnerability.
		final double previous = (route & BloodRules.DAMAGE_OP_RAPID) == 0 ? 0 : lent.getLastDamage();
		boolean accepted = false;
		int outcome;
		HITS.put(lent, hit);
		try {
			if (previous != 0) lent.setLastDamage(0);
			switch (kind) {
				case BloodRules.DAMAGE_OP_EXPLOSION -> lent.damage(amount, misfire);
				case BloodRules.DAMAGE_OP_SOURCELESS -> lent.damage(amount);
				case BloodRules.DAMAGE_OP_ATTACKER -> lent.damage(amount, source);
				default -> throw new IllegalStateException("Unknown damage route");
			}
			double nextHealth = lent.getHealth();
			var decision1101 = BloodGate.DamageHandler_applyOnce_decision1.observe(hit.event != null);
			if (decision1101.probe == 2) decision1101 = decision1101.observe(hit.event.isCancelled());
			boolean confirmed = decision1101.accept();
			outcome = BloodRules.damage_commit(confirmed, hit.death, prevHealth, prevAbsorption, nextHealth,
					confirmed && !hit.death ? lent.getAbsorptionAmount() : 0, lent instanceof Player, source != null, plan);
			accepted = (outcome & BloodRules.DAMAGE_OP_CONFIRM) != 0;
		} finally {
			HITS.remove(lent);
			var gate2322 = BloodGate.DamageHandler_applyOnce_gate2.observe(accepted);
			if (gate2322.probe == 2) gate2322 = gate2322.observe(previous != 0);
			if (gate2322.probe == 3) gate2322 = gate2322.observe(lent.isValid());
			if (gate2322.probe == 4) gate2322 = gate2322.observe(lent.isDead());
			if (gate2322.probe == 5) gate2322 = gate2322.observe(lent.getLastDamage() == 0);
			if (gate2322.accept()) {
				lent.setLastDamage(previous);
			}
		}
		if (!accepted) return false;
		if ((outcome & BloodRules.DAMAGE_OP_TETHER) != 0)
			TetherHealthListener.committedDamage(lent, links, plan[0]);
		if ((outcome & BloodRules.DAMAGE_OP_REACT) != 0)
			com.projectsevenhavens.spirit.listeners.SpiritReactions.committed((Player) lent, plan[0]);
		var decision1102 = BloodGate.DamageHandler_applyOnce_decision2.observe((outcome & BloodRules.DAMAGE_OP_STAT) != 0);
		if (decision1102.probe == 2) decision1102 = decision1102.observe(ProjectSevenHavens.isStatisticsEnabled());
		if (decision1102.accept()) {
			CoreAbility definition = CoreAbility.getAbility(ability.getName());
			long dealt = (long) plan[1];
			var liveBranch662 = BloodGate.DamageHandler_applyOnce_branch2.observe(definition != null);
			if (liveBranch662.probe == 2) liveBranch662 = liveBranch662.observe(dealt > 0);
			if (liveBranch662.accept()) {
				if (entity instanceof Player) StatisticsMethods.addStatisticAbility(source.getUniqueId(), definition, Statistic.PLAYER_DAMAGE, dealt);
				StatisticsMethods.addStatisticAbility(source.getUniqueId(), definition, Statistic.TOTAL_DAMAGE, dealt);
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
