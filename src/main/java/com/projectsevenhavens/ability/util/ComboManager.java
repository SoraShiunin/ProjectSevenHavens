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
import com.projectsevenhavens.airbending.combo.AirSweep;
import com.projectsevenhavens.airbending.combo.Twister;
import com.projectsevenhavens.chiblocking.combo.Immobilize;
import com.projectsevenhavens.earthbending.combo.EarthDomeOthers;
import com.projectsevenhavens.firebending.combo.JetBlast;
import com.projectsevenhavens.firebending.combo.JetBlaze;
import com.projectsevenhavens.waterbending.combo.IceWave;
import com.projectsevenhavens.waterbending.combo.IceBullet;
import com.projectsevenhavens.spirit.ability.dark.combo.Nightmare;
import com.projectsevenhavens.spirit.ability.dark.combo.Infest;
import com.projectsevenhavens.spirit.ability.dark.combo.Overtake;
import com.projectsevenhavens.spirit.ability.dark.combo.Pandemonium;
import com.projectsevenhavens.spirit.ability.light.combo.Awakening;
import com.projectsevenhavens.spirit.ability.light.combo.RadiantCorruption;
import com.projectsevenhavens.spirit.ability.light.combo.Rejuvenate;
import com.projectsevenhavens.spirit.ability.light.combo.Sanctuary;
import com.projectsevenhavens.spirit.ability.primal.PrimalLink;
import com.projectsevenhavens.spirit.ability.primal.PrimalLink2;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.ability.spirit.combo.Phase;
import com.projectsevenhavens.spirit.ability.spirit.combo.Skyrocket;
import com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.combo.EarthDomeSelf;
import com.projectsevenhavens.firebending.FireBlastCharged;
import com.projectsevenhavens.firebending.combo.FireKick;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.ReflectionHandler;

public class ComboManager {
	private static final long CLEANUP_DELAY = 20 * 60;
	private static final Map<String, ArrayList<AbilityInformation>> RECENTLY_USED = new ConcurrentHashMap<>();
	private static final Map<String, Long> LAST_USE = new HashMap<>();
	private static final HashMap<String, ComboAbilityInfo> COMBO_ABILITIES = new LinkedHashMap<>();
	private static final Set<UUID> STARTING = new HashSet<>();
	private static final HashMap<String, String> AUTHORS = new HashMap<>();
	private static final HashMap<String, String> DESCRIPTIONS = new HashMap<>();
	private static final HashMap<String, String> INSTRUCTIONS = new HashMap<>();

