package com.projectsevenhavens.ability.util;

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
	private static final long CLEANUP_DELAY = 20 * 60;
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
		Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, ComboManager::registerCombos, 1L);
		startCleanupTask();
	}

	public static void addComboAbility(final Player player, final ClickType type) {
		addComboAbility(player, type, null);
	}

	// A recipe may use a cooling move or a temporary hotbar label. Check the owning
	// element and caster location without attempting a cast or consuming its input.
	private static boolean allowsGesture(Player player, BendingPlayer profile, CoreAbility owner) {
		if (profile == null || profile.getPlayer() != player || !player.isOnline()) return false;
		if (player.isDead() || player.getGameMode() == org.bukkit.GameMode.SPECTATOR || profile.isPermaRemoved()
				|| !profile.canBendInWorld() || Commands.isToggledForAll || !profile.isToggled()
				|| profile.isChiBlocked() || Stamina.exhausted(player)
				|| owner != null && !profile.isElementToggled(owner.getElement())) {
			forget(player);
			return false;
		}
		if (owner == null || !STARTING.add(player.getUniqueId())) return false;
		try {
			boolean protectedHere = RegionProtection.isRegionProtected(player, player.getLocation(), owner);
			if (BendingPlayer.getBendingPlayer(player) != profile) return false;
			if (protectedHere) forget(player);
			return !protectedHere;
		} finally {
			STARTING.remove(player.getUniqueId());
		}
	}

	/** Use the victim from the actual melee event, even when a swing also arrived this tick. */
	public static boolean addChiContact(Player player, Entity victim) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null || victim == null || !victim.isValid() || victim.isDead()
				|| victim.getWorld() != player.getWorld()) return false;
		String name = profile.getBoundAbilityName();
		if (!"QuickStrike".equalsIgnoreCase(name) && !"SwiftKick".equalsIgnoreCase(name)) return false;
		return punch(player, victim);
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
		if (stream != null && stream.getComboType() instanceof AirStream) {
			record(player, contact ? ClickType.LEFT_CLICK_ENTITY : ClickType.LEFT_CLICK, null, stream);
		}
	}

	public static void twisterFinish(Player player, boolean contact) {
		var twister = COMBO_ABILITIES.get("Twister");
		if (twister != null && twister.getComboType() instanceof Twister) {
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
		if (abilityName == null || abilityName.isBlank()) return false;
		final String overlay = MultiAbilityManager.getBoundMultiAbility(player);
		// Editing controls and sphere modes are private to the overlay, even if a label
		// like Stream or Earth also resolves to an ordinary ability.
		if (overlay != null && switch (overlay) {
			case "ShapeEarth", "ShapeIce", "Reshape", "BloodControl", "ElementSphere" -> true;
			default -> false;
		}) return false;
		final CoreAbility owner = CoreAbility.getAbility(overlay == null ? abilityName : overlay);
		if (!allowsGesture(player, bPlayer, owner)) return false;
		if (overlay == null && owner instanceof ComboAbility) {
			if (type != ClickType.LEFT_CLICK && type != ClickType.LEFT_CLICK_ENTITY) return false;
			return debugPunch(player, bPlayer, owner, required, victim);
		}
		if (type == ClickType.RIGHT_CLICK || type == ClickType.RIGHT_CLICK_BLOCK || type == ClickType.RIGHT_CLICK_ENTITY) {
			long tick = CoreAbility.getCurrentTick();
			Long last = LAST_USE.put(player.getName(), tick);
			if (last != null && last == tick) return false;
		}

		// Flight has different labels while flying. Its double-tap gesture belongs to the parent.
		String gesture = "Flight".equals(overlay) && (type == ClickType.SHIFT_UP || type == ClickType.SHIFT_DOWN)
				? overlay : abilityName;
		final AbilityInformation info = new AbilityInformation(gesture, type, System.currentTimeMillis());
		if (clicked != null && type == ClickType.RIGHT_CLICK_BLOCK && player.getWorld() == clicked.getWorld()
				&& clicked.getWorld().isChunkLoaded(clicked.getX() >> 4, clicked.getZ() >> 4)) {
			info.use = new BlockUse(clicked, clicked.getBlockData());
		}
		if (required != null) {
			var candidate = getRecentlyUsedAbilities(player, 31);
			candidate.add(info);
			if (!matches(candidate, required.abilities) && !matches(candidate, required.alternate)) {
				// Shield holds reserve other casts, but must retain intermediate AirStream inputs.
				if (required.getComboType() instanceof AirStream
						&& (partialMatch(candidate, required.abilities) || partialMatch(candidate, required.alternate))) {
					addRecentAbility(player, info);
				}
				return false;
			}
		}
		addRecentAbility(player, info);
		ArrayList<AbilityInformation> inputs = RECENTLY_USED.get(player.getName());
		if (inputs == null || !STARTING.add(player.getUniqueId())) return false;
		try {
			// A refused or cooling recipe leaves the gesture available to the next matching
			// recipe and, ultimately, to the ordinary ability on this same input.
			var world = player.getWorld();
			FireShield shield = CoreAbility.getAbility(player, FireShield.class);
			var candidates = required == null ? new ArrayList<>(COMBO_ABILITIES.values()) : java.util.List.of(required);
			for (ComboAbilityInfo candidate : candidates) {
				if (automatic(candidate.getComboType())) continue;
				var recipe = matches(inputs, candidate.abilities) ? candidate.abilities
						: matches(inputs, candidate.alternate) ? candidate.alternate : null;
				if (recipe == null || !player.hasPermission("bending.ability." + candidate.getName())) continue;
				if (shield != null && !includesShield(inputs, recipe)) continue;
				if (!validUses(player, candidate, inputs, recipe)) continue;
				if (!eligibleSteps(player, bPlayer, candidate, recipe)) continue;
				if (!player.isOnline() || player.isDead() || world != player.getWorld()
						|| BendingPlayer.getBendingPlayer(player) != bPlayer
						|| !abilityName.equals(bPlayer.getBoundAbilityName())
						|| RECENTLY_USED.get(player.getName()) != inputs || inputs.isEmpty() || inputs.getLast() != info
						|| CoreAbility.getAbility(player, FireShield.class) != shield) return false;
				if (COMBO_ABILITIES.get(candidate.getName()) != candidate) continue;
				if (activate(player, candidate.getComboType(), shield, victim, info.use)) {
					consume(inputs, info);
					return true;
				}
			}
			return false;
		} finally {
			STARTING.remove(player.getUniqueId());
		}
	}

	private static boolean automatic(Object kind) {
		return kind instanceof TrueConnections || kind instanceof PrimalLink && !(kind instanceof PrimalLink2);
	}

	/** Operator slots never turn passive/automatic links, hidden helpers or add-ons into shortcuts. */
	public static boolean canDebugBind(Player player, CoreAbility ability) {
		if (player == null || !player.isOp() || player.hasMetadata("NPC") || !(ability instanceof ComboAbility)
				|| ability instanceof com.projectsevenhavens.ability.AddonAbility || automatic(ability)
				|| ability.isHiddenAbility() || !ability.isEnabled()
				|| !player.hasPermission("bending.command.bind") || !player.hasPermission("bending.ability." + ability.getName())) return false;
		// Profile loading may run during the one tick before recipe registration. Activation
		// always requires a live recipe, including for a previously saved operator slot.
		ComboAbilityInfo combo = COMBO_ABILITIES.get(ability.getName());
		return combo == null ? !recipesReady : combo.getComboType().getClass() == ability.getClass()
				&& combo.abilities != null && !combo.abilities.isEmpty();
	}

	private static boolean eligibleSteps(Player player, BendingPlayer profile, ComboAbilityInfo combo,
			java.util.List<AbilityInformation> recipe) {
		// Legacy external recipes may contain mode labels with no standalone ability.
		if (!(combo.getComboType() instanceof CoreAbility ability)
				|| ability instanceof com.projectsevenhavens.ability.AddonAbility) return true;
		if (!ability.isEnabled() || !profile.isElementToggled(ability.getElement()) || !profile.canBindPreview(ability)) return false;
		var seen = new HashSet<String>();
		for (AbilityInformation step : recipe) {
			if (!seen.add(step.getAbilityName())) continue;
			CoreAbility input = CoreAbility.getAbility(step.getAbilityName());
			if (input == null || !input.isEnabled() || !player.hasPermission("bending.ability." + input.getName())
					|| !profile.isElementToggled(input.getElement()) || !profile.canBindPreview(input)) return false;
		}
		return true;
	}

	private static boolean validUses(Player player, ComboAbilityInfo combo, ArrayList<AbilityInformation> inputs,
			java.util.List<AbilityInformation> recipe) {
		Object kind = combo.getComboType();
		boolean ice = kind instanceof IceWalk;
		boolean crevice = kind instanceof Crevice;
		if (!ice && !crevice && !(kind instanceof EarthDomeSelf || kind instanceof EarthDomeOthers)) return true;
		int first = inputs.size() - recipe.size();
		for (int i = 0; i < recipe.size(); i++) {
			ClickType click = recipe.get(i).getClickType();
			if (click != ClickType.RIGHT_CLICK_BLOCK && !((ice || crevice) && click == ClickType.RIGHT_CLICK)) continue;
			if (ice && i < recipe.size() - 1 && !Wilds.flag((IceWalk)kind, "block-use-all", true)) continue;
			if (first + i >= inputs.size()) return false;
			AbilityInformation step = inputs.get(first + i);
			if (step.use == null || !step.use.valid(player, step.getAbilityName())
					|| RegionProtection.isRegionProtected(player, step.use.block().getLocation(), combo.getName())) return false;
			if (ice && Wilds.flag((IceWalk)kind, "block-use-ice", true)
					&& !WaterSourceVolume.isIceMaterial(step.use.block().getType())) return false;
			if (crevice && !com.projectsevenhavens.ability.EarthAbility.isEarthbendable(player, combo.getName(), step.use.block())) return false;
		}
		return true;
	}

	private static boolean debugPunch(Player player, BendingPlayer profile, CoreAbility owner, ComboAbilityInfo required, Entity victim) {
		ComboAbilityInfo combo = COMBO_ABILITIES.get(owner.getName());
		if (combo == null || required != null && required != combo || !canDebugBind(player, owner)
				|| !STARTING.add(player.getUniqueId())) return false;
		try {
			var world = player.getWorld();
			FireShield shield = CoreAbility.getAbility(player, FireShield.class);
			var recipe = combo.abilities;
			if (!eligibleSteps(player, profile, combo, recipe)) {
				recipe = combo.alternate;
				if (recipe == null || recipe.isEmpty() || !eligibleSteps(player, profile, combo, recipe)) return false;
			}
			if (shield != null && recipe.stream().noneMatch(step -> "FireShield".equalsIgnoreCase(step.getAbilityName()))) return false;
			if (!profile.canBendIgnoreCooldowns(owner)) return false;
			ClickType trigger = recipe.getLast().getClickType();
			if (trigger == ClickType.SHIFT_UP || trigger == ClickType.SHIFT_DOWN) BlockSource.update(player, ClickType.SHIFT_DOWN);
			if (trigger == ClickType.RIGHT_CLICK_BLOCK) {
				Block target = BlockSource.aimed(player, 6);
				if (target == null || !new BlockUse(target, target.getBlockData()).valid(player, owner.getName())) return false;
			}
			if (!player.isOnline() || player.isDead() || world != player.getWorld() || !canDebugBind(player, owner)
					|| profile != BendingPlayer.getBendingPlayer(player) || !owner.getName().equals(profile.getBoundAbilityName())
					|| COMBO_ABILITIES.get(owner.getName()) != combo || CoreAbility.getAbility(player, FireShield.class) != shield) return false;
			RECENTLY_USED.remove(player.getName());
			return activate(player, combo.getComboType(), shield, victim, null);
		} finally {
			STARTING.remove(player.getUniqueId());
		}
	}

	private static boolean activate(Player player, Object kind, FireShield shield, Entity victim, BlockUse finalUse) {
		if (kind instanceof PrimalLink2 merge) return merge.offer(player);
		var held = kind instanceof Overtake ? CoreAbility.getAbility(player, Overtake.class) : null;
		Object instance;
		if (kind instanceof IceWalk && finalUse != null) {
			// Bind the passage to the accepted click, including its original natural block data.
			instance = new IceWalk(player, new WaterSourceVolume.Selection(finalUse.block(), finalUse.expected(), null));
		} else if (kind instanceof Immobilize && victim != null) {
			instance = new Immobilize(player, victim);
		} else if (kind instanceof WeakeningJab && victim != null) {
			instance = new WeakeningJab(player, victim);
		} else if (kind instanceof Siphon && victim != null) {
			instance = new Siphon(player, victim);
		} else if (kind instanceof ComboAbility combo) {
			instance = combo.createNewComboInstance(player);
		} else if (kind instanceof Class<?> clazz) {
			try {
				instance = ReflectionHandler.instantiateObject(clazz, player);
			} catch (Exception failure) {
				ProjectSevenHavens.log.log(java.util.logging.Level.WARNING, "Cannot start combo " + clazz.getName(), failure);
				return false;
			}
		} else return false;
		if (held != null && held.isRemoved()) return true;
		if (instance instanceof EarthDomeSelf dome) return dome.startedDome();
		if (instance == null || instance instanceof CoreAbility cast && (!cast.isStarted() || cast.isRemoved())) return false;
		finishShield(shield, instance);
		return true;
	}

	private static boolean includesShield(java.util.List<AbilityInformation> inputs, java.util.List<AbilityInformation> recipe) {
		return matches(inputs, recipe) && recipe.stream().anyMatch(step -> "FireShield".equalsIgnoreCase(step.getAbilityName()));
	}

	private static void finishShield(FireShield shield, Object instance) {
		if (shield != null && !shield.isRemoved() && instance instanceof CoreAbility next
				&& next.isStarted() && !next.isRemoved()) shield.remove();
	}

	// A start hook can change bindings or append input. Consume only through the accepted gesture.
	private static boolean consume(ArrayList<AbilityInformation> inputs, AbilityInformation last) {
		int end = inputs.indexOf(last);
		if (end < 0) return false;
		inputs.subList(0, end + 1).clear();
		return true;
	}

	private record BlockUse(Block block, BlockData expected) {
		boolean valid(Player player, String ability) {
			return player.getWorld() == block.getWorld() && block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
					&& expected.equals(block.getBlockData()) && !block.getCollisionShape().getBoundingBoxes().isEmpty()
					&& player.getEyeLocation().distanceSquared(block.getLocation().add(.5, .5, .5)) <= 36
					&& !RegionProtection.isRegionProtected(player, block.getLocation(), ability);
		}
	}

	public static void bindingChanged(Player player, String previous, String replacement) {
		if (previous == null || previous.equalsIgnoreCase(replacement)) return;
		var inputs = RECENTLY_USED.get(player.getName());
		if (inputs != null && inputs.stream().anyMatch(input -> previous.equalsIgnoreCase(input.getAbilityName()))) forget(player);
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
			if (last.recordedTick > info.recordedTick || info.recordedTick - last.recordedTick > 40) list.clear();
			else if (last.recordedTick == info.recordedTick && info.clickType == ClickType.LEFT_CLICK_ENTITY
					&& last.clickType == ClickType.LEFT_CLICK && last.abilityName.equals(info.abilityName)) list.removeLast();
		}
		list.add(info);
		if (list.size() > 32) list.remove(0);
		RECENTLY_USED.put(name, list);
	}

	/**
	 * Removes a recent combo combination
	 * @param player The player to remove
	 * @param type The type of combo to remove
	 */
	public static void removeRecentType(final Player player, ClickType type) {
		if (RECENTLY_USED.containsKey(player.getName())) {
			ArrayList<AbilityInformation> list = RECENTLY_USED.get(player.getName());

			if (list.size() > 0) {
				AbilityInformation last = list.get(list.size() - 1);
				if (last.recordedTick == CoreAbility.getCurrentTick() && last.getClickType() == type) {
					list.remove(last);
				}
			}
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
		final ArrayList<AbilityInformation> playerCombo = getRecentlyUsedAbilities(player, 32);
		for (final String ability : COMBO_ABILITIES.keySet()) {
			final ComboAbilityInfo customAbility = COMBO_ABILITIES.get(ability);
			// These recipes are shown in help, but completing the live tethers activates them.
			Object type = customAbility.getComboType();
			if (automatic(type)) continue;
			if (matches(playerCombo, customAbility.getAbilities()) || matches(playerCombo, customAbility.alternate)) {
				return customAbility;
			}
		}
		return null;
	}

	private static boolean partialMatch(ArrayList<AbilityInformation> recent, ArrayList<AbilityInformation> recipe) {
		if (recipe == null) return false;
		for (int length = Math.min(recent.size(), recipe.size() - 1); length >= 2; length--) {
			if (matches(recent, recipe.subList(0, length))) return true;
		}
		return false;
	}

	private static boolean matches(java.util.List<AbilityInformation> recent, java.util.List<AbilityInformation> combination) {
		if (combination == null || combination.isEmpty() || recent.size() < combination.size()) return false;
		long newest = CoreAbility.getCurrentTick();
		int window = comboWindow();
		for (int i = 1; i <= combination.size(); i++) {
			AbilityInformation actual = recent.get(recent.size() - i);
			if (CoreAbility.getCurrentTick() - actual.recordedTick > window || (i > 1 && newest - actual.recordedTick > 40)) return false;
			newest = actual.recordedTick;
			AbilityInformation expected = combination.get(combination.size() - i);
			if (actual.getAbilityName().equals(expected.getAbilityName()) && expected.getClickType() == ClickType.RIGHT_CLICK
					&& (actual.getClickType() == ClickType.RIGHT_CLICK_BLOCK || actual.getClickType() == ClickType.RIGHT_CLICK_ENTITY)) continue;
			if (actual.getAbilityName().equals(expected.getAbilityName()) && actual.getClickType() == ClickType.LEFT_CLICK_ENTITY
					&& expected.getClickType() == ClickType.LEFT_CLICK) continue;
			if (!actual.equalsWithoutTime(expected)) return false;
		}
		return true;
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
		return Math.clamp(ConfigManager.ownerSettings().getInt("Properties.Combo.WindowTicks", 100), 1, 1200);
	}

	/**
	 * Gets the player's most recently used abilities, up to a maximum of 10.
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
		if (list.size() < amount) {
			return new ArrayList<AbilityInformation>(list);
		}

		final ArrayList<AbilityInformation> tempList = new ArrayList<AbilityInformation>();
		for (int i = 0; i < amount; i++) {
			tempList.add(0, list.get(list.size() - 1 - i));
		}

		return tempList;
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
				long cutoff = CoreAbility.getCurrentTick() - comboWindow();
				RECENTLY_USED.entrySet().removeIf(entry -> {
					entry.getValue().removeIf(input -> input.recordedTick < cutoff);
					return entry.getValue().isEmpty();
				});
			}
		}.runTaskTimer(ProjectSevenHavens.plugin, 0, CLEANUP_DELAY);
	}

	public static long getCleanupDelay() {
		return CLEANUP_DELAY;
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

	private static void registerCombos() {
		recipesReady = true;
		var abilities = CoreAbility.getAbilities();
		abilities.sort(java.util.Comparator.comparing(CoreAbility::getName, String.CASE_INSENSITIVE_ORDER));
		for (CoreAbility ability : abilities) {
			if (ability instanceof ComboAbility && ability.isEnabled()) {
				final ComboAbility combo = (ComboAbility) ability;
				try { //Using a try catch here because we can run addon code. And that may crash/stop the loop
					ArrayList<AbilityInformation> combination = combo.getCombination();
					if (combination != null) {
						ComboAbilityInfo info = new ComboAbilityInfo(ability.getName(), combination, combo);
						String alternatePath = "Abilities." + ability.getElement().getName() + "." + ability.getName() + ".AlternateCombination";
						var alternate = com.projectsevenhavens.configuration.ConfigManager.defaultConfig.get().getStringList(alternatePath);
						if (!alternate.isEmpty()) info.alternate = ComboUtil.generateCombinationFromList(combo, alternate);
						// Prefer the one-slot finish in help, retaining owner-defined combinations.
						if (combo instanceof Twister && alternate.equals(java.util.List.of("AirShield:SNEAK_DOWN", "AirShield:SNEAK_UP", "Tornado:SNEAK_DOWN", "Tornado:LEFT_CLICK"))
								&& ConfigManager.defaultConfig.get().getStringList("Abilities.Air.Twister.Combination").equals(java.util.List.of(
								"AirShield:SNEAK_DOWN", "AirShield:SNEAK_UP", "Tornado:SNEAK_DOWN", "AirBlast:LEFT_CLICK"))) {
							info.abilities = info.alternate;
							info.alternate = combination;
						}
						ComboManager.getComboAbilities().put(ability.getName(), info);
						ComboManager.getDescriptions().put(ability.getName(), ability.getDescription());
						ComboManager.getInstructions().put(ability.getName(), ability.getInstructions());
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
			return this.getAbilityName().equals(info.getAbilityName()) && this.getClickType().equals(info.getClickType());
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
