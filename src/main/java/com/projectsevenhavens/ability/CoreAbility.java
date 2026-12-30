package com.projectsevenhavens.ability;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.io.File;
import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.jar.JarFile;

import com.projectsevenhavens.attribute.*;
import com.projectsevenhavens.command.CooldownCommand;
import com.projectsevenhavens.event.AbilityRecalculateAttributeEvent;
import org.bukkit.permissions.Permission;

import org.apache.commons.lang3.Validate;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.Manager;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.util.AbilityLoader;
import com.projectsevenhavens.ability.util.AddonAbilityLoader;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.CollisionManager;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager.MultiAbilityInfo;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.event.AbilityEndEvent;
import com.projectsevenhavens.event.AbilityProgressEvent;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.util.FlightHandler;
import com.projectsevenhavens.util.TimeUtil;

/**
 * CoreAbility provides default implementation of an Ability, including methods
 * to control the life cycle of a specific instance. CoreAbility also provides a
 * system to load CoreAbilities within a {@link JavaPlugin}, or located in an
 * external {@link JarFile}.
 * <p>
 * For {@link CollisionManager} and {@link Collision}, a CoreAbility may need to
 * override {@link #isCollidable()}, {@link #getCollisionRadius()},
 * {@link #handleCollision(Collision)}, and {@link #getLocations()}.
 *
 * @see #start()
 * @see #progress()
 * @see #remove()
 * @see #registerAddonAbilities(String)
 * @see #registerPluginAbilities(JavaPlugin, String)
 */
public abstract class CoreAbility implements Ability {

	private static final Set<CoreAbility> INSTANCES = Collections.newSetFromMap(new ConcurrentHashMap<CoreAbility, Boolean>());
	private static final Map<Class<? extends CoreAbility>, Map<UUID, Map<Integer, CoreAbility>>> INSTANCES_BY_PLAYER = new ConcurrentHashMap<>();
	private static final Map<Class<? extends CoreAbility>, Set<CoreAbility>> INSTANCES_BY_CLASS = new ConcurrentHashMap<>();
	private static final Map<String, CoreAbility> ABILITIES_BY_NAME = new ConcurrentSkipListMap<>(); // preserves ordering.
	private static final Map<Class<? extends CoreAbility>, CoreAbility> ABILITIES_BY_CLASS = new ConcurrentHashMap<>();
	private static final double DEFAULT_COLLISION_RADIUS = BloodTuning.Constant_CoreAbility_DEFAULT_COLLISION_RADIUS;
	private static final List<String> ADDON_PLUGINS = new ArrayList<>();
	private static final Map<Class<? extends CoreAbility>, Map<String, AttributeCache>> ATTRIBUTE_FIELDS = new HashMap<>();

	private static int idCounter;
	private static long currentTick;

	protected Player player;
	protected BendingPlayer bPlayer;
	protected FlightHandler flightHandler;

	private boolean starting;
	private boolean started;
	private boolean removed;
	private boolean hidden;
	private int id;
	private long startTime;
	private long startTick;
	@Deprecated
	private boolean attributesModified;
	private boolean recalculatingAttributes;
	private boolean attributeValuesCached;

	/**
	 * The default constructor is needed to create a fake instance of each
	 * CoreAbility via reflection in {@link #registerAbilities()}. More
	 * specifically, {@link #registerPluginAbilities} calls
	 * getDeclaredConstructor which is only usable with a public default
	 * constructor. Reflection lets us create a list of all of the plugin's
	 * abilities when the plugin first loads.
	 *
	 * @see #ABILITIES_BY_NAME
	 * @see #getAbility(String)
	 */
	public CoreAbility() {
		if (!ATTRIBUTE_FIELDS.containsKey(this.getClass())) {
			ATTRIBUTE_FIELDS.put(this.getClass(), new HashMap<>());
		}
		for (final Field field : this.getClass().getDeclaredFields()) { //Iterate over all fields in the class
			if (field.isAnnotationPresent(Attribute.class)) { //Check if they are marked with an attribute annotation
				final Attribute attribute = field.getAnnotation(Attribute.class);
				AttributeCache cache = new AttributeCache(field, attribute.value());
				field.setAccessible(true);

				for (Annotation annotation : field.getDeclaredAnnotations()) { //Get all annotations on the field, and check if they are attribute markers
					if (annotation.annotationType().isAnnotationPresent(AttributeMarker.class)) {
						cache.addMaker(annotation);
					}
				}

				cache.calculateAvatarStateModifier(this); //Pull values from the AvatarState config
				ATTRIBUTE_FIELDS.get(this.getClass()).put(attribute.value(), cache); //Store a cache value for the field and the attribute
			}
		}
	}

	/**
	 * Creates a new CoreAbility instance but does not start it.
	 *
	 * @param player the non-null player that created this instance
	 * @see #start()
	 */
	public CoreAbility(final Player player) {
		var liveBranch1 = BloodGate.CoreAbility_open_branch1.observe(player == null);
		if (liveBranch1.probe == 2) liveBranch1 = liveBranch1.observe(this.isEnabled());
		if (liveBranch1.accept()) {
			return;
		}

		this.player = player;
		this.bPlayer = BendingPlayer.getBendingPlayer(player);
		this.flightHandler = Manager.getManager(FlightHandler.class);
		this.startTime = System.currentTimeMillis();
		this.started = false;
		this.id = idCounter++;
	}

	/**
	 * Causes the ability to begin updating every tick by calling
	 * {@link #progress()} until {@link #remove()} is called. This method cannot
	 * be overridden, and any code that needs to be performed before start
	 * should be handled in the constructor.
	 *
	 * @see #getStartTime()
	 * @see #isStarted()
	 * @see #isRemoved()
	 */
	public void start() {
		start(true);
	}

	private boolean preflight(int plan) {
		for (; plan != 0; plan >>>= 4) {
			boolean pass = switch (plan & 15) {
				case BloodRules.CASTER_OP_ENABLED -> isEnabled();
				case BloodRules.CLOCK_OP_UNLOCKED, BloodRules.CLOCK_OP_ALLOWED -> applyProgressStep(plan & 15);
				default -> throw new IllegalStateException("Unknown cast admission check");
			};
			if (!pass) return false;
		}
		return true;
	}

