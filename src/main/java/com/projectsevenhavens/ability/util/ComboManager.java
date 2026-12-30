package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.combo.AirStream;
import com.projectsevenhavens.airbending.combo.Twister;
import com.projectsevenhavens.chiblocking.combo.Immobilize;
import com.projectsevenhavens.chiblocking.WeakeningJab;
import com.projectsevenhavens.earthbending.Crevice;
import com.projectsevenhavens.waterbending.blood.Siphon;
import com.projectsevenhavens.waterbending.ice.IceWalk;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.combo.EarthDomeOthers;
import com.projectsevenhavens.spirit.ability.dark.combo.Overtake;
import com.projectsevenhavens.spirit.ability.primal.PrimalLink;
import com.projectsevenhavens.spirit.ability.primal.PrimalLink2;
import com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.combo.EarthDomeSelf;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.ReflectionHandler;

public class ComboManager {
	private static boolean recipesReady;
	private static final Map<String, ArrayList<AbilityInformation>> RECENTLY_USED = new ConcurrentHashMap<>();
	private static final Map<String, Long> LAST_USE = new HashMap<>();
	private static final HashMap<String, ComboAbilityInfo> COMBO_ABILITIES = new LinkedHashMap<>();
	private static final Set<UUID> STARTING = new HashSet<>();
	private static final HashMap<String, String> AUTHORS = new HashMap<>();
	private static final HashMap<String, String> DESCRIPTIONS = new HashMap<>();
	private static final HashMap<String, String> INSTRUCTIONS = new HashMap<>();

