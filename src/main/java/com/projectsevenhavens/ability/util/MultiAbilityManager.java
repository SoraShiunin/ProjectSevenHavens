package com.projectsevenhavens.ability.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.board.BendingBoardManager;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.event.PlayerBindChangeEvent;

public class MultiAbilityManager {

	public static Map<Player, HashMap<Integer, String>> playerAbilities = new ConcurrentHashMap<>();
	public static Map<Player, Integer> playerSlot = new ConcurrentHashMap<>();
	public static Map<Player, String> playerBoundAbility = new ConcurrentHashMap<>();
	public static ArrayList<MultiAbilityInfo> multiAbilityList = new ArrayList<MultiAbilityInfo>();

	public MultiAbilityManager() {
		multiAbilityList.clear();
		final ArrayList<MultiAbilityInfoSub> waterArms = new ArrayList<MultiAbilityInfoSub>();
		waterArms.add(new MultiAbilityInfoSub("Pull", Element.WATER));
		waterArms.add(new MultiAbilityInfoSub("Punch", Element.WATER));
		waterArms.add(new MultiAbilityInfoSub("Grapple", Element.WATER));
		waterArms.add(new MultiAbilityInfoSub("Grab", Element.WATER));
		waterArms.add(new MultiAbilityInfoSub("Freeze", Element.ICE));
		waterArms.add(new MultiAbilityInfoSub("Spear", Element.ICE));
        waterArms.add(new MultiAbilityInfoSub("Cling", Element.WATER));
        waterArms.add(new MultiAbilityInfoSub("Ending", Element.WATER));
		multiAbilityList.add(new MultiAbilityInfo("WaterArms", waterArms));
	}

	/**
	 * Sets up a player's binds for a MultiAbility.
	 *
	 * @param player Player having the multiability bound
	 * @param multiAbility MultiAbility being bound
	 */
	public static void bindMultiAbility(final Player player, final String multiAbility) {
		if (closingAll || !opening.add(player.getUniqueId())) return;
		try {
			bind(player, multiAbility);
		} finally {
			opening.remove(player.getUniqueId());
		}
	}

	private static boolean closingAll;
	private static final java.util.Set<java.util.UUID> opening = new java.util.HashSet<>();

	private static void bind(Player player, String multiAbility) {
		var registered = getMultiAbility(multiAbility);
		var previous = playerAbilities.get(player);
		var origin = player.getWorld();
		int slot = player.getInventory().getHeldItemSlot();
		var profile = BendingPlayer.getBendingPlayer(player);
		if (!player.isOnline() || profile == null || profile.getPlayer() != player || registered == null || registered.getAbilities().isEmpty()
				|| registered.getAbilities().size() > 9) return;
		
		final PlayerBindChangeEvent event = new PlayerBindChangeEvent(player, multiAbility, 0, true, true);
		Bukkit.getServer().getPluginManager().callEvent(event);
		if (event.isCancelled() || !player.isOnline() || profile != BendingPlayer.getBendingPlayer(player)
				|| player.isDead() || origin != player.getWorld() || playerAbilities.get(player) != previous
				|| player.getInventory().getHeldItemSlot() != slot || getMultiAbility(multiAbility) != registered) return;

		if (playerAbilities.containsKey(player)) {
			unbindMultiAbility(player);
		}
		
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		
		if (bPlayer != profile || !player.isOnline() || player.isDead() || origin != player.getWorld()
				|| playerAbilities.containsKey(player) || getMultiAbility(multiAbility) != registered) return;
		playerSlot.put(player, player.getInventory().getHeldItemSlot());
		playerBoundAbility.put(player, multiAbility);
		playerAbilities.put(player, new HashMap<Integer, String>(bPlayer.getAbilities()));

		final List<MultiAbilityInfoSub> modes = registered.getAbilities();

		bPlayer.getAbilities().clear();
		for (int i = 0; i < modes.size(); i++) {
			if (!player.hasPermission("bending.ability." + multiAbility + "." + modes.get(i).getName())) {
				bPlayer.getAbilities().put(i + 1, new StringBuilder().append(modes.get(i).getAbilityColor()).append(ChatColor.STRIKETHROUGH).append(modes.get(i).getName()).toString());
			} else {
				bPlayer.getAbilities().put(i + 1, modes.get(i).getAbilityColor() + modes.get(i).getName());
			}
		}
		BendingBoardManager.updateAllSlots(player);
		
		player.getInventory().setHeldItemSlot(0);
	}

	/**
	 * Returns the MultiAbility the player has bound. Returns null if no
	 * multiability is bound and active.
	 *
	 * @param player The player to use
	 * @return name of multi ability bounded
	 */
	public static String getBoundMultiAbility(final Player player) {
		if (playerBoundAbility.containsKey(player)) {
			return playerBoundAbility.get(player);
		}
		return null;
	}