	public ComboManager() {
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

	/** Real Chi contacts already supply a victim. Do not select another target on the next tick. */
	public static boolean addChiContact(Player player, Entity victim) {
		var profile = BendingPlayer.getBendingPlayer(player);
		if (STARTING.contains(player.getUniqueId()) || profile == null || victim == null || !victim.isValid() || victim.isDead()
				|| victim.getWorld() != player.getWorld() || !profile.canBendInWorld()) return false;
		String name = profile.getBoundAbilityName();
		if (!"QuickStrike".equalsIgnoreCase(name) && !"SwiftKick".equalsIgnoreCase(name)) return false;
		addRecentAbility(player, new AbilityInformation(name, ClickType.LEFT_CLICK_ENTITY, System.currentTimeMillis()));
		var match = checkForValidCombo(player);
		if (match == null || !(match.getComboType() instanceof Immobilize)
				|| !player.hasPermission("bending.ability." + match.getName())) return false;
		if (!STARTING.add(player.getUniqueId())) return false;
		try {
			var cast = new Immobilize(player, victim);
			if (!cast.isStarted() || cast.isRemoved()) return false;
			RECENTLY_USED.remove(player.getName());
			return true;
		} finally {
			STARTING.remove(player.getUniqueId());
		}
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
		if (STARTING.contains(player.getUniqueId())) return false;
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null || !bPlayer.canBendInWorld()) {
			return false;
		}

		final String abilityName = bPlayer.getBoundAbilityName();
		if (abilityName == null || abilityName.isBlank()) return false;
		if (type == ClickType.RIGHT_CLICK || type == ClickType.RIGHT_CLICK_BLOCK || type == ClickType.RIGHT_CLICK_ENTITY) {
			long tick = CoreAbility.getCurrentTick();
			Long last = LAST_USE.put(player.getName(), tick);
			if (last != null && last == tick) return false;
		}

		final AbilityInformation info = new AbilityInformation(abilityName, type, System.currentTimeMillis());
		if (clicked != null && abilityName.equalsIgnoreCase("RaiseEarth")) info.use = new BlockUse(clicked, clicked.getBlockData());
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
		final ComboAbilityInfo comboAbil = required != null ? required : checkForValidCombo(player);
		if (comboAbil == null) {
			return false;
		} else if (!player.hasPermission("bending.ability." + comboAbil.getName())) {
			return false;
		}

		final var inputs = RECENTLY_USED.get(player.getName());
		final var kind = comboAbil.getComboType();
		if (kind instanceof PrimalLink2 merge) {
			STARTING.add(player.getUniqueId());
			try {
				if (!merge.offer(player)) return false;
				consume(inputs, info);
				return true;
			} finally {
				STARTING.remove(player.getUniqueId());
			}
		}
		final BlockUse source = (kind instanceof EarthDomeSelf || kind instanceof EarthDomeOthers)
				&& inputs.size() >= 2 ? inputs.get(inputs.size() - 2).use : null;
		if (source != null && !source.valid(player)) return false;
		if (kind instanceof Nightmare || kind instanceof Infest || kind instanceof Overtake || kind instanceof Pandemonium
				|| kind instanceof Awakening || kind instanceof RadiantCorruption || kind instanceof Rejuvenate || kind instanceof Sanctuary
				|| (type == ClickType.SHIFT_DOWN && kind instanceof IceBullet)
				|| (type == ClickType.LEFT_CLICK || type == ClickType.LEFT_CLICK_ENTITY)
				&& (kind instanceof JetBlast || kind instanceof JetBlaze || kind instanceof FireKick
				|| kind instanceof AirSweep || kind instanceof Twister || kind instanceof AirStream
				|| kind instanceof EarthDomeOthers || kind instanceof Skyrocket
				|| kind instanceof Phase || kind instanceof Levitation || kind instanceof IceWave)) {
			STARTING.add(player.getUniqueId());
			try {
				// A second Overtake gesture releases the existing group without starting a replacement.
				var held = kind instanceof Overtake ? CoreAbility.getAbility(player, Overtake.class) : null;
				Object instance = ((ComboAbility) kind).createNewComboInstance(player);
				boolean released = held != null && held.isRemoved();
				if (!released && (!(instance instanceof CoreAbility cast) || !cast.isStarted() || cast.isRemoved())) return false;
				consume(inputs, info);
				return true;
			} finally {
				STARTING.remove(player.getUniqueId());
			}
		}

		final boolean selfDome = comboAbil.getComboType() instanceof EarthDomeSelf && type == ClickType.RIGHT_CLICK_BLOCK;
		final Runnable dome = selfDome ? EarthDomeSelf.capture(player, clicked) : null;
		if (selfDome && dome == null) return false;
		final var world = player.getWorld();
		final boolean immobilize = "Immobilize".equalsIgnoreCase(comboAbil.getName());
		final Entity contact = immobilize ? Immobilize.findContact(player) : null;
		final boolean nativeFireKick = comboAbil.getComboType() instanceof FireKick;
		final FireBlastCharged kickReservation = nativeFireKick ? FireBlastCharged.reserveForKick(player) : null;
		new BukkitRunnable() {
			@Override
			public void run() {
				if (!player.isOnline() || player.isDead() || world != player.getWorld()
						|| BendingPlayer.getBendingPlayer(player) != bPlayer || !bPlayer.canBendInWorld()
						|| COMBO_ABILITIES.get(comboAbil.getName()) != comboAbil
						|| !player.hasPermission("bending.ability." + comboAbil.getName())
						|| RECENTLY_USED.get(player.getName()) != inputs || source != null && !source.valid(player)
						|| !consume(inputs, info)) {
					if (kickReservation != null) kickReservation.completeKickReservation(false);
					return;
				}
				if (dome != null) {
					dome.run();
				} else if (immobilize) {
					new Immobilize(player, contact);
				} else if (nativeFireKick) {
					FireKick.completeCombo(player, kickReservation);
				} else if (comboAbil.getComboType() instanceof Class) {
					final Class<?> clazz = (Class<?>) comboAbil.getComboType();
					try {
						ReflectionHandler.instantiateObject(clazz, player);
					} catch (final Exception e) {
						e.printStackTrace();
					}
				} else {
					if (comboAbil.getComboType() instanceof ComboAbility) {
						((ComboAbility) comboAbil.getComboType()).createNewComboInstance(player);
						return;
					}
				}
			}

		}.runTaskLater(ProjectSevenHavens.plugin, 1L);
		return false;
	}

	// A block placement, bind change or a second dispatch can invalidate a delayed combination.
	private static boolean consume(ArrayList<AbilityInformation> inputs, AbilityInformation last) {
		int end = inputs.indexOf(last);
		if (end < 0) return false;
		inputs.subList(0, end + 1).clear();
		return true;
	}

	private record BlockUse(Block block, BlockData expected) {
		boolean valid(Player player) {
			return player.getWorld() == block.getWorld() && block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
					&& expected.equals(block.getBlockData()) && !block.getCollisionShape().getBoundingBoxes().isEmpty()
					&& player.getEyeLocation().distanceSquared(block.getLocation().add(.5, .5, .5)) <= 36
					&& !com.projectsevenhavens.region.RegionProtection.isRegionProtected(player, block.getLocation(), "RaiseEarth");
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
			if (type instanceof TrueConnections || type instanceof PrimalLink && !(type instanceof PrimalLink2)) continue;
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