	public ComboManager() {
		recipesReady = false;
		COMBO_ABILITIES.clear();
		DESCRIPTIONS.clear();
		INSTRUCTIONS.clear();

		cleanupOldCombos();
		Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, ComboManager::registerCombos, admission()[250]);
		startCleanupTask();
	}

	public static void addComboAbility(final Player player, final ClickType type) {
		addComboAbility(player, type, null);
	}

	// Immutable branch targets, initialized only after the native plugin
	// has loaded. No player or recipe data is cached across callbacks.
	private static volatile int[] admissionRoutes;

	private static int[] admission() {
		int[] routes = admissionRoutes;
		if (routes == null) {
			routes = new int[294];
			if (!BloodRules.pairing_plan(routes)) throw new IllegalStateException("Missing combo lifecycle plan");
			admissionRoutes = routes;
		}
		return routes;
	}

	// A recipe may use a cooling move or a temporary hotbar label. Check the owning
	// element and caster location without attempting a cast or consuming its input.
	private static boolean allowsGesture(Player player, BendingPlayer profile, CoreAbility owner) {
		int[] plan = admission();
		int op = 1;
		boolean guard = false, blocked = false;
		try {
			while (op > 0) {
				boolean result = switch (op) {
					case 1 -> profile != null;
					case 104 -> profile.getPlayer() == player;
					case 105 -> player.isOnline();
					case 2 -> player.isDead();
					case 3 -> player.getGameMode() == org.bukkit.GameMode.SPECTATOR;
					case 4 -> profile.isPermaRemoved();
					case 5 -> profile.canBendInWorld();
					case 6 -> Commands.isToggledForAll;
					case 7 -> profile.isToggled();
					case 8 -> profile.isChiBlocked();
					case 9 -> Stamina.exhausted(player);
					case 10 -> owner != null;
					case 11 -> profile.isElementToggled(owner.getElement());
					case 12 -> guard = STARTING.add(player.getUniqueId());
					case 13 -> {
						blocked = RegionProtection.isRegionProtected(player, player.getLocation(), owner);
						yield BendingPlayer.getBendingPlayer(player) == profile;
					}
					case 14 -> blocked;
					default -> throw new IllegalStateException("Invalid gesture admission stage");
				};
				op = plan[op * 2 + (result ? 1 : 0)];
			}
			if (op == -1) forget(player);
			return op == -2;
		} finally {
			if (guard) STARTING.remove(player.getUniqueId());
		}
	}

	/** Use the victim from the actual melee event, even when a swing also arrived this tick. */
	public static boolean addChiContact(Player player, Entity victim) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null || victim == null) return false;
		boolean valid = victim.isValid();
		var decision68 = BloodGate.ComboManager_addChiContact_decision1.observe(valid);
		if (decision68.probe == 2) decision68 = decision68.observe(victim.isDead());
		boolean dead = decision68.accept();
		var decision69 = BloodGate.ComboManager_addChiContact_decision2.observe(valid);
		if (decision69.probe == 2) decision69 = decision69.observe(dead);
		if (decision69.probe == 3) decision69 = decision69.observe(victim.getWorld() == player.getWorld());
		boolean sameWorld = decision69.accept();
		String name = sameWorld ? profile.getBoundAbilityName() : null;
		var decision70 = BloodGate.ComboManager_addChiContact_decision3.observe(BloodRules.gestures_contact(valid, dead, sameWorld, "QuickStrike".equalsIgnoreCase(name), "SwiftKick".equalsIgnoreCase(name)));
		if (decision70.probe == 2) decision70 = decision70.observe(punch(player, victim));
		return decision70.accept();
	}

	/** Keep the void API for add-ons. Native listeners need to know whether the combo took the gesture. */
	public static boolean use(Player player, ClickType type, Block clicked) {
		return record(player, type, clicked);
	}

	/** Keep the accepted entity for a contact finisher, including a target off the aim ray. */
	public static boolean use(Player player, ClickType type, Block clicked, Entity victim) {
		return record(player, type, clicked, null, victim);
	}

	public static boolean punch(Player player, Entity victim) {
		return record(player, victim == null ? ClickType.LEFT_CLICK : ClickType.LEFT_CLICK_ENTITY, null, null, victim);
	}

	public static void addComboAbility(final Player player, final ClickType type, final Block clicked) {
		record(player, type, clicked);
	}

	/** Return true only if a built-in combo actually took this punch. */
	public static boolean punch(Player player, boolean contact) {
		return record(player, contact ? ClickType.LEFT_CLICK_ENTITY : ClickType.LEFT_CLICK, null);
	}

	public static boolean sneak(Player player, boolean releasing) {
		return record(player, releasing ? ClickType.SHIFT_UP : ClickType.SHIFT_DOWN, null);
	}

	public static void airStreamPunch(Player player, boolean contact) {
		var stream = COMBO_ABILITIES.get("AirStream");
		var gate102 = BloodGate.ComboManager_airStreamPunch_gate1.observe(stream != null);
		if (gate102.probe == 2) gate102 = gate102.observe(stream.getComboType() instanceof AirStream);
		if (gate102.accept()) {
			record(player, contact ? ClickType.LEFT_CLICK_ENTITY : ClickType.LEFT_CLICK, null, stream);
		}
	}

	public static void twisterFinish(Player player, boolean contact) {
		var twister = COMBO_ABILITIES.get("Twister");
		var liveBranch10 = BloodGate.ComboManager_twisterFinish_branch1.observe(twister != null);
		if (liveBranch10.probe == 2) liveBranch10 = liveBranch10.observe(twister.getComboType() instanceof Twister);
		if (liveBranch10.accept()) {
			record(player, contact ? ClickType.LEFT_CLICK_ENTITY : ClickType.LEFT_CLICK, null, twister);
		}
	}

	private static boolean record(Player player, ClickType type, Block clicked) {
		return record(player, type, clicked, null);
	}

	private static boolean record(Player player, ClickType type, Block clicked, ComboAbilityInfo required) {
		return record(player, type, clicked, required, null);
	}

	private static boolean record(Player player, ClickType type, Block clicked, ComboAbilityInfo required, Entity victim) {
		if (STARTING.contains(player.getUniqueId())) return false;
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) return false;
		final String abilityName = bPlayer.getBoundAbilityName();
		var gate103 = BloodGate.ComboManager_record_gate1.observe(abilityName == null);
		if (gate103.probe == 2) gate103 = gate103.observe(abilityName.isBlank());
		if (gate103.accept()) return false;
		final String overlay = MultiAbilityManager.getBoundMultiAbility(player);
		// Editing controls and sphere modes are private to the overlay, even if a label
		// like Stream or Earth also resolves to an ordinary ability.
		int mode = overlay == null ? 1 : BloodRules.chain_overlay(overlay.chars().toArray());
		if (mode == 0) return false;
		final CoreAbility owner = CoreAbility.getAbility(overlay == null ? abilityName : overlay);
		if (!allowsGesture(player, bPlayer, owner)) return false;
		int[] plan = new int[32];
		int op = BloodRules.pattern_record(clickCode(type), overlay != null, mode == 2,
				owner instanceof ComboAbility, clicked != null, required != null, plan);
		if (op == -1) return debugPunch(player, bPlayer, owner, required, victim);
		boolean locked = false;
		AbilityInformation info = null;
		ArrayList<AbilityInformation> inputs = null, recipe = null;
		java.util.Iterator<ComboAbilityInfo> candidates = null;
		ComboAbilityInfo candidate = null;
		org.bukkit.World world = null;
		FireShield shield = null;
		int choice = 0, outcome = 0;
		try {
			while (op > 0) {
				boolean result = switch (op) {
					case 1 -> {
						long tick = CoreAbility.getCurrentTick();
						Long last = LAST_USE.put(player.getName(), tick);
						yield last == null || last != tick;
					}
					case 2, 3 -> {
						info = new AbilityInformation(op == 3 ? overlay : abilityName, type, System.currentTimeMillis());
						yield true;
					}
					case 4 -> player.getWorld() == clicked.getWorld()
							&& clicked.getWorld().isChunkLoaded(clicked.getX() >> 4, clicked.getZ() >> 4);
					case 5 -> {
						info.use = new BlockUse(clicked, clicked.getBlockData());
						yield true;
					}
					case 6 -> {
						var preview = getRecentlyUsedAbilities(player, admission()[1]);
						preview.add(info);
						choice = choose(preview, required, required.getComboType() instanceof AirStream);
						yield choice == -3;
					}
					case 7 -> choice != 0;
					case 8 -> {
						addRecentAbility(player, info);
						yield true;
					}
					case 9 -> {
						addRecentAbility(player, info);
						inputs = RECENTLY_USED.get(player.getName());
						yield inputs != null;
					}
					case 10 -> locked = STARTING.add(player.getUniqueId());
					case 11 -> {
						if (candidates == null) {
							world = player.getWorld();
							shield = CoreAbility.getAbility(player, FireShield.class);
							candidates = (required == null ? new ArrayList<>(COMBO_ABILITIES.values()) : java.util.List.of(required)).iterator();
						}
						yield candidates.hasNext();
					}
					case 12 -> {
						candidate = candidates.next();
						yield automatic(candidate.getComboType());
					}
					case 13 -> {
						recipe = switch (choose(inputs, candidate, false)) {
							case -1 -> candidate.abilities;
							case -2 -> candidate.alternate;
							default -> null;
						};
						yield recipe != null;
					}
					case 14 -> {
						outcome = runRecipe(player, bPlayer, candidate, recipe, world, shield, victim,
								inputs, info, abilityName, null);
						yield outcome != 0;
					}
					case 15 -> outcome == -2;
					default -> throw new IllegalStateException("Invalid gesture stage");
				};
				op = plan[op * 2 + (result ? 1 : 0)];
			}
			return op == -2;
		} finally {
			if (locked) STARTING.remove(player.getUniqueId());
		}
	}

	private static boolean automatic(Object kind) {
		var gate104 = BloodGate.ComboManager_automatic_gate1.observe(kind instanceof TrueConnections);
		if (gate104.probe == 2) gate104 = gate104.observe(kind instanceof PrimalLink);
		if (gate104.accept()) return false;
		return BloodRules.gestures_automatic(kind instanceof TrueConnections, kind instanceof PrimalLink, kind instanceof PrimalLink2);
	}

	/** Operator slots never turn passive/automatic links, hidden helpers or add-ons into shortcuts. */
	public static boolean canDebugBind(Player player, CoreAbility ability) {
		int[] plan = admission();
		int op = 15;
		while (op > 0) {
			boolean result = switch (op) {
				case 15 -> player != null && player.isOp() && !player.hasMetadata("NPC");
				case 16 -> ability instanceof ComboAbility;
				case 17 -> ability instanceof com.projectsevenhavens.ability.AddonAbility;
				case 18 -> automatic(ability);
				case 19 -> ability.isHiddenAbility();
				case 20 -> ability.isEnabled();
				case 21 -> player.hasPermission("bending.command.bind");
				case 22 -> player.hasPermission("bending.ability." + ability.getName());
				default -> throw new IllegalStateException("Invalid operator binding stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		if (op != -2) return false;
		// Profile loading may run during the one tick before recipe registration. Activation
		// always requires a live recipe, including for a previously saved operator slot.
		ComboAbilityInfo combo = COMBO_ABILITIES.get(ability.getName());
		return BloodRules.combo_debug_slot(recipesReady, combo != null,
				combo != null && combo.getComboType().getClass() == ability.getClass(),
				combo != null && combo.abilities != null && !combo.abilities.isEmpty());
	}

	private static boolean eligibleSteps(Player player, BendingPlayer profile, ComboAbilityInfo combo,
			java.util.List<AbilityInformation> recipe) {
		int[] plan = admission();
		int op = 23;
		Object kind = combo.getComboType();
		CoreAbility ability = kind instanceof CoreAbility core ? core : null;
		CoreAbility input = null;
		java.util.Iterator<AbilityInformation> steps = null;
		AbilityInformation step = null;
		var seen = new HashSet<String>();
		while (op > 0) {
			boolean result = switch (op) {
				case 23 -> ability != null;
				case 106 -> !(ability instanceof com.projectsevenhavens.ability.AddonAbility);
				case 24 -> ability.isEnabled();
				case 25 -> profile.isElementToggled(ability.getElement());
				case 26 -> profile.canBindPreview(ability);
				case 27 -> {
					if (steps == null) steps = recipe.iterator();
					yield steps.hasNext();
				}
				case 28 -> {
					step = steps.next();
					yield seen.add(step.getAbilityName());
				}
				case 29 -> (input = CoreAbility.getAbility(step.getAbilityName())) != null;
				case 107 -> input.isEnabled();
				case 30 -> player.hasPermission("bending.ability." + input.getName());
				case 31 -> profile.isElementToggled(input.getElement());
				case 32 -> profile.canBindPreview(input);
				default -> throw new IllegalStateException("Invalid input eligibility stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		return op == -2;
	}

	private static boolean validUses(Player player, ComboAbilityInfo combo, ArrayList<AbilityInformation> inputs,
			java.util.List<AbilityInformation> recipe) {
		Object kind = combo.getComboType();
		boolean ice = kind instanceof IceWalk;
		boolean crevice = kind instanceof Crevice;
		int[] plan = new int[24];
		int op = BloodRules.pattern_source(ice, crevice, kind instanceof EarthDomeSelf || kind instanceof EarthDomeOthers, plan);
		if (op <= 0) return op == -1;
		int first = inputs.size() - recipe.size(), i = -1;
		AbilityInformation step = null;
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> ++i < recipe.size();
				case 2 -> {
					ClickType click = recipe.get(i).getClickType();
					int size = recipe.size();
					var decision71 = BloodGate.ComboManager_validUses_decision1.observe(ice);
					if (decision71.probe == 2) decision71 = decision71.observe(i == size - 1);
					if (decision71.probe == 3) decision71 = decision71.observe(Wilds.flag((IceWalk) kind, "block-use-all", true));
					boolean all = decision71.accept();
					yield BloodRules.chain_source(ice, crevice, clickCode(click), i, size, all) != 0;
				}
				case 3 -> first + i < inputs.size();
				case 4 -> {
					step = inputs.get(first + i);
					yield step.use != null && step.use.valid(player, step.getAbilityName());
				}
				case 5 -> RegionProtection.isRegionProtected(player, step.use.block().getLocation(), combo.getName());
				case 6 -> Wilds.flag((IceWalk)kind, "block-use-ice", true);
				case 7 -> WaterSourceVolume.isIceMaterial(step.use.block().getType());
				case 8 -> com.projectsevenhavens.ability.EarthAbility.isEarthbendable(player, combo.getName(), step.use.block());
				default -> throw new IllegalStateException("Invalid combo source stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		return op == -1;
	}

	private static boolean debugPunch(Player player, BendingPlayer profile, CoreAbility owner, ComboAbilityInfo required, Entity victim) {
		ComboAbilityInfo combo = COMBO_ABILITIES.get(owner.getName());
		boolean acquired = false;
		try {
			int[] plan = admission();
			int op = 33;
			while (op > 0) {
				boolean result = switch (op) {
					case 33 -> combo != null;
					case 34 -> required == null || required == combo;
					case 35 -> canDebugBind(player, owner);
					case 36 -> acquired = STARTING.add(player.getUniqueId());
					case 37 -> {
						var world = player.getWorld();
						FireShield shield = CoreAbility.getAbility(player, FireShield.class);
						yield runRecipe(player, profile, combo, combo.abilities, world, shield, victim,
								null, null, null, owner) == -2;
					}
					default -> throw new IllegalStateException("Unknown operator activation stage");
				};
				op = plan[op * 2 + (result ? 1 : 0)];
			}
			return op == -1;
		} finally {
			if (acquired) STARTING.remove(player.getUniqueId());
		}
	}

	// Each stage reads live state at the time requested by Blood. Never
	// cache permission, region or bind results across a plugin callback.
	private static int runRecipe(Player player, BendingPlayer profile, ComboAbilityInfo combo,
			ArrayList<AbilityInformation> recipe, org.bukkit.World world, FireShield shield, Entity victim,
			ArrayList<AbilityInformation> inputs, AbilityInformation info, String abilityName, CoreAbility debug) {
		int[] plan = new int[56];
		int op = BloodRules.gestures_cast(debug != null, shield != null, plan);
		while (op > 0) {
			if (op == 13) {
				op = plan[40 + clickCode(recipe.getLast().getClickType())];
				continue;
			}
			boolean result = switch (op) {
				case 1 -> player.hasPermission("bending.ability." + combo.getName());
				case 2 -> includesShield(inputs, recipe);
				case 3 -> validUses(player, combo, inputs, recipe);
				case 4, 9 -> eligibleSteps(player, profile, combo, recipe);
				case 5 -> currentCast(player, profile, combo, world, shield, inputs, info, abilityName, null);
				case 6 -> COMBO_ABILITIES.get(combo.getName()) == combo;
				case 7 -> activate(player, combo.getComboType(), shield, victim, info == null ? null : info.use);
				case 8 -> consume(inputs, info);
				case 10 -> {
					recipe = combo.alternate;
					yield recipe != null && !recipe.isEmpty() && eligibleSteps(player, profile, combo, recipe);
				}
				case 11 -> recipe.stream().anyMatch(step -> "FireShield".equalsIgnoreCase(step.getAbilityName()));
				case 12 -> profile.canBendIgnoreCooldowns(debug);
				case 14 -> {
					BlockSource.update(player, ClickType.SHIFT_DOWN);
					yield true;
				}
				case 15 -> {
					Block target = BlockSource.aimed(player, BlockUse.PLAN[0]);
					yield target != null && new BlockUse(target, target.getBlockData()).valid(player, debug.getName());
				}
				case 16 -> player.isOnline() && !player.isDead() && world == player.getWorld();
				case 17 -> canDebugBind(player, debug);
				case 18 -> currentCast(player, profile, combo, world, shield, null, null, null, debug);
				case 19 -> {
					RECENTLY_USED.remove(player.getName());
					yield true;
				}
				default -> throw new IllegalStateException("Invalid recipe dispatch stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		return op;
	}

	// Never sample player, history or spell identity ahead of a permission callback.
	private static boolean currentCast(Player player, BendingPlayer profile, ComboAbilityInfo combo,
			org.bukkit.World world, FireShield shield, ArrayList<AbilityInformation> inputs,
			AbilityInformation info, String abilityName, CoreAbility debug) {
		int[] plan = admission();
		int op = 108;
		while (op > 0) {
			boolean result = switch (op) {
				case 108 -> debug != null;
				case 43 -> player.isOnline();
				case 44 -> player.isDead();
				case 45 -> world == player.getWorld();
				case 46 -> BendingPlayer.getBendingPlayer(player) == profile;
				case 47 -> abilityName.equals(profile.getBoundAbilityName());
				case 48 -> RECENTLY_USED.get(player.getName()) == inputs;
				case 49 -> !inputs.isEmpty();
				case 109 -> inputs.getLast() == info;
				case 50 -> CoreAbility.getAbility(player, FireShield.class) == shield;
				case 51 -> profile == BendingPlayer.getBendingPlayer(player);
				case 52 -> debug.getName().equals(profile.getBoundAbilityName());
				case 53 -> COMBO_ABILITIES.get(debug.getName()) == combo;
				default -> throw new IllegalStateException("Unknown commit stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		return op == -1;
	}

	private static boolean activate(Player player, Object kind, FireShield shield, Entity victim, BlockUse finalUse) {
		int action = BloodRules.chain_launch(kind instanceof PrimalLink2, kind instanceof IceWalk,
				kind instanceof Immobilize, kind instanceof WeakeningJab, kind instanceof Siphon, victim != null,
				finalUse != null, kind instanceof ComboAbility, kind instanceof Class<?>);
		if (action == 1) return ((PrimalLink2) kind).offer(player);
		var held = kind instanceof Overtake ? CoreAbility.getAbility(player, Overtake.class) : null;
		Object instance;
		switch (action) {
			case 2 -> instance = new IceWalk(player, new WaterSourceVolume.Selection(finalUse.block(), finalUse.expected(), null));
			case 3 -> instance = new Immobilize(player, victim);
			case 4 -> instance = new WeakeningJab(player, victim);
			case 5 -> instance = new Siphon(player, victim);
			case 6 -> instance = ((ComboAbility) kind).createNewComboInstance(player);
			case 7 -> {
				Class<?> clazz = (Class<?>) kind;
				try {
					instance = ReflectionHandler.instantiateObject(clazz, player);
				} catch (Exception failure) {
					ProjectSevenHavens.log.log(java.util.logging.Level.WARNING, "Cannot start combo " + clazz.getName(), failure);
					return false;
				}
			}
			default -> { return false; }
		}
		boolean ended = false, dome = false, raised = false, cast = false, started = false, removed = false;
		int outcome = 0;
		int[] plan = admission();
		int op = 79;
		while (op > 0) {
			boolean result = switch (op) {
				case 79 -> ended = held != null && held.isRemoved();
				case 80 -> dome = instance instanceof EarthDomeSelf;
				case 81 -> raised = ((EarthDomeSelf) instance).startedDome();
				case 82 -> cast = instance instanceof CoreAbility;
				case 83 -> started = ((CoreAbility) instance).isStarted();
				case 84 -> removed = ((CoreAbility) instance).isRemoved();
				case 85 -> {
					outcome = BloodRules.chain_outcome(ended, dome, raised, instance != null,
							cast, started, removed, shield != null);
					yield outcome == 2;
				}
				case 103 -> { finishShield(shield, instance); yield true; }
				default -> throw new IllegalStateException("Unknown constructor outcome stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		return outcome != 0;
	}

	private static boolean includesShield(java.util.List<AbilityInformation> inputs, java.util.List<AbilityInformation> recipe) {
		return matches(inputs, recipe) && recipe.stream().anyMatch(step -> "FireShield".equalsIgnoreCase(step.getAbilityName()));
	}

	private static void finishShield(FireShield shield, Object instance) {
		int[] plan = admission();
		int op = 38;
		while (op > 0) {
			boolean result = switch (op) {
				case 38 -> shield != null && !shield.isRemoved();
				case 39 -> instance instanceof CoreAbility;
				case 40 -> ((CoreAbility) instance).isStarted();
				case 41 -> ((CoreAbility) instance).isRemoved();
				case 42 -> { shield.remove(); yield true; }
				default -> throw new IllegalStateException("Unknown shield retirement stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
	}

	// A start hook can change bindings or append input. Consume only through the accepted gesture.
	private static boolean consume(ArrayList<AbilityInformation> inputs, AbilityInformation last) {
		int end = inputs.indexOf(last);
		if (end < 0) return false;
		inputs.subList(0, end + 1).clear();
		return true;
	}

	private record BlockUse(Block block, BlockData expected) {
		private static final int[] PLAN = new int[14];
		static {
			if (BloodRules.pattern_block(PLAN) != 1) throw new IllegalStateException("Missing block plan");
		}

		boolean valid(Player player, String ability) {
			int op = 1;
			while (op > 0) {
				boolean result = switch (op) {
					case 1 -> player.getWorld() == block.getWorld();
					case 2 -> block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
					case 3 -> expected.equals(block.getBlockData());
					case 4 -> block.getCollisionShape().getBoundingBoxes().isEmpty();
					case 5 -> player.getEyeLocation().distanceSquared(block.getLocation().add(.5, .5, .5)) <= PLAN[1];
					case 6 -> RegionProtection.isRegionProtected(player, block.getLocation(), ability);
					default -> throw new IllegalStateException("Invalid clicked block stage");
				};
				op = PLAN[op * 2 + (result ? 1 : 0)];
			}
			return op == -1;
		}
	}

	public static void bindingChanged(Player player, String previous, String replacement) {
		ArrayList<AbilityInformation> inputs = null;
		int[] plan = admission();
		int op = 54;
		while (op > 0) {
			boolean result = switch (op) {
				case 54 -> previous == null || previous.equalsIgnoreCase(replacement);
				case 55 -> (inputs = RECENTLY_USED.get(player.getName())) != null;
				case 56 -> inputs.stream().anyMatch(input -> previous.equalsIgnoreCase(input.getAbilityName()));
				case 57 -> { forget(player); yield true; }
				default -> throw new IllegalStateException("Unknown binding invalidation stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
	}

	/**
	 * Adds an {@link AbilityInformation} to the player's
	 * {@link ComboManager#RECENTLY_USED recentlyUsedAbilities}.
	 *
	 * @param player The player to add the AbilityInformation for
	 * @param info The AbilityInformation to add
	 */
	public static void addRecentAbility(final Player player, final AbilityInformation info) {
		ArrayList<AbilityInformation> list;
		final String name = player.getName();
		if (RECENTLY_USED.containsKey(name)) {
			list = RECENTLY_USED.get(name);
		} else {
			list = new ArrayList<AbilityInformation>();
		}

		if (!list.isEmpty()) {
			AbilityInformation last = list.getLast();
			int[] range = new int[2];
			if (!BloodRules.chain_append(list.size(), last.recordedTick, info.recordedTick, clickCode(last.clickType),
					clickCode(info.clickType), java.util.Objects.equals(last.abilityName, info.abilityName), range)) return;
			if (range[1] < list.size()) list.subList(range[1], list.size()).clear();
			if (range[0] > 0) list.subList(0, range[0]).clear();
		}
		list.add(info);
		RECENTLY_USED.put(name, list);
	}

	/**
	 * Removes a recent combo combination
	 * @param player The player to remove
	 * @param type The type of combo to remove
	 */
	public static void removeRecentType(final Player player, ClickType type) {
		ArrayList<AbilityInformation> list = null;
		AbilityInformation last = null;
		int[] plan = admission();
		int op = 58;
		while (op > 0) {
			boolean result = switch (op) {
				case 58 -> RECENTLY_USED.containsKey(player.getName());
				case 59 -> { list = RECENTLY_USED.get(player.getName()); yield true; }
				case 123 -> list.size() > 0;
				case 60 -> { last = list.get(list.size() - 1); yield true; }
				case 124 -> last.recordedTick == CoreAbility.getCurrentTick();
				case 61 -> last.getClickType() == type;
				case 62 -> { list.remove(last); yield true; }
				default -> throw new IllegalStateException("Unknown gesture withdrawal stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
	}

	/**
	 * Checks if a Player's {@link ComboManager#RECENTLY_USED
	 * recentlyUsedAbilities} contains a valid set of moves to perform any
	 * combos. If it does, it returns the valid combo.
	 *
	 * @param player The player for whom to check if a valid combo has been
	 *            performed
	 * @return The ComboAbility of the combo that has been performed, or null if
	 *         no valid combo was found
	 */
	public static ComboAbilityInfo checkForValidCombo(final Player player) {
		var playerCombo = getRecentlyUsedAbilities(player, admission()[0]);
		var abilities = COMBO_ABILITIES.keySet().iterator();
		ComboAbilityInfo candidate = null;
		int[] plan = admission();
		int op = 63;
		while (op > 0) {
			boolean result = switch (op) {
				case 63 -> abilities.hasNext();
				case 64 -> {
					candidate = COMBO_ABILITIES.get(abilities.next());
					yield automatic(candidate.getComboType());
				}
				case 65 -> lookup(playerCombo, candidate.getAbilities(), plan);
				case 66 -> lookup(playerCombo, candidate.alternate, plan);
				default -> throw new IllegalStateException("Unknown recipe lookup stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		return op == -1 ? candidate : null;
	}

	// Avoid an FFM crossing for recipes whose final name cannot occur on
	// this input. Custom comparison hooks are never filtered by name.
	private static boolean possible(ArrayList<AbilityInformation> inputs, ArrayList<AbilityInformation> recipe) {
		AbilityInformation last = null;
		int[] plan = admission();
		int op = 73;
		while (op > 0) {
			boolean result = switch (op) {
				case 73 -> recipe != null;
				case 114 -> recipe.getClass() == ArrayList.class && inputs.getClass() == ArrayList.class;
				case 74 -> recipe.isEmpty();
				case 75 -> recipe.size() <= inputs.size();
				case 76 -> (last = inputs.getLast()).getClass() == AbilityInformation.class;
				case 77 -> recipe.getLast().getClass() == AbilityInformation.class;
				case 78 -> last.abilityName.equals(recipe.getLast().abilityName);
				default -> throw new IllegalStateException("Unknown final step stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		return op == -1;
	}

	private static int choose(ArrayList<AbilityInformation> inputs, ComboAbilityInfo combo, boolean reserve) {
		int[] plan = admission();
		int op = 67;
		while (op > 0) {
			boolean result = switch (op) {
				case 67 -> reserve;
				case 68 -> possible(inputs, combo.abilities);
				case 69 -> possible(inputs, combo.alternate);
				case 70 -> plain(inputs);
				case 71 -> plain(combo.abilities);
				case 72 -> plain(combo.alternate);
				default -> throw new IllegalStateException("Unknown comparison selection stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		if (op == 0) return 0;
		if (op == -1) {
			var names = new HashMap<String, Integer>();
			long[] history = new long[inputs.size() * 3];
			for (int i = 0; i < inputs.size(); i++) {
				var input = inputs.get(i);
				history[3 * i] = input.recordedTick;
				history[3 * i + 1] = names.computeIfAbsent(input.abilityName, key -> names.size());
				history[3 * i + 2] = clickCode(input.clickType);
			}
			return BloodRules.gestures_recipe(history, encodeRecipe(combo.abilities, names),
					encodeRecipe(combo.alternate, names), CoreAbility.getCurrentTick(),
					ConfigManager.ownerSettings().getInt("Properties.Combo.WindowTicks", BloodTuning.Read_Properties_Combo_WindowTicks), reserve);
		}
		int phase = plan[197];
		while (phase > 0) {
			var recipe = plan[188 + phase] == 1 ? combo.abilities : combo.alternate;
			phase = evaluate(inputs, recipe, phase, combo, reserve);
		}
		return phase;
	}

	private static boolean plain(ArrayList<AbilityInformation> steps) {
		int[] plan = admission();
		int kind = steps == null ? 0 : steps.getClass() == ArrayList.class ? 2 : 1;
		int action = plan[220 + kind];
		if (action <= 0) return action == -1;
		for (var step : steps) {
			int type = step == null ? 0 : step.getClass() != AbilityInformation.class ? 1
					: step.abilityName == null ? 2 : 3;
			if (plan[223 + type] == 0) return false;
		}
		return true;
	}

	// Do not retain tokens across add-on getters. A hook on the next
	// registration may mutate the same input objects in the history copy.
	private static boolean lookup(ArrayList<AbilityInformation> history, ArrayList<AbilityInformation> steps, int[] plan) {
		int op = 116;
		while (op > 0) {
			boolean result = switch (op) {
				case 116 -> steps != null;
				case 117 -> steps.getClass() == ArrayList.class;
				case 118 -> !steps.isEmpty();
				case 119 -> steps.size() <= history.size();
				case 120 -> plain(history);
				case 121 -> plain(steps);
				case 122 -> history.getLast().abilityName.equals(steps.getLast().abilityName);
				default -> throw new IllegalStateException("Unknown recipe lookup mode");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		if (op == 0) return false;
		if (op == -2) return matches(history, steps);
		// Built-in steps use exact name equality. Directly marshal the
		// requested suffix in the layout consumed by the native matcher.
		int width = steps.size(), first = history.size() - width;
		long[] rows = new long[width * 4];
		for (int i = 0; i < width; i++) {
			AbilityInformation actual = history.get(first + i), expected = steps.get(i);
			rows[3 * i] = actual.recordedTick;
			rows[3 * i + 1] = clickCode(actual.clickType);
			rows[3 * i + 2] = clickCode(expected.clickType);
			rows[3 * width + i] = plan[actual.abilityName.equals(expected.abilityName) ? 200 : 199];
		}
		return BloodRules.chain_resolve(plan[197], rows, width, CoreAbility.getCurrentTick(),
				ConfigManager.ownerSettings().getInt("Properties.Combo.WindowTicks",
						BloodTuning.Read_Properties_Combo_WindowTicks), false, false) < 0;
	}

	private static final int[] NO_RECIPE = new int[0];

	private static int[] encodeRecipe(ArrayList<AbilityInformation> steps, Map<String, Integer> names) {
		if (steps == null) return NO_RECIPE;
		int[] data = new int[steps.size() * 2];
		for (int i = 0; i < steps.size(); i++) {
			var step = steps.get(i);
			data[i * 2] = names.getOrDefault(step.abilityName, -1);
			data[i * 2 + 1] = clickCode(step.clickType);
		}
		return data;
	}

	private static boolean partialMatch(ArrayList<AbilityInformation> recent, ArrayList<AbilityInformation> recipe) {
		return matchSuffix(recent, recipe, true);
	}

	private static boolean matches(java.util.List<AbilityInformation> recent, java.util.List<AbilityInformation> combination) {
		return matchSuffix(recent, combination, false);
	}

	private static int clickCode(ClickType click) {
		return click == null ? 15 : click.ordinal();
	}

	// Custom getters and comparators may run plugin code. Follow the live
	// suffix newest first, rejecting stale steps before observing hooks.
	private static boolean matchSuffix(java.util.List<AbilityInformation> recent,
			java.util.List<AbilityInformation> recipe, boolean partial) {
		return evaluate(recent, recipe, admission()[partial ? 198 : 197], null, false) < 0;
	}

	private static int evaluate(java.util.List<AbilityInformation> recent, java.util.List<AbilityInformation> recipe,
			int phase, ComboAbilityInfo combo, boolean reserve) {
		int[] plan = admission();
		boolean partial = plan[192 + phase] != 0;
		java.util.List<AbilityInformation> candidate = recipe;
		AbilityInformation actual = null, expected = null;
		int op = 127, width = 0, index = 0, window = 0;
		long newer = 0;
		while (op > 0) {
			boolean result = switch (op) {
				case 127 -> recipe != null;
				case 128, 145 -> partial;
				case 129 -> {
					width = (int) (BloodRules.chaincast_layout(true, recent.size(), recipe.size()) >>> 32);
					yield true;
				}
				case 130 -> width >= 2;
				case 146 -> { candidate = recipe.subList(0, width--); yield true; }
				case 131 -> !candidate.isEmpty();
				case 132 -> recent.size() >= candidate.size();
				case 133 -> {
					newer = CoreAbility.getCurrentTick();
					window = comboWindow();
					index = 1;
					yield true;
				}
				case 134 -> index <= candidate.size();
				case 135 -> {
					actual = recent.get(recent.size() - index);
					boolean timely = BloodRules.pairing_timely(CoreAbility.getCurrentTick(), newer,
							actual.recordedTick, window, index > 1);
					newer = actual.recordedTick;
					yield timely;
				}
				case 136 -> {
					expected = candidate.get(candidate.size() - index);
					yield actual.getAbilityName().equals(expected.getAbilityName());
				}
				case 137 -> expected.getClickType() == ClickType.RIGHT_CLICK;
				case 138 -> actual.getClickType() == ClickType.RIGHT_CLICK_BLOCK;
				case 139 -> actual.getClickType() == ClickType.RIGHT_CLICK_ENTITY;
				case 140 -> actual.getAbilityName().equals(expected.getAbilityName());
				case 141 -> actual.getClickType() == ClickType.LEFT_CLICK_ENTITY;
				case 142 -> expected.getClickType() == ClickType.LEFT_CLICK;
				case 143 -> actual.equalsWithoutTime(expected);
				case 144 -> { index++; yield true; }
				default -> throw new IllegalStateException("Unknown ordered recipe stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		return BloodRules.chain_phase(phase, op == -1, combo != null && combo.alternate != null, reserve);
	}

	public static void forget(Player player) {
		RECENTLY_USED.remove(player.getName());
		LAST_USE.remove(player.getName());
	}

	public static void cleanupOldCombos() {
		RECENTLY_USED.clear();
		LAST_USE.clear();
	}

	public static int comboWindow() {
		return BloodRules.chain_window(ConfigManager.ownerSettings().getInt("Properties.Combo.WindowTicks", BloodTuning.Read_Properties_Combo_WindowTicks));
	}

	/**
	 * Gets the requested suffix of the player's recorded gestures in input order.
	 *
	 * @param player The player to get recent abilities for
	 * @param amount The amount of recent abilities to get, starting from most
	 *            recent and getting older
	 * @return An ArrayList of the player's recently
	 *         used abilities
	 */
	public static ArrayList<AbilityInformation> getRecentlyUsedAbilities(final Player player, final int amount) {
		final String name = player.getName();
		if (!RECENTLY_USED.containsKey(name)) {
			return new ArrayList<AbilityInformation>();
		}

		final ArrayList<AbilityInformation> list = RECENTLY_USED.get(name);
		int size = list.size();
		int first = BloodRules.chaincast_suffix(size, amount);
		return new ArrayList<>(list.subList(first, size));
	}

	/**
	 * Gets all of the combos for a given element.
	 *
	 * @param element The element to get combos for
	 * @return An ArrayList of the combos for that element
	 */
	public static ArrayList<String> getCombosForElement(final Element element) {
		final ArrayList<String> list = new ArrayList<String>();
		for (final String comboab : COMBO_ABILITIES.keySet()) {
			final CoreAbility coreAbil = CoreAbility.getAbility(comboab);
			if (coreAbil == null) {
				continue;
			}

			Element abilElement = coreAbil.getElement();
			if (abilElement instanceof SubElement) {
				abilElement = ((SubElement) abilElement).getParentElement();
			}

			if (abilElement == element) {
				list.add(comboab);
			}
		}

		Collections.sort(list);
		return list;
	}

	public static void startCleanupTask() {
		new BukkitRunnable() {
			@Override
			public void run() {
				long now = CoreAbility.getCurrentTick();
				int window = comboWindow();
				RECENTLY_USED.entrySet().removeIf(entry -> {
					var inputs = entry.getValue();
					long[] ticks = new long[inputs.size()];
					for (int i = 0; i < ticks.length; i++) ticks[i] = inputs.get(i).recordedTick;
					int count = BloodRules.chain_expire(now, window, ticks);
					for (int i = 0; i < count; i++) inputs.set(i, inputs.get((int) ticks[i]));
					if (count < inputs.size()) inputs.subList(count, inputs.size()).clear();
					return count == 0;
				});
			}
		}.runTaskTimer(ProjectSevenHavens.plugin, admission()[251], getCleanupDelay());
	}

	public static long getCleanupDelay() {
		return admission()[252];
	}

	public static HashMap<String, ComboAbilityInfo> getComboAbilities() {
		return COMBO_ABILITIES;
	}

	public static HashMap<String, String> getAuthors() {
		return AUTHORS;
	}

	public static HashMap<String, String> getDescriptions() {
		return DESCRIPTIONS;
	}

	public static HashMap<String, String> getInstructions() {
		return INSTRUCTIONS;
	}

	private static boolean stockTwister(java.util.List<String> steps, boolean alternate) {
		return BloodRules.pattern_twister(steps.size(), String.join("|", steps).chars().toArray(), alternate);
	}

	private static void registerCombos() {
		recipesReady = true;
		var abilities = CoreAbility.getAbilities();
		abilities.sort(java.util.Comparator.comparing(CoreAbility::getName, String.CASE_INSENSITIVE_ORDER));
		for (CoreAbility ability : abilities) {
			var gate106 = BloodGate.ComboManager_registerCombos_gate1.observe(ability instanceof ComboAbility);
			if (gate106.probe == 2) gate106 = gate106.observe(ability.isEnabled());
			if (gate106.accept()) {
				final ComboAbility combo = (ComboAbility) ability;
				try { //Using a try catch here because we can run addon code. And that may crash/stop the loop
					ArrayList<AbilityInformation> combination = combo.getCombination();
					ComboAbilityInfo info = null;
					java.util.List<String> alternate = null;
					int[] plan = admission();
					int op = 86;
					while (op > 0) {
						boolean result = switch (op) {
							case 86 -> combination != null;
							case 87 -> {
								info = new ComboAbilityInfo(ability.getName(), combination, combo);
								String path = "Abilities." + ability.getElement().getName() + "." + ability.getName() + ".AlternateCombination";
								alternate = ConfigManager.defaultConfig.get().getStringList(path);
								yield alternate.isEmpty();
							}
							case 88 -> { info.alternate = ComboUtil.generateCombinationFromList(combo, alternate); yield true; }
							case 89 -> combo instanceof Twister;
							case 90 -> stockTwister(alternate, true);
							case 91 -> stockTwister(ConfigManager.defaultConfig.get().getStringList("Abilities.Air.Twister.Combination"), false);
							case 92 -> {
								info.abilities = info.alternate;
								info.alternate = combination;
								yield true;
							}
							case 93 -> {
								ComboManager.getComboAbilities().put(ability.getName(), info);
								ComboManager.getDescriptions().put(ability.getName(), ability.getDescription());
								ComboManager.getInstructions().put(ability.getName(), ability.getInstructions());
								yield true;
							}
							default -> throw new IllegalStateException("Unknown registration stage");
						};
						op = plan[op * 2 + (result ? 1 : 0)];
					}
				} catch (Error | Exception e) {
					e.printStackTrace();
				}
			}
		}
	}

	/**
	 * Contains information on an ability used in a combo.
	 *
	 * @author kingbirdy
	 *
	 */
	public static class AbilityInformation {
		private String abilityName;
		private ClickType clickType;
		private long time;
		private final long recordedTick = CoreAbility.getCurrentTick();
		private BlockUse use;

		public AbilityInformation(final String name, final ClickType type) {
			this(name, type, 0);
		}

		public AbilityInformation(final String name, final ClickType type, final long time) {
			this.abilityName = name;
			this.clickType = type;
			this.time = time;
		}

		/**
		 * Compares if two {@link AbilityInformation}'s are equal without
		 * respect to {@link AbilityInformation#time time}.
		 *
		 * @param info The AbilityInformation to compare against
		 * @return True if they are equal without respect to time
		 */
		public boolean equalsWithoutTime(final AbilityInformation info) {
			var policy = BloodGate.ComboManager_equalsWithoutTime;
			while (policy.probe > 0) {
			    policy = policy.observe(switch (policy.probe) {
			        case 1 -> this.getAbilityName().equals(info.getAbilityName());
			        case 2 -> this.getClickType().equals(info.getClickType());
			        default -> throw new IllegalStateException("Unknown cast observation");
			    });
			}
			return policy.accept();
		}

		/**
		 * Gets the name of the ability.
		 *
		 * @return The name of the ability.
		 */
		public String getAbilityName() {
			return this.abilityName;
		}

		/**
		 * Gets the {@link ClickType} of the {@link AbilityInformation}.
		 *
		 * @return The ClickType
		 */
		public ClickType getClickType() {
			return this.clickType;
		}

		public long getTime() {
			return this.time;
		}

		public void setAbilityName(final String abilityName) {
			this.abilityName = abilityName;
		}

		public void setClickType(final ClickType clickType) {
			this.clickType = clickType;
		}

		public void setTime(final long time) {
			this.time = time;
		}

		@Override
		public String toString() {
			return this.abilityName + " " + this.clickType + " " + this.time;
		}
	}

	public static class ComboAbilityInfo {
		private String name;
		private ArrayList<AbilityInformation> abilities;
		private Object comboType;
		private ArrayList<AbilityInformation> alternate;

		public ComboAbilityInfo(final String name, final ArrayList<AbilityInformation> abilities, final Object comboType) {
			this.name = name;
			this.abilities = abilities;
			this.comboType = comboType;
		}


        public java.util.List<AbilityInformation> getAlternateAbilities() {
            return this.alternate == null ? java.util.List.of() : java.util.List.copyOf(this.alternate);
        }

		public ArrayList<AbilityInformation> getAbilities() {
			return this.abilities;
		}

		public Object getComboType() {
			return this.comboType;
		}

		public String getName() {
			return this.name;
		}

		public void setAbilities(final ArrayList<AbilityInformation> abilities) {
			this.abilities = abilities;
		}

		public void setComboType(final Object comboType) {
			this.comboType = comboType;
		}

		public void setName(final String name) {
			this.name = name;
		}

		@Override
		public String toString() {
			return this.name;
		}
	}
}