	/** Preparation and child projectiles can delegate their stamina cost to the releasing cast. */
	protected final void start(boolean chargeActivation) {
		var decision25 = BloodGate.CoreAbility_start_decision1.observe(!BloodRules.players_may_start(player != null, starting, removed));
		if (decision25.probe == 2) decision25 = decision25.observe(preflight(CastSchedule.PREFLIGHT));
		if (decision25.accept()) return;
		starting = true;
		try {
			final var origin = player.getWorld();
			final AbilityStartEvent event = new AbilityStartEvent(this);
			Bukkit.getPluginManager().callEvent(event);
			long plan = BloodRules.state_after_event(started, this instanceof PassiveAbility, chargeActivation,
					this instanceof com.projectsevenhavens.spirit.ability.lightspirit.passive.Afterglow);
			for (; plan != 0; plan >>>= 4) {
				int operation = (int) (plan & 15);
				int bit = 1 << operation;
				var gate55 = BloodGate.CoreAbility_start_gate1.observe((CastSchedule.COMMIT_POLICY & (bit << 16)) != 0);
				if (gate55.probe == 2) gate55 = gate55.observe(removed);
				if (gate55.accept()) return;
				boolean pass = true;
				switch (operation) {
					case BloodRules.STATE_OP_CANCEL_NOTICE -> { if (event.isCancelled()) ChatUtil.castCancelled(this); }
					case BloodRules.STATE_OP_PRESENT -> pass = !removed;
					case BloodRules.STATE_OP_ACCEPTED -> pass = !event.isCancelled();
					case BloodRules.STATE_OP_ONLINE -> pass = player.isOnline();
					case BloodRules.STATE_OP_ACCESS -> pass = preflight(CastSchedule.ACCESS);
					case BloodRules.STATE_OP_ALIVE -> pass = !player.isDead();
					case BloodRules.STATE_OP_AFTERGLOW -> player.isDead();
					case BloodRules.STATE_OP_ORIGIN -> pass = origin == player.getWorld();
					case BloodRules.STATE_OP_SESSION -> pass = bPlayer == BendingPlayer.getBendingPlayer(player);
					case BloodRules.STATE_OP_PERMANENT -> pass = bPlayer == null || !bPlayer.isPermaRemoved();
					case BloodRules.RUNTIME_OP_REST -> pass = !Stamina.exhausted(player);
					case BloodRules.RUNTIME_OP_CHARGE -> pass = Stamina.spend(this, false);
					case BloodRules.RUNTIME_OP_START -> {
						started = true;
						startTime = System.currentTimeMillis();
						startTick = getCurrentTick();
						recalculateAttributes();
					}
					case BloodRules.RUNTIME_OP_ATTACH -> {
						final Class<? extends CoreAbility> clazz = getClass();
						INSTANCES_BY_PLAYER.computeIfAbsent(clazz, ignored -> new ConcurrentHashMap<>())
								.computeIfAbsent(player.getUniqueId(), ignored -> new ConcurrentHashMap<>()).put(id, this);
						INSTANCES_BY_CLASS.computeIfAbsent(clazz, ignored -> ConcurrentHashMap.newKeySet()).add(this);
						INSTANCES.add(this);
					}
					case BloodRules.RUNTIME_OP_NOTICE -> ChatUtil.castStarted(this);
					default -> throw new IllegalStateException("Unknown cast commit operation");
				}
				if (!pass) {
					if ((CastSchedule.COMMIT_POLICY & bit) != 0) remove();
					return;
				}
			}
		} finally {
			starting = false;
		}
	}

    // Cached native instruction streams. Each traversal has its own cursor.
    private static final class CastSchedule {
        static final int PREFLIGHT = BloodRules.caster_preflight(true);
        static final int ACCESS = BloodRules.caster_preflight(false);
        static final int COMMIT_POLICY = BloodRules.caster_commit_policy();
        static final int RECOVERY = BloodRules.caster_recovery(true, false);
        static final int ATTRIBUTE = BloodRules.caster_attribute(true);
        static final int MISSING = BloodRules.caster_attribute(false);
        static final long ACTIVE = BloodRules.caster_progress(BloodRules.clock_cast(false));
        static final long PASSIVE = BloodRules.clock_cast(true);
        static final long FLUSH = BloodRules.clock_flush();
        static final int ELEMENT = BloodRules.state_element();
        static final int PHYSICAL = BloodRules.state_contact(true);
        static final int NONPHYSICAL = BloodRules.state_contact(false);
    }

    private boolean applyProgressStep(int operation) {
        return switch (operation) {
            case BloodRules.CLOCK_OP_PRESENT -> !isRemoved();
            case BloodRules.CLOCK_OP_UNLOCKED -> !com.projectsevenhavens.avatar.EnergyLocks.isLocked(player.getUniqueId());
            case BloodRules.CLOCK_OP_ALLOWED -> com.projectsevenhavens.wilds.Wilds.permits(player, this);
            case BloodRules.CLOCK_OP_PROGRESSABLE -> ((PassiveAbility) this).isProgressable();
            case BloodRules.CLOCK_OP_ONLINE -> getPlayer().isOnline();
            case BloodRules.CLOCK_OP_ALIVE -> !getPlayer().isDead();
            case BloodRules.CLOCK_OP_FRESH -> !Stamina.exhausted(getPlayer());
            case BloodRules.CLOCK_OP_INTAKE -> !com.projectsevenhavens.waterbending.plant.PlantRegrowth.drying(this);
            case BloodRules.CLOCK_OP_SUSTAIN -> Stamina.spend(this, true);
            case BloodRules.CLOCK_OP_ADVANCE -> {
                progress();
                yield true;
            }
            case BloodRules.CLOCK_OP_NOTIFY -> {
                Bukkit.getServer().getPluginManager().callEvent(new AbilityProgressEvent(this));
                yield true;
            }
            default -> throw new IllegalStateException("Unknown Blood cast operation " + operation);
        };
    }

    private long runCastPlan(long plan) {
        while (plan != 0) {
            int operation = (int) (plan & 15);
            if (operation == BloodRules.CLOCK_OP_CALLBACKS) return plan >>> 5;
            if (operation == BloodRules.CASTER_OP_BILLABLE) {
                plan >>>= consumesSustainedStamina() ? 5 : 10;
                continue;
            }
            if (!applyProgressStep(operation)) {
                if ((plan & 16) != 0) remove();
                break;
            }
            plan >>>= 5;
        }
        return 0;
    }

	/**
	 * Causes this CoreAbility instance to be removed, and {@link #progress}
	 * will no longer be called every tick. If this method is overridden then
	 * the new method must call <b>super.remove()</b>.
	 *
	 * {@inheritDoc}
	 *
	 * @see #isRemoved()
	 */
	@Override
	public void remove() {
		transition(false, null);
	}

	private void transition(boolean redirect, Player target) {
		long plan = BloodRules.state_transition(redirect, target == player, player != null, removed);
		for (; plan != 0; plan >>>= 4) {
			// Removal marks the cast retired before callbacks. A failed callback
			// cannot defer unlinking to a later remove(), which would be a no-op.
			try {
				switch ((int) (plan & 15)) {
					case BloodRules.STATE_OP_RETIRE -> removed = true;
					case BloodRules.STATE_OP_CONTACTS -> ContactFields.forget(this);
					case BloodRules.STATE_OP_WATER -> com.projectsevenhavens.waterbending.util.WaterIntake.release(this);
					case BloodRules.STATE_OP_END -> Bukkit.getPluginManager().callEvent(new AbilityEndEvent(this));
					case BloodRules.STATE_OP_UNLINK -> {
						var classMap = INSTANCES_BY_PLAYER.get(getClass());
						if (classMap == null) continue;
						var playerMap = classMap.get(player.getUniqueId());
						if (playerMap != null) {
							playerMap.remove(id);
							if (playerMap.isEmpty()) classMap.remove(player.getUniqueId());
						}
						if (classMap.isEmpty()) INSTANCES_BY_PLAYER.remove(getClass());
					}
					case BloodRules.STATE_OP_CACHE -> {
						for (AttributeCache cache : ATTRIBUTE_FIELDS.getOrDefault(getClass(), Map.of()).values()) {
							cache.getInitialValues().remove(this);
							cache.getCurrentModifications().remove(this);
						}
					}
					case BloodRules.STATE_OP_CLASS -> {
						if (INSTANCES_BY_CLASS.containsKey(getClass())) INSTANCES_BY_CLASS.get(getClass()).remove(this);
					}
					case BloodRules.STATE_OP_GLOBAL -> INSTANCES.remove(this);
					case BloodRules.STATE_OP_REDIRECT -> {
						var clazz = getClass();
						if (!INSTANCES_BY_PLAYER.containsKey(clazz)) INSTANCES_BY_PLAYER.put(clazz, new ConcurrentHashMap<>());
						var classMap = INSTANCES_BY_PLAYER.get(clazz);
						if (!classMap.containsKey(target.getUniqueId())) classMap.put(target.getUniqueId(), new ConcurrentHashMap<>());
						classMap.get(target.getUniqueId()).put(getId(), this);
					}
					case BloodRules.STATE_OP_OWNER -> player = target;
					case BloodRules.STATE_OP_PROFILE -> {
						var profile = BendingPlayer.getBendingPlayer(target);
						if (profile != null) bPlayer = profile;
					}
					default -> throw new IllegalStateException("Unknown cast transition");
				}
			} catch (RuntimeException | LinkageError failure) {
				if (redirect || !removed) throw failure;
				ProjectSevenHavens.log.log(java.util.logging.Level.SEVERE,
						"Unable to finish removal step " + (plan & 15) + " for " + getClass().getName(), failure);
			}
		}
	}

