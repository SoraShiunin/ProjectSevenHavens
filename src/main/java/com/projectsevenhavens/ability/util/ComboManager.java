package com.projectsevenhavens.ability.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.chiblocking.combo.Immobilize;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.combo.EarthDomeOthers;
import com.projectsevenhavens.firebending.FireBlastCharged;
import com.projectsevenhavens.firebending.combo.FireKick;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.ReflectionHandler;

public class ComboManager {
	private static final long CLEANUP_DELAY = 20 * 60;
	private static final Map<String, ArrayList<AbilityInformation>> RECENTLY_USED = new ConcurrentHashMap<>();
	private static final HashMap<String, ComboAbilityInfo> COMBO_ABILITIES = new HashMap<>();
	private static final HashMap<String, String> AUTHORS = new HashMap<>();
	private static final HashMap<String, String> DESCRIPTIONS = new HashMap<>();
	private static final HashMap<String, String> INSTRUCTIONS = new HashMap<>();

	public ComboManager() {
		COMBO_ABILITIES.clear();
		DESCRIPTIONS.clear();
		INSTRUCTIONS.clear();

		/*if (ConfigManager.defaultConfig.get().getBoolean("Abilities.Earth.EarthDome.Enabled")) {
			final ArrayList<AbilityInformation> earthDomeOthers = new ArrayList<>();
			earthDomeOthers.add(new AbilityInformation("RaiseEarth", ClickType.RIGHT_CLICK_BLOCK));
			earthDomeOthers.add(new AbilityInformation("Shockwave", ClickType.LEFT_CLICK));
			COMBO_ABILITIES.put("EarthDomeOthers", new ComboAbilityInfo("EarthDomeOthers", earthDomeOthers, EarthDomeOthers.class));
		}*/

		Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, ComboManager::registerCombos, 1L);
		startCleanupTask();
	}

	public static void addComboAbility(final Player player, final ClickType type) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return;
		}

		final String abilityName = bPlayer.getBoundAbilityName();
		if (abilityName == null) {
			return;
		}

		final AbilityInformation info = new AbilityInformation(abilityName, type, System.currentTimeMillis());
		addRecentAbility(player, info);

		final ComboAbilityInfo comboAbil = checkForValidCombo(player);
		if (comboAbil == null) {
			return;
		} else if (!player.hasPermission("bending.ability." + comboAbil.getName())) {
			return;
		}

		final boolean immobilize = "Immobilize".equalsIgnoreCase(comboAbil.getName());
		final Entity contact = immobilize ? Immobilize.findContact(player) : null;
		final boolean nativeFireKick = comboAbil.getComboType() instanceof FireKick;
		final FireBlastCharged kickReservation = nativeFireKick ? FireBlastCharged.reserveForKick(player) : null;
		new BukkitRunnable() {
			@Override
			public void run() {
				if (immobilize) {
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
				if (last.getTime() > System.currentTimeMillis() - 50 && last.getClickType() == type) { //If the ability was within the last tick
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
			if (matches(playerCombo, customAbility.getAbilities()) || matches(playerCombo, customAbility.alternate)) {
				return customAbility;
			}
		}
		return null;
	}

	private static boolean matches(ArrayList<AbilityInformation> recent, ArrayList<AbilityInformation> combination) {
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

	public static void cleanupOldCombos() {
		RECENTLY_USED.clear();
	}

	private static int comboWindow() {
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
		for (CoreAbility ability : CoreAbility.getAbilities()) {
			if (ability instanceof ComboAbility && ability.isEnabled()) {
				final ComboAbility combo = (ComboAbility) ability;
				try { //Using a try catch here because we can run addon code. And that may crash/stop the loop
					ArrayList<AbilityInformation> combination = combo.getCombination();
					if (combination != null) {
						ComboAbilityInfo info = new ComboAbilityInfo(ability.getName(), combination, combo);
						String alternatePath = "Abilities." + ability.getElement().getName() + "." + ability.getName() + ".AlternateCombination";
						var alternate = com.projectsevenhavens.configuration.ConfigManager.defaultConfig.get().getStringList(alternatePath);
						if (!alternate.isEmpty()) info.alternate = ComboUtil.generateCombinationFromList(combo, alternate);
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
