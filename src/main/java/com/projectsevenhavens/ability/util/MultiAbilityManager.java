package com.projectsevenhavens.ability.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.board.BendingBoardManager;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.event.PlayerBindChangeEvent;
import com.projectsevenhavens.spirit.ability.light.LightForm;
import com.projectsevenhavens.spirit.ability.spirit.SelfScale;

public class MultiAbilityManager {

	// Bukkit players from successive logins may compare equal. A late quit must
	// never read, remove or replace the new connection's permanent bindings.
	public static Map<Player, HashMap<Integer, String>> playerAbilities = Collections.synchronizedMap(new IdentityHashMap<>());
	public static Map<Player, Integer> playerSlot = Collections.synchronizedMap(new IdentityHashMap<>());
	public static Map<Player, String> playerBoundAbility = Collections.synchronizedMap(new IdentityHashMap<>());
	public static ArrayList<MultiAbilityInfo> multiAbilityList = new ArrayList<MultiAbilityInfo>();

	private record Session(BendingPlayer profile, World world, String name, int slot, List<String> modes) {
		boolean owns(Player player) {
			return profile.getPlayer() == player && BendingPlayer.getBendingPlayer(player) == profile;
		}

		boolean usable(Player player) {
			return owns(player) && player.isOnline() && Bukkit.getPlayer(player.getUniqueId()) == player
					&& !player.isDead() && player.getGameMode() != GameMode.SPECTATOR && player.getWorld() == world
					&& profile.canBendInWorld() && !profile.isPermaRemoved()
					&& !SelfScale.ownsModeInput(player) && !LightForm.ownsModeInput(player);
		}

		boolean permitted(Player player, int index) {
			return player.hasPermission("bending.ability." + name + "." + modes.get(index));
		}
	}