	/**
	 * Causes {@link #progress()} to be called on every CoreAbility instance
	 * that has been started and has not been removed.
	 */
	public static void progressAll() {
		for (final Set<CoreAbility> setAbils : INSTANCES_BY_CLASS.values()) {
			for (final CoreAbility abil : setAbils) {
				long stream = abil instanceof PassiveAbility ? CastSchedule.PASSIVE : CastSchedule.ACTIVE;
				try {
					long callbacks = abil.runCastPlan(stream);
					if (callbacks == 0) continue;
					abil.runCastPlan(callbacks);
				} catch (Exception | LinkageError e) {
					for (int plan = CastSchedule.RECOVERY; plan != 0; plan >>>= 4) {
						switch (plan & 15) {
							case BloodRules.CASTER_OP_REPORT -> {
								Bukkit.getLogger().log(java.util.logging.Level.SEVERE,
										"Unable to progress " + abil.getClass().getName(), e);
							}
							case BloodRules.CASTER_OP_NOTIFY -> {
								try {
									abil.getPlayer().sendMessage(UiColors.MUTED + "[" + new SimpleDateFormat("dd-MM-yyyy HH:mm:ss").format(new Date()) + "] " + UiColors.NEGATIVE + "There was an error running " + abil.getName() + ". please notify the server owner describing exactly what you were doing at this moment");
								} catch (Exception | LinkageError me) {
									Bukkit.getLogger().severe("unable to notify ability user of error");
								}
							}
							case BloodRules.CASTER_OP_REMOVE -> {
								try {
									abil.remove();
								} catch (Exception | LinkageError re) {
									Bukkit.getLogger().severe("unable to fully remove ability of above error");
								}
							}
							default -> throw new IllegalStateException("Unknown cast recovery operation");
						}
					}
				}
			}
		}
		for (long tasks = CastSchedule.FLUSH; tasks != 0; tasks >>>= 4) {
			switch ((int) (tasks & 15)) {
				case BloodRules.CLOCK_OP_WATER -> com.projectsevenhavens.waterbending.util.WaterIntake.tick();
				case BloodRules.CLOCK_OP_FOCUS -> com.projectsevenhavens.util.SourceFocus.tick();
				case BloodRules.CLOCK_OP_BEAMS -> {
					try {
						com.projectsevenhavens.spirit.ability.api.SpiritBeam.resolvePending();
					} catch (RuntimeException failure) {
						Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Unable to finish the Spirit Beam frame", failure);
					} finally {
						currentTick++;
					}
				}
				default -> throw new IllegalStateException("Invalid Blood frame flush");
			}
		}
	}

	/**
	 * Removes every CoreAbility instance that has been started but not yet
	 * removed.
	 */
	public static void removeAll() {
		unload(null, null, null);
	}

	// Resolve the bulk shutdown order during registration. A failed runtime
	// at shutdown must not prevent us from reaching the independent addon hooks.
	private static final class RegistrySchedule {
		static final int REMOVE_ALL = BloodRules.state_unload(true, false);
		static final String CORE = ProjectSevenHavens.class.getPackageName();
		static final String SPIRITS = com.projectsevenhavens.spirit.SpiritModule.class.getPackageName() + ".ability";
		static final int REGISTER = BloodRules.caster_registry(SPIRITS.startsWith(CORE + "."));
	}