	/**
	 * Returns a MultiAbility based on name.
	 *
	 * @param multiAbility Name of the multiability
	 * @return the multiability object or null
	 */
	public static MultiAbilityInfo getMultiAbility(final String multiAbility) {
		for (final MultiAbilityInfo ma : multiAbilityList) {
			if (ma.getName().equalsIgnoreCase(multiAbility)) {
				return ma;
			}
		}
		return null;
	}

	/**
	 * Returns a boolean based on whether a player has a MultiAbility active.
	 *
	 * @param player The player to check
	 * @return true If player has a multiability active
	 */
	public static boolean hasMultiAbilityBound(final Player player) {
		return playerAbilities.containsKey(player);
	}

	/**
	 * MultiAbility equivalent of
	 * {@link BendingPlayer#getBoundAbility()}. Returns a boolean based
	 * on whether a player has a specific MultiAbility active.
	 *
	 * @param player The player to check
	 * @param multiAbility The multiability name
	 * @return true If player has the specified multiability active
	 */
	public static boolean hasMultiAbilityBound(final Player player, final String multiAbility) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return false;
		}

		return playerAbilities.containsKey(player) && multiAbility.equals(playerBoundAbility.get(player));
	}

	/**
	 * Clears all MultiAbility data for a player. Called on player quit event.
	 *
	 * @param player
	 */
	public static void remove(final Player player) {
		boolean guard = opening.add(player.getUniqueId());
		try {
			unbindMultiAbility(player);
		} finally {
			if (guard) opening.remove(player.getUniqueId());
		}
	}

	/** End overlays without letting callbacks open replacements during shutdown. */
	public static void removeAll() {
		if (closingAll) return;
		closingAll = true;
		try {
			for (Player player : List.copyOf(playerAbilities.keySet())) unbindMultiAbility(player);
			playerSlot.clear();
			playerBoundAbility.clear();
		} finally {
			closingAll = false;
		}
	}

	/**
	 * Keeps track of the player's selected slot while a MultiAbility is active.
	 */
	public static boolean canChangeSlot(final Player player, int slot) {
		if (playerAbilities.isEmpty()) {
			return true;
		}
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer != null) {
			if (bPlayer.getBoundAbility() == null && multiAbilityList.contains(getMultiAbility(playerBoundAbility.getOrDefault(player, "")))) {
				return slot < getMultiAbility(playerBoundAbility.get(player)).getAbilities().size();
			}
		}
		return true;
	}

	/**
	 * Reverts a player's binds to a previous state before use of a
	 * MultiAbility.
	 *
	 * @param player
	 */
	public static void unbindMultiAbility(final Player player) {
		// Restore before dispatching callbacks. A listener may change a bind, quit or open another mode.
		HashMap<Integer, String> saved = playerAbilities.remove(player);
		String name = playerBoundAbility.remove(player);
		Integer slot = playerSlot.remove(player);
		if (saved == null) return;
		var profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null || profile.getPlayer() != player) return;
		profile.getAbilities().clear();
		profile.getAbilities().putAll(saved);
		if (slot != null && slot >= 0 && slot < 9 && player.isOnline()) player.getInventory().setHeldItemSlot(slot);
		if (name != null) Bukkit.getPluginManager().callEvent(new PlayerBindChangeEvent(player, name, false, true));
		if (player.isOnline() && profile == BendingPlayer.getBendingPlayer(player)) BendingBoardManager.updateAllSlots(player);
	}

	/**
	 * MultiAbility class. Manages each MultiAbility's sub abilities.
	 *
	 */
	public static class MultiAbilityInfo {
		private String name;
		private ArrayList<MultiAbilityInfoSub> abilities;

		public MultiAbilityInfo(final String name, final ArrayList<MultiAbilityInfoSub> abilities) {
			this.name = name;
			this.abilities = abilities;
		}

		public ArrayList<MultiAbilityInfoSub> getAbilities() {
			return this.abilities;
		}

		public String getName() {
			return this.name;
		}

		public void setAbilities(final ArrayList<MultiAbilityInfoSub> abilities) {
			this.abilities = abilities;
		}

		public void setName(final String name) {
			this.name = name;
		}
	}

	public static class MultiAbilityInfoSub {
		private String name;
		private Element element;
		private ChatColor color;

		public MultiAbilityInfoSub(final String name, final Element element) {
			this.name = name;
			this.element = element;
		}

		public MultiAbilityInfoSub(final String name, final Element element, final ChatColor color) {
			this.name = name;
			this.element = element;
			this.color = color;
		}

		public Element getElement() {
			return this.element;
		}

		public String getName() {
			return this.name;
		}

		public void setElement(final Element element) {
			this.element = element;
		}

		public void setName(final String name) {
			this.name = name;
		}

		public ChatColor getAbilityColor() {
			if (this.element == null){
				return null;
			}

			if (this.color == null){
				return this.element.getColor();
			}else{
				return this.color;
			}
		}
	}

}