	private static final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
	// A null entry keeps an interrupted bind blocked until its callback unwinds.
	private static final Map<UUID, Player> opening = new HashMap<>();
	private static boolean closingAll;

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
		UUID id = player.getUniqueId();
		if (closingAll || opening.containsKey(id)) return;
		opening.put(id, player);
		try {
			bind(player, multiAbility);
		} finally {
			opening.remove(id);
		}
	}

	private static List<String> modeNames(MultiAbilityInfo registered) {
		var modes = registered.getAbilities();
		if (modes == null || modes.isEmpty() || modes.size() > 9) return List.of();
		List<String> names = new ArrayList<>(modes.size());
		for (var mode : modes) {
			if (mode == null || mode.getName() == null || mode.getName().isBlank()) return List.of();
			names.add(mode.getName());
		}
		return List.copyOf(names);
	}

	private static void bind(Player player, String multiAbility) {
		var registered = getMultiAbility(multiAbility);
		var profile = BendingPlayer.getBendingPlayer(player);
		UUID id = player.getUniqueId();
		if (profile == null || profile.getPlayer() != player || registered == null || Bukkit.getPlayer(id) != player) return;
		int held = player.getInventory().getHeldItemSlot();
		var names = modeNames(registered);
		if (held < 0 || held >= 9 || names.isEmpty()) return;
		Session previous = sessions.get(id);
		if (previous != null && !previous.owns(player)) {
			close(previous);
			previous = null;
		}
		var next = new Session(profile, player.getWorld(), registered.getName(),
				previous == null ? held : previous.slot(), names);
		if (!next.usable(player)) return;
		var underlying = playerAbilities.get(player);
		var saved = profile.savedBinds();
		var event = new PlayerBindChangeEvent(player, next.name(), 0, true, true);
		Bukkit.getPluginManager().callEvent(event);
		if (event.isCancelled() || sessions.get(id) != previous || !ready(player, next, registered, saved, held)) return;

		// Prepare every label before publishing any part of the overlay. Permission
		// hooks and bind listeners can change the player's profile, selection or binds.
		var labels = new HashMap<Integer, String>();
		var modes = List.copyOf(registered.getAbilities());
		for (int index = 0; index < modes.size(); index++) {
			var color = modes.get(index).getAbilityColor();
			labels.put(index + 1, (color == null ? ChatColor.RESET : color).toString()
					+ (next.permitted(player, index) ? "" : ChatColor.STRIKETHROUGH.toString()) + names.get(index));
		}
		if (!ready(player, next, registered, saved, held) || sessions.get(id) != previous
				|| playerAbilities.get(player) != underlying) return;
		if (previous != null) {
			// A repeated request for the active bar must not reset its selected mode.
			if (previous.equals(next)) return;
			close(previous);
			if (!ready(player, next, registered, saved, next.slot()) || sessions.containsKey(id)) return;
		}

		playerSlot.put(player, next.slot());
		playerBoundAbility.put(player, next.name());
		playerAbilities.put(player, saved);
		profile.getAbilities().clear();
		profile.getAbilities().putAll(labels);
		sessions.put(id, next);
		player.getInventory().setHeldItemSlot(0);
		BendingBoardManager.updateModeSlots(player);
	}

	private static boolean ready(Player player, Session next, MultiAbilityInfo registered,
			Map<Integer, String> saved, int held) {
		return opening.get(player.getUniqueId()) == player && next.usable(player)
				&& player.getInventory().getHeldItemSlot() == held && saved.equals(next.profile().savedBinds())
				&& getMultiAbility(next.name()) == registered && next.modes().equals(modeNames(registered));
	}
	
	/** Opaque identity for the active overlay. Editing a saved bind does not change this token. */
	public static Object getSessionToken(Player player) {
		Session session = sessions.get(player.getUniqueId());
		return session != null && session.owns(player) ? session : null;
	}

	/**
	 * Returns the MultiAbility the player has bound. Returns null if no
	 * multiability is bound and active.
	 *
	 * @param player The player to use
	 * @return name of multi ability bounded
	 */
	public static String getBoundMultiAbility(final Player player) {
		Session session = sessions.get(player.getUniqueId());
		return session != null && session.owns(player) ? session.name() : null;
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
		return getBoundMultiAbility(player) != null;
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
		return multiAbility != null && multiAbility.equalsIgnoreCase(getBoundMultiAbility(player));
	}

	/**
	 * Clears all MultiAbility data for a player. Called on player quit event.
	 *
	 * @param player
	 */
	public static void remove(final Player player) {
		UUID id = player.getUniqueId();
		boolean guard = !opening.containsKey(id);
		if (guard || opening.get(id) == player) opening.put(id, null);
		try {
			unbindMultiAbility(player);
		} finally {
			if (guard) opening.remove(id);
		}
	}

	/** End overlays without letting callbacks open replacements during shutdown. */
	public static void removeAll() {
		if (closingAll) return;
		closingAll = true;
		try {
			opening.replaceAll((id, player) -> null);
			for (Session session : List.copyOf(sessions.values())) close(session);
		} finally {
			closingAll = false;
		}
	}

	/**
	 * Keeps track of the player's selected slot while a MultiAbility is active.
	 */
	public static boolean canChangeSlot(final Player player, int slot) {
		if (slot < 0 || slot >= 9) return false;
		Session session = sessions.get(player.getUniqueId());
		if (session == null || !session.owns(player)) return true;
		return slot < session.modes().size() && session.permitted(player, slot)
				&& session.usable(player) && sessions.get(player.getUniqueId()) == session;
	}

	/**
	 * Reverts a player's binds to a previous state before use of a
	 * MultiAbility.
	 *
	 * @param player
	 */
	public static void unbindMultiAbility(final Player player) {
		UUID id = player.getUniqueId();
		if (opening.get(id) == player) opening.put(id, null);
		Session session = sessions.get(id);
		if (session != null && session.profile().getPlayer() == player) close(session);
	}

	private static void close(Session session) {
		var profile = session.profile();
		Player player = profile.getPlayer();
		UUID id = player.getUniqueId();
		if (sessions.get(id) != session || !sessions.remove(id, session)) return;
		// An offhand exchange may have replaced the permanent bar while controls
		// were displayed. Restore the latest saved binds to their original owner.
		HashMap<Integer, String> saved = playerAbilities.remove(player);
		playerBoundAbility.remove(player);
		playerSlot.remove(player);
		if (saved == null) return;
		profile.getAbilities().clear();
		profile.getAbilities().putAll(saved);
		if (!session.owns(player) || !player.isOnline() || Bukkit.getPlayer(id) != player) return;
		player.getInventory().setHeldItemSlot(session.slot());
		// A normal unbind listener may edit the restored binds or immediately reopen.
		Bukkit.getPluginManager().callEvent(new PlayerBindChangeEvent(player, session.name(), session.slot(), false, true));
		if (!closingAll && session.owns(player) && !sessions.containsKey(id)) BendingBoardManager.updateModeSlots(player);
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