	private static <T extends CoreAbility> void unload(Class<T> clazz, CoreAbility prototype, String name) {
		int plan = clazz == null ? RegistrySchedule.REMOVE_ALL : BloodRules.state_unload(false, prototype instanceof PassiveAbility);
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.STATE_OP_REMOVE_INSTANCES -> {
					if (clazz != null) {
						for (CoreAbility ability : List.copyOf(getAbilities(clazz))) ability.remove();
						continue;
					}
					for (Set<CoreAbility> abilities : INSTANCES_BY_CLASS.values()) {
						for (CoreAbility ability : abilities) {
							try {
								ability.remove();
							} catch (Exception | LinkageError failure) {
								ProjectSevenHavens.log.log(java.util.logging.Level.SEVERE,
										"Unable to retire ability " + ability.getClass().getName(), failure);
							}
						}
					}
				}
				case BloodRules.STATE_OP_STOP_ADDONS -> {
					for (CoreAbility ability : ABILITIES_BY_NAME.values()) {
						if (ability instanceof AddonAbility addon) {
							try {
								addon.stop();
							} catch (Exception | LinkageError failure) {
								ProjectSevenHavens.log.log(java.util.logging.Level.SEVERE,
										"Unable to stop addon " + ability.getClass().getName(), failure);
							}
						}
					}
				}
				case BloodRules.STATE_OP_UNLOAD_CLASS -> ABILITIES_BY_CLASS.remove(clazz, prototype);
				case BloodRules.STATE_OP_UNLOAD_PASSIVE -> {
					PassiveManager.getPassives().remove(name, prototype);
					PassiveManager.getPassiveClasses().remove((PassiveAbility) prototype);
				}
				case BloodRules.STATE_OP_UNLOAD_NAME -> ABILITIES_BY_NAME.remove(name.toLowerCase(java.util.Locale.ROOT), prototype);
				default -> throw new IllegalStateException("Unknown ability unload operation");
			}
		}
	}

	/**
	 * Returns any T CoreAbility that has been started and not yet removed. May
	 * return null if no such ability exists.
	 *
	 * @param player the player that created the CoreAbility instance
	 * @param clazz the class of the type of CoreAbility
	 * @param <T> the ability type
	 * @return a CoreAbility instance or null
	 */
	public static <T extends CoreAbility> T getAbility(final Player player, final Class<T> clazz) {
		final var instances = getAbilities(player, clazz).iterator();
		return instances.hasNext() ? instances.next() : null;
	}

	/**
	 * Returns a "fake" instance for the CoreAbility represented by abilityName.
	 * This method does not look into CoreAbility instances that were created by
	 * Players, instead this method looks at the CoreAbilities that were created
	 * via Reflection by {@link #registerAbilities()} when the plugin was first
	 * loaded.
	 *
	 * <p>
	 * These "fake" instances have a null player, but methods such as
	 * {@link Ability#getName()}, and {@link Ability#getElement()} will still
	 * work, as will checking the type of the ability with instanceof.
	 *
	 * <p>
	 * CoreAbility coreAbil = getAbility(someString); <br>
	 * if (coreAbil instanceof FireAbility &amp;&amp; coreAbil.isSneakAbility())
	 *
	 * @param abilityName the name of a loaded CoreAbility
	 * @return a "fake" CoreAbility instance, or null if no such ability exists
	 */
	public static CoreAbility getAbility(final String abilityName) {
		return abilityName != null ? ABILITIES_BY_NAME.get(abilityName.toLowerCase(java.util.Locale.ROOT)) : null;
	}

	/**
	 * Returns a "fake" instance for a CoreAbility with the specific class.
	 *
	 * @param clazz the class for the type of CoreAbility to be returned
	 * @return a "fake" CoreAbility instance or null if the ability doesn't exist or <b>isn't enabled</b>
	 */
	public static CoreAbility getAbility(final Class<? extends CoreAbility> clazz) {
		return clazz != null ? ABILITIES_BY_CLASS.get(clazz) : null;
	}

	/**
	 * Gets a list of all "fake" instances of CoreAbilities that have been loaded. May return double ups if abilities
	 * have the same name.
	 * @return a list of "fake" instances for each ability that was loaded by
	 *         {@link #registerAbilities()}
	 */
	public static ArrayList<CoreAbility> getAbilities() {
		return new ArrayList<CoreAbility>(ABILITIES_BY_CLASS.values());
	}

	/**
	 * Gets a list of all "fake" instances of CoreAbilities that have been loaded.
	 * @return a list of "fake" instances for each ability that was loaded by
	 *         {@link #registerAbilities()}
	 */
	public static ArrayList<CoreAbility> getAbilitiesByName() {
		return new ArrayList<CoreAbility>(ABILITIES_BY_NAME.values());
	}

	/**
	 * Returns a Collection of all of the player created instances for a
	 * specific type of CoreAbility.
	 *
	 * @param clazz the class for the type of CoreAbilities
	 * @param <T> the ability type
	 * @return a Collection of real instances
	 */
	public static <T extends CoreAbility> Collection<T> getAbilities(final Class<T> clazz) {
		final var instances = clazz == null ? null : INSTANCES_BY_CLASS.get(clazz);
		return instances == null || instances.isEmpty() ? Collections.emptySet() : (Collection<T>) instances;
	}

	/**
	 * Returns a Collection of specific CoreAbility instances that were created
	 * by the specified player.
	 *
	 * @param player the player that created the instances
	 * @param clazz the class for the type of CoreAbilities
	 * @param <T> the ability type
	 * @return a Collection of real instances
	 */
	public static <T extends CoreAbility> Collection<T> getAbilities(final Player player, final Class<T> clazz) {
		if (player == null || clazz == null) return Collections.emptySet();
		final var players = INSTANCES_BY_PLAYER.get(clazz);
		final var instances = players == null ? null : players.get(player.getUniqueId());
		return instances == null ? Collections.emptySet() : (Collection<T>) instances.values();
	}

	/**
	 * Returns a Collection of all of the CoreAbilities that are currently active.
	 * @return a Collection of all of the CoreAbilities that are currently
	 *         alive. Do not modify this Collection.
	 */
	public static Collection<CoreAbility> getAbilitiesByInstances() {
		return INSTANCES;
	}

	/**
	 * Returns an List of fake instances that were loaded by
	 * {@link #registerAbilities()} filtered by Element.
	 *
	 * @param element the Element of the loaded abilities
	 * @return a list of fake CoreAbility instances
	 */
	public static List<CoreAbility> getAbilitiesByElement(final Element element) {
		final ArrayList<CoreAbility> abilities = new ArrayList<CoreAbility>();
		if (element != null) {
			for (final CoreAbility ability : getAbilities()) {
				if (belongsTo(ability, element)) abilities.add(ability);
			}
		}
		return abilities;
	}

	private static boolean belongsTo(CoreAbility ability, Element element) {
		for (int plan = CastSchedule.ELEMENT; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.STATE_OP_DIRECT -> { if (ability.getElement() == element) return true; }
				case BloodRules.STATE_OP_PARENT -> {
					var gate56 = BloodGate.CoreAbility_belongsTo_gate1.observe(ability.getElement() instanceof SubElement);
					if (gate56.probe == 2) gate56 = gate56.observe(((SubElement) ability.getElement()).getParentElement() == element);
					if (gate56.accept()) return true;
				}
				default -> throw new IllegalStateException("Unknown element lookup operation");
			}
		}
		return false;
	}

	/**
	 * CoreAbility keeps track of plugins that have registered abilities to use
	 * for bending reload purposes <br>
	 * <b>This isn't a simple list, external use isn't recommended</b>
	 *
	 * @return a list of entrys with the plugin name and path abilities can be
	 *         found at
	 */
	public static List<String> getAddonPlugins() {
		return ADDON_PLUGINS;
	}

	/**
	 * Returns true if the player has an active CoreAbility instance of type T.
	 *
	 * @param player the player that created the T instance
	 * @param clazz the class for the type of CoreAbility
	 * @param <T> the ability type
	 * @return true if the player has an active instance of T
	 */
	public static <T extends CoreAbility> boolean hasAbility(final Player player, final Class<T> clazz) {
		return !getAbilities(player, clazz).isEmpty();
	}

	/**
	 * Unloads the ability
	 *
	 * @param clazz Ability class to unload
	 */
	public static <T extends CoreAbility> void unloadAbility(final Class<T> clazz) {
		if (!ABILITIES_BY_CLASS.containsKey(clazz)) {
			return;
		}
		final CoreAbility prototype = ABILITIES_BY_CLASS.get(clazz);
		final String name = prototype.getName();
		unload(clazz, prototype, name);
		ProjectSevenHavens.log.info("Unloaded ability: " + name);
	}

	/**
	 * Returns a Set of all of the players that currently have an active
	 * instance of clazz.
	 *
	 * @param clazz the clazz for the type of CoreAbility
	 * @return a Set of players that have an active instance of clazz
	 */
	public static Set<Player> getPlayers(final Class<? extends CoreAbility> clazz) {
		final HashSet<Player> players = new HashSet<>();
		if (clazz != null) {
			final Map<UUID, Map<Integer, CoreAbility>> uuidMap = INSTANCES_BY_PLAYER.get(clazz);
			if (uuidMap != null) {
				for (final UUID uuid : uuidMap.keySet()) {
					final Player uuidPlayer = Bukkit.getPlayer(uuid);
					if (uuidPlayer != null) {
						players.add(uuidPlayer);
					}
				}
			}
		}
		return players;
	}

	/**
	 * Scans and loads plugin CoreAbilities, and Addon CoreAbilities that are
	 * located in a Jar file inside of the plugins/ProjectSevenHavens/Abilities/ folder.
	 */
	public static void registerAbilities() {
		int plan = RegistrySchedule.REGISTER;
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.CASTER_OP_CLEAR_NAMES -> ABILITIES_BY_NAME.clear();
				case BloodRules.CASTER_OP_CLEAR_TYPES -> ABILITIES_BY_CLASS.clear();
				case BloodRules.CASTER_OP_CLEAR_PASSIVES -> PassiveManager.getPassives().clear();
				case BloodRules.CASTER_OP_CLEAR_LOOKUP -> PassiveManager.getPassiveClasses().clear();
				case BloodRules.CASTER_OP_BUILTIN -> registerPluginAbilities(ProjectSevenHavens.plugin, RegistrySchedule.CORE);
				case BloodRules.CASTER_OP_SPIRIT -> registerPluginAbilities(ProjectSevenHavens.plugin, RegistrySchedule.SPIRITS);
				case BloodRules.CASTER_OP_EXTERNAL -> registerAddonAbilities("/Abilities/");
				default -> throw new IllegalStateException("Unknown registry operation");
			}
		}
	}

	// Internal implementations share a cast name. Keep their class prototypes for mechanics
	// and attributes, but never let jar entry order decide which move owns a bind or /b help.
	private static final Set<Class<? extends CoreAbility>> SHARED_NAME_HELPERS = Set.of(
			com.projectsevenhavens.earthbending.CollapseWall.class,
			com.projectsevenhavens.earthbending.RaiseEarthWall.class,
			com.projectsevenhavens.earthbending.Ripple.class,
			com.projectsevenhavens.firebending.BlazeArc.class,
			com.projectsevenhavens.firebending.BlazeRing.class,
			com.projectsevenhavens.firebending.FireBlastCharged.class,
			com.projectsevenhavens.spirit.ability.dark.DarkSoar.class,
			com.projectsevenhavens.spirit.ability.light.LightSoar.class,
			com.projectsevenhavens.spirit.ability.spirit.PaintChangeColor.class,
			com.projectsevenhavens.spirit.ability.spirit.Soar.class,
			com.projectsevenhavens.waterbending.SurgeWave.class,
			com.projectsevenhavens.waterbending.TorrentWave.class,
			com.projectsevenhavens.waterbending.WaterSpoutWave.class,
			com.projectsevenhavens.waterbending.ice.IceSpikePillar.class,
			com.projectsevenhavens.waterbending.ice.IceSpikePillarField.class);

	/**
	 * Scans a JavaPlugin and registers CoreAbility class files.
	 *
	 * @param plugin a JavaPlugin containing CoreAbility class files
	 * @param packageBase a prefix of the package name, used to increase
	 *            performance
	 * @see #getAbilities()
	 * @see #getAbility(String)
	 */
	public static void registerPluginAbilities(final JavaPlugin plugin, final String packageBase) {
		final AbilityLoader<CoreAbility> abilityLoader = new AbilityLoader<CoreAbility>(plugin, packageBase);
		final List<CoreAbility> loadedAbilities = abilityLoader.load(CoreAbility.class, CoreAbility.class);
		final String entry = plugin.getName() + "::" + packageBase;
		if (!ADDON_PLUGINS.contains(entry)) {
			ADDON_PLUGINS.add(entry);
		}

		for (final CoreAbility coreAbil : loadedAbilities) {
			boolean helper = SHARED_NAME_HELPERS.contains(coreAbil.getClass());
			if (helper) coreAbil.setHiddenAbility(true);
			int roles = BloodRules.state_register(false, coreAbil instanceof AddonAbility, helper,
                    !helper && coreAbil.isEnabled(), coreAbil instanceof ComboAbility,
                    coreAbil instanceof MultiAbility, coreAbil instanceof PassiveAbility);
            if (roles == 0) {
				ABILITIES_BY_CLASS.put(coreAbil.getClass(), coreAbil);
				continue;
			}

			final String name = coreAbil.getName();

			var liveBranch2 = BloodGate.CoreAbility_registerPluginAbilities_branch1.observe(name == null);
			if (liveBranch2.probe == 2) liveBranch2 = liveBranch2.observe(name.equals(""));
			if (liveBranch2.accept()) {
				plugin.getLogger().warning("Ability " + coreAbil.getClass().getName() + " has no name?");
				continue;
			}

			try {
				publishPrototype(coreAbil, name, roles, null);
			} catch (Exception | Error e) {
				plugin.getLogger().warning("The ability " + coreAbil.getName() + " was not able to load, if this message shows again please remove it!");
				e.printStackTrace();
				rollbackPrototype(coreAbil, name, false);
			}
		}
	}

	/**
	 * Scans all of the Jar files in the ProjectSevenHavens Abilities folder and registers
	 * all of the CoreAbility class files that were found.
	 *
	 * @param folder the name of the folder to scan
	 * @see #getAbilities()
	 * @see #getAbility(String)
	 */
	public static void registerAddonAbilities(final String folder) {
		final ProjectSevenHavens plugin = ProjectSevenHavens.plugin;
		final File path = new File(plugin.getDataFolder().toString() + folder);
		if (!path.exists()) {
			path.mkdir();
			return;
		}

		final AddonAbilityLoader<CoreAbility> abilityLoader = new AddonAbilityLoader<CoreAbility>(plugin, path);
		final List<CoreAbility> loadedAbilities = abilityLoader.load(CoreAbility.class, CoreAbility.class);
		final Permission bendingPlayerPerm = Bukkit.getPluginManager().getPermission("bending.player");

		for (final CoreAbility coreAbil : loadedAbilities) {
			boolean external = coreAbil instanceof AddonAbility;
            int roles = BloodRules.state_register(true, external, false, external && coreAbil.isEnabled(),
                    coreAbil instanceof ComboAbility, coreAbil instanceof MultiAbility, coreAbil instanceof PassiveAbility);
            if (roles < 0) {
				plugin.getLogger().warning(coreAbil.getName() + " is an addon ability and must implement the AddonAbility interface");
				continue;
			} else if (roles == 0) {
				ABILITIES_BY_CLASS.put(coreAbil.getClass(), coreAbil);
				//plugin.getLogger().info(coreAbil.getName() + " is disabled");
				continue;
			}

			final String name = coreAbil.getName();

			var liveBranch3 = BloodGate.CoreAbility_registerAddonAbilities_branch1.observe(name == null);
			if (liveBranch3.probe == 2) liveBranch3 = liveBranch3.observe(name.equals(""));
			if (liveBranch3.accept()) {
				plugin.getLogger().warning("AddonAbility " + coreAbil.getClass().getName() + " has no name?");
				continue;
			}

			try {
				publishPrototype(coreAbil, name, roles, bendingPlayerPerm);
			} catch (Exception | Error e) {
				plugin.getLogger().warning("The ability " + coreAbil.getName() + " was not able to load, if this message shows again please remove it!");
				e.printStackTrace();
				rollbackPrototype(coreAbil, name, true);
			}
		}
	}

	private static void rollbackPrototype(CoreAbility ability, String name, boolean external) {
		for (int plan = BloodRules.caster_recovery(false, external); plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.CASTER_OP_STOP -> {
					try {
						((AddonAbility) ability).stop();
					} catch (Exception failure) {
						failure.printStackTrace();
					}
				}
				case BloodRules.CASTER_OP_FORGET_NAME -> ABILITIES_BY_NAME.remove(name.toLowerCase(java.util.Locale.ROOT));
				case BloodRules.CASTER_OP_FORGET_TYPE -> ABILITIES_BY_CLASS.remove(ability.getClass());
				default -> throw new IllegalStateException("Unknown prototype rollback operation");
			}
		}
	}

	private static void publishPrototype(CoreAbility ability, String name, int plan, Permission parent) {
		final int roles = plan & 15;
		for (plan >>>= 4; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.STATE_OP_LOAD -> ((AddonAbility) ability).load();
				case BloodRules.STATE_OP_PUBLISH -> {
					ABILITIES_BY_NAME.put(name.toLowerCase(java.util.Locale.ROOT), ability);
					ABILITIES_BY_CLASS.put(ability.getClass(), ability);
				}
				case BloodRules.STATE_OP_COMBINATION -> {
					final ComboAbility combo = (ComboAbility) ability;
					if (combo.getCombination() == null) continue;
					ComboManager.getComboAbilities().put(name, new ComboManager.ComboAbilityInfo(name, combo.getCombination(), combo));
					ComboManager.getDescriptions().put(name, ability.getDescription());
					ComboManager.getInstructions().put(name, ability.getInstructions());
					ComboManager.getAuthors().put(name, ((AddonAbility) ability).getAuthor());
				}
				case BloodRules.STATE_OP_ROLES -> registerAbilityRoles(ability, name, roles);
				case BloodRules.STATE_OP_PERMISSION -> {
					Permission permission = Bukkit.getPluginManager().getPermission("bending.ability." + ability.getName());
					if (permission != null) continue;
					permission = new Permission("bending.ability." + ability.getName());
					permission.addParent(parent, ((AddonAbility) ability).isDefault());
					Bukkit.getPluginManager().addPermission(permission);
				}
				case BloodRules.STATE_OP_VISIBILITY, BloodRules.STATE_OP_COOLDOWN -> {
					var decision26 = BloodGate.CoreAbility_publishPrototype_decision1.observe(ability.isEnabled());
					if (decision26.probe == 2) decision26 = decision26.observe(ability.isHiddenAbility());
					if (decision26.probe == 3) decision26 = decision26.observe((plan & 15) == BloodRules.STATE_OP_COOLDOWN);
					if (decision26.accept()) {
						CooldownCommand.addCooldownType(ability.getName());
					}
				}
				default -> throw new IllegalStateException("Unknown ability registration operation");
			}
		}
	}

	private static void registerAbilityRoles(CoreAbility coreAbil, String name, int roles) {
		for (int plan = BloodRules.caster_roles(roles); plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.CASTER_OP_MULTI -> {
					final MultiAbility multi = (MultiAbility) coreAbil;
					MultiAbilityManager.multiAbilityList.add(new MultiAbilityInfo(name, multi.getMultiAbilities()));
				}
				case BloodRules.CASTER_OP_HIDE -> coreAbil.setHiddenAbility(true);
				case BloodRules.CASTER_OP_PASSIVE -> PassiveManager.getPassives().put(name, coreAbil);
				case BloodRules.CASTER_OP_LOOKUP -> {
					PassiveAbility passive = (PassiveAbility) coreAbil;
					if (!PassiveManager.getPassiveClasses().containsKey(passive)) {
						PassiveManager.getPassiveClasses().put(passive, coreAbil.getClass());
					}
				}
				default -> throw new IllegalStateException("Unknown prototype role operation");
			}
		}
	}

	public long getStartTime() {
		return this.startTime;
	}

	public long getStartTick() {
		return this.startTick;
	}

	public static long getCurrentTick() {
		return currentTick;
	}

	public long getRunningTicks() {
		return currentTick - this.startTick;
	}

	public boolean isStarted() {
		return this.started;
	}

	public boolean isRemoved() {
		return this.removed;
	}

	public BendingPlayer getBendingPlayer() {
		return this.bPlayer;
	}

	public int getId() {
		return this.id;
	}

	@Override
	public boolean isHiddenAbility() {
		return this.hidden;
	}

	public void setHiddenAbility(final boolean hidden) {
		this.hidden = hidden;
	}

	private static final ClassValue<Integer> CONFIG_PATHS = new ClassValue<>() {
		@Override
		protected Integer computeValue(Class<?> type) {
			return BloodRules.caster_paths(AddonAbility.class.isAssignableFrom(type),
					PassiveAbility.class.isAssignableFrom(type), ComboAbility.class.isAssignableFrom(type));
		}
	};

	private String configurationElement(int kind) {
		String elementName = this.getElement().getName();
		if (this.getElement() instanceof SubElement) {
			elementName = ((SubElement) this.getElement()).getParentElement().getName();
		}
		return switch (kind) {
			case BloodRules.CASTER_OP_REGULAR -> elementName;
			case BloodRules.CASTER_OP_PASSIVE_KEY -> elementName + ".Passive";
			case BloodRules.CASTER_OP_COMBO_KEY -> elementName + ".Combo";
			default -> throw new IllegalStateException("Unknown ability key");
		};
	}

	@Override
	public boolean isEnabled() {
		int kind = CONFIG_PATHS.get(getClass()) & 15;
		if (kind == BloodRules.CASTER_OP_BYPASS) return true;
		String tag = "Abilities." + configurationElement(kind) + "." + this.getName() + ".Enabled";
		// Read once, including inherited defaults. Missing or non-boolean keys stay enabled.
		return !(getConfig().get(tag) instanceof Boolean flag) || flag;
	}

	@Override
	public String getInstructions() {
		String elementName = configurationElement((CONFIG_PATHS.get(getClass()) >>> 4) & 15);
		return ConfigManager.languageConfig.get().contains("Abilities." + elementName + "." + this.getName() + ".Instructions") ? ConfigManager.languageConfig.get().getString("Abilities." + elementName + "." + this.getName() + ".Instructions") : "";
	}

	@Override
	public String getDescription() {
		String elementName = configurationElement((CONFIG_PATHS.get(getClass()) >>> 8) & 15);
		return ConfigManager.languageConfig.get().getString("Abilities." + elementName + "." + this.getName() + ".Description");
	}

	public String getMovePreview(final Player player) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		String displayedMessage = getMovePreviewWithoutCooldownTimer(player, false);
		if (bPlayer.isOnCooldown(this)) {
			final long cooldown = bPlayer.getCooldown(this.getName()) - System.currentTimeMillis();
			displayedMessage += UiColors.DIVIDER + " - " + UiColors.WARNING + TimeUtil.formatTime(cooldown);
		}

		return displayedMessage;
	}

	/** Describe this point for material reactions. Non-physical effects opt out by default. */
	public ElementalPart elementAt(Location point) {
		return ElementalPart.NONE;
	}

	/** Call after checking the traveled path and before applying a hit. True retires only this component. */
	public final boolean reactAt(Location point) {
		return reactAt(point, elementAt(point));
	}

	/** Supply the direction even when a projectile changes heading between frames. */
	public final boolean reactAt(Location point, org.bukkit.util.Vector travel) {
		return reactAt(point, elementAt(point), travel);
	}

	/** Multi-part shots resolve their own material at a swept sample, independent of the cast center. */
	public final boolean reactAt(Location point, ElementalPart part) {
		return reactAt(point, part, null);
	}

	/** Travel is the actual step of this component. Guard fields let receding shots pass. */
	public final boolean reactAt(Location point, ElementalPart part, org.bukkit.util.Vector travel) {
		int plan = part == ElementalPart.NONE ? CastSchedule.NONPHYSICAL : CastSchedule.PHYSICAL;
		for (; plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.STATE_OP_REMOVED -> { if (isRemoved()) return isRemoved(); }
				case BloodRules.STATE_OP_INTERCEPT -> { if (ContactFields.intercept(this, point, part, travel)) return true; }
				case BloodRules.STATE_OP_STATUS -> { if (isRemoved()) return true; }
				case BloodRules.STATE_OP_TOUCH -> TerrainReactions.touch(this, point, part);
				default -> throw new IllegalStateException("Unknown contact operation");
			}
		}
		return false;
	}

	/** Sample one already validated movement step, never a ray through unknown terrain. */
	public final boolean reactAlong(Location from, org.bukkit.util.Vector motion) {
		int n = BloodRules.players_contact_count(motion.length());
        if (n == 0) return true;
        double[] points = new double[n * 3];
        int i = 0;
        while (i < n) {
            double x = from.getX(), y = from.getY(), z = from.getZ();
            double dx = motion.getX(), dy = motion.getY(), dz = motion.getZ();
            if (!BloodRules.runtime_sweep(n, i, x, y, z, dx, dy, dz, points)) return true;
            do {
                int p = 3 * i++;
                Location sample = from.clone();
                sample.setX(points[p]);
                sample.setY(points[p + 1]);
                sample.setZ(points[p + 2]);
                if (reactAt(sample, elementAt(sample), motion)) return true;
            } while (i < n && x == from.getX() && y == from.getY() && z == from.getZ()
                    && dx == motion.getX() && dy == motion.getY() && dz == motion.getZ());
        }
		return false;
	}

	public boolean consumesSustainedStamina() {
		return com.projectsevenhavens.util.BloodCatalog.CoreAbility.consumesSustainedStamina;
	}

    public String getMovePreviewWithoutCooldownTimer(final Player player, boolean forceCooldown) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
        final String name = getName();
        var decision27 = BloodGate.CoreAbility_getMovePreviewWithoutCooldownTimer_decision1.observe(bPlayer.getStance() != null);
        if (decision27.probe == 2) decision27 = decision27.observe(name.equals(bPlayer.getStance().getStanceName()));
        boolean stance = decision27.accept();
        var decision28 = BloodGate.CoreAbility_getMovePreviewWithoutCooldownTimer_decision2.observe(stance);
        if (decision28.probe == 2) decision28 = decision28.observe(name.equals("AvatarState"));
        if (decision28.probe == 3) decision28 = decision28.observe(bPlayer.isAvatarState());
        boolean avatar = decision28.accept();
        var decision29 = BloodGate.CoreAbility_getMovePreviewWithoutCooldownTimer_decision3.observe(stance);
        if (decision29.probe == 2) decision29 = decision29.observe(name.equals("Illumination"));
        if (decision29.probe == 3) decision29 = decision29.observe(com.projectsevenhavens.firebending.Illumination.isLit(player));
        boolean lit = decision29.accept();
        var decision30 = BloodGate.CoreAbility_getMovePreviewWithoutCooldownTimer_decision4.observe(stance);
        if (decision30.probe == 2) decision30 = decision30.observe(name.equals("Tremorsense"));
        if (decision30.probe == 3) decision30 = decision30.observe(bPlayer.isTremorSensing());
        boolean sensing = decision30.accept();
        var decision31 = BloodGate.CoreAbility_getMovePreviewWithoutCooldownTimer_decision5.observe(sensing);
        if (decision31.probe == 2) decision31 = decision31.observe(hasAbility(player, com.projectsevenhavens.earthbending.Tremorsense.class));
        boolean tremor = decision31.accept();
        var decision32 = BloodGate.CoreAbility_getMovePreviewWithoutCooldownTimer_decision6.observe(forceCooldown);
        if (decision32.probe == 2) decision32 = decision32.observe(bPlayer.isOnCooldown(this));
        boolean cooling = decision32.accept();
        boolean source = !forceCooldown && !cooling && bPlayer.getCooldowns().entrySet().stream()
                .anyMatch(entry -> entry.getKey().equalsIgnoreCase(name + ":source")
                        && BloodRules.players_cooling(entry.getValue().getCooldown(), System.currentTimeMillis()));
        int style = BloodRules.runtime_preview(stance, avatar, lit, sensing, tremor, forceCooldown, cooling, source);
        StringBuilder label = new StringBuilder(getElement().getColor().toString());
        if ((style & 1) != 0) label.append(ChatColor.BOLD).append(ChatColor.UNDERLINE);
        if ((style & 2) != 0) label.append(ChatColor.STRIKETHROUGH);
        return label.append(name).toString();
	}

	@Override
	public Player getPlayer() {
		return this.player;
	}

	/**
	 * Changes the player that owns this ability instance. Used for redirection
	 * and other abilities that change the player object.
	 *
	 * @param target The player who now controls the ability
	 */
	public void setPlayer(final Player target) {
		transition(true, target);
	}

	/**
	 * Used by the CollisionManager to check if two instances can collide with
	 * each other. For example, an EarthBlast is not collidable right when the
	 * person selects a source block, but it is collidable once the block begins
	 * traveling.
	 *
	 * @return true if the instance is currently collidable
	 * @see CollisionManager
	 */
	public boolean isCollidable() {
		return com.projectsevenhavens.util.BloodCatalog.CoreAbility.isCollidable;
	}

	/**
	 * The radius for collision of the ability instance. Some circular abilities
	 * are better represented with 1 single Location with a small or large
	 * radius, such as AirShield, FireShield, EarthSmash, WaterManipulation,
	 * EarthBlast, etc. Some abilities consist of multiple Locations with small
	 * radiuses, such as AirSpout, WaterSpout, Torrent, RaiseEarth, AirSwipe,
	 * FireKick, etc.
	 *
	 * @return the radius for a location returned by {@link #getLocations()}
	 * @see CollisionManager
	 */
	public double getCollisionRadius() {
		return DEFAULT_COLLISION_RADIUS;
	}

	/**
	 * Called when this ability instance collides with another. Some abilities
	 * may want advanced behavior on a Collision; e.g. FireCombos only remove
	 * the stream that was hit rather than the entire ability.
	 * <p>
	 * collision.getAbilitySecond() - the ability that we are colliding with
	 * collision.isRemovingFirst() - if this ability should be removed
	 * <p>
	 * This ability should only worry about itself because handleCollision will
	 * be called for the other ability instance as well.
	 *
	 * @param collision with data about the other ability instance
	 * @see CollisionManager
	 */
	public void handleCollision(final Collision collision) {
		if (collision.isRemovingFirst()) {
			this.remove();
		}
	}

	/**
	 * A List of Locations used to represent the ability. Some abilities might
	 * just be 1 Location with a radius, while some might be multiple Locations
	 * with small radiuses.
	 *
	 * @return a List of the ability's locations
	 * @see CollisionManager
	 */
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		locations.add(this.getLocation());
		return locations;
	}

	/**
	 * This method no longer works as of 1.12.0. Instead, listen to the {@link AbilityRecalculateAttributeEvent} to modify
	 * attributes and call {@link #recalculateAttributes()} to call the event.
	 */
	@Deprecated
	public CoreAbility addAttributeModifier(final String attribute, final Number value, final AttributeModifier modification) {
		return this;//.addAttributeModifier(attribute, value, modification, AttributePriority.MEDIUM);
	}

	@Deprecated
	public CoreAbility addAttributeModifier(final String attribute, final Number value, final AttributeModifier modificationType, final AttributePriority priority) {
	    return this;//.addAttributeModifier(attribute, value, modificationType, priority, UUID.randomUUID());
	}

	@Deprecated
	public CoreAbility addAttributeModifier(final String attribute, final Number value, final AttributeModifier modificationType, final AttributePriority priority, final UUID uuid) {
		return this;
	}

	@Deprecated
	public CoreAbility setAttribute(final String attribute, final Object value) {
		return this;
	}

	/**
	 * Recalculate what the ability's attributes should be. This is called
	 * whenever an ability is created, but should be called whenever you want an
	 * ability to recalculate some of it's values. E.g. day turns to night, AvatarState
	 * gets toggled, etc.
	 */
	public void recalculateAttributes() {
		int plan = BloodRules.state_attributes(recalculatingAttributes || removed, attributeValuesCached);
		try {
			for (; plan != 0; plan >>>= 4) {
				switch (plan & 15) {
					case BloodRules.STATE_OP_BUSY -> recalculatingAttributes = true;
					case BloodRules.STATE_OP_CAPTURE -> {
						try {
							for (AttributeCache cache : ATTRIBUTE_FIELDS.getOrDefault(getClass(), Map.of()).values()) {
								cache.getInitialValues().put(this, cache.getField().get(this));
							}
						} catch (IllegalAccessException e) {
							e.printStackTrace();
						}
						attributeValuesCached = true;
					}
					case BloodRules.STATE_OP_REFRESH -> refreshAttributeFields();
					case BloodRules.STATE_OP_IDLE -> recalculatingAttributes = false;
					default -> throw new IllegalStateException("Unknown attribute operation");
				}
			}
		} catch (RuntimeException | Error failure) {
			// An interrupted refresh did not get to execute STATE_OP_IDLE.
			recalculatingAttributes = false;
			throw failure;
		}
	}

	private void refreshAttributeFields() {
		AttributeFrame frame = null;
		for (AttributeCache cache : ATTRIBUTE_FIELDS.getOrDefault(this.getClass(), Map.of()).values()) {
			String attribute = cache.getAttribute();
			Object initialValue = cache.getInitialValues().get(this);

			int plan = initialValue == null ? CastSchedule.MISSING : CastSchedule.ATTRIBUTE;
			AbilityRecalculateAttributeEvent event = null;
			fieldSteps: for (; plan != 0; plan >>>= 4) {
				switch (plan & 15) {
					case BloodRules.CASTER_OP_MISSING ->
						ProjectSevenHavens.log.severe("Initial value for " + attribute + " is null for " + this.getName() + "! Please report this to ProjectSevenHavens!");
					case BloodRules.CASTER_OP_DISPATCH -> {
						event = new AbilityRecalculateAttributeEvent(this, attribute, initialValue);
						Bukkit.getServer().getPluginManager().callEvent(event);
						// A listener may have removed the cast and cleared its attribute caches.
						if (removed) return;
					}
					case BloodRules.CASTER_OP_RECORD -> cache.getCurrentModifications().put(this, event.getModifications());
					case BloodRules.CASTER_OP_RESOLVE, BloodRules.CASTER_OP_ASSIGN -> {
						try {
							if ((plan & 15) == BloodRules.CASTER_OP_ASSIGN) {
								cache.getField().set(this, initialValue);
							} else if (!event.getModifications().isEmpty()) {
								if (frame == null) frame = new AttributeFrame();
								initialValue = frame.resolve(initialValue, event.getModifications());
							}
						} catch (IllegalArgumentException | IllegalAccessException e) {
							ProjectSevenHavens.log.severe("Failed to recalculate attribute " + attribute + " for " + this.getName() + "!");
							e.printStackTrace();
							break fieldSteps;
						}
					}
					default -> throw new IllegalStateException("Unknown attribute field operation");
				}
			}
		}
	}

    // A calculation owns its frame, so nested events on another cast are safe.
    // Ask Number for each JVM conversion directly. For example, narrowing a
    // Double through a long first would give a different int at the limits.
    private static final class AttributeFrame {
        private Object[] references;
        private int[] tags;
        private long[] whole;
        private double[] real;

        private void store(int index, int op, Object value) {
            references[index] = value;
            int p = 2 * index;
            tags[p] = op;
            tags[p + 1] = 0;
            if (value instanceof Number n) {
                tags[p + 1] = n instanceof Double ? 1 : n instanceof Float ? 2 :
                        n instanceof Long ? 3 : n instanceof Integer ? 4 : 5;
                whole[p] = n.longValue();
                whole[p + 1] = n.intValue();
                real[p] = n.doubleValue();
                real[p + 1] = n.floatValue();
            }
        }

        Object resolve(Object initial, Set<AttributeModification> modifiers) {
            int rows = modifiers.size() + 1;
            var liveBranch4 = BloodGate.CoreAbility_resolve_branch1.observe(references == null);
            if (liveBranch4.probe == 2) liveBranch4 = liveBranch4.observe(references.length < rows);
            if (liveBranch4.accept()) {
                references = new Object[rows];
                tags = new int[2 * rows];
                whole = new long[2 * rows];
                real = new double[2 * rows];
            }
            store(0, 4, initial);
            int i = 0;
            for (AttributeModification mod : modifiers) {
                store(++i, mod.getModifier().ordinal(), mod.getModification());
            }
            int result = BloodRules.runtime_attributes(i, tags, whole, real);
            if (result >= 0) return references[result];
            switch (result) {
                case -1 -> { return Double.valueOf(real[0]); }
                case -2 -> { return Float.valueOf((float) real[0]); }
                case -3 -> { return Long.valueOf(whole[0]); }
                case -4 -> { return Integer.valueOf((int) whole[0]); }
                case -5 -> throw new ClassCastException("Expected numeric attribute modifier");
                case -6 -> throw new IllegalArgumentException("Attribute modifier for DIVISION cannot be zero!");
                default -> throw new IllegalStateException("Invalid attribute frame");
            }
        }
    }

	/**
	 * @return the current FileConfiguration for the plugin
	 */
	public static FileConfiguration getConfig() {
		return ConfigManager.getConfig();
	}

	/**
	 * @return the language.yml for the plugin
	 */
	public static FileConfiguration getLanguageConfig() {
		return ConfigManager.languageConfig.get();
	}

	/**
	 * Returns a String used to debug potential CoreAbility memory that can be
	 * caused by a developer forgetting to call {@link #remove()}
	 */
	public static String getDebugString() {
		final StringBuilder sb = new StringBuilder();
		int playerCounter = 0;
		final HashMap<String, Integer> classCounter = new HashMap<>();

		for (final Map<UUID, Map<Integer, CoreAbility>> map1 : INSTANCES_BY_PLAYER.values()) {
			playerCounter++;
			for (final Map<Integer, CoreAbility> map2 : map1.values()) {
				for (final CoreAbility coreAbil : map2.values()) {
					final String simpleName = coreAbil.getClass().getSimpleName();

					if (classCounter.containsKey(simpleName)) {
						classCounter.put(simpleName, classCounter.get(simpleName) + 1);
					} else {
						classCounter.put(simpleName, 1);
					}
				}
			}
		}

		for (final Set<CoreAbility> set : INSTANCES_BY_CLASS.values()) {
			for (final CoreAbility coreAbil : set) {
				final String simpleName = coreAbil.getClass().getSimpleName();
				if (classCounter.containsKey(simpleName)) {
					classCounter.put(simpleName, classCounter.get(simpleName) + 1);
				} else {
					classCounter.put(simpleName, 1);
				}
			}
		}

		sb.append("Class->UUID's in memory: " + playerCounter + "\n");
		sb.append("Abilities in memory:\n");
		for (final String className : classCounter.keySet()) {
			sb.append(className + ": " + classCounter.get(className) + "\n");
		}
		return sb.toString();
	}

	public static double getDefaultCollisionRadius() {
		return DEFAULT_COLLISION_RADIUS;
	}

	public static Map<String, AttributeCache> getAttributeCache(CoreAbility ability) {
		return ATTRIBUTE_FIELDS.get(ability.getClass());
	}

	@Override
	public String toString() {
		return ToStringBuilder.reflectionToString(this, ToStringStyle.MULTI_LINE_STYLE);
	}

	public static class StoredModifier {
	    
	    private final UUID uuid;
	    private final AttributeModifier type;
	    private final Number value;
	    
	    private StoredModifier(UUID uuid, AttributeModifier type, Number value) {
	        this.uuid = uuid;
	        this.type = type;
	        this.value = value;
	    }
	    
	    @Override
	    public boolean equals(Object object) {
	        if (!(object instanceof StoredModifier)) {
	            return false;
	        }
	        
	        return uuid.equals(((StoredModifier) object).uuid);
	    }
	    
	    @Override
	    public int hashCode() {
	        return uuid.hashCode();
	    }
	}
}
